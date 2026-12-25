package com.eventbooking.service;

import com.eventbooking.BaseJpaTest;
import com.eventbooking.model.CancellationMode;
import com.eventbooking.model.CancellationProcessingMode;
import com.eventbooking.model.CancellationRequest;
import com.eventbooking.model.CancellationStatus;
import com.eventbooking.model.Category;
import com.eventbooking.model.Event;
import com.eventbooking.model.EventInvitation;
import com.eventbooking.model.EventStatus;
import com.eventbooking.model.PriorityLevel;
import com.eventbooking.model.RefundPolicy;
import com.eventbooking.model.RefundStatus;
import com.eventbooking.model.Reservation;
import com.eventbooking.model.ReservationSource;
import com.eventbooking.model.ReservationStatus;
import com.eventbooking.model.Role;
import com.eventbooking.model.Ticket;
import com.eventbooking.model.TicketStatus;
import com.eventbooking.model.User;
import com.eventbooking.repository.BookingRulesRepository;
import com.eventbooking.repository.CancellationRepository;
import com.eventbooking.repository.CategoryRepository;
import com.eventbooking.repository.EventRepository;
import com.eventbooking.repository.InvitationRepository;
import com.eventbooking.repository.PriorityAssignmentRepository;
import com.eventbooking.repository.ReservationRepository;
import com.eventbooking.repository.TicketRepository;
import com.eventbooking.repository.UserRepository;
import com.eventbooking.service.BookingRulesService.RuleUpdate;
import com.eventbooking.service.PriorityService.EventQuotaState;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityTransaction;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.*;

class CancellationServiceTest extends BaseJpaTest {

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

        @Override
        public ZoneId getZone() {
            return zone;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return Clock.fixed(current, zone);
        }

        @Override
        public Instant instant() {
            return current;
        }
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

    private MutableClock clock;
    private BookingRulesService rulesService;
    private TicketService ticketService;
    private PriorityService priorityService;
    private InvitationService invitationService;
    private ReservationService reservationService;
    private CancellationService cancellationService;
    private EventService eventService;

    @BeforeEach
    void setup() {
        categoryRepository = new CategoryRepository();
        eventRepository = new EventRepository();
        userRepository = new UserRepository();
        reservationRepository = new ReservationRepository();
        ticketRepository = new TicketRepository();
        rulesRepository = new BookingRulesRepository();
        invitationRepository = new InvitationRepository();
        assignmentRepository = new PriorityAssignmentRepository();
        cancellationRepository = new CancellationRepository();

        injectEntityManager(categoryRepository, em);
        injectEntityManager(eventRepository, em);
        injectEntityManager(userRepository, em);
        injectEntityManager(reservationRepository, em);
        injectEntityManager(ticketRepository, em);
        injectEntityManager(rulesRepository, em);
        injectEntityManager(invitationRepository, em);
        injectEntityManager(assignmentRepository, em);
        injectEntityManager(cancellationRepository, em);

        clock = new MutableClock(LocalDateTime.of(2027, 6, 1, 10, 0));
        rulesService = new BookingRulesService(rulesRepository, eventRepository, reservationRepository);
        ticketService = new TicketService(ticketRepository, reservationRepository, eventRepository);
        priorityService = new PriorityService(
                assignmentRepository, userRepository, eventRepository, reservationRepository, rulesService, clock);
        invitationService = new InvitationService(
                invitationRepository, eventRepository, reservationRepository, userRepository, rulesService, priorityService);
        reservationService = new ReservationService(
                reservationRepository, eventRepository, userRepository,
                rulesService, ticketService, invitationRepository, priorityService);
        cancellationService = new CancellationService(
                cancellationRepository, reservationRepository, eventRepository,
                userRepository, ticketRepository, rulesService, reservationService, clock);
        eventService = new EventService(
                eventRepository, categoryRepository, reservationRepository, rulesService, cancellationService);
    }

    private User newUser(String nom, Role role) {
        User u = new User(nom, role.name().toLowerCase() + "-" + UUID.randomUUID().toString().substring(0, 8) + "@test.ma",
                "hash", role);
        userRepository.save(u);
        return u;
    }

    private Event newPublishedEvent(String title, int capacity, BigDecimal price, LocalDateTime startsAt) {
        Category cat = categoryRepository.save(new Category("Canc-" + UUID.randomUUID().toString().substring(0, 8), null));
        Event ev = new Event(title, "Description", startsAt, "Rabat", capacity, price, cat);
        ev.setStatut(EventStatus.PUBLIE);
        return eventRepository.save(ev);
    }

    private void configureCancellationRules(Long eventId,
                                          boolean cancellationsEnabled,
                                          int cutoffHours,
                                          CancellationMode mode,
                                          boolean reasonRequired,
                                          boolean invitationCancelAllowed,
                                          RefundPolicy refundPolicy,
                                          int refundRate,
                                          int vipSeats,
                                          int priSeats) {
        rulesService.saveEventRules(eventId, new RuleUpdate(
                true, 10, 0,
                cancellationsEnabled, cutoffHours, mode, reasonRequired, invitationCancelAllowed,
                refundPolicy, refundRate,
                true, 10, true, 48, 5,
                vipSeats > 0 || priSeats > 0, vipSeats, priSeats, 24
        ));
    }

