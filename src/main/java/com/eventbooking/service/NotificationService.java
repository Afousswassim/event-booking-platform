package com.eventbooking.service;

import com.eventbooking.model.*;
import com.eventbooking.repository.EventRepository;
import com.eventbooking.repository.NotificationRepository;
import com.eventbooking.repository.ReservationRepository;
import com.eventbooking.service.NotificationTemplateService.RenderedMessage;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Service métier centralisé orchestrant la file Outbox transactionnelle des notifications,
 * la prévention des doublons, l'envoi d'invitations, les rappels automatiques
 * et le paramétrage technique DEMO / REAL.
 */
@ApplicationScoped
public class NotificationService {

    @Inject
    private NotificationRepository notificationRepository;

    @Inject
    private BookingRulesService bookingRulesService;

    @Inject
    private EventRepository eventRepository;

    @Inject
    private ReservationRepository reservationRepository;

    @Inject
    private NotificationDispatcher notificationDispatcher;

    @Inject
    private Event<NotificationQueuedEvent> queuedEventBus;

    private final NotificationTemplateService templates = new NotificationTemplateService();
    private final ProviderConfiguration providerConfig = new ProviderConfiguration();
    private final Clock clock;

    public NotificationService() {
        this(Clock.systemDefaultZone());
    }

    public NotificationService(Clock clock) {
        this.clock = clock != null ? clock : Clock.systemDefaultZone();
    }

    public NotificationService(NotificationRepository notificationRepository,
                               BookingRulesService bookingRulesService,
                               EventRepository eventRepository,
                               ReservationRepository reservationRepository,
                               NotificationDispatcher notificationDispatcher,
                               Clock clock) {
        this.notificationRepository = notificationRepository;
        this.bookingRulesService = bookingRulesService;
        this.eventRepository = eventRepository;
        this.reservationRepository = reservationRepository;
        this.notificationDispatcher = notificationDispatcher;
        this.clock = clock != null ? clock : Clock.systemDefaultZone();
    }

    public LocalDateTime now() {
        return LocalDateTime.now(clock);
    }

    private BookingRulesService rulesService() {
        return bookingRulesService != null ? bookingRulesService : new BookingRulesService();
    }

    public NotificationSettings getSettings() {
        NotificationSettings existing = notificationRepository != null ? notificationRepository.findSettings() : null;
        if (existing != null) return existing;
        return NotificationSettings.defaultGlobal();
    }

    public ProviderConfiguration.ConfigSummary getProviderConfigSummary() {
        return providerConfig.nonSensitiveSummary();
    }

    public ProviderConfiguration getProviderConfiguration() {
        return providerConfig;
    }

    @Transactional
    public NotificationSettings updateSettings(String baseUrl, int maxRetryAttempts) {
        return updateSettings(NotificationMode.REAL, baseUrl, maxRetryAttempts);
    }

    @Transactional
    public NotificationSettings updateSettings(NotificationMode mode, String baseUrl, int maxRetryAttempts) {
        if (mode == null) {
            throw new IllegalArgumentException("Sélectionnez un mode valide.");
        }
        if (maxRetryAttempts < 1 || maxRetryAttempts > 10) {
            throw new IllegalArgumentException("Le nombre maximal de tentatives doit être compris entre 1 et 10.");
        }
        String cleanUrl = baseUrl != null ? baseUrl.strip().replaceAll("/+$", "") : "";
        if (!cleanUrl.isEmpty() && !cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) {
            throw new IllegalArgumentException("L’URL de base doit commencer par http:// ou https://.");
        }
        NotificationSettings settings = notificationRepository.findSettings();
        if (settings == null) {
            settings = NotificationSettings.defaultGlobal();
        }
        settings.setMode(mode);
        settings.setBaseUrl(cleanUrl.isEmpty() ? "http://localhost:8081/event-booking-platform" : cleanUrl);
        settings.setMaxRetryAttempts(maxRetryAttempts);
        settings.setUpdatedAt(now());
        return notificationRepository.saveOrUpdateSettings(settings);
    }

    // =========================================================================
    // Enfilement transactionnel Outbox (appelé dans les transactions métier)
    // =========================================================================

