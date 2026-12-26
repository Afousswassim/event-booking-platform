package com.eventbooking.service;

import com.eventbooking.BaseJpaTest;
import com.eventbooking.model.*;
import com.eventbooking.repository.*;
import com.eventbooking.service.BookingRulesService.RuleUpdate;
import com.eventbooking.service.ProviderResult.FailureKind;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityTransaction;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.*;

class NotificationServiceTest extends BaseJpaTest {

    private static final class MutableClock extends Clock {
        private Instant current;
        private final ZoneId zone;

        private MutableClock(LocalDateTime initial) {
            this.zone = ZoneId.systemDefault();
            this.current = initial.atZone(this.zone).toInstant();
        }

        void setNow(LocalDateTime time) {
            this.current = time.atZone(this.zone).toInstant();
        }

        @Override public ZoneId getZone() { return zone; }
        @Override public Clock withZone(ZoneId zone) { return Clock.fixed(current, zone); }
        @Override public Instant instant() { return current; }
    }

    private CategoryRepository categoryRepository;
    private EventRepository eventRepository;
    private UserRepository userRepository;
    private ReservationRepository reservationRepository;
    private TicketRepository ticketRepository;
    private BookingRulesRepository rulesRepository;
    private InvitationRepository invitationRepository;
    private PriorityAssignmentRepository assignmentRepository;
    private CancellationRepository cancellationRepository;
    private NotificationRepository notificationRepository;

    private MutableClock clock;
    private BookingRulesService rulesService;
    private PriorityService priorityService;
    private TicketService ticketService;
    private InvitationService invitationService;
    private NotificationDispatcher dispatcher;
    private NotificationService notificationService;
    private ReservationService reservationService;
    private CancellationService cancellationService;
    private EventService eventService;

    private EmailProvider controllableEmailProvider;
    private SmsProvider controllableSmsProvider;
    private ProviderResult nextEmailOutcome;
    private ProviderResult nextSmsOutcome;
    private String previousSmsFlag;

    @BeforeEach
    void initServices() {
        previousSmsFlag = System.setProperty("evently.sms.enabled", "true");
        categoryRepository = new CategoryRepository();
        eventRepository = new EventRepository();
        userRepository = new UserRepository();
        reservationRepository = new ReservationRepository();
        ticketRepository = new TicketRepository();
        rulesRepository = new BookingRulesRepository();
        invitationRepository = new InvitationRepository();
        assignmentRepository = new PriorityAssignmentRepository();
        cancellationRepository = new CancellationRepository();
        notificationRepository = new NotificationRepository();

        for (Object repo : List.of(categoryRepository, eventRepository, userRepository, reservationRepository,
                ticketRepository, rulesRepository, invitationRepository, assignmentRepository,
                cancellationRepository, notificationRepository)) {
            injectEntityManager(repo, em);
        }

        clock = new MutableClock(LocalDateTime.of(2027, 5, 1, 10, 0));
        nextEmailOutcome = ProviderResult.accepted("SMTP-OK-1");
        nextSmsOutcome = ProviderResult.accepted("SM-TWILIO-1");
        controllableEmailProvider = n -> nextEmailOutcome;
        controllableSmsProvider = n -> nextSmsOutcome;

        rulesService = new BookingRulesService(rulesRepository, eventRepository, reservationRepository);
        priorityService = new PriorityService(assignmentRepository, userRepository, eventRepository, reservationRepository, rulesService, clock);
        ticketService = new TicketService(ticketRepository, reservationRepository, eventRepository);
        invitationService = new InvitationService(invitationRepository, eventRepository, reservationRepository, userRepository, rulesService, priorityService);
        dispatcher = new NotificationDispatcher(notificationRepository, rulesService, controllableEmailProvider, controllableSmsProvider, clock);
        notificationService = new NotificationService(notificationRepository, rulesService, eventRepository, reservationRepository, dispatcher, clock);
        priorityService.setNotificationService(notificationService);
        reservationService = new ReservationService(reservationRepository, eventRepository, userRepository, rulesService, ticketService, invitationRepository, priorityService, notificationService);
        cancellationService = new CancellationService(cancellationRepository, reservationRepository, eventRepository, userRepository, ticketRepository, rulesService, reservationService, notificationService, clock);
        eventService = new EventService(eventRepository, categoryRepository, reservationRepository, rulesService, cancellationService);
        eventService.setNotificationService(notificationService);

        doInTransaction(() -> {
            em.createQuery("DELETE FROM Notification").executeUpdate();
            em.createQuery("DELETE FROM NotificationSettings").executeUpdate();
        });
    }

    @AfterEach
    void restoreSmsFlag() {
        if (previousSmsFlag == null) System.clearProperty("evently.sms.enabled");
        else System.setProperty("evently.sms.enabled", previousSmsFlag);
    }

    @Test
    void disabledSmsPreventsQueueingAndSkipsExistingMessages() {
        doInTransaction(() -> {
            User user = newUser("Canal test", Role.CLIENT, "0612345678");
            Event event = newPublishedEvent("Canal e-mail", 10, new BigDecimal("60.00"), LocalDateTime.now(clock).plusDays(2));
            configureNotifRules(event.getId(), true, true, true, true, true, true, true, true, false, false, 24, CancellationMode.AUTOMATIC);
            reservationService.reserver(user.getId(), event.getId(), 1);
            Notification oldSms = notificationRepository.searchAdmin(null, NotificationChannel.SMS,
                    null, null, event.getId(), null, null, false).getFirst();
            System.setProperty("evently.sms.enabled", "false");
            Reservation second = reservationService.reserver(user.getId(), event.getId(), 1);
            assertThat(notificationRepository.searchAdmin(null, null, null, null, event.getId(), null, null, false)
                    .stream().filter(notification -> notification.getReservation().getId().equals(second.getId())).toList())
                    .extracting(Notification::getChannel).containsExactly(NotificationChannel.EMAIL);
            assertThat(dispatcher.dispatchSingle(oldSms.getId()).getStatus()).isEqualTo(NotificationStatus.SKIPPED);
        });
    }

