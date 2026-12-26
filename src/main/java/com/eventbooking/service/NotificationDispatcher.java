package com.eventbooking.service;

import com.eventbooking.model.*;
import com.eventbooking.repository.NotificationRepository;
import jakarta.annotation.Resource;
import jakarta.enterprise.concurrent.ManagedScheduledExecutorService;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;
import jakarta.inject.Inject;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Dispatcheur asynchrone Outbox traitant les notifications en file avec reprises
 * exponentielles (1 min, 5 min, 15 min), récupération après crash et isolation des verrous :
 * les appels réseau aux fournisseurs s'exécutent hors transaction et hors verrous de réservation.
 */
@ApplicationScoped
public class NotificationDispatcher {

    @Inject
    private NotificationRepository notificationRepository;

    @Inject
    private BookingRulesService bookingRulesService;

    @Inject
    private DemoNotificationProvider demoProvider;

    @Inject
    private SmtpEmailProvider smtpEmailProvider;

    @Inject
    private BrevoEmailProvider brevoEmailProvider;

    @Inject
    private TwilioSmsProvider twilioSmsProvider;

    @Resource(lookup = "java:jboss/ee/concurrency/scheduler/default")
    private ManagedScheduledExecutorService managedScheduler;

    private final Clock clock;
    private final ProviderConfiguration providerConfig;
    private final ReentrantLock localBatchLock = new ReentrantLock();
    private EmailProvider customEmailProvider;
    private SmsProvider customSmsProvider;

    public NotificationDispatcher() {
        this(Clock.systemDefaultZone());
    }

    public NotificationDispatcher(Clock clock) {
        this.clock = clock != null ? clock : Clock.systemDefaultZone();
        this.providerConfig = new ProviderConfiguration();
    }

    public NotificationDispatcher(NotificationRepository notificationRepository,
                                  BookingRulesService bookingRulesService,
                                  EmailProvider emailProvider,
                                  SmsProvider smsProvider,
                                  Clock clock) {
        this(notificationRepository, bookingRulesService, emailProvider, smsProvider, clock, new ProviderConfiguration());
    }

    NotificationDispatcher(NotificationRepository notificationRepository,
                           BookingRulesService bookingRulesService,
                           EmailProvider emailProvider,
                           SmsProvider smsProvider,
                           Clock clock,
                           ProviderConfiguration providerConfig) {
        this.notificationRepository = notificationRepository;
        this.bookingRulesService = bookingRulesService;
        this.clock = clock != null ? clock : Clock.systemDefaultZone();
        this.providerConfig = providerConfig != null ? providerConfig : new ProviderConfiguration();
        this.customEmailProvider = emailProvider;
        this.customSmsProvider = smsProvider;
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }

    /**
     * Après validation effective de la transaction métier, planifie le traitement asynchrone
     * via ManagedScheduledExecutorService (jamais de thread Java non géré ni d'appel réseau en transaction).
     */
    public void onNotificationsQueued(@Observes(during = TransactionPhase.AFTER_SUCCESS) NotificationQueuedEvent event) {
        if (event == null || event.notificationIds() == null || event.notificationIds().isEmpty()) {
            return;
        }
        if (managedScheduler != null) {
            managedScheduler.schedule(() -> {
                try {
                    processBatch(25);
                } catch (Exception ignored) {
                    // Les reprises automatiques sont assurées par NotificationScheduler
                }
            }, 50, TimeUnit.MILLISECONDS);
        }
    }

    /**
     * Traite un lot de notifications éligibles (PENDING ou FAILED dont nextRetryAt <= now).
     */
    public int processBatch(int batchSize) {
        if (notificationRepository == null) return 0;
        if (!localBatchLock.tryLock()) {
            return 0;
        }
        try {
            LocalDateTime currentTime = now();
            notificationRepository.recoverStuckProcessingTx(currentTime.minusMinutes(3), currentTime);

            List<Long> claimedIds = notificationRepository.claimDueNotificationIdsTx(currentTime, Math.max(1, batchSize));
            for (Long id : claimedIds) {
                dispatchSingle(id);
            }
            return claimedIds.size();
        } finally {
            localBatchLock.unlock();
        }
    }

