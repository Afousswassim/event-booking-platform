import com.eventbooking.model.CancellationMode;
import com.eventbooking.model.Category;
import com.eventbooking.model.Event;
import com.eventbooking.model.EventStatus;
import com.eventbooking.model.NotificationMode;
import com.eventbooking.model.PriorityLevel;
import com.eventbooking.model.RefundPolicy;
import com.eventbooking.model.Role;
import com.eventbooking.model.User;
import com.eventbooking.repository.ReservationRepository;
import com.eventbooking.repository.UserRepository;
import com.eventbooking.security.PasswordUtils;
import com.eventbooking.service.BookingRulesService;
import com.eventbooking.service.CancellationService;
import com.eventbooking.service.EventService;
import com.eventbooking.service.InvitationService;
import com.eventbooking.service.NotificationService;
import com.eventbooking.service.PriorityService;
import com.eventbooking.service.ReservationService;
import jakarta.annotation.PostConstruct;
import jakarta.ejb.Singleton;
import jakarta.ejb.Startup;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import jakarta.inject.Inject;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Classe à ajouter temporairement au WAR local pour préparer la présentation. */
@Singleton
@Startup
public class EventlyCatalogueSeed {
    private static final String DISCLAIMER = " Événement fictif du catalogue Evently. Visuel d’illustration.";
    private static final List<Sample> SAMPLES = List.of(
            new Sample("Sessions de l’Atlantique", "Concerts", "Cour de la Fabrique culturelle, Casablanca",
                    "Deux sets acoustiques mêlent guitare, oud et percussions, dans une cour aménagée en gradins.",
                    6, 20, 180, "140.00"),
            new Sample("Festival des horizons sonores", "Festivals", "Esplanade de l’Océan, Agadir",
                    "Trois scènes accueillent des formations indépendantes, entre électro, fusion et musiques du monde.",
                    11, 17, 900, "280.00"),
            new Sample("Scène 212 · Rap marocain", "Rap marocain", "Halle des Arts, Casablanca",
                    "Une soirée consacrée au rap en darija, avec deux concerts et une session freestyle animée par un DJ.",
                    17, 20, 450, "180.00"),
            new Sample("Les cordes de l’Andalousie", "Musique traditionnelle", "Patio des Artisans, Tétouan",
                    "Un ensemble de oud, violon et percussions présente trois suites du répertoire arabo-andalou.",
                    21, 19, 140, "120.00"),
            new Sample("Jazz au bord du Bouregreg", "Jazz", "Studio du Fleuve, Rabat",
                    "Un quartet de saxophone, piano, contrebasse et batterie alterne compositions et improvisations.",
                    25, 20, 200, "170.00"),
            new Sample("Regards sur la médina", "Art & culture", "Galerie de la médina, Fès",
                    "Une visite commentée d’une exposition photo ouvre la discussion sur les métiers et les lieux de la médina.",
                    30, 17, 75, "65.00"),
            new Sample("Rabat Product Lab", "Conférences", "Forum des Métiers, Rabat",
                    "Conférences courtes et atelier sur le prototypage, l’accessibilité et les services numériques.",
                    34, 10, 140, "90.00"),
            new Sample("Relais des remparts", "Sport", "Esplanade de Bab Jdid, Marrakech",
                    "Relais urbain de 5 km par équipe de deux, avec échauffement encadré et ravitaillement à l’arrivée.",
                    40, 9, 240, "85.00")
    );

    @Inject private EventService events;
    @Inject private UserRepository users;
    @Inject private ReservationRepository reservations;
    @Inject private ReservationService booking;
    @Inject private BookingRulesService rules;
    @Inject private InvitationService invitations;
    @Inject private PriorityService priorities;
    @Inject private CancellationService cancellations;
    @Inject private NotificationService notifications;