    @Test
    void schedulerDoesNotClaimTerminalOrExhaustedFailures() {
        doInTransaction(() -> {
            LocalDateTime now = LocalDateTime.now(clock);
            List<Long> ids = new ArrayList<>();
            for (int index = 0; index < 3; index++) {
                Notification notification = new Notification();
                notification.setType(NotificationType.BOOKING_CONFIRMED);
                notification.setChannel(NotificationChannel.EMAIL);
                notification.setTextContent("Notification de test");
                notification.setStatus(NotificationStatus.FAILED);
                notification.setCreatedAt(now.minusHours(1));
                notification.setIdempotencyKey("retry-regression-" + index);
                notification.setAttempts(index == 1 ? 4 : 1);
                notification.setMaxAttempts(4);
                notification.setNextRetryAt(index == 0 ? null : now.minusMinutes(1));
                ids.add(notificationRepository.save(notification).getId());
            }
            assertThat(notificationRepository.claimDueNotificationIds(now, 25)).containsExactly(ids.getLast());
        });
    }

    private User newUser(String nom, Role role, String phone) {
        User u = new User(nom, nom.toLowerCase().replace(" ", "") + "-" + UUID.randomUUID().toString().substring(0, 6) + "@evently.ma", "hash", role);
        u.setTelephone(phone);
        userRepository.save(u);
        return u;
    }

    private Event newPublishedEvent(String titre, int cap, BigDecimal prix, LocalDateTime debut) {
        Category cat = categoryRepository.save(new Category("Cat-" + UUID.randomUUID().toString().substring(0, 6), null));
        Event ev = new Event(titre, "Description test", debut, "Rabat — Salle Test", cap, prix, cat);
        ev.setStatut(EventStatus.PUBLIE);
        return eventRepository.save(ev);
    }

    private void configureNotifRules(Long eventId, boolean master, boolean email, boolean sms,
                                     boolean booking, boolean counter, boolean inv,
                                     boolean cancel, boolean evChange, boolean priorityNotif,
                                     boolean reminders, int reminderHours, CancellationMode cancelMode) {
        RuleUpdate update = new RuleUpdate(
                true, 8, 0,
                true, 0, cancelMode, false, true, RefundPolicy.PARTIAL, 80,
                true, 8, true, 48, 5,
                false, 0, 0, 24,
                master, email, sms, booking, counter, inv, cancel, evChange, priorityNotif,
                reminders, reminderHours
        );
        if (eventId == null) {
            rulesService.updateGlobalRules(update);
        } else {
            rulesService.saveEventRules(eventId, update);
        }
    }

    @Test
    @DisplayName("Génération multi-canaux : ONLINE, GUICHET (client/walk-in/sans coordonnées), INVITATION, envoi lien et refus expirée/révoquée")
    void generatesChannelSpecificNotificationsAndRespectsOptCoordsAndInvitationState() {
        doInTransaction(() -> {
            notificationService.updateSettings(NotificationMode.DEMO, "http://localhost:8081/event-booking-platform", 4);
            User admin = newUser("Admin Notif", Role.ADMIN, null);
            User agent = newUser("Agent Notif", Role.AGENT, null);
            User client = newUser("Sara Client", Role.CLIENT, "0612345678");
            Event ev = newPublishedEvent("Forum Digital", 20, new BigDecimal("150.00"), LocalDateTime.of(2027, 6, 20, 19, 0));
            configureNotifRules(ev.getId(), true, true, true, true, true, true, true, true, false, false, 24, CancellationMode.AUTOMATIC);

            // 1) ONLINE (Sara avec email + téléphone marocain normalisé +212) -> BOOKING_CONFIRMED (Email + SMS)
            Reservation onlineRes = reservationService.reserver(client.getId(), ev.getId(), 2);
            List<Notification> all = notificationRepository.searchAdmin(null, null, null, null, ev.getId(), null, null, false);
            assertThat(all).hasSize(2);
            assertThat(all).allMatch(n -> n.getType() == NotificationType.BOOKING_CONFIRMED);
            assertThat(all).extracting(Notification::getRecipient).containsExactlyInAnyOrder(client.getEmail(), "+212612345678");
            Notification emailOnline = all.stream().filter(n -> n.getChannel() == NotificationChannel.EMAIL).findFirst().orElseThrow();
            assertThat(emailOnline.getTextContent()).doesNotContain("payée").contains("300 DH").contains("/my-reservations?reservationId=" + onlineRes.getId());

            // Dispatch DEMO -> SIMULATED
            int processed = dispatcher.processBatch(25);
            assertThat(processed).isEqualTo(2);
            assertThat(notificationRepository.findById(emailOnline.getId()).getStatus()).isEqualTo(NotificationStatus.SIMULATED);

            // 2) GUICHET sans compte avec coordonnées -> COUNTER_TICKETS_ISSUED (zéro doublon BOOKING_CONFIRMED, zéro lien privé)
            Reservation walkinWithCoords = reservationService.distribuerAuGuichet(
                    agent.getId(), ev.getId(), null, "Marcheur", "marcheur@test.ma", "+212655443322", 1);
            List<Notification> walkinNotifs = notificationRepository.searchAdmin("EVT-" + walkinWithCoords.getId(), null, null, null, ev.getId(), null, null, false);
            assertThat(walkinNotifs).hasSize(2);
            assertThat(walkinNotifs).allMatch(n -> n.getType() == NotificationType.COUNTER_TICKETS_ISSUED);
            assertThat(walkinNotifs.stream().filter(n -> n.getChannel() == NotificationChannel.EMAIL).findFirst().orElseThrow().getTextContent())
                    .contains("Distribution au guichet").doesNotContain("/my-tickets");

            // 3) GUICHET sans aucune coordonnée -> distribution fonctionne, notifications proprement SKIPPED
            Reservation walkinNoCoords = reservationService.distribuerAuGuichet(
                    agent.getId(), ev.getId(), null, "Sans Coords", null, null, 1);
            assertThat(walkinNoCoords.getId()).isNotNull();
            List<Notification> skippedWalkin = notificationRepository.searchAdmin("EVT-" + walkinNoCoords.getId(), null, null, null, ev.getId(), null, null, false);
            assertThat(skippedWalkin).allMatch(n -> n.getStatus() == NotificationStatus.SKIPPED);

            // 4) INVITATION_SENT (sans consommer usedCount) puis INVITATION_BOOKING_CONFIRMED
            EventInvitation inv = invitationService.createInvitation(admin.getId(), ev.getId(), "VIP Presse", 2, 48);
            var sent = notificationService.sendInvitationNotifications(inv, "presse@media.ma", "0622334455", true, true, "Bienvenue !");
            assertThat(sent).hasSize(2);
            assertThat(sent).allMatch(n -> n.getType() == NotificationType.INVITATION_SENT);
            assertThat(invitationRepository.findById(inv.getId()).getUsedCount()).isZero();

            Reservation invRes = reservationService.reserverViaInvitation(client.getId(), inv.getToken(), 1);
            List<Notification> invBookNotifs = notificationRepository.searchAdmin("EVT-" + invRes.getId(), null, null, null, ev.getId(), null, null, false);
            assertThat(invBookNotifs).hasSize(2).allMatch(n -> n.getType() == NotificationType.INVITATION_BOOKING_CONFIRMED);

            // Révocation -> refus d'envoi
            invitationService.revokeInvitation(inv.getId());
            assertThatThrownBy(() -> notificationService.sendInvitationNotifications(inv, "autre@test.ma", null, true, false, null))
                    .isInstanceOf(IllegalStateException.class);
        });
    }

