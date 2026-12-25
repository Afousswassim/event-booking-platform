package com.eventbooking.service;

import com.eventbooking.BaseJpaTest;
import com.eventbooking.model.Category;
import com.eventbooking.model.Event;
import com.eventbooking.model.EventStatus;
import com.eventbooking.model.Reservation;
import com.eventbooking.model.ReservationStatus;
import com.eventbooking.model.Role;
import com.eventbooking.model.TicketStatus;
import com.eventbooking.model.User;
import com.eventbooking.repository.BookingRulesRepository;
import com.eventbooking.repository.CategoryRepository;
import com.eventbooking.repository.EventRepository;
import com.eventbooking.repository.ReservationRepository;
import com.eventbooking.repository.UserRepository;
import com.eventbooking.service.BookingRulesService.EffectiveBookingRules;
import com.eventbooking.service.BookingRulesService.RuleUpdate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

class BookingRulesServiceTest extends BaseJpaTest {

    private BookingRulesRepository rulesRepository;
    private EventRepository eventRepository;
    private CategoryRepository categoryRepository;
    private ReservationRepository reservationRepository;
    private UserRepository userRepository;

    private BookingRulesService rulesService;
    private ReservationService reservationService;
    private EventService eventService;

    @BeforeEach
    void setup() {
        rulesRepository = new BookingRulesRepository();
        eventRepository = new EventRepository();
        categoryRepository = new CategoryRepository();
        reservationRepository = new ReservationRepository();
        userRepository = new UserRepository();

        injectEntityManager(rulesRepository, em);
        injectEntityManager(eventRepository, em);
        injectEntityManager(categoryRepository, em);
        injectEntityManager(reservationRepository, em);
        injectEntityManager(userRepository, em);

        rulesService = new BookingRulesService(rulesRepository, eventRepository);
        reservationService = new ReservationService(reservationRepository, eventRepository, userRepository, rulesService);
        eventService = new EventService(eventRepository, categoryRepository, reservationRepository);
    }

    @Test
    @DisplayName("Devrait créer, persister et résoudre les règles globales et spécifiques par événement")
    void globalAndEventOverridePersistenceAndResolution() {
        final Long[] ids = new Long[2];
        doInTransaction(() -> {
            Category cat = categoryRepository.save(new Category("Rules-" + UUID.randomUUID().toString().substring(0, 6), null));
            Event ev1 = new Event("Event Global", "Desc", LocalDateTime.now().plusDays(10), "Casa", 50, BigDecimal.TEN, cat);
            ev1.setStatut(EventStatus.PUBLIE);
            eventRepository.save(ev1);

            Event ev2 = new Event("Event Custom", "Desc", LocalDateTime.now().plusDays(10), "Rabat", 50, BigDecimal.TEN, cat);
            ev2.setStatut(EventStatus.PUBLIE);
            eventRepository.save(ev2);
            ids[0] = ev1.getId();
            ids[1] = ev2.getId();

            rulesService.updateGlobalRules(new RuleUpdate(true, 4, 2, true, 24));
            rulesService.saveEventRules(ev2.getId(), new RuleUpdate(true, 10, 0, false, 0));
            em.flush();
        });

        em.clear();

        EffectiveBookingRules global = rulesService.getGlobalRules();
        assertThat(global.maxTicketsPerReservation()).isEqualTo(4);
        assertThat(global.reservationCutoffHours()).isEqualTo(2);
        assertThat(global.cancellationCutoffHours()).isEqualTo(24);

        EffectiveBookingRules ev1Rules = rulesService.getEffectiveRules(ids[0]);
        assertThat(ev1Rules.customized()).isFalse();
        assertThat(ev1Rules.maxTicketsPerReservation()).isEqualTo(4);

        EffectiveBookingRules ev2Rules = rulesService.getEffectiveRules(ids[1]);
        assertThat(ev2Rules.customized()).isTrue();
        assertThat(ev2Rules.maxTicketsPerReservation()).isEqualTo(10);
        assertThat(ev2Rules.cancellationsEnabled()).isFalse();

        doInTransaction(() -> {
            assertThat(rulesService.resetEventRules(ids[1])).isTrue();
            em.flush();
        });
        em.clear();

        EffectiveBookingRules afterReset = rulesService.getEffectiveRules(ids[1]);
        assertThat(afterReset.customized()).isFalse();
        assertThat(afterReset.maxTicketsPerReservation()).isEqualTo(4);
        assertThat(afterReset.cancellationsEnabled()).isTrue();
    }