    @Transactional
    public List<Notification> enqueueBookingConfirmation(Reservation reservation) {
        if (reservation == null || reservation.getEvent() == null || reservation.getId() == null
                || notificationRepository == null) {
            return List.of();
        }
        var rules = rulesService().getEffectiveRules(reservation.getEvent().getId());
        if (!rules.notificationsEnabled()) {
            return List.of();
        }

        NotificationType type;
        boolean categoryAllowed;
        ReservationSource src = reservation.getSource() != null ? reservation.getSource() : ReservationSource.ONLINE;
        switch (src) {
            case GUICHET -> {
                type = NotificationType.COUNTER_TICKETS_ISSUED;
                categoryAllowed = rules.counterNotifEnabled();
            }
            case INVITATION -> {
                type = NotificationType.INVITATION_BOOKING_CONFIRMED;
                categoryAllowed = rules.bookingConfirmationNotifEnabled();
            }
            default -> {
                type = NotificationType.BOOKING_CONFIRMED;
                categoryAllowed = rules.bookingConfirmationNotifEnabled();
            }
        }
        if (!categoryAllowed) {
            return List.of();
        }

        NotificationSettings settings = getSettings();
        RenderedMessage rendered = templates.renderBookingConfirmation(reservation, type, rules, resolveBaseUrl(settings));
        RecipientPair recipients = resolveRecipientPair(reservation);
        String ref = "EVT-" + reservation.getId();

        return enqueueEnabledChannels(
                rules, settings, type,
                recipients.email(), recipients.phone(), recipients.displayName(),
                reservation.getUser(), reservation.getEvent(), reservation, reservation.getInvitation(), null,
                ref, rendered, "BOOKING:" + reservation.getId() + ":" + type.name()
        );
    }

    public RenderedMessage previewInvitation(EventInvitation invitation, String customNote) {
        NotificationSettings settings = getSettings();
        String url = NotificationTemplateService.cleanBaseUrl(resolveBaseUrl(settings))
                + "/invite/" + invitation.getToken();
        return templates.renderInvitationSent(invitation, url, customNote);
    }

    @Transactional
    public List<Notification> sendInvitationNotifications(EventInvitation invitation,
                                                          String emailInput,
                                                          String phoneInput,
                                                          boolean sendEmail,
                                                          boolean sendSms,
                                                          String customNote) {
        if (invitation == null || invitation.getEvent() == null || invitation.getId() == null) {
            throw new IllegalArgumentException("Invitation introuvable.");
        }
        LocalDateTime currentTime = now();
        com.eventbooking.model.Event event = invitation.getEvent();
        if (event.getStatut() == EventStatus.ANNULE) {
            throw new IllegalStateException("Impossible d’envoyer une invitation liée à un événement annulé.");
        }
        if (event.getStatut() == EventStatus.TERMINE || !event.getDateDebut().isAfter(currentTime)) {
            throw new IllegalStateException("Impossible d’envoyer une invitation pour un événement terminé.");
        }
        if (invitation.isRevoked()) {
            throw new IllegalStateException("Impossible d’envoyer une invitation révoquée.");
        }
        if (!invitation.getExpiresAt().isAfter(currentTime)) {
            throw new IllegalStateException("Impossible d’envoyer une invitation déjà expirée.");
        }
        if (invitation.getUsedCount() >= invitation.getMaxUses()) {
            throw new IllegalStateException("Cette invitation a déjà atteint son nombre maximal d’utilisations.");
        }

        var rules = rulesService().getEffectiveRules(event.getId());
        if (!rules.notificationsEnabled() || !rules.invitationNotifEnabled()) {
            throw new IllegalStateException("Les notifications d’invitation sont désactivées dans les règles de cet événement.");
        }
        if (!sendEmail && !sendSms) {
            throw new IllegalArgumentException("Sélectionnez au moins un canal (E-mail ou SMS).");
        }

        String validEmail = null;
        if (sendEmail) {
            if (!rules.emailNotificationsEnabled()) {
                throw new IllegalStateException("Le canal E-mail est désactivé dans les règles de cet événement.");
            }
            validEmail = PhoneUtils.normalizeValidEmail(emailInput);
            if (validEmail == null) {
                throw new IllegalArgumentException("Saisissez une adresse e-mail valide pour envoyer l’invitation.");
            }
        }
        String validPhone = null;
        if (sendSms) {
            if (!providerConfig.isSmsChannelEnabled() || !rules.smsNotificationsEnabled()) {
                throw new IllegalStateException("Le canal SMS est désactivé.");
            }
            validPhone = PhoneUtils.normalizeToE164(phoneInput);
            if (validPhone == null) {
                throw new IllegalArgumentException("Saisissez un numéro de téléphone valide (ex. +2126... ou 06...).");
            }
        }

        NotificationSettings settings = getSettings();
        String inviteUrl = NotificationTemplateService.cleanBaseUrl(resolveBaseUrl(settings))
                + "/invite/" + invitation.getToken();
        RenderedMessage rendered = templates.renderInvitationSent(invitation, inviteUrl, customNote);
        List<Notification> created = new ArrayList<>();
        List<Long> queuedIds = new ArrayList<>();
        String batchStamp = UUID.randomUUID().toString().substring(0, 8);

        if (sendEmail) {
            Notification n = buildNotification(
                    NotificationType.INVITATION_SENT, NotificationChannel.EMAIL,
                    validEmail, validEmail,
                    null, event, null, invitation, null,
                    "INV-" + invitation.getId(),
                    rendered.subject(), rendered.textContent(), rendered.htmlContent(),
                    settings, NotificationStatus.PENDING,
                    "INV_SEND:" + invitation.getId() + ":EMAIL:" + validEmail + ":" + batchStamp,
                    null, currentTime
            );
            notificationRepository.save(n);
            created.add(n);
            queuedIds.add(n.getId());
        }
        if (sendSms) {
            Notification n = buildNotification(
                    NotificationType.INVITATION_SENT, NotificationChannel.SMS,
                    validPhone, validPhone,
                    null, event, null, invitation, null,
                    "INV-" + invitation.getId(),
                    null, rendered.smsContent(), null,
                    settings, NotificationStatus.PENDING,
                    "INV_SEND:" + invitation.getId() + ":SMS:" + validPhone + ":" + batchStamp,
                    null, currentTime
            );
            notificationRepository.save(n);
            created.add(n);
            queuedIds.add(n.getId());
        }
        emitQueuedEvent(queuedIds);
        return created;
    }