    @Test
    @DisplayName("Règles granulaires, annulations, remboursement manuel, modif importante événement et priorité désactivée par défaut")
    void cancellationRefundEventUpdatePriorityAndChannelToggles() {
        doInTransaction(() -> {
            User admin = newUser("Admin Notif2", Role.ADMIN, null);
            User client = newUser("Youssef Client", Role.CLIENT, "+212699887766");
            Event ev = newPublishedEvent("Conférence IA", 15, new BigDecimal("200.00"), LocalDateTime.of(2027, 7, 10, 18, 0));

            // Priorité désactivée par défaut (priorityNotif = false)
            configureNotifRules(ev.getId(), true, true, false, true, true, true, true, true, false, false, 24, CancellationMode.ADMIN_APPROVAL);
            PriorityAssignment pa = priorityService.assignPriority(admin.getId(), client.getId(), ev.getId(), PriorityLevel.VIP, null, "Note interne confidentielle");
            assertThat(notificationRepository.searchAdmin(null, null, NotificationType.PRIORITY_ASSIGNED, null, ev.getId(), null, null, false)).isEmpty();

            // Si activée -> PRIORITY_ASSIGNED sans divulguer la note interne !
            configureNotifRules(ev.getId(), true, true, false, true, true, true, true, true, true, false, 24, CancellationMode.ADMIN_APPROVAL);
            priorityService.updateAssignment(admin.getId(), pa.getId(), PriorityLevel.VIP, null, "Secret interne");
            List<Notification> prioNotifs = notificationRepository.searchAdmin(null, null, NotificationType.PRIORITY_ASSIGNED, null, ev.getId(), null, null, false);
            assertThat(prioNotifs).hasSize(1);
            assertThat(prioNotifs.getFirst().getTextContent()).doesNotContain("Secret interne");

            // Modification esthétique (titre seul via payload détaché) -> aucun EVENT_UPDATED ; changement de lieu -> EVENT_UPDATED généré
            Reservation res = reservationService.reserver(client.getId(), ev.getId(), 2);
            Event titleOnly = new Event("Conférence IA 2027", ev.getDescription(), ev.getDateDebut(), ev.getLieu(), ev.getCapacite(), ev.getPrix(), ev.getCategory());
            titleOnly.setId(ev.getId());
            eventService.updateEvent(titleOnly);
            assertThat(notificationRepository.searchAdmin(null, null, NotificationType.EVENT_UPDATED, null, ev.getId(), null, null, false)).isEmpty();

            Event venueChanged = new Event("Conférence IA 2027", ev.getDescription(), ev.getDateDebut(), "Casablanca — Twin Center", ev.getCapacite(), ev.getPrix(), ev.getCategory());
            venueChanged.setId(ev.getId());
            eventService.updateEvent(venueChanged);
            List<Notification> updatedNotifs = notificationRepository.searchAdmin(null, null, NotificationType.EVENT_UPDATED, null, ev.getId(), null, null, false);
            assertThat(updatedNotifs).hasSize(1);
            assertThat(updatedNotifs.getFirst().getTextContent()).contains("Casablanca — Twin Center");

            // Cycle ADMIN_APPROVAL : soumission -> refus -> nouvelle demande -> retrait -> nouvelle demande -> approbation -> remboursement manuel
            CancellationRequest req1 = cancellationService.submitClientCancellation(client.getId(), res.getId(), "Empêchement");
            assertThat(notificationRepository.searchAdmin(null, null, NotificationType.CANCELLATION_REQUESTED, null, ev.getId(), null, null, false)).hasSize(1);

            cancellationService.rejectRequest(admin.getId(), req1.getId(), "Justificatif requis");
            List<Notification> rej = notificationRepository.searchAdmin(null, null, NotificationType.CANCELLATION_REJECTED, null, ev.getId(), null, null, false);
            assertThat(rej).hasSize(1);
            assertThat(rej.getFirst().getTextContent()).contains("Justificatif requis").contains("confirmée");

            CancellationRequest req2 = cancellationService.submitClientCancellation(client.getId(), res.getId(), "Retrait");
            cancellationService.withdrawClientRequest(client.getId(), req2.getId());
            assertThat(notificationRepository.searchAdmin(null, null, NotificationType.CANCELLATION_WITHDRAWN, null, ev.getId(), null, null, false)).hasSize(1);

            CancellationRequest req3 = cancellationService.submitClientCancellation(client.getId(), res.getId(), "Définitif");
            cancellationService.approveRequest(admin.getId(), req3.getId(), "Accordé", false);
            assertThat(notificationRepository.searchAdmin(null, null, NotificationType.CANCELLATION_APPROVED, null, ev.getId(), null, null, false)).hasSize(1);

            cancellationService.markManualRefund(admin.getId(), req3.getId(), "VIR-99", "Note interne trésorerie");
            List<Notification> refNotifs = notificationRepository.searchAdmin(null, null, NotificationType.REFUND_STATUS_UPDATED, null, ev.getId(), null, null, false);
            assertThat(refNotifs).hasSize(1);
            assertThat(refNotifs.getFirst().getTextContent())
                    .contains("VIR-99").contains("suivi administratif")
                    .doesNotContain("Note interne trésorerie");
        });
    }

