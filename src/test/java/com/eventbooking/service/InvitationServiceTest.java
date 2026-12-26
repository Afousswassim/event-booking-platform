package com.eventbooking.service;

import com.eventbooking.BaseJpaTest;
import com.eventbooking.model.Category;
import com.eventbooking.model.Event;
import com.eventbooking.model.EventInvitation;
import com.eventbooking.model.EventStatus;
import com.eventbooking.model.InvitationStatus;
import com.eventbooking.model.Reservation;
import com.eventbooking.model.ReservationSource;
import com.eventbooking.model.ReservationStatus;
import com.eventbooking.model.Role;
import com.eventbooking.model.Ticket;
import com.eventbooking.model.TicketStatus;
import com.eventbooking.model.User;
import com.eventbooking.repository.BookingRulesRepository;
import com.eventbooking.repository.CategoryRepository;
import com.eventbooking.repository.EventRepository;
import com.eventbooking.repository.InvitationRepository;
import com.eventbooking.repository.ReservationRepository;
import com.eventbooking.repository.TicketRepository;
import com.eventbooking.repository.UserRepository;
import com.eventbooking.service.BookingRulesService.RuleUpdate;
import com.eventbooking.service.InvitationService.PublicInvitationCheck;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityTransaction;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class InvitationServiceTest extends BaseJpaTest {

    private BookingRulesRepository rulesRepository;
    private EventRepository eventRepository;
    private CategoryRepository categoryRepository;
    private InvitationRepository invitationRepository;
    private ReservationRepository reservationRepository;
    private TicketRepository ticketRepository;
    private UserRepository userRepository;

    private BookingRulesService rulesService;
    private InvitationService invitationService;
    private TicketService ticketService;
    private ReservationService reservationService;
    private EventService eventService;

    @BeforeEach
    void setup() {
        rulesRepository = new BookingRulesRepository();
        eventRepository = new EventRepository();
        categoryRepository = new CategoryRepository();
        invitationRepository = new InvitationRepository();
        reservationRepository = new ReservationRepository();
        ticketRepository = new TicketRepository();
        userRepository = new UserRepository();

        injectEntityManager(rulesRepository, em);
        injectEntityManager(eventRepository, em);
        injectEntityManager(categoryRepository, em);
        injectEntityManager(invitationRepository, em);
        injectEntityManager(reservationRepository, em);
        injectEntityManager(ticketRepository, em);
        injectEntityManager(userRepository, em);

        rulesService = new BookingRulesService(rulesRepository, eventRepository);
        invitationService = new InvitationService(
                invitationRepository, eventRepository, reservationRepository, userRepository, rulesService);
        ticketService = new TicketService(ticketRepository);
        reservationService = new ReservationService(
                reservationRepository, eventRepository, userRepository, rulesService, ticketService, invitationRepository);
        eventService = new EventService(eventRepository, categoryRepository, reservationRepository);
    }

    @Test
    @DisplayName("Devrait créer des invitations avec jetons cryptographiques et appliquer les plafonds de création")
    void invitationCreationTokenSecurityAndRuleLimits() {
        doInTransaction(() -> {
            User admin = new User("Admin Inv", "admin-inv-" + UUID.randomUUID() + "@evently.ma", "hash", Role.ADMIN);
            User client = new User("Client Inv", "client-inv-" + UUID.randomUUID() + "@evently.ma", "hash", Role.CLIENT);
            userRepository.save(admin);
            userRepository.save(client);

            Category cat = categoryRepository.save(new Category("InvCat-" + UUID.randomUUID().toString().substring(0, 6), null));
            Event published = new Event("Gala Partenaires", "Soirée privée",
                    LocalDateTime.now().plusDays(10), "Casablanca", 50, new BigDecimal("250.00"), cat);
            published.setStatut(EventStatus.PUBLIE);
            eventRepository.save(published);

            // Invitations désactivées par défaut -> création refusée
            rulesService.updateGlobalRules(new RuleUpdate(true, 8, 0, true, 0, false, 8, false, 48, 3));
            assertThatThrownBy(() -> invitationService.createInvitation(admin.getId(), published.getId(), "VIP", 1, 24))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("désactivées");

            // Activation avec max 3 utilisations et 48h de validité
            rulesService.updateGlobalRules(new RuleUpdate(true, 8, 0, true, 0, false, 8, true, 48, 3));

            // Refus si non-admin
            assertThatThrownBy(() -> invitationService.createInvitation(client.getId(), published.getId(), "VIP", 1, 24))
                    .isInstanceOf(IllegalStateException.class);

            // Refus si dépassement des règles
            assertThatThrownBy(() -> invitationService.createInvitation(admin.getId(), published.getId(), "VIP", 4, 24))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("compris entre 1 et 3");
            assertThatThrownBy(() -> invitationService.createInvitation(admin.getId(), published.getId(), "VIP", 2, 72))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("48 heure(s)");

            EventInvitation inv1 = invitationService.createInvitation(admin.getId(), published.getId(), "Partenaires A", 3, 48);
            EventInvitation inv2 = invitationService.createInvitation(admin.getId(), published.getId(), "Partenaires B", 2, 24);

            assertThat(inv1.getToken()).matches("[A-Za-z0-9_-]{43}");
            assertThat(inv2.getToken()).matches("[A-Za-z0-9_-]{43}");
            assertThat(inv1.getToken()).isNotEqualTo(inv2.getToken());
            assertThat(inv1.getComputedStatus(LocalDateTime.now())).isEqualTo(InvitationStatus.ACTIVE);
            assertThat(inv1.getRemainingUses()).isEqualTo(3);

            // Modification ultérieure des plafonds ne réécrit pas inv1
            rulesService.updateGlobalRules(new RuleUpdate(true, 8, 0, true, 0, false, 8, true, 12, 1));
            EventInvitation reloaded = invitationRepository.findById(inv1.getId());
            assertThat(reloaded.getMaxUses()).isEqualTo(3);
        });
    }

    @Test
    @DisplayName("Devrait exécuter le parcours complet d'utilisation, de suivi client et de validation agent sans double utilisation")
    void fullInvitationBookingFlowClientWalletAndValidation() {
        doInTransaction(() -> {
            User admin = new User("Admin Flow", "admin-flow-" + UUID.randomUUID() + "@evently.ma", "hash", Role.ADMIN);
            User c1 = new User("Client 1", "c1-" + UUID.randomUUID() + "@evently.ma", "hash", Role.CLIENT);
            User c2 = new User("Client 2", "c2-" + UUID.randomUUID() + "@evently.ma", "hash", Role.CLIENT);
            User c3 = new User("Client 3", "c3-" + UUID.randomUUID() + "@evently.ma", "hash", Role.CLIENT);
            userRepository.save(admin);
            userRepository.save(c1);
            userRepository.save(c2);
            userRepository.save(c3);

            Category cat = categoryRepository.save(new Category("Flow-" + UUID.randomUUID().toString().substring(0, 6), null));
            Event event = new Event("Festival VIP", "Concert",
                    LocalDateTime.now().plusDays(12), "Rabat", 20, new BigDecimal("180.00"), cat);
            event.setStatut(EventStatus.PUBLIE);
            eventRepository.save(event);

            rulesService.updateGlobalRules(new RuleUpdate(true, 4, 0, true, 0, false, 8, true, 72, 2));
            EventInvitation inv = invitationService.createInvitation(admin.getId(), event.getId(), "Invités d'honneur", 2, 48);

            // Simple ouverture du lien ne consomme pas d'utilisation
            PublicInvitationCheck publicCheck = invitationService.evaluateForPublicView(inv.getToken(), null, null);
            assertThat(publicCheck.bookable()).isTrue();
            assertThat(publicCheck.usedCount()).isEqualTo(0);
            assertThat(invitationRepository.findById(inv.getId()).getUsedCount()).isEqualTo(0);

            // Client 1 réserve 2 tickets
            Reservation res1 = reservationService.reserverViaInvitation(c1.getId(), inv.getToken(), 2);
            assertThat(res1.getSource()).isEqualTo(ReservationSource.INVITATION);
            assertThat(res1.getInvitation().getId()).isEqualTo(inv.getId());
            assertThat(res1.getTickets()).hasSize(2);
            assertThat(eventService.getAvailablePlaces(event.getId())).isEqualTo(18);
            assertThat(invitationRepository.findById(inv.getId()).getUsedCount()).isEqualTo(1);
            assertThat(invitationRepository.findById(inv.getId()).getRemainingUses()).isEqualTo(1);

            // Visibilité espace client et validation agent
            assertThat(reservationService.getReservationsByUser(c1.getId()))
                    .extracting(Reservation::getId).contains(res1.getId());
            assertThat(ticketService.getTicketsByUser(c1.getId())).hasSize(2);
            Ticket firstTicket = res1.getTickets().get(0);
            Ticket validated = ticketService.validerTicket(firstTicket.getCodeUnique());
            assertThat(validated.getStatut()).isEqualTo(TicketStatus.UTILISE);
            assertThatThrownBy(() -> ticketService.validerTicket(firstTicket.getCodeUnique()))
                    .isInstanceOf(IllegalStateException.class);

            // Deuxième utilisation par le même client c1 refusée
            assertThatThrownBy(() -> reservationService.reserverViaInvitation(c1.getId(), inv.getToken(), 1))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("déjà utilisé");

            // Client 2 consomme la 2e utilisation -> statut devient EPUISEE
            Reservation res2 = reservationService.reserverViaInvitation(c2.getId(), inv.getToken(), 1);
            assertThat(res2.getStatut()).isEqualTo(ReservationStatus.CONFIRMEE);
            EventInvitation exhausted = invitationRepository.findById(inv.getId());
            assertThat(exhausted.getUsedCount()).isEqualTo(2);
            assertThat(exhausted.getComputedStatus(LocalDateTime.now())).isEqualTo(InvitationStatus.EPUISEE);

            // Client 3 refusé car épuisée
            assertThatThrownBy(() -> reservationService.reserverViaInvitation(c3.getId(), inv.getToken(), 1))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("nombre maximal d'utilisations");

            // Annuler res2 ne réactive ni l'invitation ni ne réautorise c2
            reservationService.annulerReservationPourClient(res2.getId(), c2.getId());
            assertThat(invitationRepository.findById(inv.getId()).getUsedCount()).isEqualTo(2);
            assertThatThrownBy(() -> reservationService.reserverViaInvitation(c2.getId(), inv.getToken(), 1))
                    .isInstanceOf(IllegalStateException.class);
        });
    }

    @Test
    @DisplayName("Devrait refuser jeton invalide, expiré, révoqué, règles désactivées, capacité/délai et rôles non-CLIENT sans consommer")
    void invalidExpiredRevokedRulesAndRoleRestrictions() {
        doInTransaction(() -> {
            User admin = new User("Admin Restr", "admin-r-" + UUID.randomUUID() + "@evently.ma", "hash", Role.ADMIN);
            User agent = new User("Agent Restr", "agent-r-" + UUID.randomUUID() + "@evently.ma", "hash", Role.AGENT);
            User client = new User("Client Restr", "client-r-" + UUID.randomUUID() + "@evently.ma", "hash", Role.CLIENT);
            User client2 = new User("Client2 Restr", "client2-r-" + UUID.randomUUID() + "@evently.ma", "hash", Role.CLIENT);
            userRepository.save(admin);
            userRepository.save(agent);
            userRepository.save(client);
            userRepository.save(client2);

            Category cat = categoryRepository.save(new Category("Restr-" + UUID.randomUUID().toString().substring(0, 6), null));
            Event event = new Event("Conférence VIP", "Tech",
                    LocalDateTime.now().plusHours(10), "Tanger", 3, new BigDecimal("100.00"), cat);
            event.setStatut(EventStatus.PUBLIE);
            eventRepository.save(event);

            rulesService.updateGlobalRules(new RuleUpdate(true, 2, 0, true, 0, false, 8, true, 48, 5));

            // Jeton invalide
            assertThatThrownBy(() -> reservationService.reserverViaInvitation(client.getId(), "jeton-inconnu-invalide-1234", 1))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("invalide");

            // Invitation active réservée par client, puis révoquée -> réservation existante préservée, client2 bloqué
            EventInvitation revocable = invitationService.createInvitation(admin.getId(), event.getId(), "Revocable", 5, 24);
            Reservation kept = reservationService.reserverViaInvitation(client.getId(), revocable.getToken(), 1);
            invitationService.revokeInvitation(revocable.getId());
            assertThat(reservationRepository.findById(kept.getId()).getStatut()).isEqualTo(ReservationStatus.CONFIRMEE);
            assertThat(revocable.getComputedStatus(LocalDateTime.now())).isEqualTo(InvitationStatus.REVOQUEE);
            assertThatThrownBy(() -> reservationService.reserverViaInvitation(client2.getId(), revocable.getToken(), 1))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("révoqué");

            // Invitation expirée
            EventInvitation expired = invitationService.createInvitation(admin.getId(), event.getId(), "Expirée", 5, 24);
            expired.setExpiresAt(LocalDateTime.now().minusMinutes(5));
            invitationRepository.update(expired);
            assertThat(expired.getComputedStatus(LocalDateTime.now())).isEqualTo(InvitationStatus.EXPIREE);
            assertThatThrownBy(() -> reservationService.reserverViaInvitation(client2.getId(), expired.getToken(), 1))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("expiré");

            // Invitation active pour tests de règles et rôle
            EventInvitation active = invitationService.createInvitation(admin.getId(), event.getId(), "Active", 5, 24);

            // Rôles ADMIN & AGENT bloqués
            assertThatThrownBy(() -> reservationService.reserverViaInvitation(admin.getId(), active.getToken(), 1))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("compte client");
            assertThatThrownBy(() -> reservationService.reserverViaInvitation(agent.getId(), active.getToken(), 1))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("compte client");

            // Désactivation des invitations bloque immédiatement
            rulesService.saveEventRules(event.getId(), new RuleUpdate(true, 2, 0, true, 0, false, 8, false, 48, 5));
            assertThatThrownBy(() -> reservationService.reserverViaInvitation(client2.getId(), active.getToken(), 1))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("désactivées");

            // Désactivation générale des réservations bloque aussi
            rulesService.saveEventRules(event.getId(), new RuleUpdate(false, 2, 0, true, 0, false, 8, true, 48, 5));
            assertThatThrownBy(() -> reservationService.reserverViaInvitation(client2.getId(), active.getToken(), 1))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("désactivées");

            // Délai limite dépassé (24h alors que l'événement est dans 10h)
            rulesService.saveEventRules(event.getId(), new RuleUpdate(true, 2, 24, true, 0, false, 8, true, 48, 5));
            assertThatThrownBy(() -> reservationService.reserverViaInvitation(client2.getId(), active.getToken(), 1))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("délai limite de réservation");

            // Dépassement du max tickets (max 2, demande 3) et capacité (reste 2 places, max 5, demande 3)
            rulesService.saveEventRules(event.getId(), new RuleUpdate(true, 2, 0, true, 0, false, 8, true, 48, 5));
            assertThatThrownBy(() -> reservationService.reserverViaInvitation(client2.getId(), active.getToken(), 3))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("Capacité insuffisante");

            // Annulation de l'événement bloque toute nouvelle utilisation
            eventService.cancelEvent(event.getId());
            assertThatThrownBy(() -> reservationService.reserverViaInvitation(client2.getId(), active.getToken(), 1))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("pas ouvert aux réservations");

            // Aucune consommation n'a eu lieu sur `active` malgré tous les échecs
            assertThat(invitationRepository.findById(active.getId()).getUsedCount()).isEqualTo(0);
        });
    }

    @Test
    @DisplayName("Devrait annuler réservation, tickets et compteur d'utilisation si la génération des billets échoue")
    void rollbackOnTicketCreationFailure() {
        Long adminId;
        Long clientId;
        String token;

        em.getTransaction().begin();
        User admin = new User("Admin RB", "admin-rb-" + UUID.randomUUID() + "@evently.ma", "hash", Role.ADMIN);
        User client = new User("Client RB", "client-rb-" + UUID.randomUUID() + "@evently.ma", "hash", Role.CLIENT);
        userRepository.save(admin);
        userRepository.save(client);
        Category cat = categoryRepository.save(new Category("RBInv-" + UUID.randomUUID().toString().substring(0, 6), null));
        Event event = new Event("RB Event", "Desc", LocalDateTime.now().plusDays(6), "Agadir", 10, BigDecimal.TEN, cat);
        event.setStatut(EventStatus.PUBLIE);
        eventRepository.save(event);
        rulesService.updateGlobalRules(new RuleUpdate(true, 8, 0, true, 0, false, 8, true, 48, 3));
        EventInvitation inv = invitationService.createInvitation(admin.getId(), event.getId(), "Rollback", 3, 24);
        adminId = admin.getId();
        clientId = client.getId();
        token = inv.getToken();
        em.getTransaction().commit();

        TicketService failingTicketService = mock(TicketService.class);
        when(failingTicketService.issueTicket(any())).thenThrow(new IllegalStateException("Erreur simulée"));
        ReservationService failingService = new ReservationService(
                reservationRepository, eventRepository, userRepository, rulesService, failingTicketService, invitationRepository);

        em.getTransaction().begin();
        assertThatThrownBy(() -> failingService.reserverViaInvitation(clientId, token, 2))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Erreur simulée");
        if (em.getTransaction().isActive()) {
            em.getTransaction().rollback();
        }

        em.clear();
        EventInvitation checkInv = invitationRepository.findByToken(token);
        assertThat(checkInv.getUsedCount()).isEqualTo(0);
        assertThat(reservationRepository.findByInvitationWithDetails(checkInv.getId())).isEmpty();
        assertThat(adminId).isNotNull();
    }

    @Test
    @DisplayName("Test de concurrence réel : dernière utilisation, même client en parallèle et 3 canaux sur capacité limitée")
    void concurrentInvitationLastUseDuplicateClientAndCrossChannelCapacity() throws Exception {
        // 1. Setup :
        // - Inv A : maxUses = 1, Event capacity = 10 -> 2 clients en parallèle -> 1 seul succès
        // - Inv B : maxUses = 5, Event capacity = 10 -> 1 même client en parallèle (2 threads) -> 1 seul succès
        // - Inv C + ONLINE + GUICHET sur Event limité à 2 places -> 3 threads (1 place chacun) -> max 2 succès, 0 surréservation
        EntityTransaction initTx = em.getTransaction();
        initTx.begin();
        User admin = new User("Admin Conc", "admin-c-" + UUID.randomUUID() + "@evently.ma", "hash", Role.ADMIN);
        User agent = new User("Agent Conc", "agent-c-" + UUID.randomUUID() + "@evently.ma", "hash", Role.AGENT);
        User c1 = new User("C1", "c1c-" + UUID.randomUUID() + "@evently.ma", "hash", Role.CLIENT);
        User c2 = new User("C2", "c2c-" + UUID.randomUUID() + "@evently.ma", "hash", Role.CLIENT);
        User c3 = new User("C3", "c3c-" + UUID.randomUUID() + "@evently.ma", "hash", Role.CLIENT);
        userRepository.save(admin);
        userRepository.save(agent);
        userRepository.save(c1);
        userRepository.save(c2);
        userRepository.save(c3);

        Category cat = categoryRepository.save(new Category("ConcInv-" + UUID.randomUUID().toString().substring(0, 6), null));
        Event room10 = new Event("Event 10", "Desc", LocalDateTime.now().plusDays(10), "Casa", 10, BigDecimal.TEN, cat);
        room10.setStatut(EventStatus.PUBLIE);
        eventRepository.save(room10);

        Event room2 = new Event("Event 2", "Desc", LocalDateTime.now().plusDays(11), "Rabat", 2, BigDecimal.TEN, cat);
        room2.setStatut(EventStatus.PUBLIE);
        eventRepository.save(room2);

        rulesService.updateGlobalRules(new RuleUpdate(true, 4, 0, true, 0, true, 4, true, 48, 5));

        EventInvitation invLastUse = invitationService.createInvitation(admin.getId(), room10.getId(), "Last Use", 1, 24);
        EventInvitation invSameClient = invitationService.createInvitation(admin.getId(), room10.getId(), "Same Client", 5, 24);
        EventInvitation invCrossChannel = invitationService.createInvitation(admin.getId(), room2.getId(), "Cross Channel", 5, 24);
        initTx.commit();

        // Scenario A: 2 distinct clients racing for the 1 remaining use on invLastUse
        int[] resLastUse = runConcurrent(2, i -> threadService -> {
            long uid = (i == 0 ? c1.getId() : c2.getId());
            threadService.reserverViaInvitation(uid, invLastUse.getToken(), 1);
        });
        assertThat(resLastUse[0]).isEqualTo(1);
        assertThat(resLastUse[1]).isEqualTo(1);

        // Scenario B: Same client c3 racing 2 threads on invSameClient (maxUses = 5)
        int[] resSameClient = runConcurrent(2, i -> threadService ->
                threadService.reserverViaInvitation(c3.getId(), invSameClient.getToken(), 1));
        assertThat(resSameClient[0]).isEqualTo(1);
        assertThat(resSameClient[1]).isEqualTo(1);

        // Scenario C: 3 simultaneous channels (ONLINE, GUICHET, INVITATION) on Event room2 (capacity 2)
        int[] resCross = runConcurrent(3, i -> threadService -> {
            switch (i) {
                case 0 -> threadService.reserver(c1.getId(), room2.getId(), 1);
                case 1 -> threadService.distribuerAuGuichet(agent.getId(), room2.getId(), null, "WalkIn", null, null, 1);
                default -> threadService.reserverViaInvitation(c2.getId(), invCrossChannel.getToken(), 1);
            }
        });
        assertThat(resCross[0]).isEqualTo(2);
        assertThat(resCross[1]).isEqualTo(1);

        EntityManager verifyEm = emf.createEntityManager();
        try {
            InvitationRepository verifyInvRepo = new InvitationRepository();
            ReservationRepository verifyResRepo = new ReservationRepository();
            injectEntityManager(verifyInvRepo, verifyEm);
            injectEntityManager(verifyResRepo, verifyEm);

            assertThat(verifyInvRepo.findById(invLastUse.getId()).getUsedCount()).isEqualTo(1);
            assertThat(verifyInvRepo.findById(invSameClient.getId()).getUsedCount()).isEqualTo(1);
            assertThat(verifyResRepo.countReservedPlaces(room2.getId())).isEqualTo(2);
        } finally {
            verifyEm.close();
        }
    }

    @FunctionalInterface
    private interface BookingTask {
        void run(ReservationService service) throws Exception;
    }

    @FunctionalInterface
    private interface IndexedTaskFactory {
        BookingTask forIndex(int index);
    }

    private int[] runConcurrent(int threads, IndexedTaskFactory factory) throws InterruptedException {
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);
        AtomicInteger success = new AtomicInteger(0);
        AtomicInteger failure = new AtomicInteger(0);

        for (int i = 0; i < threads; i++) {
            final BookingTask task = factory.forIndex(i);
            executor.submit(() -> {
                EntityManager threadEm = emf.createEntityManager();
                try {
                    ReservationRepository resR = new ReservationRepository();
                    EventRepository evR = new EventRepository();
                    UserRepository uR = new UserRepository();
                    BookingRulesRepository brR = new BookingRulesRepository();
                    TicketRepository tR = new TicketRepository();
                    InvitationRepository iR = new InvitationRepository();

                    injectEntityManager(resR, threadEm);
                    injectEntityManager(evR, threadEm);
                    injectEntityManager(uR, threadEm);
                    injectEntityManager(brR, threadEm);
                    injectEntityManager(tR, threadEm);
                    injectEntityManager(iR, threadEm);

                    ReservationService threadService = new ReservationService(
                            resR, evR, uR,
                            new BookingRulesService(brR, evR),
                            new TicketService(tR),
                            iR);

                    ready.countDown();
                    start.await();

                    EntityTransaction tx = threadEm.getTransaction();
                    tx.begin();
                    try {
                        task.run(threadService);
                        tx.commit();
                        success.incrementAndGet();
                    } catch (Exception e) {
                        if (tx.isActive()) {
                            tx.rollback();
                        }
                        failure.incrementAndGet();
                    }
                } catch (Exception outer) {
                    failure.incrementAndGet();
                } finally {
                    if (threadEm.isOpen()) {
                        threadEm.close();
                    }
                    done.countDown();
                }
            });
        }

        assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
        start.countDown();
        assertThat(done.await(15, TimeUnit.SECONDS)).isTrue();
        executor.shutdown();
        return new int[]{success.get(), failure.get()};
    }

    @Test
    @DisplayName("Nouvel événement : invitations activées automatiquement même si global=false, sans réactiver les anciens événements")
    void newEventsAutoEnableInvitationsWithoutReactivatingExistingDisabledEvents() {
        doInTransaction(() -> {
            User admin = new User("Admin AutoInv", "admin-autoinv-" + UUID.randomUUID() + "@evently.ma", "hash", Role.ADMIN);
            userRepository.save(admin);
            Category cat = categoryRepository.save(new Category("AutoInv-" + UUID.randomUUID().toString().substring(0, 6), null));
            EventService evtService = new EventService(eventRepository, categoryRepository, reservationRepository, rulesService);

            // 1) Sans ligne globale -> défaut invitations activées
            em.createQuery("DELETE FROM BookingRules").executeUpdate();
            assertThat(rulesService.getGlobalRules().invitationsEnabled()).isTrue();

            Event freshEvent = new Event("Conférence Auto", "Desc", LocalDateTime.now().plusDays(15), "Rabat", 40, new BigDecimal("100.00"), cat);
            freshEvent.setStatut(EventStatus.PUBLIE);
            Event createdFresh = evtService.createEvent(freshEvent, cat.getId());
            assertThat(rulesService.getEffectiveRules(createdFresh.getId()).invitationsEnabled()).isTrue();
            assertThat(invitationService.createInvitation(admin.getId(), createdFresh.getId(), "Lien immédiat", 1, 24).getToken()).isNotBlank();

            // 2) Ancienne base avec global invitationsEnabled = false + ancien événement existant désactivé
            rulesService.updateGlobalRules(new RuleUpdate(true, 8, 0, true, 0, false, 8, false, 48, 3));
            Event legacyEvent = new Event("Ancien Event", "Desc", LocalDateTime.now().plusDays(20), "Casa", 30, new BigDecimal("80.00"), cat);
            legacyEvent.setStatut(EventStatus.PUBLIE);
            eventRepository.save(legacyEvent);
            rulesService.saveEventRules(legacyEvent.getId(), new RuleUpdate(true, 8, 0, true, 0, false, 8, false, 48, 3));

            // Nouvel événement créé ensuite -> invitations automatiquement actives !
            Event newEvent = new Event("Nouvel Event", "Desc", LocalDateTime.now().plusDays(25), "Tanger", 50, new BigDecimal("120.00"), cat);
            newEvent.setStatut(EventStatus.PUBLIE);
            Event createdNew = evtService.createEvent(newEvent, cat.getId());
            assertThat(rulesService.getEffectiveRules(createdNew.getId()).invitationsEnabled()).isTrue();
            assertThat(invitationService.createInvitation(admin.getId(), createdNew.getId(), "Accès VIP", 2, 24).getToken()).isNotBlank();

            // Ancien événement volontairement désactivé -> reste désactivé !
            assertThat(rulesService.getEffectiveRules(legacyEvent.getId()).invitationsEnabled()).isFalse();
            assertThatThrownBy(() -> invitationService.createInvitation(admin.getId(), legacyEvent.getId(), "Refusé", 1, 24))
                    .isInstanceOf(IllegalStateException.class);

            // Désactivation volontaire du nouvel événement -> respectée immédiatement
            rulesService.saveEventRules(createdNew.getId(), new RuleUpdate(true, 8, 0, true, 0, false, 8, false, 48, 3));
            assertThat(rulesService.getEffectiveRules(createdNew.getId()).invitationsEnabled()).isFalse();
            assertThatThrownBy(() -> invitationService.createInvitation(admin.getId(), createdNew.getId(), "Désactivé", 1, 24))
                    .isInstanceOf(IllegalStateException.class);
        });
    }
}
