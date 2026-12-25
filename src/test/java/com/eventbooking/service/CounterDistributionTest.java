package com.eventbooking.service;

import com.eventbooking.BaseJpaTest;
import com.eventbooking.model.Category;
import com.eventbooking.model.Event;
import com.eventbooking.model.EventStatus;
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
import com.eventbooking.repository.ReservationRepository;
import com.eventbooking.repository.TicketRepository;
import com.eventbooking.repository.UserRepository;
import com.eventbooking.service.BookingRulesService.RuleUpdate;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityTransaction;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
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

class CounterDistributionTest extends BaseJpaTest {

    private BookingRulesRepository rulesRepository;
    private EventRepository eventRepository;
    private CategoryRepository categoryRepository;
    private ReservationRepository reservationRepository;
    private TicketRepository ticketRepository;
    private UserRepository userRepository;

    private BookingRulesService rulesService;
    private TicketService ticketService;
    private ReservationService reservationService;
    private EventService eventService;

    @BeforeEach
    void setup() {
        rulesRepository = new BookingRulesRepository();
        eventRepository = new EventRepository();
        categoryRepository = new CategoryRepository();
        reservationRepository = new ReservationRepository();
        ticketRepository = new TicketRepository();
        userRepository = new UserRepository();

        injectEntityManager(rulesRepository, em);
        injectEntityManager(eventRepository, em);
        injectEntityManager(categoryRepository, em);
        injectEntityManager(reservationRepository, em);
        injectEntityManager(ticketRepository, em);
        injectEntityManager(userRepository, em);

        rulesService = new BookingRulesService(rulesRepository, eventRepository);
        ticketService = new TicketService(ticketRepository);
        reservationService = new ReservationService(
                reservationRepository, eventRepository, userRepository, rulesService, ticketService);
        eventService = new EventService(eventRepository, categoryRepository, reservationRepository);
    }

    @Test
    @DisplayName("Devrait distribuer des tickets au guichet pour un client existant et pour un bénéficiaire sans compte")
    void counterDistributionRegisteredClientAndWalkInBeneficiary() {
        doInTransaction(() -> {
            User agent1 = new User("Agent One", "agent1-" + UUID.randomUUID() + "@evently.ma", "hash", Role.AGENT);
            User agent2 = new User("Agent Two", "agent2-" + UUID.randomUUID() + "@evently.ma", "hash", Role.AGENT);
            User client = new User("Sara Client", "sara-" + UUID.randomUUID() + "@evently.ma", "hash", Role.CLIENT);
            userRepository.save(agent1);
            userRepository.save(agent2);
            userRepository.save(client);
            long usersBeforeWalkIn = userRepository.countByRole(Role.CLIENT);

            Category cat = categoryRepository.save(new Category("Guichet-" + UUID.randomUUID().toString().substring(0, 6), null));
            Event event = new Event("Festival Guichet", "Desc",
                    LocalDateTime.now().plusDays(10), "Casablanca", 20, new BigDecimal("150.00"), cat);
            event.setStatut(EventStatus.PUBLIE);
            eventRepository.save(event);

            rulesService.updateGlobalRules(new RuleUpdate(true, 4, 0, true, 0, true, 5));

            // 1. Distribution pour client existant (2 tickets)
            Reservation clientDist = reservationService.distribuerAuGuichet(
                    agent1.getId(), event.getId(), client.getId(), null, null, null, 2);
            assertThat(clientDist.getSource()).isEqualTo(ReservationSource.GUICHET);
            assertThat(clientDist.getAgent().getId()).isEqualTo(agent1.getId());
            assertThat(clientDist.getUser().getId()).isEqualTo(client.getId());
            assertThat(clientDist.getTickets()).hasSize(2);
            assertThat(clientDist.getTickets().stream().map(Ticket::getCodeUnique).distinct().count()).isEqualTo(2);

            // Les tickets apparaissent bien dans l'espace client
            assertThat(reservationService.getReservationsByUser(client.getId()))
                    .extracting(Reservation::getId).contains(clientDist.getId());
            assertThat(ticketService.getTicketsByUser(client.getId())).hasSize(2);

            // 2. Distribution pour bénéficiaire sans compte (1 ticket)
            Reservation walkInDist = reservationService.distribuerAuGuichet(
                    agent1.getId(), event.getId(), null, "Nadia Walkin", "nadia@walkin.ma", "+212611223344", 1);
            assertThat(walkInDist.getSource()).isEqualTo(ReservationSource.GUICHET);
            assertThat(walkInDist.getUser()).isNull();
            assertThat(walkInDist.getAgent().getId()).isEqualTo(agent1.getId());
            assertThat(walkInDist.getDisplayBeneficiaryName()).isEqualTo("Nadia Walkin");
            assertThat(walkInDist.getBeneficiaryPhone()).isEqualTo("+212611223344");
            assertThat(walkInDist.getTickets()).hasSize(1);

            // Aucun faux compte client créé
            assertThat(userRepository.countByRole(Role.CLIENT)).isEqualTo(usersBeforeWalkIn);

            // Capacité commune mise à jour (20 - 3 = 17)
            assertThat(eventService.getAvailablePlaces(event.getId())).isEqualTo(17);

            // Traçabilité isolée par agent
            assertThat(reservationService.getDistributionsByAgent(agent1.getId())).hasSize(2);
            assertThat(reservationService.getDistributionForAgent(walkInDist.getId(), agent1.getId())).isNotNull();
            assertThat(reservationService.getDistributionForAgent(walkInDist.getId(), agent2.getId())).isNull();
            Ticket walkInTicket = walkInDist.getTickets().get(0);
            assertThat(ticketService.getTicketForAgent(walkInTicket.getId(), agent1.getId())).isNotNull();
            assertThat(ticketService.getTicketForAgent(walkInTicket.getId(), agent2.getId())).isNull();

            // Validation d'un ticket distribué au guichet puis refus de seconde validation
            Ticket validated = ticketService.validerTicket(walkInTicket.getCodeUnique());
            assertThat(validated.getStatut()).isEqualTo(TicketStatus.UTILISE);
            assertThatThrownBy(() -> ticketService.validerTicket(walkInTicket.getCodeUnique()))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("déjà été utilisé");
        });
    }