    /**
     * Exécute l'envoi d'une notification déjà réclamée en état PROCESSING (hors verrou long).
     */
    public Notification dispatchSingle(Long notificationId) {
        if (notificationId == null || notificationRepository == null) return null;
        Notification n = notificationRepository.findByIdWithDetails(notificationId);
        if (n == null) return null;
        if (n.getStatus() != NotificationStatus.PROCESSING
                && n.getStatus() != NotificationStatus.PENDING
                && n.getStatus() != NotificationStatus.FAILED) {
            return n;
        }

        LocalDateTime currentTime = now();

        String cancelOrSkip = checkPreSendValidity(n, currentTime);
        if (cancelOrSkip != null) {
            NotificationStatus targetStatus = cancelOrSkip.startsWith("SKIP:")
                    ? NotificationStatus.SKIPPED : NotificationStatus.CANCELLED;
            String msg = cancelOrSkip.replaceFirst("^(SKIP|CANCEL):", "");
            return notificationRepository.persistDispatchOutcomeTx(
                    n.getId(), targetStatus, n.getMode(), null, msg, false, null, currentTime);
        }

        NotificationMode initialMode = n.getInitialMode() != null ? n.getInitialMode() : NotificationMode.REAL;
        NotificationMode globalMode = resolveGlobalMode(n);

        // Politique stricte DEMO vs REAL :
        // 1) Une notification créée en DEMO n'est jamais envoyée à un vrai destinataire en mode REAL.
        if (initialMode == NotificationMode.DEMO && globalMode == NotificationMode.REAL) {
            return notificationRepository.persistDispatchOutcomeTx(
                    n.getId(), NotificationStatus.SKIPPED, NotificationMode.DEMO, null,
                    "Notification créée en mode DEMO ignorée en mode REAL (aucun envoi externe sans ré-émission explicite).",
                    false, null, currentTime);
        }
        // 2) Une notification créée en REAL n'est jamais silencieusement simulée après passage en mode DEMO.
        if (initialMode == NotificationMode.REAL && globalMode == NotificationMode.DEMO) {
            return notificationRepository.persistDispatchOutcomeTx(
                    n.getId(), NotificationStatus.FAILED, NotificationMode.REAL, null,
                    "Mode DEMO actif : notification créée en mode REAL suspendue (aucune simulation silencieuse ; réactivez REAL pour la relancer).",
                    false, null, currentTime);
        }

        NotificationMode effectiveMode = initialMode;
        ProviderResult result;
        if (effectiveMode == NotificationMode.DEMO) {
            DemoNotificationProvider demo = demoProvider != null ? demoProvider : new DemoNotificationProvider();
            result = n.getChannel() == NotificationChannel.EMAIL ? demo.sendEmail(n) : demo.sendSms(n);
        } else {
            EmailProvider emailProv = resolveRealEmailProvider();
            SmsProvider smsProv = customSmsProvider != null
                    ? customSmsProvider
                    : (twilioSmsProvider != null ? twilioSmsProvider : new TwilioSmsProvider());
            result = n.getChannel() == NotificationChannel.EMAIL ? emailProv.sendEmail(n) : smsProv.sendSms(n);
        }

        if (result.success()) {
            NotificationStatus finalStatus = result.simulated()
                    ? NotificationStatus.SIMULATED
                    : (result.delivered() ? NotificationStatus.DELIVERED : NotificationStatus.SENT);
            return notificationRepository.persistDispatchOutcomeTx(
                    n.getId(), finalStatus, effectiveMode, result.externalId(), null, false, null, currentTime);
        }

        int nextAttempt = n.getAttempts() + 1;
        boolean canRetry = !result.permanentFailure()
                && !result.uncertainOutcome()
                && nextAttempt < n.getMaxAttempts();
        LocalDateTime nextRetry = canRetry ? currentTime.plusMinutes(backoffMinutes(nextAttempt)) : null;
        String errorText = result.errorMessage();
        if (result.uncertainOutcome()) {
            errorText = (errorText != null ? errorText + " " : "")
                    + "[Résultat incertain — relance automatique suspendue pour limiter le risque de double envoi.]";
        } else if (!result.permanentFailure() && !canRetry) {
            errorText = (errorText != null ? errorText + " " : "")
                    + "[Nombre maximal de tentatives atteint (" + nextAttempt + "/" + n.getMaxAttempts() + ").]";
        }
        return notificationRepository.persistDispatchOutcomeTx(
                n.getId(), NotificationStatus.FAILED, effectiveMode, null, errorText, canRetry, nextRetry, currentTime);
    }