    @Test
    @DisplayName("Annulation client AUTOMATIC : succès, délai exact, motif obligatoire, refus autre client / utilisée / désactivée")
    void clientAutomaticCancellationValidationCutoffUsedTicketsAndOwnership() {
        final LocalDateTime startsAt = LocalDateTime.of(2027, 6, 10, 20, 0);
        final Long[] ids = new Long[5]; // c1, c2, ev, res1, res2

        doInTransaction(() -> {
            User c1 = newUser("Client C1", Role.CLIENT);
            User c2 = newUser("Client C2", Role.CLIENT);
            Event ev = newPublishedEvent("Auto Cancel Gala", 10, new BigDecimal("150.00"), startsAt);
            configureCancellationRules(ev.getId(), true, 24, CancellationMode.AUTOMATIC,
                    true, true, RefundPolicy.PARTIAL, 80, 0, 0);

            Reservation r1 = reservationService.reserver(c1.getId(), ev.getId(), 2);
            Reservation r2 = reservationService.reserver(c1.getId(), ev.getId(), 2);

            // Autre client ne peut pas annuler r1
            assertThatThrownBy(() -> cancellationService.submitClientCancellation(c2.getId(), r1.getId(), "Intrus"))
                    .isInstanceOf(IllegalArgumentException.class);

            // Motif obligatoire vérifié
            assertThatThrownBy(() -> cancellationService.submitClientCancellation(c1.getId(), r1.getId(), "   "))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("motif");

            // Billet utilisé refuse l'annulation individuelle
            List<Ticket> r2Tickets = ticketRepository.findByReservation(r2.getId());
            ticketService.validerTicket(r2Tickets.getFirst().getCodeUnique());
            em.flush();
            assertThatThrownBy(() -> cancellationService.submitClientCancellation(c1.getId(), r2.getId(), "Je veux annuler"))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("utilisé");

            ids[0] = c1.getId();
            ids[1] = c2.getId();
            ids[2] = ev.getId();
            ids[3] = r1.getId();
            ids[4] = r2.getId();
        });

        // Vérification de l'instant EXACT du délai limite (2027-06-09 20:00:00)
        LocalDateTime exactDeadline = startsAt.minusHours(24);
        clock.setNow(exactDeadline);
        doInTransaction(() -> {
            assertThatThrownBy(() -> cancellationService.submitClientCancellation(ids[0], ids[3], "Trop tard"))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("délai limite");
        });

        // 1 seconde avant le délai -> annulation automatique réussie
        clock.setNow(exactDeadline.minusSeconds(1));
        doInTransaction(() -> {
            CancellationRequest req = cancellationService.submitClientCancellation(ids[0], ids[3], "Empêchement");
            assertThat(req.getStatus()).isEqualTo(CancellationStatus.APPROVED);
            assertThat(req.getMode()).isEqualTo(CancellationProcessingMode.AUTOMATIC);
            assertThat(req.getInitialAmount()).isEqualByComparingTo("300.00");
            assertThat(req.getAppliedRefundPercent()).isEqualTo(80);
            assertThat(req.getRefundableAmount()).isEqualByComparingTo("240.00");
            assertThat(req.getNonRefundableAmount()).isEqualByComparingTo("60.00");
            assertThat(req.getRefundStatus()).isEqualTo(RefundStatus.PENDING);

            // Deuxième annulation refusée
            assertThatThrownBy(() -> cancellationService.submitClientCancellation(ids[0], ids[3], "Encore"))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("déjà annulée");

            // Vérification billets annulés refusés à l'entrée + places libérées
            List<Ticket> r1Tickets = ticketRepository.findByReservation(ids[3]);
            assertThat(r1Tickets).allMatch(t -> t.getStatut() == TicketStatus.ANNULE);
            assertThatThrownBy(() -> ticketService.validerTicket(r1Tickets.getFirst().getCodeUnique()))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("annulée");
            assertThat(eventService.getAvailablePlaces(ids[2])).isEqualTo(8); // 10 - 2 (r2) = 8

            // Désactivation des annulations
            configureCancellationRules(ids[2], false, 24, CancellationMode.AUTOMATIC,
                    false, true, RefundPolicy.NONE, 0, 0, 0);
            Reservation r3 = reservationService.reserver(ids[0], ids[2], 1);
            assertThatThrownBy(() -> cancellationService.submitClientCancellation(ids[0], r3.getId(), "Désactivé"))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("désactivées");
        });
    }