    @Test
    @DisplayName("Devrait appliquer les règles du guichet, les statuts d'événement et la capacité disponible")
    void counterRulesAndRestrictionsEnforced() {
        doInTransaction(() -> {
            User agent = new User("Agent Rules", "agent-r-" + UUID.randomUUID() + "@evently.ma", "hash", Role.AGENT);
            userRepository.save(agent);
            Category cat = categoryRepository.save(new Category("RulesC-" + UUID.randomUUID().toString().substring(0, 6), null));

            Event event = new Event("Concert Limite", "Desc",
                    LocalDateTime.now().plusHours(12), "Rabat", 4, new BigDecimal("90.00"), cat);
            event.setStatut(EventStatus.PUBLIE);
            eventRepository.save(event);

            // Guichet désactivé -> refus même si réservations générales activées
            rulesService.updateGlobalRules(new RuleUpdate(true, 8, 0, true, 0, false, 4));
            assertThatThrownBy(() -> reservationService.distribuerAuGuichet(
                    agent.getId(), event.getId(), null, "Beneficiaire", null, null, 1))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("guichet est désactivée");

            // Réservations générales désactivées -> refus même si guichet activé
            rulesService.updateGlobalRules(new RuleUpdate(false, 8, 0, true, 0, true, 4));
            assertThatThrownBy(() -> reservationService.distribuerAuGuichet(
                    agent.getId(), event.getId(), null, "Beneficiaire", null, null, 1))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("désactivées");

            // Plafond guichet = 2 (en ligne = 8), capacité = 4 -> 3 tickets refusés
            rulesService.updateGlobalRules(new RuleUpdate(true, 8, 0, true, 0, true, 2));
            assertThatThrownBy(() -> reservationService.distribuerAuGuichet(
                    agent.getId(), event.getId(), null, "Beneficiaire", null, null, 3))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("plus de 2 billet(s)");

            // Délai limite = 24h (événement dans 12h) -> refus au guichet
            rulesService.updateGlobalRules(new RuleUpdate(true, 8, 24, true, 0, true, 5));
            assertThatThrownBy(() -> reservationService.distribuerAuGuichet(
                    agent.getId(), event.getId(), null, "Beneficiaire", null, null, 1))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("délai limite de réservation");

            // Capacité insuffisante (capacité 4, demande 5 avec plafond 8)
            rulesService.updateGlobalRules(new RuleUpdate(true, 8, 0, true, 0, true, 8));
            assertThatThrownBy(() -> reservationService.distribuerAuGuichet(
                    agent.getId(), event.getId(), null, "Beneficiaire", null, null, 5))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("Capacité insuffisante");

            // Événement annulé ou terminé -> refus
            eventService.cancelEvent(event.getId());
            assertThatThrownBy(() -> reservationService.distribuerAuGuichet(
                    agent.getId(), event.getId(), null, "Beneficiaire", null, null, 1))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("pas ouvert aux réservations");
        });
    }