    @Transactional
    public List<Notification> enqueueCancellationLifecycle(NotificationType type,
                                                           CancellationRequest req,
                                                           Reservation res,
                                                           String uniqueSuffix) {
        if (res == null || res.getEvent() == null || notificationRepository == null) {
            return List.of();
        }
        var rules = rulesService().getEffectiveRules(res.getEvent().getId());
        if (!rules.notificationsEnabled() || !rules.cancellationNotifEnabled()) {
            return List.of();
        }
        // Si la réservation vient d'être annulée, invalider d'éventuels rappels restés PENDING
        if (res.getStatut() == ReservationStatus.ANNULEE && res.getId() != null) {
            notificationRepository.cancelPendingForReservation(
                    res.getId(), NotificationType.EVENT_REMINDER,
                    "Rappel annulé : réservation annulée.");
        }

        NotificationSettings settings = getSettings();
        RenderedMessage rendered = templates.renderCancellationLifecycle(type, req, res, resolveBaseUrl(settings));
        RecipientPair recipients = resolveRecipientPair(res);
        String ref = res.getId() != null ? "EVT-" + res.getId() : "ANN";
        String keyPrefix = "CANCEL:" + (res.getId() != null ? res.getId() : 0L)
                + ":" + type.name()
                + ":" + (req != null && req.getId() != null ? req.getId() : "0")
                + (uniqueSuffix != null ? ":" + uniqueSuffix : "");

        return enqueueEnabledChannels(
                rules, settings, type,
                recipients.email(), recipients.phone(), recipients.displayName(),
                res.getUser(), res.getEvent(), res, res.getInvitation(), req,
                ref, rendered, keyPrefix
        );
    }

