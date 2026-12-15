package com.eventbooking.service;

import com.eventbooking.BaseJpaTest;
import com.eventbooking.model.Category;
import com.eventbooking.model.Event;
import com.eventbooking.model.EventInvitation;
import com.eventbooking.model.EventStatus;
import com.eventbooking.model.PriorityAssignment;
import com.eventbooking.model.PriorityLevel;
import com.eventbooking.model.Reservation;
import com.eventbooking.model.ReservationSource;
import com.eventbooking.model.ReservationStatus;
import com.eventbooking.model.Role;
import com.eventbooking.model.Ticket;
import com.eventbooking.model.User;
import com.eventbooking.repository.BookingRulesRepository;
import com.eventbooking.repository.CategoryRepository;
import com.eventbooking.repository.EventRepository;
import com.eventbooking.repository.InvitationRepository;
import com.eventbooking.repository.PriorityAssignmentRepository;
import com.eventbooking.repository.ReservationRepository;
import com.eventbooking.repository.TicketRepository;
import com.eventbooking.repository.UserRepository;
import com.eventbooking.service.BookingRulesService.RuleUpdate;
import com.eventbooking.service.PriorityService.EffectivePriority;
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

class PriorityServiceTest extends BaseJpaTest {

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

    private BookingRulesService rulesService;
    private TicketService ticketService;
    private MutableClock clock;
    private PriorityService priorityService;
    private InvitationService invitationService;
    private ReservationService reservationService;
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

        injectEntityManager(categoryRepository, em);
        injectEntityManager(eventRepository, em);
        injectEntityManager(userRepository, em);
        injectEntityManager(reservationRepository, em);
        injectEntityManager(ticketRepository, em);
        injectEntityManager(rulesRepository, em);
        injectEntityManager(invitationRepository, em);
        injectEntityManager(assignmentRepository, em);