    @Test
    @DisplayName("Annulation complète d'événement : notifications bénéficiaires sans doublons et isolation client")
    void eventCancellationAvoidsDuplicatesAndIsolatesClientInbox() {
        doInTransaction(() -> {
            User admin = newUser("Admin EvC", Role.ADMIN, null);
            User c1 = newUser("Client A", Role.CLIENT, null);
            User c2 = newUser("Client B", Role.CLIENT, null);
            Event ev = newPublishedEvent("Concert Test", 10, new BigDecimal("100.00"), LocalDateTime.of(2027, 8, 1, 20, 0));
            configureNotifRules(ev.getId(), true, true, false, true, true, true, true, true, false, false, 24, CancellationMode.AUTOMATIC);

            // Client A possède 2 réservations distinctes sur le même événement -> 1 seul EVENT_CANCELLED par destinataire unique
            reservationService.reserver(c1.getId(), ev.getId(), 1);
            reservationService.reserver(c1.getId(), ev.getId(), 1);
            reservationService.reserver(c2.getId(), ev.getId(), 1);

            eventService.cancelEvent(admin.getId(), ev.getId(), "Force majeure", true);
            List<Notification> evCancelled = notificationRepository.searchAdmin(null, null, NotificationType.EVENT_CANCELLED, null, ev.getId(), null, null, false);
            assertThat(evCancelled).hasSize(2);
            // Aucun RESERVATION_CANCELLED redondant généré
            assertThat(notificationRepository.searchAdmin(null, null, NotificationType.RESERVATION_CANCELLED, null, ev.getId(), null, null, false)).isEmpty();

            // Client B ne voit que ses propres notifications et ne peut pas marquer celle de Client A comme lue
            Notification notifC1 = notificationService.getClientNotifications(c1.getId()).getFirst();
            assertThat(notificationService.getClientNotifications(c2.getId())).allMatch(n -> c2.getId().equals(n.getUser().getId()));
            assertThatThrownBy(() -> notificationService.markClientNotificationRead(c2.getId(), notifC1.getId()))
                    .isInstanceOf(IllegalArgumentException.class);
        });
    }