    @Transactional
    public List<Notification> enqueueEventCancelled(com.eventbooking.model.Event event,
                                                    Map<Reservation, CancellationRequest> affectedMap) {
        if (event == null || affectedMap == null || affectedMap.isEmpty() || notificationRepository == null) {
            return List.of();
        }
        // Annuler immédiatement tous les rappels encore en attente sur cet événement
        notificationRepository.cancelPendingRemindersForEvent(event.getId(), "Rappel annulé : événement annulé.");

        var rules = rulesService().getEffectiveRules(event.getId());
        if (!rules.notificationsEnabled() || !rules.cancellationNotifEnabled()) {
            return List.of();
        }
        NotificationSettings settings = getSettings();
        List<Notification> created = new ArrayList<>();
        Set<String> seenRecipientsPerChannel = new HashSet<>();

        for (Map.Entry<Reservation, CancellationRequest> entry : affectedMap.entrySet()) {
            Reservation res = entry.getKey();
            CancellationRequest req = entry.getValue();
            RecipientPair recipients = resolveRecipientPair(res);
            RenderedMessage rendered = templates.renderEventCancelled(event, res, req, resolveBaseUrl(settings));
            String ref = res.getId() != null ? "EVT-" + res.getId() : "EVENT-" + event.getId();

            // Éviter le doublon si le même bénéficiaire (email ou téléphone) possède plusieurs réservations sur l'événement annulé
            String emailDedupe = recipients.email() != null ? "EMAIL:" + recipients.email() : "EMAIL:RES:" + res.getId();
            String smsDedupe = recipients.phone() != null ? "SMS:" + recipients.phone() : "SMS:RES:" + res.getId();

            List<Notification> batch = enqueueSingleChannelSelective(
                    rules, settings, NotificationType.EVENT_CANCELLED,
                    seenRecipientsPerChannel.add(emailDedupe),
                    seenRecipientsPerChannel.add(smsDedupe),
                    recipients.email(), recipients.phone(), recipients.displayName(),
                    res.getUser(), event, res, res.getInvitation(), req,
                    ref, rendered,
                    "EV_CANCEL:" + event.getId() + ":RES:" + res.getId()
            );
            created.addAll(batch);
        }
        return created;
    }

    @Transactional
    public List<Notification> enqueueEventImportantUpdate(com.eventbooking.model.Event event,
                                                          boolean dateChanged,
                                                          boolean venueChanged,
                                                          List<Reservation> confirmedReservations) {
        if (event == null || (!dateChanged && !venueChanged) || notificationRepository == null) {
            return List.of();
        }
        if (dateChanged) {
            notificationRepository.cancelPendingRemindersForEvent(
                    event.getId(), "Rappel recalculé suite au report de l’événement.");
        }
        if (confirmedReservations == null || confirmedReservations.isEmpty()) {
            return List.of();
        }
        var rules = rulesService().getEffectiveRules(event.getId());
        if (!rules.notificationsEnabled() || !rules.eventChangeNotifEnabled()) {
            return List.of();
        }
        NotificationSettings settings = getSettings();
        String changeStamp = UUID.randomUUID().toString().substring(0, 8);
        List<Notification> created = new ArrayList<>();
        Set<String> dedupe = new HashSet<>();

        for (Reservation res : confirmedReservations) {
            if (res.getStatut() != ReservationStatus.CONFIRMEE) continue;
            RecipientPair recipients = resolveRecipientPair(res);
            RenderedMessage rendered = templates.renderEventUpdated(event, res, dateChanged, venueChanged, resolveBaseUrl(settings));
            String ref = res.getId() != null ? "EVT-" + res.getId() : "EVENT-" + event.getId();
            String emailDedupe = recipients.email() != null ? "EMAIL:" + recipients.email() : "EMAIL:RES:" + res.getId();
            String smsDedupe = recipients.phone() != null ? "SMS:" + recipients.phone() : "SMS:RES:" + res.getId();

            List<Notification> batch = enqueueSingleChannelSelective(
                    rules, settings, NotificationType.EVENT_UPDATED,
                    dedupe.add(emailDedupe),
                    dedupe.add(smsDedupe),
                    recipients.email(), recipients.phone(), recipients.displayName(),
                    res.getUser(), event, res, res.getInvitation(), null,
                    ref, rendered,
                    "EV_UPD:" + event.getId() + ":RES:" + res.getId() + ":" + changeStamp
            );
            created.addAll(batch);
        }
        return created;
    }