    @Test
    @DisplayName("Devrait effectuer un rollback complet si la génération d'un ticket échoue")
    void rollbackOnTicketCreationFailure() {
        Long eventId;
        Long agentId;

        em.getTransaction().begin();
        User agent = new User("Agent Rollback", "agent-rb-" + UUID.randomUUID() + "@evently.ma", "hash", Role.AGENT);
        userRepository.save(agent);
        Category cat = categoryRepository.save(new Category("RB-" + UUID.randomUUID().toString().substring(0, 6), null));
        Event event = new Event("Event Rollback", "Desc",
                LocalDateTime.now().plusDays(5), "Fès", 10, new BigDecimal("50.00"), cat);
        event.setStatut(EventStatus.PUBLIE);
        eventRepository.save(event);
        rulesService.updateGlobalRules(new RuleUpdate(true, 8, 0, true, 0, true, 8));
        em.getTransaction().commit();

        eventId = event.getId();
        agentId = agent.getId();

        TicketService failingTicketService = mock(TicketService.class);
        when(failingTicketService.issueTicket(any(Reservation.class)))
                .thenReturn(new Ticket("OK-1", new Reservation()))
                .thenThrow(new RuntimeException("Simulated ticket failure"));

        ReservationService failingService = new ReservationService(
                reservationRepository, eventRepository, userRepository, rulesService, failingTicketService);

        em.getTransaction().begin();
        assertThatThrownBy(() -> failingService.distribuerAuGuichet(
                agentId, eventId, null, "Walkin Rollback", null, null, 2))
                .isInstanceOf(RuntimeException.class);
        em.getTransaction().rollback();

        assertThat(reservationRepository.countReservedPlaces(eventId)).isZero();
        assertThat(reservationRepository.countDistributionsByAgent(agentId)).isZero();
    }

    @Test
    @DisplayName("Concurrence en ligne + guichet : aucune surréservation possible sur les dernières places")
    void concurrentOnlineAndCounterBookingNoOverselling() throws Exception {
        em.getTransaction().begin();
        User onlineClient = new User("Online Client", "online-" + UUID.randomUUID() + "@test.ma", "hash", Role.CLIENT);
        User agent = new User("Counter Agent", "counter-" + UUID.randomUUID() + "@test.ma", "hash", Role.AGENT);
        userRepository.save(onlineClient);
        userRepository.save(agent);
        Category cat = categoryRepository.save(new Category("Conc-" + UUID.randomUUID().toString().substring(0, 6), null));
        Event event = new Event("Concurrent Show", "Desc",
                LocalDateTime.now().plusDays(7), "Marrakech", 3, new BigDecimal("100.00"), cat);
        event.setStatut(EventStatus.PUBLIE);
        eventRepository.save(event);
        rulesService.updateGlobalRules(new RuleUpdate(true, 8, 0, true, 0, true, 8));
        em.getTransaction().commit();

        long eventId = event.getId();
        long clientId = onlineClient.getId();
        long agentId = agent.getId();

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch startSignal = new CountDownLatch(1);
        CountDownLatch doneSignal = new CountDownLatch(2);
        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger failureCount = new AtomicInteger(0);

        for (int i = 0; i < 2; i++) {
            final boolean isCounter = (i == 1);
            executor.submit(() -> {
                EntityManager threadEm = emf.createEntityManager();
                try {
                    ReservationRepository rRepo = new ReservationRepository();
                    EventRepository eRepo = new EventRepository();
                    UserRepository uRepo = new UserRepository();
                    BookingRulesRepository brRepo = new BookingRulesRepository();
                    TicketRepository tRepo = new TicketRepository();
                    injectEntityManager(rRepo, threadEm);
                    injectEntityManager(eRepo, threadEm);
                    injectEntityManager(uRepo, threadEm);
                    injectEntityManager(brRepo, threadEm);
                    injectEntityManager(tRepo, threadEm);

                    BookingRulesService brService = new BookingRulesService(brRepo, eRepo);
                    TicketService tService = new TicketService(tRepo);
                    ReservationService svc = new ReservationService(rRepo, eRepo, uRepo, brService, tService);

                    startSignal.await();
                    EntityTransaction tx = threadEm.getTransaction();
                    tx.begin();
                    try {
                        if (isCounter) {
                            svc.distribuerAuGuichet(agentId, eventId, null, "Walkin Conc", null, null, 2);
                        } else {
                            svc.reserver(clientId, eventId, 2);
                        }
                        tx.commit();
                        successCount.incrementAndGet();
                    } catch (Exception e) {
                        if (tx.isActive()) tx.rollback();
                        failureCount.incrementAndGet();
                    }
                } catch (Exception e) {
                    failureCount.incrementAndGet();
                } finally {
                    if (threadEm.isOpen()) threadEm.close();
                    doneSignal.countDown();
                }
            });
        }

        startSignal.countDown();
        boolean completed = doneSignal.await(10, TimeUnit.SECONDS);
        executor.shutdown();

        assertThat(completed).isTrue();
        assertThat(successCount.get()).isEqualTo(1);
        assertThat(failureCount.get()).isEqualTo(1);

        EntityManager verifyEm = emf.createEntityManager();
        try {
            ReservationRepository verifyRepo = new ReservationRepository();
            injectEntityManager(verifyRepo, verifyEm);
            assertThat(verifyRepo.countReservedPlaces(eventId)).isEqualTo(2);
        } finally {
            verifyEm.close();
        }
    }
}
