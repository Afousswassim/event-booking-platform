package com.eventbooking.service;

import com.eventbooking.BaseJpaTest;
import com.eventbooking.model.Category;
import com.eventbooking.model.Event;
import com.eventbooking.model.EventStatus;
import com.eventbooking.model.Reservation;
import com.eventbooking.model.ReservationStatus;
import com.eventbooking.model.Role;
import com.eventbooking.model.User;
import com.eventbooking.repository.CategoryRepository;
import com.eventbooking.repository.EventRepository;
import com.eventbooking.repository.ReservationRepository;
import com.eventbooking.repository.TicketRepository;
import com.eventbooking.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

class AdminServicesTest extends BaseJpaTest {

    private CategoryRepository categoryRepository;
    private EventRepository eventRepository;
    private ReservationRepository reservationRepository;
    private TicketRepository ticketRepository;
    private UserRepository userRepository;

    private EventService eventService;
    private ReservationService reservationService;
    private TicketService ticketService;
    private AdminDashboardService dashboardService;

    @BeforeEach
    void setup() {
        categoryRepository = new CategoryRepository();
        eventRepository = new EventRepository();
        reservationRepository = new ReservationRepository();
        ticketRepository = new TicketRepository();
        userRepository = new UserRepository();

        injectEntityManager(categoryRepository, em);
        injectEntityManager(eventRepository, em);
        injectEntityManager(reservationRepository, em);
        injectEntityManager(ticketRepository, em);
        injectEntityManager(userRepository, em);

        eventService = new EventService(eventRepository, categoryRepository, reservationRepository);
        reservationService = new ReservationService(reservationRepository, eventRepository, userRepository);
        ticketService = new TicketService(ticketRepository);
        dashboardService = new AdminDashboardService(
                eventRepository, categoryRepository, reservationRepository, ticketRepository, userRepository);
    }

    @Test
    @DisplayName("Devrait empêcher les doublons de catégories et la suppression d'une catégorie utilisée")
    void categoryDuplicatesAndIntegrityProtection() {
        doInTransaction(() -> {
            String uniqueName = "Jazz-" + UUID.randomUUID().toString().substring(0, 8);
            Category created = eventService.createCategory(new Category(uniqueName, "Concerts"));
            assertThat(created.getId()).isNotNull();

            assertThatThrownBy(() -> eventService.createCategory(new Category(uniqueName.toLowerCase(), "Doublon")))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("existe déjà");

            Event ev = new Event("Soirée " + uniqueName, "Desc",
                    LocalDateTime.now().plusDays(10), "Casablanca", 50, new BigDecimal("120.00"), null);
            eventService.createEvent(ev, created.getId());

            assertThatThrownBy(() -> eventService.deleteCategory(created.getId()))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("événement");

            Category unused = eventService.createCategory(new Category("Temp-" + UUID.randomUUID().toString().substring(0, 8), null));
            Category renamed = eventService.updateCategory(unused.getId(), unused.getNom() + "-Maj", "Nouvelle desc");
            assertThat(renamed.getDescription()).isEqualTo("Nouvelle desc");
            assertThat(eventService.deleteCategory(renamed.getId())).isTrue();
        });
    }