    @Transactional
    public List<Notification> enqueuePriorityAssigned(PriorityAssignment assignment) {
        if (assignment == null || assignment.getClient() == null || notificationRepository == null) {
            return List.of();
        }
        Long eventId = assignment.getEvent() != null ? assignment.getEvent().getId() : null;
        var rules = rulesService().getEffectiveRules(eventId);
        if (!rules.notificationsEnabled() || !rules.priorityNotifEnabled()) {
            return List.of();
        }
        NotificationSettings settings = getSettings();
        User client = assignment.getClient();
        RenderedMessage rendered = templates.renderPriorityAssigned(assignment, resolveBaseUrl(settings));
        String stamp = assignment.getAssignedAt() != null ? assignment.getAssignedAt().toString() : now().toString();
        return enqueueEnabledChannels(
                rules, settings, NotificationType.PRIORITY_ASSIGNED,
                PhoneUtils.normalizeValidEmail(client.getEmail()),
                PhoneUtils.normalizeToE164(client.getTelephone()),
                client.getNom(),
                client, assignment.getEvent(), null, null, null,
                "PRIO-" + assignment.getId(), rendered,
                "PRIO:" + assignment.getId() + ":" + stamp
        );
    }

    // =========================================================================
    // Rappels automatiques avant événement
    // =========================================================================

    @Transactional
    public int generateDueReminders() {
        if (eventRepository == null || reservationRepository == null || notificationRepository == null) {
            return 0;
        }
        LocalDateTime currentTime = now();
        List<com.eventbooking.model.Event> published = eventRepository.findPublishedEvents();
        NotificationSettings settings = getSettings();
        int createdCount = 0;

        for (com.eventbooking.model.Event event : published) {
            if (event.getStatut() != EventStatus.PUBLIE || !event.getDateDebut().isAfter(currentTime)) {
                continue;
            }
            var rules = rulesService().getEffectiveRules(event.getId());
            if (!rules.notificationsEnabled() || !rules.remindersEnabled()) {
                continue;
            }
            if (!rules.emailNotificationsEnabled() && !rules.smsNotificationsEnabled()) {
                continue;
            }
            LocalDateTime triggerAt = event.getDateDebut().minusHours(rules.reminderHoursBefore());
            if (currentTime.isBefore(triggerAt)) {
                continue;
            }

            List<Reservation> reservations = reservationRepository.findByEventWithDetails(event.getId());
            for (Reservation res : reservations) {
                if (res.getStatut() != ReservationStatus.CONFIRMEE) {
                    continue;
                }
                RecipientPair recipients = resolveRecipientPair(res);
                RenderedMessage rendered = templates.renderEventReminder(
                        event, res, rules.reminderHoursBefore(), resolveBaseUrl(settings));
                String ref = "EVT-" + res.getId();
                // La date de début fait partie de la clé : en cas de report, un nouveau rappel est généré automatiquement
                String baseKey = "REMINDER:" + res.getId() + ":" + event.getDateDebut();
                List<Notification> batch = enqueueEnabledChannels(
                        rules, settings, NotificationType.EVENT_REMINDER,
                        recipients.email(), recipients.phone(), recipients.displayName(),
                        res.getUser(), event, res, res.getInvitation(), null,
                        ref, rendered, baseKey
                );
                createdCount += batch.size();
            }
        }
        return createdCount;
    }

    /**
     * Exécute un cycle complet : génération des rappels arrivés à échéance + traitement asynchrone Outbox.
     */
    public CycleReport runScheduledCycle() {
        int reminders = generateDueReminders();
        int dispatched = notificationDispatcher != null ? notificationDispatcher.processBatch(25) : 0;
        return new CycleReport(reminders, dispatched);
    }

    // =========================================================================
    // Administration & Espace Client
    // =========================================================================

    public List<Notification> searchAdminNotifications(String query, NotificationChannel channel, NotificationType type,
                                                       NotificationStatus status, Long eventId,
                                                       LocalDate dateFrom, LocalDate dateTo, boolean demoOnly) {
        return notificationRepository.searchAdmin(query, channel, type, status, eventId, dateFrom, dateTo, demoOnly);
    }

    public List<Notification> searchAdminProductionNotifications(String query, NotificationType type,
                                                                 NotificationStatus status, Long eventId,
                                                                 LocalDate dateFrom, LocalDate dateTo) {
        return notificationRepository.searchAdminProduction(query, type, status, eventId, dateFrom, dateTo);
    }