        clock = new MutableClock(LocalDateTime.of(2027, 6, 1, 10, 0));
        rulesService = new BookingRulesService(rulesRepository, eventRepository, reservationRepository);
        ticketService = new TicketService(ticketRepository);
        priorityService = new PriorityService(
                assignmentRepository, userRepository, eventRepository, reservationRepository, rulesService, clock);
        invitationService = new InvitationService(
                invitationRepository, eventRepository, reservationRepository, userRepository, rulesService, priorityService);
        reservationService = new ReservationService(
                reservationRepository, eventRepository, userRepository,
                rulesService, ticketService, invitationRepository, priorityService);
        eventService = new EventService(eventRepository, categoryRepository, reservationRepository, rulesService);
    }

    private User newUser(String nom, Role role) {
        User u = new User(nom, role.name().toLowerCase() + "-" + UUID.randomUUID().toString().substring(0, 8) + "@test.ma",
                "hash", role);
        userRepository.save(u);
        return u;
    }

    private Event newPublishedEvent(String title, int capacity, LocalDateTime startsAt) {
        Category cat = categoryRepository.save(new Category("Prio-" + UUID.randomUUID().toString().substring(0, 8), null));
        Event ev = new Event(title, "Description", startsAt, "Rabat", capacity, new BigDecimal("100.00"), cat);
        ev.setStatut(EventStatus.PUBLIE);
        return eventRepository.save(ev);
    }

    private void enableEventQuotas(Long eventId, int vipSeats, int priSeats, int windowHours, int maxTickets) {
        rulesService.saveEventRules(eventId, new RuleUpdate(
                true, maxTickets, 0, true, 0,
                true, maxTickets, true, 48, 5,
                true, vipSeats, priSeats, windowHours
        ));
    }

    @Test
    @DisplayName("Devrait attribuer, résoudre (événement > globale), expirer et préserver l'historique après modification/retrait")
    void assignmentResolutionPrecedenceExpirationAndHistoricalSnapshot() {
        final Long[] ids = new Long[5]; // admin, client, ev1, ev2, reservation
        doInTransaction(() -> {
            User admin = newUser("Admin Prio", Role.ADMIN);
            User client = newUser("Client Prio", Role.CLIENT);
            User agent = newUser("Agent Prio", Role.AGENT);
            Event ev1 = newPublishedEvent("Event Overrides", 20, LocalDateTime.of(2027, 7, 1, 20, 0));
            Event ev2 = newPublishedEvent("Event Global", 20, LocalDateTime.of(2027, 7, 2, 20, 0));
            enableEventQuotas(ev1.getId(), 3, 3, 24, 8);
            enableEventQuotas(ev2.getId(), 3, 3, 24, 8);

            // Seul un ADMIN peut attribuer
            assertThatThrownBy(() -> priorityService.assignPriority(
                    agent.getId(), client.getId(), null, PriorityLevel.VIP, null, "Interdit"))
                    .isInstanceOf(IllegalStateException.class);
            assertThatThrownBy(() -> priorityService.assignPriority(
                    client.getId(), client.getId(), null, PriorityLevel.VIP, null, "Interdit"))
                    .isInstanceOf(IllegalStateException.class);

            // Client sans attribution => STANDARD
            assertThat(priorityService.resolveEffectivePriority(client.getId(), ev1.getId(), clock.instant().atZone(clock.getZone()).toLocalDateTime()).level())
                    .isEqualTo(PriorityLevel.STANDARD);

            // Attribution globale PRIORITY
            PriorityAssignment global = priorityService.assignPriority(
                    admin.getId(), client.getId(), null, PriorityLevel.PRIORITY,
                    LocalDateTime.of(2027, 6, 10, 12, 0), "Membre partenaire");
            // Attribution spécifique VIP pour ev1 avec expiration plus courte
            priorityService.assignPriority(
                    admin.getId(), client.getId(), ev1.getId(), PriorityLevel.VIP,
                    LocalDateTime.of(2027, 6, 5, 12, 0), "Invité d'honneur ev1");

            ids[0] = admin.getId();
            ids[1] = client.getId();
            ids[2] = ev1.getId();
            ids[3] = ev2.getId();
            ids[4] = global.getId();
        });

        em.clear();

        // Sur ev1 : spécifique VIP prévaut sur globale PRIORITY
        EffectivePriority onEv1 = priorityService.resolveEffectivePriority(ids[1], ids[2], LocalDateTime.of(2027, 6, 2, 10, 0));
        assertThat(onEv1.level()).isEqualTo(PriorityLevel.VIP);
        assertThat(onEv1.source()).isEqualTo("EVENT");

        // Sur ev2 : pas d'attribution spécifique -> globale PRIORITY
        EffectivePriority onEv2 = priorityService.resolveEffectivePriority(ids[1], ids[3], LocalDateTime.of(2027, 6, 2, 10, 0));
        assertThat(onEv2.level()).isEqualTo(PriorityLevel.PRIORITY);
        assertThat(onEv2.source()).isEqualTo("GLOBAL");

        // Confirmer une réservation VIP sur ev1 puis retirer/modifier la priorité ne change pas la réservation
        final Long[] resId = new Long[1];
        doInTransaction(() -> {
            Reservation r = reservationService.reserver(ids[1], ids[2], 2);
            resId[0] = r.getId();
            assertThat(r.getPriorityLevel()).isEqualTo(PriorityLevel.VIP);
            assertThat(r.getAllocatedVipPlaces()).isEqualTo(2);

            priorityService.removeAssignment(ids[0], ids[4]); // retrait de la globale
        });
        em.clear();

        Reservation reloaded = reservationRepository.findByIdWithDetails(resId[0]);
        assertThat(reloaded.getPriorityLevel()).isEqualTo(PriorityLevel.VIP);
        assertThat(reloaded.getAllocatedVipPlaces()).isEqualTo(2);

        // Expiration automatique de l'attribution spécifique ev1 à l'instant exact (2027-06-05 12:00)
        EffectivePriority atExpiry = priorityService.resolveEffectivePriority(ids[1], ids[2], LocalDateTime.of(2027, 6, 5, 12, 0));
        assertThat(atExpiry.level()).isEqualTo(PriorityLevel.STANDARD);
    }

    @Test
    @DisplayName("Devrait appliquer les quotas VIP/PRIORITY/Public, bloquer les niveaux inférieurs et allouer de façon déterministe")
    void quotaProtectionDeterministicAllocationAndGlobalPercentValidation() {
        final Long[] ids = new Long[4]; // standard, priority, vip, event
        doInTransaction(() -> {
            User admin = newUser("Admin Quotas", Role.ADMIN);
            User stdClient = newUser("Client Std", Role.CLIENT);
            User priClient = newUser("Client Pri", Role.CLIENT);
            User vipClient = newUser("Client Vip", Role.CLIENT);

            // Capacité 10 : 6 publiques, 2 PRIORITY, 2 VIP
            Event ev = newPublishedEvent("Gala Quotas", 10, LocalDateTime.of(2027, 6, 15, 20, 0));
            enableEventQuotas(ev.getId(), 2, 2, 24, 10);

            priorityService.assignPriority(admin.getId(), priClient.getId(), ev.getId(), PriorityLevel.PRIORITY, null, null);
            priorityService.assignPriority(admin.getId(), vipClient.getId(), ev.getId(), PriorityLevel.VIP, null, null);

            // Validations incohérentes refusées
            assertThatThrownBy(() -> rulesService.saveEventRules(ev.getId(),
                    new RuleUpdate(true, 8, 0, true, 0, true, 8, true, 48, 2, true, -1, 2, 24)))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> rulesService.saveEventRules(ev.getId(),
                    new RuleUpdate(true, 8, 0, true, 0, true, 8, true, 48, 2, true, 6, 6, 24)))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("dépasse la capacité");

            // Pourcentage global incohérent (> 100%) refusé
            assertThatThrownBy(() -> rulesService.updateGlobalRules(
                    new RuleUpdate(true, 8, 0, true, 0, true, 8, true, 48, 2, true, 60, 50, 24)))
                    .isInstanceOf(IllegalArgumentException.class);

            // VIP réserve 4 places : prend 2 VIP + 2 PRIORITY (ordre VIP -> PRI -> PUB)
            Reservation vipRes = reservationService.reserver(vipClient.getId(), ev.getId(), 4);
            assertThat(vipRes.getAllocatedVipPlaces()).isEqualTo(2);
            assertThat(vipRes.getAllocatedPriorityPlaces()).isEqualTo(2);
            assertThat(vipRes.getAllocatedPublicPlaces()).isZero();

            // PRIORITY est maintenant limité aux 6 places publiques restantes (ne peut pas prendre le dernier bloc ? Ici PRI=0, PUB=6)
            assertThatThrownBy(() -> reservationService.reserver(priClient.getId(), ev.getId(), 7))
                    .isInstanceOf(IllegalStateException.class);

            // STANDARD prend les 6 places publiques
            Reservation stdRes = reservationService.reserver(stdClient.getId(), ev.getId(), 6);
            assertThat(stdRes.getAllocatedPublicPlaces()).isEqualTo(6);

            ids[0] = stdClient.getId();
            ids[1] = priClient.getId();
            ids[2] = vipClient.getId();
            ids[3] = ev.getId();
        });

        // Second scénario : uniquement places VIP et PRIORITY restantes
        doInTransaction(() -> {
            User admin = newUser("Admin Q2", Role.ADMIN);
            User std = newUser("Std 2", Role.CLIENT);
            User pri = newUser("Pri 2", Role.CLIENT);
            User vip = newUser("Vip 2", Role.CLIENT);

            Event ev = newPublishedEvent("Gala Protégé", 5, LocalDateTime.of(2027, 6, 20, 20, 0));
            // 1 publique, 2 PRI, 2 VIP
            enableEventQuotas(ev.getId(), 2, 2, 24, 5);
            priorityService.assignPriority(admin.getId(), pri.getId(), ev.getId(), PriorityLevel.PRIORITY, null, null);
            priorityService.assignPriority(admin.getId(), vip.getId(), ev.getId(), PriorityLevel.VIP, null, null);

            // Baisser la capacité sous les quotas est bloqué
            assertThatThrownBy(() -> {
                Event copy = new Event(ev.getTitre(), ev.getDescription(), ev.getDateDebut(), ev.getLieu(), 3, ev.getPrix(), ev.getCategory());
                copy.setId(ev.getId());
                eventService.updateEvent(copy, ev.getCategory().getId());
            }).isInstanceOf(IllegalStateException.class);

            reservationService.reserver(std.getId(), ev.getId(), 1); // épuise publique (0 pub, 2 PRI, 2 VIP)

            // STANDARD est bloqué alors qu'il reste 4 places protégées
            assertThatThrownBy(() -> reservationService.reserver(std.getId(), ev.getId(), 1))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("libérées avant l’événement");

            // PRIORITY ne peut prendre que 2 (pas les 2 VIP)
            assertThatThrownBy(() -> reservationService.reserver(pri.getId(), ev.getId(), 3))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("2 place");

            Reservation priRes = reservationService.reserver(pri.getId(), ev.getId(), 2);
            assertThat(priRes.getAllocatedPriorityPlaces()).isEqualTo(2);

            // Désormais seules 2 places VIP restent -> PRIORITY bloqué, VIP accepté
            assertThatThrownBy(() -> reservationService.reserver(pri.getId(), ev.getId(), 1))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("VIP");

            Reservation vipRes = reservationService.reserver(vip.getId(), ev.getId(), 2);
            assertThat(vipRes.getAllocatedVipPlaces()).isEqualTo(2);
        });
    }

    @Test
    @DisplayName("Devrait libérer automatiquement les quotas à l'instant exact, respecter les règles générales et gérer les annulations/billets utilisés")
    void autoReleaseExactBoundaryRulesInteractionAndCancellationIntegrity() {
        final LocalDateTime startsAt = LocalDateTime.of(2027, 6, 15, 20, 0);
        final LocalDateTime releaseAt = startsAt.minusHours(24); // 2027-06-14 20:00

        final Long[] ids = new Long[3]; // std, vip, event
        doInTransaction(() -> {
            User admin = newUser("Admin Release", Role.ADMIN);
            User std = newUser("Client Std Rel", Role.CLIENT);
            User vip = newUser("Client Vip Rel", Role.CLIENT);
            Event ev = newPublishedEvent("Release Test", 6, startsAt);
            // 2 pub, 2 PRI, 2 VIP ; plafond 2 billets, libération 24h avant
            enableEventQuotas(ev.getId(), 2, 2, 24, 2);
            priorityService.assignPriority(admin.getId(), vip.getId(), ev.getId(), PriorityLevel.VIP, null, null);

            // VIP consomme 2 VIP places
            Reservation rVip = reservationService.reserver(vip.getId(), ev.getId(), 2);
            assertThat(rVip.getAllocatedVipPlaces()).isEqualTo(2);

            // Un client VIP ne peut JAMAIS dépasser maxTicketsPerReservation (plafond 2)
            assertThatThrownBy(() -> reservationService.reserver(vip.getId(), ev.getId(), 3))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("plus de 2 billet");

            // Standard prend les 2 publiques (0 pub, 2 PRI, 0 VIP restantes)
            reservationService.reserver(std.getId(), ev.getId(), 2);

            ids[0] = std.getId();
            ids[1] = vip.getId();
            ids[2] = ev.getId();
        });

        // 1 seconde AVANT la libération (19:59:59) -> quotas encore protégés -> STANDARD bloqué
        clock.setNow(releaseAt.minusSeconds(1));
        doInTransaction(() -> {
            assertThatThrownBy(() -> reservationService.reserver(ids[0], ids[2], 1))
                    .isInstanceOf(IllegalStateException.class);
        });

        // À l'instant EXACT de libération (20:00:00) -> places PRI libérées -> STANDARD accepté !
        clock.setNow(releaseAt);
        doInTransaction(() -> {
            Event ev = eventRepository.findById(ids[2]);
            EventQuotaState state = priorityService.getQuotaState(ev, clock.instant().atZone(clock.getZone()).toLocalDateTime());
            assertThat(state.quotasReleased()).isTrue();
            assertThat(state.publicRemaining()).isEqualTo(2);

            Reservation rAfter = reservationService.reserver(ids[0], ids[2], 2);
            assertThat(rAfter.getAllocatedPublicPlaces()).isEqualTo(2);
        });

        // Vérifier l'annulation et les billets UTILISE : ne jamais ré-ouvrir un billet UTILISE
        doInTransaction(() -> {
            User adminCancel = newUser("Admin Cancel", Role.ADMIN);
            User vip = userRepository.findById(ids[1]);
            Event ev2 = newPublishedEvent("Cancel Quota Test", 4, LocalDateTime.of(2027, 7, 10, 20, 0));
            enableEventQuotas(ev2.getId(), 2, 0, 24, 4);
            priorityService.assignPriority(adminCancel.getId(), vip.getId(), ev2.getId(), PriorityLevel.VIP, null, null);

            // Avant libération (10 juin), VIP réserve 2 places VIP
            clock.setNow(LocalDateTime.of(2027, 6, 20, 12, 0));
            Reservation vipRes = reservationService.reserver(vip.getId(), ev2.getId(), 2);
            em.flush();

            // 1 billet sur 2 est déjà UTILISE à l'entrée ; l'autre reste VALIDE
            List<Ticket> vipTickets = ticketRepository.findByReservation(vipRes.getId());
            assertThat(vipTickets).hasSize(2);
            vipTickets.get(0).setStatut(com.eventbooking.model.TicketStatus.UTILISE);
            ticketRepository.update(vipTickets.get(0));
            em.flush();

            // Annulation libère uniquement la place VALIDE (1 place VIP redevient libre, la place UTILISE reste comptabilisée)
            boolean cancelled = reservationService.annulerReservationPourClient(vipRes.getId(), vip.getId());
            assertThat(cancelled).isTrue();
            em.flush();
            em.clear();

            Event refreshed = eventRepository.findById(ev2.getId());
            EventQuotaState qs = priorityService.getQuotaState(refreshed, LocalDateTime.of(2027, 6, 20, 12, 5));
            assertThat(qs.totalReserved()).isEqualTo(1);
            assertThat(qs.totalRemaining()).isEqualTo(3); // 4 - 1 UTILISE = 3
            assertThat(qs.usedVipQuota()).isEqualTo(1);
            assertThat(qs.protectedVipRemaining()).isEqualTo(1); // 2 configured - 1 UTILISE = 1
            assertThat(qs.publicRemaining()).isEqualTo(2);
        });
    }

    @Test
    @DisplayName("Devrait intégrer les canaux Guichet (sans compte=STANDARD, client=prioritaire) et Invitation sans consommation si quota refusé")
    void counterAndInvitationIntegrationWithPriority() {
        doInTransaction(() -> {
            User admin = newUser("Admin Canaux", Role.ADMIN);
            User agent = newUser("Agent Canaux", Role.AGENT);
            User stdClient = newUser("Std Canal", Role.CLIENT);
            User vipClient = newUser("Vip Canal", Role.CLIENT);

            Event ev = newPublishedEvent("Canal Priority", 4, LocalDateTime.of(2027, 7, 1, 20, 0));
            enableEventQuotas(ev.getId(), 2, 0, 24, 4); // 2 pub, 2 VIP
            priorityService.assignPriority(admin.getId(), vipClient.getId(), ev.getId(), PriorityLevel.VIP, null, null);

            EventInvitation inv = invitationService.createInvitation(
                    admin.getId(), ev.getId(), "Invités Mix", 3, 24);

            // Standard prend 2 places publiques en ligne (reste 2 VIP seulement)
            reservationService.reserver(stdClient.getId(), ev.getId(), 2);

            // Guichet sans compte (toujours STANDARD) doit être refusé sur les 2 places VIP restantes
            assertThatThrownBy(() -> reservationService.distribuerAuGuichet(
                    agent.getId(), ev.getId(), null, "Marcheur Anonyme", null, null, 1))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("libérées avant l’événement");

            // Un autre client STANDARD tente d'utiliser l'invitation -> bloqué et l'invitation n'est PAS consommée !
            User std2 = newUser("Std Invite", Role.CLIENT);
            assertThatThrownBy(() -> reservationService.reserverViaInvitation(std2.getId(), inv.getToken(), 1))
                    .isInstanceOf(IllegalStateException.class);
            EventInvitation reloadInv = invitationRepository.findById(inv.getId());
            assertThat(reloadInv.getUsedCount()).isZero();

            // Client VIP via guichet prend 1 place VIP
            Reservation counterVip = reservationService.distribuerAuGuichet(
                    agent.getId(), ev.getId(), vipClient.getId(), null, null, null, 1);
            assertThat(counterVip.getSource()).isEqualTo(ReservationSource.GUICHET);
            assertThat(counterVip.getPriorityLevel()).isEqualTo(PriorityLevel.VIP);
            assertThat(counterVip.getAllocatedVipPlaces()).isEqualTo(1);

            // Client VIP via invitation prend la dernière place VIP et consomme 1 utilisation
            Reservation invVip = reservationService.reserverViaInvitation(vipClient.getId(), inv.getToken(), 1);
            assertThat(invVip.getSource()).isEqualTo(ReservationSource.INVITATION);
            assertThat(invVip.getPriorityLevel()).isEqualTo(PriorityLevel.VIP);
            assertThat(invVip.getAllocatedVipPlaces()).isEqualTo(1);
            assertThat(invitationRepository.findById(inv.getId()).getUsedCount()).isEqualTo(1);
        });
    }

    @Test
    @DisplayName("Concurrence réelle multi-thread : VIP et STANDARD sur ONLINE/GUICHET/INVITATION ne dépassent jamais ni quotas ni capacité")
    void concurrentPriorityQuotaAndCapacityEnforcement() throws Exception {
        final Long[] ids = new Long[6]; // event, vip, pri, std1, std2, agent
        final String[] invToken = new String[1];

        doInTransaction(() -> {
            User admin = newUser("Admin Conc", Role.ADMIN);
            User agent = newUser("Agent Conc", Role.AGENT);
            User vip = newUser("Vip Conc", Role.CLIENT);
            User pri = newUser("Pri Conc", Role.CLIENT);
            User std1 = newUser("Std1 Conc", Role.CLIENT);
            User std2 = newUser("Std2 Conc", Role.CLIENT);

            // Capacité 5 : 2 publiques, 1 PRIORITY, 2 VIP
            Event ev = newPublishedEvent("Concurrent Quotas", 5, LocalDateTime.of(2027, 8, 10, 20, 0));
            enableEventQuotas(ev.getId(), 2, 1, 24, 5);
            priorityService.assignPriority(admin.getId(), vip.getId(), ev.getId(), PriorityLevel.VIP, null, null);
            priorityService.assignPriority(admin.getId(), pri.getId(), ev.getId(), PriorityLevel.PRIORITY, null, null);
            EventInvitation inv = invitationService.createInvitation(admin.getId(), ev.getId(), "Conc Inv", 2, 24);

            ids[0] = ev.getId();
            ids[1] = vip.getId();
            ids[2] = pri.getId();
            ids[3] = std1.getId();
            ids[4] = std2.getId();
            ids[5] = agent.getId();
            invToken[0] = inv.getToken();
        });

        // 4 threads simultanés :
        // T1: std1 ONLINE demande 2 (max public = 2)
        // T2: std2 GUICHET sans compte demande 2 (max public = 2) -> un seul de T1/T2 doit réussir sur public
        // T3: pri ONLINE demande 2 (1 PRI + 1 PUB si public reste, ou max 1 PRI si public épuisé -> ne touche jamais VIP)
        // T4: vip INVITATION demande 2 (quota VIP = 2)
        int threads = 4;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);
        AtomicInteger stdSuccess = new AtomicInteger(0);
        AtomicInteger vipSuccess = new AtomicInteger(0);

        for (int idx = 0; idx < threads; idx++) {
            final int roleIdx = idx;
            executor.submit(() -> {
                EntityManager threadEm = emf.createEntityManager();
                try {
                    ReservationRepository rRepo = new ReservationRepository();
                    EventRepository eRepo = new EventRepository();
                    UserRepository uRepo = new UserRepository();
                    BookingRulesRepository brRepo = new BookingRulesRepository();
                    TicketRepository tRepo = new TicketRepository();
                    InvitationRepository iRepo = new InvitationRepository();
                    PriorityAssignmentRepository pRepo = new PriorityAssignmentRepository();

                    injectEntityManager(rRepo, threadEm);
                    injectEntityManager(eRepo, threadEm);
                    injectEntityManager(uRepo, threadEm);
                    injectEntityManager(brRepo, threadEm);
                    injectEntityManager(tRepo, threadEm);
                    injectEntityManager(iRepo, threadEm);
                    injectEntityManager(pRepo, threadEm);

                    BookingRulesService brSvc = new BookingRulesService(brRepo, eRepo, rRepo);
                    PriorityService pSvc = new PriorityService(pRepo, uRepo, eRepo, rRepo, brSvc, clock);
                    ReservationService rSvc = new ReservationService(
                            rRepo, eRepo, uRepo, brSvc, new TicketService(tRepo), iRepo, pSvc);

                    ready.countDown();
                    start.await();

                    EntityTransaction tx = threadEm.getTransaction();
                    tx.begin();
                    try {
                        if (roleIdx == 0) {
                            rSvc.reserver(ids[3], ids[0], 2);
                            tx.commit();
                            stdSuccess.incrementAndGet();
                        } else if (roleIdx == 1) {
                            rSvc.distribuerAuGuichet(ids[5], ids[0], null, "Walkin Conc", null, null, 2);
                            tx.commit();
                            stdSuccess.incrementAndGet();
                        } else if (roleIdx == 2) {
                            rSvc.reserver(ids[2], ids[0], 2);
                            tx.commit();
                        } else {
                            rSvc.reserverViaInvitation(ids[1], invToken[0], 2);
                            tx.commit();
                            vipSuccess.incrementAndGet();
                        }
                    } catch (Exception ex) {
                        if (tx.isActive()) tx.rollback();
                    }
                } catch (Exception ignored) {
                } finally {
                    threadEm.close();
                    done.countDown();
                }
            });
        }

        ready.await();
        start.countDown();
        done.await();
        executor.shutdown();

        em.clear();
        int totalReserved = reservationRepository.countReservedPlaces(ids[0]);
        var usage = reservationRepository.sumQuotaAllocations(ids[0]);
        assertThat(totalReserved).isLessThanOrEqualTo(5);
        assertThat(vipSuccess.get()).isEqualTo(1);
        assertThat(usage.publicUsed()).isLessThanOrEqualTo(2);
        // Jamais les deux STANDARD de 2 places ensemble sur 2 places publiques
        assertThat(stdSuccess.get()).isLessThanOrEqualTo(1);
    }

    @Test
    @DisplayName("Devrait rouvrir les places protégées si les priorités sont désactivées, respecter cutoff/fermeture et faire un rollback complet si TicketService échoue")
    void disablingPriorityReopensProtectedSeatsAndFailureRollsBackCompletely() {
        final Long[] ids = new Long[3]; // event, vip, std
        doInTransaction(() -> {
            User admin = newUser("Admin Dis", Role.ADMIN);
            User vip = newUser("Vip Dis", Role.CLIENT);
            User std = newUser("Std Dis", Role.CLIENT);
            Event ev = newPublishedEvent("Toggle Quotas", 4, LocalDateTime.of(2027, 7, 15, 20, 0));
            enableEventQuotas(ev.getId(), 2, 0, 24, 4); // 2 publiques, 2 VIP
            priorityService.assignPriority(admin.getId(), vip.getId(), ev.getId(), PriorityLevel.VIP, null, null);

            // VIP prend 1 VIP, STANDARD prend 2 publiques -> reste 1 VIP protégée
            reservationService.reserver(vip.getId(), ev.getId(), 1);
            reservationService.reserver(std.getId(), ev.getId(), 2);
            assertThatThrownBy(() -> reservationService.reserver(std.getId(), ev.getId(), 1))
                    .isInstanceOf(IllegalStateException.class);

            // Désactiver les priorités rouvre immédiatement la dernière place au public sans annuler la résa VIP
            rulesService.saveEventRules(ev.getId(), new RuleUpdate(
                    true, 4, 0, true, 0, true, 4, true, 48, 5, false, 0, 0, 24));
            Reservation stdLast = reservationService.reserver(std.getId(), ev.getId(), 1);
            assertThat(stdLast.getPriorityLevel()).isEqualTo(PriorityLevel.STANDARD);
            assertThat(reservationRepository.countReservedPlaces(ev.getId())).isEqualTo(4);

            // Désactivation des réservations bloque même VIP
            Event evClosed = newPublishedEvent("Closed VIP", 4, LocalDateTime.of(2027, 7, 16, 20, 0));
            priorityService.assignPriority(admin.getId(), vip.getId(), evClosed.getId(), PriorityLevel.VIP, null, null);
            rulesService.saveEventRules(evClosed.getId(), new RuleUpdate(
                    false, 4, 0, true, 0, true, 4, true, 48, 5, true, 2, 0, 24));
            assertThatThrownBy(() -> reservationService.reserver(vip.getId(), evClosed.getId(), 1))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("désactivées");

            ids[0] = evClosed.getId();
            ids[1] = vip.getId();
            ids[2] = std.getId();
        });

        // Rollback complet si la création des tickets échoue : réservation, quota et invitation intacts
        final Long[] evRollback = new Long[2];
        final String[] invTok = new String[1];
        doInTransaction(() -> {
            User admin = newUser("Admin RB", Role.ADMIN);
            Event ev = newPublishedEvent("Rollback VIP", 4, LocalDateTime.of(2027, 9, 1, 20, 0));
            enableEventQuotas(ev.getId(), 2, 0, 24, 4);
            priorityService.assignPriority(admin.getId(), ids[1], ev.getId(), PriorityLevel.VIP, null, null);
            EventInvitation inv = invitationService.createInvitation(admin.getId(), ev.getId(), "RB Inv", 2, 24);
            evRollback[0] = ev.getId();
            evRollback[1] = inv.getId();
            invTok[0] = inv.getToken();
        });

        TicketService failingTickets = new TicketService(ticketRepository) {
            @Override
            public Ticket issueTicket(Reservation reservation) {
                throw new IllegalStateException("Panne simulée TicketService");
            }
        };
        ReservationService failingBookingService = new ReservationService(
                reservationRepository, eventRepository, userRepository,
                rulesService, failingTickets, invitationRepository, priorityService);

        EntityTransaction rbTx = em.getTransaction();
        rbTx.begin();
        try {
            failingBookingService.reserverViaInvitation(ids[1], invTok[0], 2);
            fail("Une exception aurait dû être levée.");
        } catch (IllegalStateException expected) {
            assertThat(expected.getMessage()).contains("Panne simulée");
            if (rbTx.isActive()) rbTx.rollback();
        }
        em.clear();

        assertThat(reservationRepository.countAllReservationsForEvent(evRollback[0])).isZero();
        assertThat(invitationRepository.findById(evRollback[1]).getUsedCount()).isZero();
    }
}