    @Test
    @DisplayName("Transactions, échecs REAL, backoff exponentiel, arrêt sur erreur permanente, crash recovery & concurrence multi-thread")
    void rollbackRealModeFailuresBackoffCrashRecoveryAndConcurrency() throws Exception {
        // 1) Rollback réservation -> 0 notification persistée
        final Long[] ids = new Long[3];
        doInTransaction(() -> {
            User client = newUser("Client RB", Role.CLIENT, "+212611111111");
            Event ev = newPublishedEvent("Event RB", 5, new BigDecimal("50.00"), LocalDateTime.of(2027, 9, 1, 20, 0));
            configureNotifRules(ev.getId(), true, true, true, true, true, true, true, true, false, false, 24, CancellationMode.AUTOMATIC);
            notificationService.updateSettings(NotificationMode.REAL, "http://localhost:8081/event-booking-platform", 3);
            ids[0] = client.getId();
            ids[1] = ev.getId();
        });

        em.getTransaction().begin();
        try {
            Reservation res = reservationService.reserver(ids[0], ids[1], 1);
            ids[2] = res.getId();
            throw new RuntimeException("Simulated booking rollback");
        } catch (RuntimeException expected) {
            em.getTransaction().rollback();
        }
        assertThat(notificationRepository.searchAdmin(null, null, null, null, ids[1], null, null, false)).isEmpty();

        // 2) Échec temporaire SMTP/SMS en mode REAL -> réservation reste confirmée, retries 1m -> 5m -> FAILED
        doInTransaction(() -> {
            Reservation confirmed = reservationService.reserver(ids[0], ids[1], 1);
            ids[2] = confirmed.getId();
        });

        nextEmailOutcome = ProviderResult.temporaryFailure(FailureKind.TEMPORARY_PROVIDER_ERROR, "SMTP 421 busy", false);
        nextSmsOutcome = ProviderResult.permanentFailure(FailureKind.INVALID_CREDENTIALS, "Twilio auth refused");

        doInTransaction(() -> dispatcher.processBatch(10)); // Tentative 1
        em.clear();
        assertThat(reservationRepository.findById(ids[2]).getStatut()).isEqualTo(ReservationStatus.CONFIRMEE);

        List<Notification> queued = notificationRepository.searchAdmin("EVT-" + ids[2], null, null, null, ids[1], null, null, false);
        Notification emailNotif = queued.stream().filter(n -> n.getChannel() == NotificationChannel.EMAIL).findFirst().orElseThrow();
        Notification smsNotif = queued.stream().filter(n -> n.getChannel() == NotificationChannel.SMS).findFirst().orElseThrow();

        // Erreur permanente SMS -> 1 tentative et nextRetryAt == null (pas de boucle infinie)
        assertThat(smsNotif.getStatus()).isEqualTo(NotificationStatus.FAILED);
        assertThat(smsNotif.getAttempts()).isEqualTo(1);
        assertThat(smsNotif.getNextRetryAt()).isNull();

        // Erreur temporaire Email -> +1 min
        assertThat(emailNotif.getStatus()).isEqualTo(NotificationStatus.FAILED);
        assertThat(emailNotif.getAttempts()).isEqualTo(1);
        assertThat(emailNotif.getNextRetryAt()).isEqualTo(clock.instant().atZone(clock.getZone()).toLocalDateTime().plusMinutes(1));

        // Succès à la tentative 2 après +1 min -> SENT avec providerMessageId
        clock.setNow(emailNotif.getNextRetryAt().plusSeconds(5));
        nextEmailOutcome = ProviderResult.accepted("MSG-ID-123");
        doInTransaction(() -> dispatcher.processBatch(10));
        em.clear();
        Notification emailAfter = notificationRepository.findById(emailNotif.getId());
        assertThat(emailAfter.getStatus()).isEqualTo(NotificationStatus.SENT);
        assertThat(emailAfter.getProviderMessageId()).isEqualTo("MSG-ID-123");

        // 3) Crash recovery : une notification bloquée PROCESSING > 3 min redevient PENDING et est traitée
        final Long[] stuckId = new Long[1];
        doInTransaction(() -> {
            notificationService.updateSettings(NotificationMode.DEMO, "http://localhost:8081/event-booking-platform", 3);
            Notification stuck = new Notification();
            stuck.setType(NotificationType.BOOKING_CONFIRMED);
            stuck.setChannel(NotificationChannel.EMAIL);
            stuck.setRecipient("stuck@evently.ma");
            stuck.setTextContent("Test");
            stuck.setMode(NotificationMode.DEMO);
            stuck.setStatus(NotificationStatus.PROCESSING);
            stuck.setProcessingStartedAt(LocalDateTime.now(clock).minusMinutes(10));
            stuck.setIdempotencyKey("STUCK-" + UUID.randomUUID());
            stuck.setCreatedAt(LocalDateTime.now(clock).minusMinutes(10));
            notificationRepository.save(stuck);
            stuckId[0] = stuck.getId();
        });
        doInTransaction(() -> dispatcher.processBatch(10));
        em.clear();
        assertThat(notificationRepository.findById(stuckId[0]).getStatus()).isEqualTo(NotificationStatus.SIMULATED);

        // 4) Concurrence multi-thread : 2 workers appellent processBatch simultanément sur 1 seule notification PENDING -> exactement 1 envoi !
        final Long[] concNotifId = new Long[1];
        doInTransaction(() -> {
            notificationService.updateSettings(NotificationMode.REAL, "http://localhost:8081/event-booking-platform", 3);
            Notification conc = new Notification();
            conc.setType(NotificationType.BOOKING_CONFIRMED);
            conc.setChannel(NotificationChannel.EMAIL);
            conc.setRecipient("conc@evently.ma");
            conc.setTextContent("Conc");
            conc.setMode(NotificationMode.REAL);
            conc.setStatus(NotificationStatus.PENDING);
            conc.setNextRetryAt(LocalDateTime.now(clock));
            conc.setIdempotencyKey("CONC-" + UUID.randomUUID());
            conc.setCreatedAt(LocalDateTime.now(clock));
            notificationRepository.save(conc);
            concNotifId[0] = conc.getId();
        });

        AtomicInteger realSendCalls = new AtomicInteger(0);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        for (int i = 0; i < 2; i++) {
            pool.submit(() -> {
                EntityManager tEm = emf.createEntityManager();
                try {
                    NotificationRepository nr = new NotificationRepository();
                    BookingRulesRepository br = new BookingRulesRepository();
                    EventRepository er = new EventRepository();
                    ReservationRepository rr = new ReservationRepository();
                    injectEntityManager(nr, tEm); injectEntityManager(br, tEm);
                    injectEntityManager(er, tEm); injectEntityManager(rr, tEm);
                    BookingRulesService brSvc = new BookingRulesService(br, er, rr);
                    NotificationDispatcher tDisp = new NotificationDispatcher(nr, brSvc, n -> {
                        realSendCalls.incrementAndGet();
                        return ProviderResult.accepted("EXT-OK");
                    }, n -> ProviderResult.accepted("SMS-OK"), clock);

                    ready.countDown();
                    start.await();
                    EntityTransaction tx = tEm.getTransaction();
                    tx.begin();
                    try {
                        tDisp.processBatch(10);
                        tx.commit();
                    } catch (Exception ex) {
                        if (tx.isActive()) tx.rollback();
                    }
                } catch (Exception ignored) {
                } finally {
                    tEm.close();
                }
            });
        }
        ready.await();
        start.countDown();
        pool.shutdown();
        while (!pool.isTerminated()) Thread.sleep(20);
        assertThat(realSendCalls.get()).isEqualTo(1);
    }

    @Test
    @DisplayName("Rappels automatiques (MutableClock) : fenêtre, zéro doublon, exclusions annulées, recalcul après report")
    void reminderSchedulingZeroDuplicatesExclusionsAndRescheduleRecalculation() {
        doInTransaction(() -> {
            User client1 = newUser("Rem1", Role.CLIENT, null);
            User client2 = newUser("Rem2", Role.CLIENT, null);
            LocalDateTime eventStart = LocalDateTime.of(2027, 11, 20, 20, 0);
            Event ev = newPublishedEvent("Soirée Classique", 10, new BigDecimal("100.00"), eventStart);
            configureNotifRules(ev.getId(), true, true, false, true, true, true, true, true, false, true, 24, CancellationMode.AUTOMATIC);

            Reservation rActive = reservationService.reserver(client1.getId(), ev.getId(), 1);
            Reservation rCancelled = reservationService.reserver(client2.getId(), ev.getId(), 1);
            cancellationService.submitClientCancellation(client2.getId(), rCancelled.getId(), "Annulé");

            // Trop tôt (-48h) -> 0 rappel
            clock.setNow(eventStart.minusHours(48));
            assertThat(notificationService.generateDueReminders()).isZero();

            // Dans la fenêtre (-24h pile) -> 1 rappel uniquement pour rActive (pas rCancelled)
            clock.setNow(eventStart.minusHours(24));
            assertThat(notificationService.generateDueReminders()).isEqualTo(1);
            // Deuxième exécution -> 0 doublon
            assertThat(notificationService.generateDueReminders()).isZero();

            List<Notification> rem1 = notificationRepository.searchAdmin(null, null, NotificationType.EVENT_REMINDER, null, ev.getId(), null, null, false);
            assertThat(rem1).hasSize(1);
            assertThat(rem1.getFirst().getReservation().getId()).isEqualTo(rActive.getId());

            // Report de l'événement (+10 jours) -> annule l'ancien rappel PENDING et recalcul au nouveau J-24h
            LocalDateTime newStart = eventStart.plusDays(10);
            Event movedPayload = new Event(ev.getTitre(), ev.getDescription(), newStart, ev.getLieu(), ev.getCapacite(), ev.getPrix(), ev.getCategory());
            movedPayload.setId(ev.getId());
            eventService.updateEvent(movedPayload);
            em.flush();
            em.clear();

            assertThat(notificationRepository.findById(rem1.getFirst().getId()).getStatus()).isEqualTo(NotificationStatus.CANCELLED);
            assertThat(notificationService.generateDueReminders()).isZero();

            clock.setNow(newStart.minusHours(24));
            assertThat(notificationService.generateDueReminders()).isEqualTo(1);
        });
    }