    @Test
    @DisplayName("Devrait bloquer une baisse de capacité sous les places déjà réservées et bloquer la suppression d'un événement réservé")
    void eventCapacityAndDeletionIntegrity() {
        doInTransaction(() -> {
            Category cat = eventService.createCategory(new Category("Tech-" + UUID.randomUUID().toString().substring(0, 8), null));
            User client = new User("Client AdminTest", "client-" + UUID.randomUUID() + "@test.ma", "hash", Role.CLIENT);
            userRepository.save(client);

            Event event = eventService.createEvent(new Event(
                    "Rabat Summit", "Conf", LocalDateTime.now().plusDays(15), "Rabat", 10, new BigDecimal("200.00"), null
            ), cat.getId());
            eventService.publishEvent(event.getId());

            Reservation booking = reservationService.reserver(client.getId(), event.getId(), 4);
            assertThat(booking.getTickets()).hasSize(4);

            Event invalidCapacityUpdate = new Event(
                    "Rabat Summit", "Conf", LocalDateTime.now().plusDays(15), "Rabat", 3, new BigDecimal("200.00"), null
            );
            invalidCapacityUpdate.setId(event.getId());

            assertThatThrownBy(() -> eventService.updateEvent(invalidCapacityUpdate, cat.getId()))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("déjà réservée");

            Event validUpdate = new Event(
                    "Rabat Summit 2", "Updated", LocalDateTime.now().plusDays(16), "Rabat", 12, new BigDecimal("220.00"), null
            );
            validUpdate.setId(event.getId());
            Event updated = eventService.updateEvent(validUpdate, cat.getId());
            assertThat(updated.getCapacite()).isEqualTo(12);
            assertThat(eventService.getAvailablePlaces(event.getId())).isEqualTo(8);

            assertThatThrownBy(() -> eventService.deleteEvent(event.getId()))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("réservation");

            Event emptyDraft = eventService.createEvent(new Event(
                    "Brouillon Supprimable", "Desc", LocalDateTime.now().plusDays(20), "Tanger", 30, BigDecimal.ZERO, null
            ), cat.getId());
            assertThat(eventService.deleteEvent(emptyDraft.getId())).isTrue();
        });
    }

    @Test
    @DisplayName("Devrait agréger les statistiques réelles du tableau de bord et filtrer les réservations")
    void dashboardSnapshotAndReservationFiltering() {
        doInTransaction(() -> {
            Category cat = eventService.createCategory(new Category("Festival-" + UUID.randomUUID().toString().substring(0, 8), null));
            User client1 = new User("Nadia", "nadia-" + UUID.randomUUID() + "@test.ma", "hash", Role.CLIENT);
            User client2 = new User("Karim", "karim-" + UUID.randomUUID() + "@test.ma", "hash", Role.CLIENT);
            userRepository.save(client1);
            userRepository.save(client2);

            Event ev = eventService.createEvent(new Event(
                    "Atlas Live", "Concert", LocalDateTime.now().plusDays(12), "Marrakech", 20, new BigDecimal("150.00"), null
            ), cat.getId());
            eventService.publishEvent(ev.getId());

            Reservation res1 = reservationService.reserver(client1.getId(), ev.getId(), 5);
            Reservation res2 = reservationService.reserver(client2.getId(), ev.getId(), 2);
            ticketService.validerTicket(res1.getTickets().get(0).getCodeUnique());
            reservationService.annulerReservation(res2.getId());

            var snapshot = dashboardService.getSnapshot();
            assertThat(snapshot.publishedEvents()).isGreaterThanOrEqualTo(1);
            assertThat(snapshot.confirmedReservations()).isGreaterThanOrEqualTo(1);
            assertThat(snapshot.cancelledReservations()).isGreaterThanOrEqualTo(1);
            assertThat(snapshot.usedTickets()).isGreaterThanOrEqualTo(1);
            assertThat(snapshot.totalClients()).isGreaterThanOrEqualTo(2);

            var stat = snapshot.eventStats().stream()
                    .filter(s -> s.eventId() == ev.getId())
                    .findFirst()
                    .orElseThrow();
            assertThat(stat.reservedPlaces()).isEqualTo(5L);
            assertThat(stat.availablePlaces()).isEqualTo(15);
            assertThat(stat.fillRatePercent()).isEqualTo(25);
            assertThat(stat.ticketsGenerated()).isEqualTo(7L);
            assertThat(stat.ticketsUsed()).isEqualTo(1L);
            assertThat(stat.revenue()).isEqualByComparingTo("750.00");
            assertThat(dashboardService.getReservationTrend()).hasSize(6)
                    .last().extracting(AdminDashboardService.ChartValue::count)
                    .isInstanceOfSatisfying(Long.class, count -> assertThat(count).isGreaterThanOrEqualTo(2L));

            List<Reservation> filtered = reservationService.searchReservations(
                    "Nadia", ev.getId(), client1.getId(), ReservationStatus.CONFIRMEE, LocalDate.now().minusDays(1), LocalDate.now().plusDays(1));
            assertThat(filtered).extracting(Reservation::getId).containsExactly(res1.getId());

            eventService.cancelEvent(ev.getId());
            assertThat(eventService.getEventById(ev.getId()).getStatut()).isEqualTo(EventStatus.ANNULE);
        });
    }
}