    @Test
    @DisplayName("Devrait rejeter les valeurs incohérentes ou hors limites lors de la configuration des règles")
    void invalidRuleParametersRejected() {
        assertThatThrownBy(() -> rulesService.updateGlobalRules(new RuleUpdate(true, 0, 0, true, 0)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("compris entre 1 et 100");

        assertThatThrownBy(() -> rulesService.updateGlobalRules(new RuleUpdate(true, 101, 0, true, 0)))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> rulesService.updateGlobalRules(new RuleUpdate(true, 5, -1, true, 0)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("délai limite de réservation");

        assertThatThrownBy(() -> rulesService.updateGlobalRules(new RuleUpdate(true, 5, 0, true, -3)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("délai limite d'annulation");

        assertThatThrownBy(() -> rulesService.saveEventRules(999999L, new RuleUpdate(true, 5, 0, true, 0)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("introuvable");
    }

    @Test
    @DisplayName("Devrait appliquer la limite de billets, la désactivation et les délais limite dans ReservationService sans toucher aux réservations existantes")
    void reservationRulesEnforcedAndExistingBookingsPreserved() {
        doInTransaction(() -> {
            User client = new User("Client Rules", "rules-" + UUID.randomUUID() + "@test.ma", "hash", Role.CLIENT);
            userRepository.save(client);
            Category cat = categoryRepository.save(new Category("Concerts-" + UUID.randomUUID().toString().substring(0, 6), null));

            Event event = new Event("Concert Rules", "Desc", LocalDateTime.now().plusHours(12), "Casa", 10, new BigDecimal("100.00"), cat);
            event.setStatut(EventStatus.PUBLIE);
            eventRepository.save(event);

            // Règle globale : max 4 billets
            rulesService.updateGlobalRules(new RuleUpdate(true, 4, 0, true, 0));

            // 5 billets refusés
            assertThatThrownBy(() -> reservationService.reserver(client.getId(), event.getId(), 5))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("plus de 4 billet(s)");

            // Exactement 4 billets autorisés (valeur limite)
            Reservation confirmed = reservationService.reserver(client.getId(), event.getId(), 4);
            assertThat(confirmed.getStatut()).isEqualTo(ReservationStatus.CONFIRMEE);
            assertThat(confirmed.getTickets()).hasSize(4);

            // Modification ultérieure : max 2 billets et réservations fermées
            rulesService.updateGlobalRules(new RuleUpdate(false, 2, 0, true, 0));

            // La réservation existante de 4 billets reste intacte
            Reservation persisted = reservationRepository.findById(confirmed.getId());
            assertThat(persisted.getStatut()).isEqualTo(ReservationStatus.CONFIRMEE);
            assertThat(persisted.getQuantite()).isEqualTo(4);
            assertThat(eventService.getAvailablePlaces(event.getId())).isEqualTo(6);

            // Nouvelle réservation refusée car désactivée
            assertThatThrownBy(() -> reservationService.reserver(client.getId(), event.getId(), 1))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("désactivées");

            // Réactivation avec délai limite de 24h (événement dans 12h => délai dépassé)
            rulesService.saveEventRules(event.getId(), new RuleUpdate(true, 6, 24, true, 0));
            assertThatThrownBy(() -> reservationService.reserver(client.getId(), event.getId(), 2))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("délai limite de réservation");

            // Contrôle de capacité toujours respecté quand délai est 1h (événement dans 12h => OK, reste 6 places)
            rulesService.saveEventRules(event.getId(), new RuleUpdate(true, 8, 1, true, 0));
            assertThatThrownBy(() -> reservationService.reserver(client.getId(), event.getId(), 7))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("Capacité insuffisante");
        });
    }

    @Test
    @DisplayName("Devrait appliquer l'interdiction et le délai limite d'annulation en préservant l'intégrité des places")
    void cancellationRulesEnforcedAndBoundaryChecked() {
        doInTransaction(() -> {
            User client = new User("Client Cancel", "cancel-" + UUID.randomUUID() + "@test.ma", "hash", Role.CLIENT);
            userRepository.save(client);
            Category cat = categoryRepository.save(new Category("Théâtre-" + UUID.randomUUID().toString().substring(0, 6), null));

            Event event = new Event("Pièce", "Desc", LocalDateTime.now().plusHours(10), "Rabat", 20, new BigDecimal("80.00"), cat);
            event.setStatut(EventStatus.PUBLIE);
            eventRepository.save(event);

            rulesService.updateGlobalRules(new RuleUpdate(true, 8, 0, true, 0));
            Reservation res = reservationService.reserver(client.getId(), event.getId(), 3);
            assertThat(eventService.getAvailablePlaces(event.getId())).isEqualTo(17);

            // Annulations désactivées -> refus
            rulesService.saveEventRules(event.getId(), new RuleUpdate(true, 8, 0, false, 0));
            assertThatThrownBy(() -> reservationService.annulerReservationPourClient(res.getId(), client.getId()))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("désactivées");

            // Délai limite d'annulation à 24h (événement dans 10h) -> refus
            rulesService.saveEventRules(event.getId(), new RuleUpdate(true, 8, 0, true, 24));
            assertThatThrownBy(() -> reservationService.annulerReservationPourClient(res.getId(), client.getId()))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("délai limite d’annulation");

            // Délai limite à 2h (événement dans 10h) -> autorisé, billets annulés et places libérées
            rulesService.saveEventRules(event.getId(), new RuleUpdate(true, 8, 0, true, 2));
            assertThat(reservationService.annulerReservationPourClient(res.getId(), client.getId())).isTrue();
            Reservation after = reservationRepository.findById(res.getId());
            assertThat(after.getStatut()).isEqualTo(ReservationStatus.ANNULEE);
            assertThat(after.getTickets()).allMatch(t -> t.getStatut() == TicketStatus.ANNULE);
            assertThat(eventService.getAvailablePlaces(event.getId())).isEqualTo(20);
        });
    }

    @Test
    @DisplayName("Devrait vérifier exactement la borne de délai limite (isPastCutoff)")
    void cutoffBoundaryCheck() {
        LocalDateTime start = LocalDateTime.of(2027, 6, 1, 20, 0);
        assertThat(BookingRulesService.isPastCutoff(start, 24, start.minusHours(24).minusSeconds(1))).isFalse();
        assertThat(BookingRulesService.isPastCutoff(start, 24, start.minusHours(24))).isTrue();
        assertThat(BookingRulesService.isPastCutoff(start, 0, start.minusSeconds(1))).isFalse();
        assertThat(BookingRulesService.isPastCutoff(start, 0, start)).isTrue();
    }
}