    @Test
    @DisplayName("Sécurité & fournisseurs réels : sans config échoue sans bascule DEMO, anti-CRLF email, validation E.164")
    void providersValidationSecurityAndNoSilentFallback() {
        assertThat(PhoneUtils.normalizeValidEmail("test@evently.ma\r\nBcc:evil@x.com")).isNull();
        assertThat(PhoneUtils.normalizeToE164("0612345678")).isEqualTo("+212612345678");
        assertThat(PhoneUtils.normalizeToE164("invalid-phone")).isNull();

        SmtpEmailProvider unconfiguredSmtp = new SmtpEmailProvider(new ProviderConfiguration() {
            @Override public boolean isSmtpConfigured() { return false; }
        });
        Notification nMail = new Notification();
        nMail.setChannel(NotificationChannel.EMAIL);
        nMail.setRecipient("client@evently.ma");
        ProviderResult smtpRes = unconfiguredSmtp.sendEmail(nMail);
        assertThat(smtpRes.success()).isFalse();
        assertThat(smtpRes.simulated()).isFalse();
        assertThat(smtpRes.kind()).isEqualTo(FailureKind.PROVIDER_NOT_CONFIGURED);

        TwilioSmsProvider unconfiguredSms = new TwilioSmsProvider(new ProviderConfiguration() {
            @Override public boolean isSmsConfigured() { return false; }
        }, null);
        Notification nSms = new Notification();
        nSms.setChannel(NotificationChannel.SMS);
        nSms.setRecipient("+212612345678");
        ProviderResult smsRes = unconfiguredSms.sendSms(nSms);
        assertThat(smsRes.success()).isFalse();
        assertThat(smsRes.simulated()).isFalse();
        assertThat(smsRes.kind()).isEqualTo(FailureKind.PROVIDER_NOT_CONFIGURED);
    }

    @Test
    void requiresAuthenticatedStartTlsForGmailAndBlocksDemoRecipients() {
        ProviderConfiguration gmail = new ProviderConfiguration() {
            @Override public String getSmtpHost() { return "smtp.gmail.com"; }
            @Override public int getSmtpPort() { return 587; }
            @Override public boolean isSmtpTlsEnabled() { return true; }
            @Override public String getSmtpFrom() { return "sender@example.org"; }
            @Override public String getSmtpUsername() { return getSmtpFrom(); }
            @Override public String getSmtpPassword() { return null; }
            @Override public String getSmtpTestRecipient() { return null; }
        };
        assertThat(gmail.isSmtpConfigured()).isFalse();
        SmtpEmailProvider smtp = new SmtpEmailProvider(gmail);
        Notification notification = new Notification();
        for (String email : List.of("ENSIASD@admin.com", "ENSIASD@AGENT.com", "ENSIASD@CLIENT.com")) {
            notification.setRecipient(email);
            assertThat(smtp.sendEmail(notification).kind()).isEqualTo(FailureKind.INVALID_EMAIL);
        }
        notification.setRecipient("client@example.org");
        assertThat(smtp.sendEmail(notification).kind()).isEqualTo(FailureKind.PROVIDER_NOT_CONFIGURED);
    }