    public Notification getById(Long id) {
        return notificationRepository.findByIdWithDetails(id);
    }

    public static boolean isVisibleProductionEmail(Notification n) {
        return n != null
                && n.getChannel() == NotificationChannel.EMAIL
                && n.getStatus() != NotificationStatus.SIMULATED
                && n.getInitialMode() == NotificationMode.REAL;
    }

    public NotificationKpi getProductionKpiSummary() {
        var byStatus = notificationRepository.countByStatusProduction();
        long pending = byStatus.getOrDefault(NotificationStatus.PENDING, 0L)
                + byStatus.getOrDefault(NotificationStatus.PROCESSING, 0L);
        long realSent = byStatus.getOrDefault(NotificationStatus.SENT, 0L)
                + byStatus.getOrDefault(NotificationStatus.DELIVERED, 0L);
        long failed = byStatus.getOrDefault(NotificationStatus.FAILED, 0L);
        long skippedOrCancelled = byStatus.getOrDefault(NotificationStatus.SKIPPED, 0L)
                + byStatus.getOrDefault(NotificationStatus.CANCELLED, 0L);
        long totalEmails = pending + realSent + failed + skippedOrCancelled;
        return new NotificationKpi(pending, realSent, 0L, failed, skippedOrCancelled, totalEmails, 0L);
    }

    public NotificationKpi getKpiSummary() {
        var byStatus = notificationRepository.countByStatus();
        var byChannel = notificationRepository.countByChannel();
        long pending = byStatus.getOrDefault(NotificationStatus.PENDING, 0L)
                + byStatus.getOrDefault(NotificationStatus.PROCESSING, 0L);
        long realSent = byStatus.getOrDefault(NotificationStatus.SENT, 0L)
                + byStatus.getOrDefault(NotificationStatus.DELIVERED, 0L);
        long simulated = byStatus.getOrDefault(NotificationStatus.SIMULATED, 0L);
        long failed = byStatus.getOrDefault(NotificationStatus.FAILED, 0L);
        long skippedOrCancelled = byStatus.getOrDefault(NotificationStatus.SKIPPED, 0L)
                + byStatus.getOrDefault(NotificationStatus.CANCELLED, 0L);
        long emails = byChannel.getOrDefault(NotificationChannel.EMAIL, 0L);
        long sms = byChannel.getOrDefault(NotificationChannel.SMS, 0L);
        return new NotificationKpi(pending, realSent, simulated, failed, skippedOrCancelled, emails, sms);
    }

    @Transactional
    public Notification retryNotification(Long id, boolean confirmResendAlreadySent) {
        Notification locked = notificationRepository.findByIdWithLock(id);
        if (locked == null) {
            throw new IllegalArgumentException("Notification introuvable.");
        }
        if (locked.getStatus() == NotificationStatus.SKIPPED || locked.getStatus() == NotificationStatus.CANCELLED) {
            throw new IllegalStateException("Une notification annulée ou ignorée ne peut pas être relancée.");
        }
        if ((locked.getStatus() == NotificationStatus.SENT
                || locked.getStatus() == NotificationStatus.DELIVERED
                || locked.getStatus() == NotificationStatus.SIMULATED) && !confirmResendAlreadySent) {
            throw new IllegalStateException(
                    "Cette notification a déjà été traitée : cochez la confirmation explicite pour la relancer.");
        }
        NotificationMode globalMode = getSettings().getMode();
        NotificationMode initMode = locked.getInitialMode();
        if (initMode != globalMode) {
            throw new IllegalStateException(initMode == NotificationMode.REAL
                    ? "Cette notification a été créée en mode REAL : activez le mode REAL pour la relancer (aucune simulation silencieuse)."
                    : "Cette notification a été créée en mode DEMO : elle ne peut pas être expédiée vers un vrai fournisseur en mode REAL.");
        }
        locked.setStatus(NotificationStatus.PENDING);
        locked.setNextRetryAt(now());
        locked.setProcessingStartedAt(null);
        locked.setLastError(null);
        locked.setMaxAttempts(Math.max(locked.getMaxAttempts(), locked.getAttempts() + 2));
        Notification updated = notificationRepository.update(locked);
        emitQueuedEvent(List.of(updated.getId()));
        return updated;
    }