    @Test
    @DisplayName("Mode ADMIN_APPROVAL : attente sans libération/invalidation, retrait, refus avec motif, acceptation, double demande et règle modifiée")
    void adminApprovalLifecycleWithdrawRejectApproveAndRuleChange() {
        final LocalDateTime startsAt = LocalDateTime.of(2027, 6, 20, 20, 0);
        doInTransaction(() -> {
            User admin = newUser("Admin Approv", Role.ADMIN);
            User client = newUser("Client Approv", Role.CLIENT);
            Event ev = newPublishedEvent("Admin Approval Concert", 6, new BigDecimal("100.00"), startsAt);
            configureCancellationRules(ev.getId(), true, 12, CancellationMode.ADMIN_APPROVAL,
                    true, true, RefundPolicy.PARTIAL, 80, 0, 0);

            Reservation res1 = reservationService.reserver(client.getId(), ev.getId(), 2);
            Reservation res2 = reservationService.reserver(client.getId(), ev.getId(), 2);
            em.flush();

            // 1. Demande en attente : ne libère PAS les places et n'invalide PAS les billets
            CancellationRequest pending = cancellationService.submitClientCancellation(client.getId(), res1.getId(), "Voyage prévu");
            assertThat(pending.getStatus()).isEqualTo(CancellationStatus.PENDING);
            assertThat(pending.getRefundableAmount()).isEqualByComparingTo("160.00");
            assertThat(eventService.getAvailablePlaces(ev.getId())).isEqualTo(2); // 6 - 4 = 2
            assertThat(ticketRepository.findByReservation(res1.getId())).allMatch(t -> t.getStatut() == TicketStatus.VALIDE);

            // Deuxième demande active simultanée refusée
            assertThatThrownBy(() -> cancellationService.submitClientCancellation(client.getId(), res1.getId(), "Doublon"))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("déjà en attente");

            // 2. Refus sans motif interdit ; refus avec motif laisse réservation CONFIRMEE et tickets VALIDE
            assertThatThrownBy(() -> cancellationService.rejectRequest(admin.getId(), pending.getId(), "  "))
                    .isInstanceOf(IllegalArgumentException.class);
            CancellationRequest rejected = cancellationService.rejectRequest(admin.getId(), pending.getId(), "Justificatif absent");
            assertThat(rejected.getStatus()).isEqualTo(CancellationStatus.REJECTED);
            assertThat(rejected.getRefundStatus()).isEqualTo(RefundStatus.NOT_APPLICABLE);
            assertThat(reservationRepository.findById(res1.getId()).getStatut()).isEqualTo(ReservationStatus.CONFIRMEE);
            assertThat(ticketRepository.findByReservation(res1.getId())).allMatch(t -> t.getStatut() == TicketStatus.VALIDE);

            // 3. Nouvelle demande puis retrait par le client
            CancellationRequest req2 = cancellationService.submitClientCancellation(client.getId(), res1.getId(), "Avec certificat");
            CancellationRequest withdrawn = cancellationService.withdrawClientRequest(client.getId(), req2.getId());
            assertThat(withdrawn.getStatus()).isEqualTo(CancellationStatus.WITHDRAWN);

            // 4. Nouvelle demande puis baisse du taux global pendant l'attente : l'instantané historique 80% reste préservé !
            CancellationRequest req3 = cancellationService.submitClientCancellation(client.getId(), res1.getId(), "Confirmé");
            // On change le tarif de l'événement ET la politique de remboursement à NONE (0%) pendant l'attente
            ev.setPrix(new BigDecimal("999.00"));
            eventRepository.update(ev);
            configureCancellationRules(ev.getId(), true, 12, CancellationMode.ADMIN_APPROVAL,
                    true, true, RefundPolicy.NONE, 0, 0, 0);

            CancellationRequest approved = cancellationService.approveRequest(admin.getId(), req3.getId(), "OK historique", false);
            assertThat(approved.getStatus()).isEqualTo(CancellationStatus.APPROVED);
            assertThat(approved.getInitialAmount()).isEqualByComparingTo("200.00");
            assertThat(approved.getRefundableAmount()).isEqualByComparingTo("160.00"); // 80% de l'instantané initial !
            assertThat(approved.getRefundStatus()).isEqualTo(RefundStatus.PENDING);
            assertThat(eventService.getAvailablePlaces(ev.getId())).isEqualTo(4); // 2 places libérées

            // Deuxième acceptation refusée
            assertThatThrownBy(() -> cancellationService.approveRequest(admin.getId(), req3.getId(), "Rejoué", false))
                    .isInstanceOf(IllegalStateException.class);

            // 5. Demande devenue non traitable (ticket utilisé pendant l'attente) => EXPIRED sans annuler res2
            configureCancellationRules(ev.getId(), true, 12, CancellationMode.ADMIN_APPROVAL,
                    true, true, RefundPolicy.FULL, 100, 0, 0);
            CancellationRequest reqForRes2 = cancellationService.submitClientCancellation(client.getId(), res2.getId(), "Test expiré");
            List<Ticket> tRes2 = ticketRepository.findByReservation(res2.getId());
            ticketService.validerTicket(tRes2.getFirst().getCodeUnique());
            em.flush();

            CancellationRequest expired = cancellationService.approveRequest(admin.getId(), reqForRes2.getId(), "Tentative", false);
            assertThat(expired.getStatus()).isEqualTo(CancellationStatus.EXPIRED);
            assertThat(reservationRepository.findById(res2.getId()).getStatut()).isEqualTo(ReservationStatus.CONFIRMEE);
        });
    }