    @Test
    @DisplayName("Isolation stricte DEMO vs REAL : initialMode conservé et retry cross-mode bloqué")
    void strictModeConsistencyBetweenDemoAndReal() {
        final Long[] ids = new Long[2]; // [eventId, notifId]
        doInTransaction(() -> {
            User alice = newUser("Alice Mode", Role.CLIENT, "0611223344");
            Event ev = newPublishedEvent("Forum Strict Mode", 15, new BigDecimal("150.00"), LocalDateTime.of(2027, 8, 10, 19, 0));
            ids[0] = ev.getId();
            configureNotifRules(ev.getId(), true, true, false, true, false, false, true, false, false, false, 24, CancellationMode.AUTOMATIC);
            notificationService.updateSettings(NotificationMode.REAL, "http://localhost:8081/event-booking-platform", 3);
            nextEmailOutcome = ProviderResult.permanentFailure(FailureKind.PROVIDER_NOT_CONFIGURED, "SMTP non configuré");

            Reservation booking = reservationService.reserver(alice.getId(), ev.getId(), 1);
            List<Notification> notifs = notificationRepository.searchAdmin("EVT-" + booking.getId(), null, null, null, ev.getId(), null, null, false);
            assertThat(notifs).hasSize(1);
            ids[1] = notifs.getFirst().getId();
        });

        // Dispatch en REAL sans config -> FAILED (jamais SIMULATED)
        doInTransaction(() -> dispatcher.processBatch(10));
        em.clear();

        Notification failedReal = notificationRepository.findById(ids[1]);
        assertThat(failedReal.getInitialMode()).isEqualTo(NotificationMode.REAL);
        assertThat(failedReal.getMode()).isEqualTo(NotificationMode.REAL);
        assertThat(failedReal.getStatus()).isEqualTo(NotificationStatus.FAILED);

        // Bascule globale vers DEMO -> ne doit JAMAIS transformer l'échec REAL en SIMULATED
        doInTransaction(() -> {
            notificationService.updateSettings(NotificationMode.DEMO, "http://localhost:8081/event-booking-platform", 3);
            Notification rePending = notificationRepository.findById(ids[1]);
            rePending.setStatus(NotificationStatus.PENDING);
            rePending.setNextRetryAt(LocalDateTime.now(clock).minusSeconds(1));
        });
        doInTransaction(() -> dispatcher.processBatch(10));
        em.clear();

        Notification afterGlobalSwitch = notificationRepository.findById(ids[1]);
        assertThat(afterGlobalSwitch.getInitialMode()).isEqualTo(NotificationMode.REAL);
        assertThat(afterGlobalSwitch.getStatus()).isEqualTo(NotificationStatus.FAILED);

        // retryNotification doit refuser de relancer une notif REAL pendant que le système est en DEMO
        doInTransaction(() -> assertThatThrownBy(() -> notificationService.retryNotification(ids[1], false))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("mode REAL"));

        // Réciproque : notification créée en DEMO puis bascule vers REAL -> SKIPPED (jamais d'envoi externe)
        final Long[] demoId = new Long[1];
        doInTransaction(() -> {
            Notification demoNotif = new Notification();
            demoNotif.setType(NotificationType.BOOKING_CONFIRMED);
            demoNotif.setChannel(NotificationChannel.EMAIL);
            demoNotif.setRecipient("alice-demo@evently.ma");
            demoNotif.setSubject("Confirmation Test");
            demoNotif.setTextContent("Contenu démo");
            demoNotif.setInitialMode(NotificationMode.DEMO);
            demoNotif.setMode(NotificationMode.DEMO);
            demoNotif.setStatus(NotificationStatus.PENDING);
            demoNotif.setNextRetryAt(LocalDateTime.now(clock).minusSeconds(1));
            demoNotif.setCreatedAt(LocalDateTime.now(clock));
            demoNotif.setIdempotencyKey("phase8-demo-to-real-" + UUID.randomUUID());
            notificationRepository.save(demoNotif);
            demoId[0] = demoNotif.getId();
            notificationService.updateSettings(NotificationMode.REAL, "http://localhost:8081/event-booking-platform", 3);
        });
        doInTransaction(() -> dispatcher.processBatch(10));
        em.clear();

        Notification demoSwitched = notificationRepository.findById(demoId[0]);
        assertThat(demoSwitched.getStatus()).isEqualTo(NotificationStatus.SKIPPED);
        assertThat(demoSwitched.getLastError()).contains("DEMO");
    }