    @Transactional
    public Notification cancelPendingNotification(Long id) {
        Notification locked = notificationRepository.findByIdWithLock(id);
        if (locked == null) {
            throw new IllegalArgumentException("Notification introuvable.");
        }
        if (locked.getStatus() != NotificationStatus.PENDING && locked.getStatus() != NotificationStatus.FAILED) {
            throw new IllegalStateException("Seule une notification en attente ou en échec peut être annulée.");
        }
        locked.setStatus(NotificationStatus.CANCELLED);
        locked.setNextRetryAt(null);
        locked.setProcessingStartedAt(null);
        locked.setLastError("Annulée manuellement depuis l’administration.");
        return notificationRepository.update(locked);
    }

    public List<Notification> getClientNotifications(long clientId) {
        return notificationRepository.findByUser(clientId);
    }

    public long countUnreadForClient(long clientId) {
        return notificationRepository.countUnreadByUser(clientId);
    }

    @Transactional
    public Notification markClientNotificationRead(long clientId, Long notificationId) {
        Notification owned = notificationRepository.findByIdForUser(notificationId, clientId);
        if (!isVisibleProductionEmail(owned)) {
            throw new IllegalArgumentException("Notification introuvable pour votre compte.");
        }
        if (owned.getReadAt() == null) {
            owned.setReadAt(now());
            return notificationRepository.update(owned);
        }
        return owned;
    }

    // =========================================================================
    // Helpers internes
    // =========================================================================

    private List<Notification> enqueueEnabledChannels(BookingRulesService.EffectiveBookingRules rules,
                                                      NotificationSettings settings,
                                                      NotificationType type,
                                                      String emailRecipient,
                                                      String phoneRecipient,
                                                      String recipientName,
                                                      User user,
                                                      com.eventbooking.model.Event event,
                                                      Reservation res,
                                                      EventInvitation inv,
                                                      CancellationRequest cr,
                                                      String ref,
                                                      RenderedMessage rendered,
                                                      String baseKey) {
        return enqueueSingleChannelSelective(
                rules, settings, type, true, true,
                emailRecipient, phoneRecipient, recipientName,
                user, event, res, inv, cr, ref, rendered, baseKey
        );
    }

    private List<Notification> enqueueSingleChannelSelective(BookingRulesService.EffectiveBookingRules rules,
                                                             NotificationSettings settings,
                                                             NotificationType type,
                                                             boolean attemptEmail,
                                                             boolean attemptSms,
                                                             String emailRecipient,
                                                             String phoneRecipient,
                                                             String recipientName,
                                                             User user,
                                                             com.eventbooking.model.Event event,
                                                             Reservation res,
                                                             EventInvitation inv,
                                                             CancellationRequest cr,
                                                             String ref,
                                                             RenderedMessage rendered,
                                                             String baseKey) {
        List<Notification> created = new ArrayList<>();
        List<Long> queuedIds = new ArrayList<>();
        LocalDateTime currentTime = now();

        if (attemptEmail && rules.emailNotificationsEnabled()) {
            String key = truncate(baseKey + ":EMAIL", 160);
            if (!notificationRepository.existsByIdempotencyKey(key)) {
                String validEmail = PhoneUtils.normalizeValidEmail(emailRecipient);
                boolean hasValidEmail = validEmail != null;
                Notification n = buildNotification(
                        type, NotificationChannel.EMAIL,
                        hasValidEmail ? validEmail : null,
                        recipientName,
                        user, event, res, inv, cr,
                        ref,
                        rendered.subject(), rendered.textContent(), rendered.htmlContent(),
                        settings,
                        hasValidEmail ? NotificationStatus.PENDING : NotificationStatus.SKIPPED,
                        key,
                        hasValidEmail ? null : "Adresse e-mail absente ou invalide pour ce destinataire.",
                        currentTime
                );
                notificationRepository.save(n);
                created.add(n);
                if (hasValidEmail) queuedIds.add(n.getId());
            }
        }

        if (attemptSms && !isBrevoProductionForced() && providerConfig.isSmsChannelEnabled() && rules.smsNotificationsEnabled()) {
            String key = truncate(baseKey + ":SMS", 160);
            if (!notificationRepository.existsByIdempotencyKey(key)) {
                String e164 = PhoneUtils.normalizeToE164(phoneRecipient);
                boolean hasValidPhone = e164 != null;
                Notification n = buildNotification(
                        type, NotificationChannel.SMS,
                        hasValidPhone ? e164 : null,
                        recipientName,
                        user, event, res, inv, cr,
                        ref,
                        null, rendered.smsContent(), null,
                        settings,
                        hasValidPhone ? NotificationStatus.PENDING : NotificationStatus.SKIPPED,
                        key,
                        hasValidPhone ? null : "Numéro de téléphone absent ou invalide (format +212 / E.164 requis).",
                        currentTime
                );
                notificationRepository.save(n);
                created.add(n);
                if (hasValidPhone) queuedIds.add(n.getId());
            }
        }

        emitQueuedEvent(queuedIds);
        return created;
    }