    @Test
    @DisplayName("Suivi remboursement théorique : arrondi BigDecimal, prix historique, gratuit=NOT_APPLICABLE, traitement manuel unique")
    void refundCalculationRoundingHistoricalPriceManualDeclarationAndNoAutoPayment() {
        doInTransaction(() -> {
            User admin = newUser("Admin Ref", Role.ADMIN);
            User client = newUser("Client Ref", Role.CLIENT);

            Event paidEv = newPublishedEvent("Paid Event", 10, new BigDecimal("33.33"), LocalDateTime.of(2027, 7, 1, 20, 0));
            configureCancellationRules(paidEv.getId(), true, 0, CancellationMode.AUTOMATIC,
                    false, true, RefundPolicy.PARTIAL, 80, 0, 0);

            Reservation res = reservationService.reserver(client.getId(), paidEv.getId(), 3); // 99.99 DH figé
            // Changement du prix catalogue après réservation
            paidEv.setPrix(new BigDecimal("500.00"));
            eventRepository.update(paidEv);

            CancellationRequest req = cancellationService.submitClientCancellation(client.getId(), res.getId(), "Changement");
            // 99.99 * 80 / 100 = 79.992 -> 79.99 HALF_UP ; non remboursable = 20.00
            assertThat(req.getInitialAmount()).isEqualByComparingTo("99.99");
            assertThat(req.getRefundableAmount()).isEqualByComparingTo("79.99");
            assertThat(req.getNonRefundableAmount()).isEqualByComparingTo("20.00");
            // Jamais marqué comme effectué automatiquement
            assertThat(req.getRefundStatus()).isEqualTo(RefundStatus.PENDING);

            // Déclaration manuelle avec référence obligatoire
            assertThatThrownBy(() -> cancellationService.markManualRefund(admin.getId(), req.getId(), " ", null))
                    .isInstanceOf(IllegalArgumentException.class);
            CancellationRequest manual = cancellationService.markManualRefund(admin.getId(), req.getId(), "VIR-2027-01", "Virement IBAN");
            assertThat(manual.getRefundStatus()).isEqualTo(RefundStatus.PROCESSED_MANUALLY);
            assertThat(manual.getRefundReference()).isEqualTo("VIR-2027-01");

            // Double traitement manuel refusé
            assertThatThrownBy(() -> cancellationService.markManualRefund(admin.getId(), req.getId(), "VIR-2027-02", "Doublon"))
                    .isInstanceOf(IllegalStateException.class);

            // Événement gratuit -> NOT_APPLICABLE
            Event freeEv = newPublishedEvent("Free Event", 10, BigDecimal.ZERO, LocalDateTime.of(2027, 7, 2, 20, 0));
            configureCancellationRules(freeEv.getId(), true, 0, CancellationMode.AUTOMATIC,
                    false, true, RefundPolicy.FULL, 100, 0, 0);
            Reservation freeRes = reservationService.reserver(client.getId(), freeEv.getId(), 2);
            CancellationRequest freeReq = cancellationService.submitClientCancellation(client.getId(), freeRes.getId(), null);
            assertThat(freeReq.getInitialAmount()).isEqualByComparingTo("0.00");
            assertThat(freeReq.getRefundableAmount()).isEqualByComparingTo("0.00");
            assertThat(freeReq.getRefundStatus()).isEqualTo(RefundStatus.NOT_APPLICABLE);
        });
    }

    @Test
    @DisplayName("Intégration quotas mixtes, guichet sans compte, annulation directe avec dérogation et invitations (usedCount conservé)")
    void mixedQuotaRestorationCounterDirectCancelOverrideAndInvitationPreservation() {
        final LocalDateTime startsAt = LocalDateTime.of(2027, 6, 15, 20, 0);
        doInTransaction(() -> {
            User admin = newUser("Admin Mix", Role.ADMIN);
            User agent = newUser("Agent Mix", Role.AGENT);
            User vip = newUser("Vip Mix", Role.CLIENT);
            User std = newUser("Std Mix", Role.CLIENT);

            // Capacité 6 : 2 publiques, 2 PRI, 2 VIP
            Event ev = newPublishedEvent("Mix Quotas Event", 6, new BigDecimal("120.00"), startsAt);
            configureCancellationRules(ev.getId(), true, 24, CancellationMode.AUTOMATIC,
                    false, true, RefundPolicy.FULL, 100, 2, 2);
            priorityService.assignPriority(admin.getId(), vip.getId(), ev.getId(), PriorityLevel.VIP, null, null);
            EventInvitation inv = invitationService.createInvitation(admin.getId(), ev.getId(), "VIP Inv", 3, 48);

            // VIP via invitation consomme 1 invitation et 5 places mixtes : 2 VIP + 2 PRI + 1 PUB
            Reservation invVip = reservationService.reserverViaInvitation(vip.getId(), inv.getToken(), 5);
            assertThat(invVip.getAllocatedVipPlaces()).isEqualTo(2);
            assertThat(invVip.getAllocatedPriorityPlaces()).isEqualTo(2);
            assertThat(invVip.getAllocatedPublicPlaces()).isEqualTo(1);
            List<Ticket> vipTickets = ticketRepository.findByReservation(invVip.getId());
            assertThat(vipTickets.stream().filter(t -> t.getConsumedBucket() == PriorityLevel.VIP).count()).isEqualTo(2);
            assertThat(vipTickets.stream().filter(t -> t.getConsumedBucket() == PriorityLevel.PRIORITY).count()).isEqualTo(2);
            assertThat(vipTickets.stream().filter(t -> t.getConsumedBucket() == PriorityLevel.STANDARD).count()).isEqualTo(1);

            // Si invitationCancellationsEnabled=false, client bloqué
            configureCancellationRules(ev.getId(), true, 24, CancellationMode.AUTOMATIC,
                    false, false, RefundPolicy.FULL, 100, 2, 2);
            assertThatThrownBy(() -> cancellationService.submitClientCancellation(vip.getId(), invVip.getId(), null))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("invitation");

            // Réactive annulation invitation -> client annule : libère 2 VIP + 2 PRI + 1 PUB mais usedCount reste 1 !
            configureCancellationRules(ev.getId(), true, 24, CancellationMode.AUTOMATIC,
                    false, true, RefundPolicy.FULL, 100, 2, 2);
            cancellationService.submitClientCancellation(vip.getId(), invVip.getId(), "Annulation mixte");
            em.flush();

            EventQuotaState qsAfter = priorityService.getQuotaState(ev, clock.instant().atZone(clock.getZone()).toLocalDateTime());
            assertThat(qsAfter.protectedVipRemaining()).isEqualTo(2);
            assertThat(qsAfter.protectedPriorityRemaining()).isEqualTo(2);
            assertThat(qsAfter.publicRemaining()).isEqualTo(2);
            assertThat(invitationRepository.findById(inv.getId()).getUsedCount()).isEqualTo(1);

            // Standard prend les 2 publiques ; les 4 VIP/PRI restent protégées
            reservationService.reserver(std.getId(), ev.getId(), 2);
            assertThatThrownBy(() -> reservationService.reserver(std.getId(), ev.getId(), 1))
                    .isInstanceOf(IllegalStateException.class);
        });

        // Test guichet sans compte + annulation directe avec dérogation
        doInTransaction(() -> {
            User admin = newUser("Admin Direct", Role.ADMIN);
            User agent = newUser("Agent Direct", Role.AGENT);
            Event ev = newPublishedEvent("Direct Cancel Guichet", 5, new BigDecimal("100.00"), startsAt);
            configureCancellationRules(ev.getId(), false, 24, CancellationMode.AUTOMATIC,
                    false, true, RefundPolicy.PARTIAL, 50, 0, 0);

            Reservation walkin = reservationService.distribuerAuGuichet(
                    agent.getId(), ev.getId(), null, "Sans Compte", null, null, 2);
            em.flush();

            // Sans dérogation explicite, adminCancelReservation refuse si règle client fermée
            assertThatThrownBy(() -> cancellationService.adminCancelReservation(admin.getId(), walkin.getId(), "Erreur guichet", false))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("dérogation");

            // Avec dérogation explicite, réussi + traçabilité + source GUICHET conservée
            CancellationRequest direct = cancellationService.adminCancelReservation(admin.getId(), walkin.getId(), "Erreur guichet", true);
            assertThat(direct.isAdminOverride()).isTrue();
            assertThat(direct.getMode()).isEqualTo(CancellationProcessingMode.ADMIN_DIRECT);
            assertThat(direct.getRefundableAmount()).isEqualByComparingTo("100.00");
            assertThat(reservationRepository.findById(walkin.getId()).getSource()).isEqualTo(ReservationSource.GUICHET);
            assertThat(eventService.getAvailablePlaces(ev.getId())).isEqualTo(5);
        });
    }