    @Test
    @DisplayName("Contrat HTTP TwilioSmsProvider vérifié sur serveur loopback éphémère")
    void twilioHttpContractWithLocalLoopbackServer() throws IOException {
        AtomicReference<String> capturedAuth = new AtomicReference<>();
        AtomicReference<String> capturedBody = new AtomicReference<>();
        AtomicInteger statusToReturn = new AtomicInteger(201);

        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            capturedAuth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            capturedBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            int code = statusToReturn.get();
            String resp = code == 201
                    ? "{\"sid\":\"SMphase8mock123\",\"status\":\"queued\"}"
                    : "{\"code\":21211,\"message\":\"Invalid 'To' Phone Number\"}";
            byte[] bytes = resp.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(code, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        server.start();
        try {
            String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
            ProviderConfiguration cfg = new ProviderConfiguration() {
                @Override public boolean isSmsConfigured() { return true; }
                @Override public String getSmsAccountSid() { return "ACtestphase8"; }
                @Override public String getSmsAuthToken() { return "tokensecretphase8"; }
                @Override public String getSmsFrom() { return "+15005550006"; }
                @Override public String getSmsApiBaseUrl() { return baseUrl; }
            };
            TwilioSmsProvider twilio = new TwilioSmsProvider(cfg, null);
            Notification sms = new Notification();
            sms.setChannel(NotificationChannel.SMS);
            sms.setRecipient("0612345678");
            sms.setTextContent("Evently test SMS");

            ProviderResult ok = twilio.sendSms(sms);
            assertThat(ok.success()).isTrue();
            assertThat(ok.externalId()).isEqualTo("SMphase8mock123");
            assertThat(capturedAuth.get()).startsWith("Basic ");
            assertThat(capturedBody.get()).contains("To=%2B212612345678");
            assertThat(capturedBody.get()).contains("From=%2B15005550006");
            assertThat(capturedBody.get()).contains("Body=Evently+test+SMS");

            statusToReturn.set(400);
            ProviderResult bad = twilio.sendSms(sms);
            assertThat(bad.success()).isFalse();
            assertThat(bad.permanentFailure()).isTrue();
            assertThat(bad.errorMessage()).contains("Invalid 'To' Phone Number");
            assertThat(bad.errorMessage()).doesNotContain("tokensecretphase8");
        } finally {
            server.stop(0);
        }
    }

    @Test
    @DisplayName("Production Brevo : masque SMS/SIMULATED/DEMO sans supprimer l'historique et force e-mail réel")
    void productionViewsHideLegacySmsAndDemoAndForceBrevoRealEmail() {
        String prevEmailProvider = System.getProperty("evently.email.provider");
        try {
            doInTransaction(() -> {
                User client = newUser("Client Prod", Role.CLIENT, "0612345678");
                Event ev = newPublishedEvent("Forum Prod", 10, new BigDecimal("100.00"), LocalDateTime.now(clock).plusDays(5));
                configureNotifRules(ev.getId(), true, true, true, true, true, true, true, true, false, false, 24, CancellationMode.AUTOMATIC);

                // Historique conservé en base : 1 e-mail réel SENT, 1 e-mail réel FAILED, 1 e-mail SIMULATED, 1 SMS réel SENT
                Notification realSent = buildTestNotif(client, ev, NotificationChannel.EMAIL, NotificationMode.REAL, NotificationStatus.SENT, "prod-sent");
                Notification realFailed = buildTestNotif(client, ev, NotificationChannel.EMAIL, NotificationMode.REAL, NotificationStatus.FAILED, "prod-fail");
                Notification demoEmail = buildTestNotif(client, ev, NotificationChannel.EMAIL, NotificationMode.DEMO, NotificationStatus.SIMULATED, "prod-demo");
                Notification legacySms = buildTestNotif(client, ev, NotificationChannel.SMS, NotificationMode.REAL, NotificationStatus.SENT, "prod-sms");
                notificationRepository.save(realSent);
                notificationRepository.save(realFailed);
                notificationRepository.save(demoEmail);
                notificationRepository.save(legacySms);

                // Les 4 lignes restent intactes en base
                assertThat(notificationRepository.searchAdmin(null, null, null, null, ev.getId(), null, null, false)).hasSize(4);

                // Les vues de production (admin, KPI, client) ne montrent QUE les 2 e-mails réels
                List<Notification> prodAdmin = notificationService.searchAdminProductionNotifications(null, null, null, ev.getId(), null, null);
                assertThat(prodAdmin).extracting(Notification::getId)
                        .containsExactlyInAnyOrder(realSent.getId(), realFailed.getId());
                assertThat(notificationService.searchAdminProductionNotifications(null, null, NotificationStatus.SIMULATED, ev.getId(), null, null)).isEmpty();

                var kpi = notificationService.getProductionKpiSummary();
                assertThat(kpi.getRealSent()).isEqualTo(1L);
                assertThat(kpi.getFailed()).isEqualTo(1L);
                assertThat(kpi.getSimulated()).isZero();
                assertThat(kpi.getSms()).isZero();

                assertThat(notificationService.getClientNotifications(client.getId()))
                        .extracting(Notification::getId)
                        .containsExactlyInAnyOrder(realSent.getId(), realFailed.getId());
                assertThat(notificationService.countUnreadForClient(client.getId())).isEqualTo(1L);
                assertThatThrownBy(() -> notificationService.markClientNotificationRead(client.getId(), demoEmail.getId()))
                        .isInstanceOf(IllegalArgumentException.class);
                assertThatThrownBy(() -> notificationService.markClientNotificationRead(client.getId(), legacySms.getId()))
                        .isInstanceOf(IllegalArgumentException.class);

                // Même si DB settings == DEMO et sms enabled == true, EMAIL_PROVIDER=BREVO force REAL + EMAIL uniquement
                notificationService.updateSettings(NotificationMode.DEMO, "https://evently.example.ma", 4);
                System.setProperty("evently.email.provider", "BREVO");
                Reservation res = reservationService.reserver(client.getId(), ev.getId(), 1);
                List<Notification> newNotifs = notificationRepository.searchAdmin("EVT-" + res.getId(), null, null, null, ev.getId(), null, null, false);
                assertThat(newNotifs).hasSize(1);
                Notification created = newNotifs.getFirst();
                assertThat(created.getChannel()).isEqualTo(NotificationChannel.EMAIL);
                assertThat(created.getInitialMode()).isEqualTo(NotificationMode.REAL);
                assertThat(created.getMode()).isEqualTo(NotificationMode.REAL);

                // Le scheduler ignore strictement les anciennes lignes SMS ou DEMO PENDING / PROCESSING sous EMAIL_PROVIDER=BREVO
                Notification pendingDemo = buildTestNotif(client, ev, NotificationChannel.EMAIL, NotificationMode.DEMO, NotificationStatus.PENDING, "pending-demo");
                Notification pendingSms = buildTestNotif(client, ev, NotificationChannel.SMS, NotificationMode.REAL, NotificationStatus.PENDING, "pending-sms");
                Notification stuckDemo = buildTestNotif(client, ev, NotificationChannel.EMAIL, NotificationMode.DEMO, NotificationStatus.PROCESSING, "stuck-demo");
                stuckDemo.setProcessingStartedAt(LocalDateTime.now(clock).minusMinutes(10));
                Notification stuckSms = buildTestNotif(client, ev, NotificationChannel.SMS, NotificationMode.REAL, NotificationStatus.PROCESSING, "stuck-sms");
                stuckSms.setProcessingStartedAt(LocalDateTime.now(clock).minusMinutes(10));
                notificationRepository.save(pendingDemo);
                notificationRepository.save(pendingSms);
                notificationRepository.save(stuckDemo);
                notificationRepository.save(stuckSms);

                assertThat(notificationRepository.recoverStuckProcessing(LocalDateTime.now(clock).minusMinutes(3), LocalDateTime.now(clock))).isZero();
                List<Long> claimed = notificationRepository.claimDueNotificationIds(LocalDateTime.now(clock), 25);
                assertThat(claimed).containsExactly(created.getId());
                assertThat(notificationRepository.findById(pendingDemo.getId()).getStatus()).isEqualTo(NotificationStatus.PENDING);
                assertThat(notificationRepository.findById(pendingSms.getId()).getStatus()).isEqualTo(NotificationStatus.PENDING);
                assertThat(notificationRepository.findById(stuckDemo.getId()).getStatus()).isEqualTo(NotificationStatus.PROCESSING);
                assertThat(notificationRepository.findById(stuckSms.getId()).getStatus()).isEqualTo(NotificationStatus.PROCESSING);
            });
        } finally {
            if (prevEmailProvider == null) System.clearProperty("evently.email.provider");
            else System.setProperty("evently.email.provider", prevEmailProvider);
        }
    }

    private Notification buildTestNotif(User user, Event ev, NotificationChannel channel, NotificationMode mode, NotificationStatus status, String keySuffix) {
        Notification n = new Notification();
        n.setUser(user);
        n.setEvent(ev);
        n.setType(NotificationType.BOOKING_CONFIRMED);
        n.setChannel(channel);
        n.setRecipient(channel == NotificationChannel.EMAIL ? user.getEmail() : "+212612345678");
        n.setSubject("Sujet " + keySuffix);
        n.setTextContent("Contenu " + keySuffix);
        n.setInitialMode(mode);
        n.setMode(mode);
        n.setStatus(status);
        n.setCreatedAt(LocalDateTime.now(clock));
        n.setIdempotencyKey("prod-test-" + keySuffix + "-" + UUID.randomUUID());
        return n;
    }
}