    @PostConstruct
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public void seed() {
        if (notifications.getSettings().getMode() != NotificationMode.DEMO) {
            throw new IllegalStateException("Le chargement des données de présentation exige le mode DEMO.");
        }
        String professorPassword = requiredEnvironment("EVENTLY_SEED_PROFESSOR_PASSWORD");
        User admin = account("Administration ENSIASD", "ENSIASD@admin.com", Role.ADMIN, professorPassword);
        User agent = account("Guichet ENSIASD", "ENSIASD@AGENT.com", Role.AGENT, professorPassword);
        User client = account("Client ENSIASD", "ENSIASD@CLIENT.com", Role.CLIENT, professorPassword);
        users.flush();

        Map<String, Event> catalogue = new LinkedHashMap<>();
        LocalDate today = LocalDate.now(ZoneId.of("Africa/Casablanca"));
        for (Sample sample : SAMPLES) {
            catalogue.put(sample.category(), upsertSample(sample, today));
        }

        Event concert = catalogue.get("Concerts");
        if (firstBooking(client, concert)) booking.reserver(client.getId(), concert.getId(), 2);
        Event festival = catalogue.get("Festivals");
        if (firstBooking(client, festival)) {
            var invite = invitations.createInvitation(admin.getId(), festival.getId(), "Accès scène principale", 5, 168);
            booking.reserverViaInvitation(client.getId(), invite.getToken(), 2);
        }
        Event rap = catalogue.get("Rap marocain");
        if (firstBooking(client, rap)) {
            priorities.assignPriority(admin.getId(), client.getId(), rap.getId(), PriorityLevel.VIP, null, "Accès scène 212");
            booking.distribuerAuGuichet(agent.getId(), rap.getId(), client.getId(), null, null, null, 2);
        }
        Event jazz = catalogue.get("Jazz");
        if (firstBooking(client, jazz)) {
            priorities.assignPriority(admin.getId(), client.getId(), jazz.getId(), PriorityLevel.PRIORITY, null, "Accueil prioritaire");
            booking.reserver(client.getId(), jazz.getId(), 1);
        }
        Event sport = catalogue.get("Sport");
        if (firstBooking(client, sport)) {
            var reservation = booking.reserver(client.getId(), sport.getId(), 2);
            var request = cancellations.submitClientCancellation(client.getId(), reservation.getId(), "Changement de disponibilité");
            cancellations.approveRequest(admin.getId(), request.getId(), "Demande traitée au guichet", false);
        }
        String email = System.getenv("EVENTLY_SEED_CLIENT_EMAIL");
        if (email != null && !email.isBlank()) {
            User emailClient = account("Client e-mail", email.strip(), Role.CLIENT,
                    requiredEnvironment("EVENTLY_SEED_CLIENT_PASSWORD"));
            Event traditional = catalogue.get("Musique traditionnelle");
            if (firstBooking(emailClient, traditional)) {
                booking.reserver(emailClient.getId(), traditional.getId(), 1);
            }
        }
    }

    private User account(String name, String email, Role role, String password) {
        User existing = users.findByEmail(email);
        if (existing != null) {
            if (existing.getRole() != role || !PasswordUtils.matches(password, existing.getPasswordHash())) {
                throw new IllegalStateException("Le compte " + email + " existe avec des paramètres différents.");
            }
            return existing;
        }
        User user = new User(name, email, PasswordUtils.hash(password), role);
        users.save(user);
        return user;
    }

    private boolean firstBooking(User client, Event event) {
        return reservations.findByUser(client.getId()).stream()
                .noneMatch(reservation -> event.getId().equals(reservation.getEvent().getId()));
    }

    private Event upsertSample(Sample sample, LocalDate today) {
        Event existing = events.getAllEvents().stream()
                .filter(event -> event.getLieu().equalsIgnoreCase(sample.venue())
                        && (event.getTitre().equalsIgnoreCase(sample.title())
                        || event.getTitre().equalsIgnoreCase(sample.title() + " — Démo Evently")))
                .findFirst().orElse(null);
        if (existing != null && !existing.getTitre().endsWith(" — Démo Evently")) return existing;

        Category category = events.getAllCategories().stream()
                .filter(item -> item.getNom().equalsIgnoreCase(sample.category()))
                .findFirst().orElseGet(() -> events.createCategory(new Category(sample.category(), null)));
        Event event;
        if (existing == null) {
            event = events.createEvent(new Event(sample.title(), sample.description() + DISCLAIMER,
                    today.plusDays(sample.days()).atTime(LocalTime.of(sample.hour(), 0)), sample.venue(),
                    sample.capacity(), new BigDecimal(sample.price()), category), category.getId());
        } else {
            existing.setTitre(sample.title());
            existing.setDescription(sample.description() + DISCLAIMER);
            event = events.updateEvent(existing, category.getId());
        }

        if (existing == null) {
            rules.saveEventRules(event.getId(), new BookingRulesService.RuleUpdate(
                    true, 8, 1, true, 4, CancellationMode.ADMIN_APPROVAL, false, true, RefundPolicy.NONE, 0,
                    true, 8, true, 168, 5, true, 12, 12, 24,
                    true, true, false, true, true, true, true, true, false, false, 24));
        }
        if (event.getStatut() == EventStatus.BROUILLON) events.publishEvent(event.getId());
        return event;
    }

    private static String requiredEnvironment(String key) {
        String value = System.getenv(key);
        if (value == null || value.isBlank()) throw new IllegalStateException("Variable manquante : " + key);
        return value;
    }

    private record Sample(String title, String category, String venue, String description,
                          int days, int hour, int capacity, String price) {}
}