    private String checkPreSendValidity(Notification n, LocalDateTime currentTime) {
        String providerRaw = providerConfig.getEmailProviderRaw();
        boolean brevoProduction = providerRaw != null && "BREVO".equalsIgnoreCase(providerRaw.strip());
        if (n.getChannel() == NotificationChannel.SMS && (brevoProduction || !providerConfig.isSmsChannelEnabled())) {
            return "SKIP:Canal SMS désactivé dans la configuration serveur.";
        }
        if (n.getType() == NotificationType.EVENT_REMINDER) {
            if (n.getReservation() != null && n.getReservation().getStatut() != ReservationStatus.CONFIRMEE) {
                return "CANCEL:Rappel annulé : la réservation n’est plus confirmée.";
            }
            if (n.getEvent() == null || n.getEvent().getStatut() != EventStatus.PUBLIE) {
                return "CANCEL:Rappel annulé : l’événement n’est plus publié.";
            }
            if (!n.getEvent().getDateDebut().isAfter(currentTime)) {
                return "CANCEL:Rappel expiré : l’événement a déjà commencé.";
            }
        }
        if (bookingRulesService != null && n.getEvent() != null) {
            var rules = bookingRulesService.getEffectiveRules(n.getEvent().getId());
            if (!rules.notificationsEnabled()) {
                return n.getType() == NotificationType.EVENT_REMINDER
                        ? "CANCEL:Rappel annulé suite à la désactivation des notifications."
                        : "SKIP:Notifications désactivées dans les règles avant traitement.";
            }
            if (n.getChannel() == NotificationChannel.EMAIL && !rules.emailNotificationsEnabled()) {
                return "SKIP:Canal E-mail désactivé avant traitement.";
            }
            if (n.getChannel() == NotificationChannel.SMS && !rules.smsNotificationsEnabled()) {
                return "SKIP:Canal SMS désactivé avant traitement.";
            }
            if (n.getType() == NotificationType.EVENT_REMINDER && !rules.remindersEnabled()) {
                return "CANCEL:Rappels désactivés dans les règles avant envoi.";
            }
        }
        return null;
    }

    private NotificationMode resolveGlobalMode(Notification n) {
        String providerRaw = providerConfig.getEmailProviderRaw();
        if (providerRaw != null && "BREVO".equalsIgnoreCase(providerRaw.strip())) {
            return NotificationMode.REAL;
        }
        if (notificationRepository != null) {
            NotificationSettings settings = notificationRepository.findSettings();
            if (settings != null && settings.getMode() != null) {
                return settings.getMode();
            }
        }
        return n.getMode() != null ? n.getMode() : NotificationMode.REAL;
    }

    EmailProvider resolveRealEmailProvider() {
        if (customEmailProvider != null) {
            return customEmailProvider;
        }
        return switch (providerConfig.resolveEmailProviderKind()) {
            case BREVO -> brevoEmailProvider != null ? brevoEmailProvider : new BrevoEmailProvider(providerConfig);
            case SMTP -> smtpEmailProvider != null ? smtpEmailProvider : new SmtpEmailProvider(providerConfig);
        };
    }

    public static long backoffMinutes(int attemptNumber) {
        return switch (attemptNumber) {
            case 1 -> 1L;
            case 2 -> 5L;
            default -> 15L;
        };
    }
}