    private Notification buildNotification(NotificationType type,
                                           NotificationChannel channel,
                                           String recipient,
                                           String recipientName,
                                           User user,
                                           com.eventbooking.model.Event event,
                                           Reservation res,
                                           EventInvitation inv,
                                           CancellationRequest cr,
                                           String ref,
                                           String subject,
                                           String textContent,
                                           String htmlContent,
                                           NotificationSettings settings,
                                           NotificationStatus status,
                                           String idempotencyKey,
                                           String skipError,
                                           LocalDateTime currentTime) {
        Notification n = new Notification();
        n.setType(type);
        n.setChannel(channel);
        n.setRecipient(recipient);
        n.setRecipientName(recipientName);
        n.setUser(user);
        n.setEvent(event);
        n.setReservation(res);
        n.setInvitation(inv);
        n.setCancellationRequest(cr);
        n.setReferenceCode(ref);
        n.setSubject(subject);
        n.setTextContent(textContent);
        n.setHtmlContent(htmlContent);
        NotificationMode resolvedMode = isBrevoProductionForced()
                ? NotificationMode.REAL
                : (settings.getMode() != null ? settings.getMode() : NotificationMode.REAL);
        n.setInitialMode(resolvedMode);
        n.setMode(resolvedMode);
        n.setStatus(status);
        n.setIdempotencyKey(idempotencyKey);
        n.setAttempts(0);
        n.setMaxAttempts(settings.getMaxRetryAttempts());
        n.setNextRetryAt(status == NotificationStatus.PENDING ? currentTime : null);
        n.setLastError(skipError);
        n.setCreatedAt(currentTime);
        return n;
    }

    private boolean isBrevoProductionForced() {
        String raw = providerConfig.getEmailProviderRaw();
        return raw != null && "BREVO".equalsIgnoreCase(raw.strip());
    }

    private void emitQueuedEvent(List<Long> ids) {
        if (ids.isEmpty()) return;
        if (queuedEventBus != null) {
            queuedEventBus.fire(new NotificationQueuedEvent(ids));
        }
    }

    private RecipientPair resolveRecipientPair(Reservation res) {
        String name = res.getDisplayBeneficiaryName();
        String email = res.getDisplayBeneficiaryEmail();
        String phone = res.getBeneficiaryPhone();
        if ((phone == null || phone.isBlank()) && res.getUser() != null) {
            phone = res.getUser().getTelephone();
        }
        return new RecipientPair(name, email, phone);
    }

    private String resolveBaseUrl(NotificationSettings settings) {
        String envOverride = providerConfig.getBaseUrlOverride();
        if (envOverride != null && !envOverride.isBlank()) {
            return envOverride;
        }
        return settings != null ? settings.getBaseUrl() : "http://localhost:8081/event-booking-platform";
    }

    private static String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max);
    }

    private record RecipientPair(String displayName, String email, String phone) {
    }

    public record CycleReport(int generatedReminders, int dispatchedNotifications) {
    }

    public record NotificationKpi(
            long pending,
            long realSent,
            long simulated,
            long failed,
            long skippedOrCancelled,
            long emails,
            long sms
    ) {
        public long getPending() { return pending; }
        public long getRealSent() { return realSent; }
        public long getSimulated() { return simulated; }
        public long getFailed() { return failed; }
        public long getSkippedOrCancelled() { return skippedOrCancelled; }
        public long getEmails() { return emails; }
        public long getSms() { return sms; }
    }
}