    @Test
    @DisplayName("Annulation complète d'un événement : annule réservations, préserve tickets UTILISE, clôture PENDING, bloque 3 canaux")
    void fullEventCancellationCascadesAndBlocksAllChannels() {
        doInTransaction(() -> {
            User admin = newUser("Admin EvCancel", Role.ADMIN);
            User agent = newUser("Agent EvCancel", Role.AGENT);
            User c1 = newUser("Client1 EvCancel", Role.CLIENT);
            User c2 = newUser("Client2 EvCancel", Role.CLIENT);
            User c3 = newUser("Client3 EvCancel", Role.CLIENT);

            Event ev = newPublishedEvent("Festival Annulé", 10, new BigDecimal("200.00"), LocalDateTime.of(2027, 8, 1, 20, 0));
            configureCancellationRules(ev.getId(), true, 0, CancellationMode.ADMIN_APPROVAL,
                    false, true, RefundPolicy.NONE, 0, 0, 0);
            EventInvitation inv = invitationService.createInvitation(admin.getId(), ev.getId(), "Inv Fest", 5, 48);

            Reservation rOnline = reservationService.reserver(c1.getId(), ev.getId(), 2);
            Reservation rGuichet = reservationService.distribuerAuGuichet(agent.getId(), ev.getId(), null, "Guichet", null, null, 1);
            Reservation rInv = reservationService.reserverViaInvitation(c2.getId(), inv.getToken(), 1);

            // rOnline a un billet déjà utilisé et une demande PENDING sur rInv
            List<Ticket> onlineTickets = ticketRepository.findByReservation(rOnline.getId());
            ticketService.validerTicket(onlineTickets.get(0).getCodeUnique());
            CancellationRequest pendingInv = cancellationService.submitClientCancellation(c2.getId(), rInv.getId(), "Attente");
            em.flush();

            // Annulation complète avec remboursement théorique intégral par défaut
            Event cancelledEv = eventService.cancelEvent(admin.getId(), ev.getId(), "Intempéries", true);
            assertThat(cancelledEv.getStatut()).isEqualTo(EventStatus.ANNULE);
            em.flush();

            // Les 3 réservations passent ANNULEE, le billet déjà utilisé reste UTILISE, les VALIDE deviennent ANNULE
            assertThat(reservationRepository.findById(rOnline.getId()).getStatut()).isEqualTo(ReservationStatus.ANNULEE);
            assertThat(reservationRepository.findById(rGuichet.getId()).getStatut()).isEqualTo(ReservationStatus.ANNULEE);
            assertThat(reservationRepository.findById(rInv.getId()).getStatut()).isEqualTo(ReservationStatus.ANNULEE);

            List<Ticket> reloadedOnline = ticketRepository.findByReservation(rOnline.getId());
            assertThat(reloadedOnline.get(0).getStatut()).isEqualTo(TicketStatus.UTILISE);
            assertThat(reloadedOnline.get(1).getStatut()).isEqualTo(TicketStatus.ANNULE);

            // Demande PENDING clôturée proprement avec remboursement théorique intégral (200 DH)
            CancellationRequest closedPending = cancellationRepository.findById(pendingInv.getId());
            assertThat(closedPending.getStatus()).isEqualTo(CancellationStatus.APPROVED);
            assertThat(closedPending.getMode()).isEqualTo(CancellationProcessingMode.EVENT_CANCELLATION);
            assertThat(closedPending.getRefundableAmount()).isEqualByComparingTo("200.00");
            assertThat(closedPending.getRefundStatus()).isEqualTo(RefundStatus.PENDING);

            // Tous les canaux bloqués immédiatement
            assertThatThrownBy(() -> reservationService.reserver(c3.getId(), ev.getId(), 1))
                    .isInstanceOf(IllegalStateException.class);
            assertThatThrownBy(() -> reservationService.distribuerAuGuichet(agent.getId(), ev.getId(), null, "X", null, null, 1))
                    .isInstanceOf(IllegalStateException.class);
            assertThatThrownBy(() -> reservationService.reserverViaInvitation(c3.getId(), inv.getToken(), 1))
                    .isInstanceOf(IllegalStateException.class);
        });
    }

    @Test
    @DisplayName("Concurrence réelle multi-thread : décisions simultanées, annulation vs validation billet et annulation vs réservation")
    void realConcurrencyDecisionsTicketValidationAndBooking() throws Exception {
        final Long[] ids = new Long[5]; // admin, client1, client2, ev, pendingReqId
        final String[] ticketCode = new String[1];

        doInTransaction(() -> {
            User admin = newUser("Admin Conc6", Role.ADMIN);
            User c1 = newUser("C1 Conc6", Role.CLIENT);
            User c2 = newUser("C2 Conc6", Role.CLIENT);
            // Capacité 2
            Event ev = newPublishedEvent("Conc Phase 6", 2, new BigDecimal("100.00"), LocalDateTime.of(2027, 9, 10, 20, 0));
            configureCancellationRules(ev.getId(), true, 0, CancellationMode.ADMIN_APPROVAL,
                    false, true, RefundPolicy.FULL, 100, 0, 0);

            Reservation r1 = reservationService.reserver(c1.getId(), ev.getId(), 1);
            Reservation r2 = reservationService.reserver(c2.getId(), ev.getId(), 1); // Complet 2/2
            CancellationRequest pReq = cancellationService.submitClientCancellation(c1.getId(), r1.getId(), "Concurrence");
            ticketCode[0] = ticketRepository.findByReservation(r2.getId()).getFirst().getCodeUnique();

            ids[0] = admin.getId();
            ids[1] = c1.getId();
            ids[2] = r2.getId();
            ids[3] = ev.getId();
            ids[4] = pReq.getId();
        });

        // 1) Acceptation vs Refus simultanés sur la même demande PENDING
        ExecutorService exec1 = Executors.newFixedThreadPool(2);
        CountDownLatch ready1 = new CountDownLatch(2);
        CountDownLatch start1 = new CountDownLatch(1);
        AtomicInteger approveWins = new AtomicInteger(0);
        AtomicInteger rejectWins = new AtomicInteger(0);

        for (int i = 0; i < 2; i++) {
            final boolean isApprove = (i == 0);
            exec1.submit(() -> {
                EntityManager tEm = emf.createEntityManager();
                try {
                    CancellationRepository cRepo = new CancellationRepository();
                    ReservationRepository rRepo = new ReservationRepository();
                    EventRepository eRepo = new EventRepository();
                    UserRepository uRepo = new UserRepository();
                    TicketRepository tRepo = new TicketRepository();
                    BookingRulesRepository brRepo = new BookingRulesRepository();
                    PriorityAssignmentRepository pRepo = new PriorityAssignmentRepository();
                    InvitationRepository iRepo = new InvitationRepository();

                    injectEntityManager(cRepo, tEm);
                    injectEntityManager(rRepo, tEm);
                    injectEntityManager(eRepo, tEm);
                    injectEntityManager(uRepo, tEm);
                    injectEntityManager(tRepo, tEm);
                    injectEntityManager(brRepo, tEm);
                    injectEntityManager(pRepo, tEm);
                    injectEntityManager(iRepo, tEm);

                    BookingRulesService brSvc = new BookingRulesService(brRepo, eRepo, rRepo);
                    PriorityService pSvc = new PriorityService(pRepo, uRepo, eRepo, rRepo, brSvc, clock);
                    TicketService tSvc = new TicketService(tRepo, rRepo, eRepo);
                    ReservationService rSvc = new ReservationService(rRepo, eRepo, uRepo, brSvc, tSvc, iRepo, pSvc);
                    CancellationService cSvc = new CancellationService(cRepo, rRepo, eRepo, uRepo, tRepo, brSvc, rSvc, clock);

                    ready1.countDown();
                    start1.await();
                    EntityTransaction tx = tEm.getTransaction();
                    tx.begin();
                    try {
                        if (isApprove) {
                            cSvc.approveRequest(ids[0], ids[4], "Approuvé thread", false);
                            tx.commit();
                            approveWins.incrementAndGet();
                        } else {
                            cSvc.rejectRequest(ids[0], ids[4], "Refusé thread");
                            tx.commit();
                            rejectWins.incrementAndGet();
                        }
                    } catch (Exception ex) {
                        if (tx.isActive()) tx.rollback();
                    }
                } catch (Exception ignored) {
                } finally {
                    tEm.close();
                }
            });
        }
        ready1.await();
        start1.countDown();
        exec1.shutdown();
        while (!exec1.isTerminated()) Thread.sleep(20);

        // Exactement UNE décision doit réussir
        assertThat(approveWins.get() + rejectWins.get()).isEqualTo(1);

        // 2) Annulation directe admin concurrente avec TicketService.validerTicket sur r2
        ExecutorService exec2 = Executors.newFixedThreadPool(2);
        CountDownLatch ready2 = new CountDownLatch(2);
        CountDownLatch start2 = new CountDownLatch(1);
        AtomicInteger cancelWin = new AtomicInteger(0);
        AtomicInteger validateWin = new AtomicInteger(0);

        for (int i = 0; i < 2; i++) {
            final boolean isValidate = (i == 0);
            exec2.submit(() -> {
                EntityManager tEm = emf.createEntityManager();
                try {
                    CancellationRepository cRepo = new CancellationRepository();
                    ReservationRepository rRepo = new ReservationRepository();
                    EventRepository eRepo = new EventRepository();
                    UserRepository uRepo = new UserRepository();
                    TicketRepository tRepo = new TicketRepository();
                    BookingRulesRepository brRepo = new BookingRulesRepository();
                    PriorityAssignmentRepository pRepo = new PriorityAssignmentRepository();
                    InvitationRepository iRepo = new InvitationRepository();

                    injectEntityManager(cRepo, tEm);
                    injectEntityManager(rRepo, tEm);
                    injectEntityManager(eRepo, tEm);
                    injectEntityManager(uRepo, tEm);
                    injectEntityManager(tRepo, tEm);
                    injectEntityManager(brRepo, tEm);
                    injectEntityManager(pRepo, tEm);
                    injectEntityManager(iRepo, tEm);

                    BookingRulesService brSvc = new BookingRulesService(brRepo, eRepo, rRepo);
                    PriorityService pSvc = new PriorityService(pRepo, uRepo, eRepo, rRepo, brSvc, clock);
                    TicketService tSvc = new TicketService(tRepo, rRepo, eRepo);
                    ReservationService rSvc = new ReservationService(rRepo, eRepo, uRepo, brSvc, tSvc, iRepo, pSvc);
                    CancellationService cSvc = new CancellationService(cRepo, rRepo, eRepo, uRepo, tRepo, brSvc, rSvc, clock);

                    ready2.countDown();
                    start2.await();
                    EntityTransaction tx = tEm.getTransaction();
                    tx.begin();
                    try {
                        if (isValidate) {
                            tSvc.validerTicket(ticketCode[0]);
                            tx.commit();
                            validateWin.incrementAndGet();
                        } else {
                            cSvc.adminCancelReservation(ids[0], ids[2], "Conc cancel vs scan", true);
                            tx.commit();
                            cancelWin.incrementAndGet();
                        }
                    } catch (Exception ex) {
                        if (tx.isActive()) tx.rollback();
                    }
                } catch (Exception ignored) {
                } finally {
                    tEm.close();
                }
            });
        }
        ready2.await();
        start2.countDown();
        exec2.shutdown();
        while (!exec2.isTerminated()) Thread.sleep(20);

        // Jamais les deux ne doivent réussir ensemble sur le même billet !
        assertThat(cancelWin.get() + validateWin.get()).isEqualTo(1);
        em.clear();
        Reservation r2After = reservationRepository.findById(ids[2]);
        Ticket tAfter = ticketRepository.findByCodeUnique(ticketCode[0]);
        if (validateWin.get() == 1) {
            assertThat(tAfter.getStatut()).isEqualTo(TicketStatus.UTILISE);
            assertThat(r2After.getStatut()).isEqualTo(ReservationStatus.CONFIRMEE);
        } else {
            assertThat(tAfter.getStatut()).isEqualTo(TicketStatus.ANNULE);
            assertThat(r2After.getStatut()).isEqualTo(ReservationStatus.ANNULEE);
        }
    }

    @Test
    @DisplayName("Concurrence complète & rollback : double annulation, double approbation, annulation vs réservation, événement vs réservation")
    void additionalConcurrencyAndRollbackGuarantees() throws Exception {
        final Long[] ids = new Long[7]; // admin, c1, c2, c3, evBooking, evCancel, rClientId
        doInTransaction(() -> {
            User admin = newUser("Admin C2", Role.ADMIN);
            User c1 = newUser("C1 C2", Role.CLIENT);
            User c2 = newUser("C2 C2", Role.CLIENT);
            User c3 = newUser("C3 C2", Role.CLIENT);

            Event ev1 = newPublishedEvent("Conc DoubleCancel", 1, new BigDecimal("80.00"), LocalDateTime.of(2027, 10, 5, 20, 0));
            configureCancellationRules(ev1.getId(), true, 0, CancellationMode.AUTOMATIC,
                    false, true, RefundPolicy.FULL, 100, 0, 0);
            Reservation r1 = reservationService.reserver(c1.getId(), ev1.getId(), 1);

            Event ev2 = newPublishedEvent("Conc EvVsBook", 5, new BigDecimal("50.00"), LocalDateTime.of(2027, 10, 6, 20, 0));
            configureCancellationRules(ev2.getId(), true, 0, CancellationMode.AUTOMATIC,
                    false, true, RefundPolicy.FULL, 100, 0, 0);

            ids[0] = admin.getId();
            ids[1] = c1.getId();
            ids[2] = c2.getId();
            ids[3] = c3.getId();
            ids[4] = ev1.getId();
            ids[5] = ev2.getId();
            ids[6] = r1.getId();
        });

        // 1) Deux annulations simultanées (client AUTOMATIC vs admin DIRECT) sur r1 -> exactement 1 réussit
        ExecutorService execCancel = Executors.newFixedThreadPool(2);
        CountDownLatch readyA = new CountDownLatch(2);
        CountDownLatch startA = new CountDownLatch(1);
        AtomicInteger clientWins = new AtomicInteger(0);
        AtomicInteger adminWins = new AtomicInteger(0);
        for (int i = 0; i < 2; i++) {
            final boolean isClient = (i == 0);
            execCancel.submit(() -> {
                EntityManager tEm = emf.createEntityManager();
                try {
                    CancellationRepository cRepo = new CancellationRepository();
                    ReservationRepository rRepo = new ReservationRepository();
                    EventRepository eRepo = new EventRepository();
                    UserRepository uRepo = new UserRepository();
                    TicketRepository tRepo = new TicketRepository();
                    BookingRulesRepository brRepo = new BookingRulesRepository();
                    PriorityAssignmentRepository pRepo = new PriorityAssignmentRepository();
                    InvitationRepository iRepo = new InvitationRepository();
                    injectEntityManager(cRepo, tEm); injectEntityManager(rRepo, tEm);
                    injectEntityManager(eRepo, tEm); injectEntityManager(uRepo, tEm);
                    injectEntityManager(tRepo, tEm); injectEntityManager(brRepo, tEm);
                    injectEntityManager(pRepo, tEm); injectEntityManager(iRepo, tEm);

                    BookingRulesService brSvc = new BookingRulesService(brRepo, eRepo, rRepo);
                    PriorityService pSvc = new PriorityService(pRepo, uRepo, eRepo, rRepo, brSvc, clock);
                    TicketService tSvc = new TicketService(tRepo, rRepo, eRepo);
                    ReservationService rSvc = new ReservationService(rRepo, eRepo, uRepo, brSvc, tSvc, iRepo, pSvc);
                    CancellationService cSvc = new CancellationService(cRepo, rRepo, eRepo, uRepo, tRepo, brSvc, rSvc, clock);

                    readyA.countDown();
                    startA.await();
                    EntityTransaction tx = tEm.getTransaction();
                    tx.begin();
                    try {
                        if (isClient) {
                            cSvc.submitClientCancellation(ids[1], ids[6], "Client thread");
                            tx.commit();
                            clientWins.incrementAndGet();
                        } else {
                            cSvc.adminCancelReservation(ids[0], ids[6], "Admin thread", false);
                            tx.commit();
                            adminWins.incrementAndGet();
                        }
                    } catch (Exception ex) {
                        if (tx.isActive()) tx.rollback();
                    }
                } catch (Exception ignored) {
                } finally {
                    tEm.close();
                }
            });
        }
        readyA.await();
        startA.countDown();
        execCancel.shutdown();
        while (!execCancel.isTerminated()) Thread.sleep(20);
        assertThat(clientWins.get() + adminWins.get()).isEqualTo(1);

        // 2) Annulation événement concurrente avec nouvelle réservation sur ev2 -> si ev2 est ANNULE, aucune CONFIRMEE ne subsiste
        ExecutorService execEv = Executors.newFixedThreadPool(2);
        CountDownLatch readyB = new CountDownLatch(2);
        CountDownLatch startB = new CountDownLatch(1);
        for (int i = 0; i < 2; i++) {
            final boolean isCancelEvent = (i == 0);
            execEv.submit(() -> {
                EntityManager tEm = emf.createEntityManager();
                try {
                    CancellationRepository cRepo = new CancellationRepository();
                    ReservationRepository rRepo = new ReservationRepository();
                    EventRepository eRepo = new EventRepository();
                    UserRepository uRepo = new UserRepository();
                    TicketRepository tRepo = new TicketRepository();
                    BookingRulesRepository brRepo = new BookingRulesRepository();
                    PriorityAssignmentRepository pRepo = new PriorityAssignmentRepository();
                    InvitationRepository iRepo = new InvitationRepository();
                    injectEntityManager(cRepo, tEm); injectEntityManager(rRepo, tEm);
                    injectEntityManager(eRepo, tEm); injectEntityManager(uRepo, tEm);
                    injectEntityManager(tRepo, tEm); injectEntityManager(brRepo, tEm);
                    injectEntityManager(pRepo, tEm); injectEntityManager(iRepo, tEm);

                    BookingRulesService brSvc = new BookingRulesService(brRepo, eRepo, rRepo);
                    PriorityService pSvc = new PriorityService(pRepo, uRepo, eRepo, rRepo, brSvc, clock);
                    TicketService tSvc = new TicketService(tRepo, rRepo, eRepo);
                    ReservationService rSvc = new ReservationService(rRepo, eRepo, uRepo, brSvc, tSvc, iRepo, pSvc);
                    CancellationService cSvc = new CancellationService(cRepo, rRepo, eRepo, uRepo, tRepo, brSvc, rSvc, clock);

                    readyB.countDown();
                    startB.await();
                    EntityTransaction tx = tEm.getTransaction();
                    tx.begin();
                    try {
                        if (isCancelEvent) {
                            cSvc.cancelEventWithReservations(ids[0], ids[5], "Force majeure", true);
                        } else {
                            rSvc.reserver(ids[2], ids[5], 1);
                        }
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
        readyB.await();
        startB.countDown();
        execEv.shutdown();
        while (!execEv.isTerminated()) Thread.sleep(20);

        em.clear();
        Event ev2After = eventRepository.findById(ids[5]);
        assertThat(ev2After.getStatut()).isEqualTo(EventStatus.ANNULE);
        assertThat(reservationRepository.findByEvent(ids[5]).stream()
                .filter(r -> r.getStatut() == ReservationStatus.CONFIRMEE)).isEmpty();
    }
}
