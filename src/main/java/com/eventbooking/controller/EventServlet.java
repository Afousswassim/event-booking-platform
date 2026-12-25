package com.eventbooking.controller;

import com.eventbooking.model.Event;
import com.eventbooking.model.PriorityLevel;
import com.eventbooking.model.Role;
import com.eventbooking.repository.ReservationRepository.QuotaUsageSummary;
import com.eventbooking.security.AuthSession;
import com.eventbooking.service.BookingRulesService;
import com.eventbooking.service.EventService;
import com.eventbooking.service.PriorityService;
import com.eventbooking.service.PriorityService.EffectivePriority;
import com.eventbooking.service.PriorityService.EventQuotaState;
import jakarta.inject.Inject;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.text.NumberFormat;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

@WebServlet({"", "/events/*"})
public class EventServlet extends HttpServlet {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.FRENCH);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    @Inject
    private EventService events;

    @Inject
    private BookingRulesService bookingRules;

    @Inject
    private PriorityService priorities;

    private BookingRulesService rulesService() {
        return bookingRules != null ? bookingRules : new BookingRulesService();
    }

    private PriorityService priorityService() {
        return priorities != null ? priorities : new PriorityService();
    }

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
        String path = request.getPathInfo();
        if (request.getServletPath().isEmpty() || path == null || path.equals("/")) {
            showCatalogue(request, response);
            return;
        }
        Long id = eventId(path);
        Event event = id == null ? null : events.getPublishedEvent(id);
        Integer availablePlaces = null;
        boolean bookingAllowed = false;
        String bookingUnavailableReason = null;
        int maxTicketsPerReservation = 0;
        EffectivePriority effectivePriority = EffectivePriority.standard();
        EventQuotaState quotaState = null;
        if (event == null) {
            response.setStatus(HttpServletResponse.SC_NOT_FOUND);
        } else {
            PriorityService prioritySvc = priorityService();
            LocalDateTime now = prioritySvc.now();
            var identity = AuthSession.identity(request.getSession(false));
            if (identity != null && identity.role() == Role.CLIENT) {
                effectivePriority = prioritySvc.resolveEffectivePriority(identity.id(), event.getId(), now);
            }
            quotaState = priorities != null
                    ? prioritySvc.getQuotaState(event, rulesService().getEffectiveRules(event.getId()), now)
                    : PriorityService.computeQuotaState(event, rulesService().getEffectiveRules(event.getId()),
                            new QuotaUsageSummary(0, 0, 0),
                            Math.max(0, event.getCapacite() - events.getAvailablePlaces(id)), now);
            int accessible = prioritySvc.accessiblePlaces(quotaState, effectivePriority.level());
            if (event.getDateDebut().isAfter(now)) {
                if (identity == null || identity.role() == Role.CLIENT) {
                    availablePlaces = accessible;
                    var availability = rulesService().checkBookingAvailability(event, accessible, now);
                    bookingAllowed = availability.allowed();
                    bookingUnavailableReason = availability.reason();
                    if (!bookingAllowed && accessible == 0 && quotaState.totalRemaining() > 0) {
                        var totalCheck = rulesService().checkBookingAvailability(event, quotaState.totalRemaining(), now);
                        if (totalCheck.allowed()) {
                            bookingUnavailableReason = prioritySvc.buildUnavailableReason(quotaState, effectivePriority.level());
                        }
                    }
                    maxTicketsPerReservation = availability.maxAllowedPerOrder();
                }
            }
        }
        request.setAttribute("availablePlaces", availablePlaces);
        request.setAttribute("bookingAllowed", bookingAllowed);
        request.setAttribute("bookingUnavailableReason", bookingUnavailableReason);
        request.setAttribute("maxTicketsPerReservation", maxTicketsPerReservation);
        request.setAttribute("clientPriorityCode", effectivePriority.level().name());
        request.setAttribute("clientPriorityLabel", effectivePriority.level().getLabel());
        request.setAttribute("quotaState", quotaState);
        request.setAttribute("event", event == null ? null : toCard(
                event,
                availablePlaces != null ? availablePlaces : (quotaState != null ? quotaState.totalRemaining() : null),
                quotaState != null ? quotaState.publicRemaining() : (availablePlaces != null ? availablePlaces : 0),
                quotaState != null ? quotaState.totalRemaining() : (availablePlaces != null ? availablePlaces : 0),
                quotaState != null && quotaState.quotasActive(),
                effectivePriority.level()));
        request.getRequestDispatcher("/WEB-INF/views/event.jsp").forward(request, response);
    }

    private void showCatalogue(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
        String input = Objects.toString(request.getParameter("q"), "").strip();
        String query = input.length() > 120 ? input.substring(0, 120) : input;
        String category = Objects.toString(request.getParameter("category"), "");
        String search = query.toLowerCase(Locale.ROOT);
        var identity = AuthSession.identity(request.getSession(false));
        boolean isClient = identity != null && identity.role() == Role.CLIENT;
        PriorityService prioritySvc = priorityService();
        LocalDateTime now = prioritySvc.now();
        var published = events.getPublishedEvents();
        var availability = events.getAvailablePlacesForPublishedEvents(published);
        var quotaUsageByEvent = priorities != null ? events.getQuotaUsageByEvent() : java.util.Map.<Long, QuotaUsageSummary>of();
        List<EventCard> catalogue = published.stream()
                .map(event -> {
                    int totalRemaining = availability.getOrDefault(event.getId(), 0);
                    int reservedTotal = Math.max(0, event.getCapacite() - totalRemaining);
                    QuotaUsageSummary usage = quotaUsageByEvent.getOrDefault(event.getId(), new QuotaUsageSummary(0, 0, 0));
                    EventQuotaState qState = PriorityService.computeQuotaState(
                            event, rulesService().getEffectiveRules(event.getId()), usage, reservedTotal, now);
                    EffectivePriority eff = isClient
                            ? prioritySvc.resolveEffectivePriority(identity.id(), event.getId(), now)
                            : EffectivePriority.standard();
                    int accessible = prioritySvc.accessiblePlaces(qState, eff.level());
                    return toCard(event, accessible, qState.publicRemaining(), qState.totalRemaining(),
                            qState.quotasActive(), eff.level());
                })
                .toList();
        List<String> categories = catalogue.stream().map(EventCard::category).distinct().sorted().toList();
        request.setAttribute("catalogueReady", true);
        request.setAttribute("query", query);
        request.setAttribute("category", category);
        request.setAttribute("categories", categories);
        request.setAttribute("featured", catalogue.isEmpty() ? null : catalogue.getFirst());
        request.setAttribute("events", catalogue.stream().filter(event -> event.matches(search, category)).toList());
        String view = "/events".equals(request.getServletPath()) ? "/WEB-INF/views/catalogue.jsp" : "/index.jsp";
        request.getRequestDispatcher(view).forward(request, response);
    }

    private static Long eventId(String path) {
        if (!path.matches("/[1-9][0-9]{0,18}")) return null;
        try {
            return Long.parseLong(path.substring(1));
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    static EventCard toCard(Event event, Integer availablePlaces) {
        int val = availablePlaces != null ? availablePlaces : 0;
        return toCard(event, availablePlaces, val, val, false, PriorityLevel.STANDARD);
    }

    static EventCard toCard(Event event, Integer availablePlaces, int publicRemaining, int totalRemaining,
                            boolean quotasActive, PriorityLevel priorityLevel) {
        String category = event.getCategory().getNom();
        String image = imageFor(event);
        String price = event.getPrix().signum() == 0 ? "Gratuit" : NumberFormat.getNumberInstance(Locale.FRENCH).format(event.getPrix()) + " MAD";
        var starts = event.getDateDebut();
        PriorityLevel effective = priorityLevel != null ? priorityLevel : PriorityLevel.STANDARD;
        return new EventCard(event.getId(), event.getTitre(), event.getDescription(), event.getLieu(), category,
                starts.toString(), DATE.format(starts), TIME.format(starts), price, image, availablePlaces,
                publicRemaining, totalRemaining, quotasActive, effective.name(), effective.getLabel());
    }

    private record ImageRule(String image, String... keywords) {
        boolean matches(String text) {
            for (String keyword : keywords) {
                if (text.contains(keyword)) return true;
            }
            return false;
        }
    }

    private static final List<ImageRule> TITLE_IMAGE_RULES = List.of(
            new ImageRule("atlas-afterdark.jpg", "atlas afterdark"),
            new ImageRule("event-festival.jpg", "mawazine", "festival"),
            // Unsplash, yS4NZkOoNBE (microphone) and dBWvUqBoOU8 (Jens Thekkeveettil).
            new ImageRule("event-rap.jpg", "rap marocain"),
            new ImageRule("event-jazz.jpg", "jazz"),
            new ImageRule("event-music.jpg", "symphon", "andalous", "concert"),
            new ImageRule("event-tech-conf.jpg", "devsecops", "cloud native", "cybersécurité", "cybersecurite"),
            new ImageRule("event-tech.jpg", "intelligence artificielle", "cloud summit", "summit"),
            new ImageRule("event-sport-run.jpg", "marathon", "trail", "relais"),
            new ImageRule("event-sport-court.jpg", "padel", "tennis", "tournoi"),
            new ImageRule("event-workshop.jpg", "bootcamp", "ux/ui", "figma", "product lab"),
            new ImageRule("event-training.jpg", "photographie", "masterclass", "formation", "entrepreneuriat"),
            new ImageRule("event-culture-expo.jpg", "biennale", "exposition", "calligraphie", "musée", "musee", "galerie"),
            new ImageRule("event-art.jpg", "palais", "lumières", "lumieres", "médina", "medina")
    );

    private static final List<ImageRule> CATEGORY_IMAGE_RULES = List.of(
            new ImageRule("event-festival.jpg", "festival"),
            new ImageRule("event-music.jpg", "musique", "concert"),
            new ImageRule("event-tech.jpg", "tech", "conférence", "conference", "numérique", "numerique"),
            new ImageRule("event-sport-run.jpg", "sport"),
            new ImageRule("event-workshop.jpg", "atelier", "formation"),
            new ImageRule("event-art.jpg", "art", "culture")
    );

    static String imageFor(Event event) {
        return imageFor(event.getTitre(), event.getCategory() == null ? null : event.getCategory().getNom());
    }

    static String imageFor(String title, String category) {
        String name = title == null ? "" : title.toLowerCase(Locale.ROOT);
        String theme = category == null ? "" : category.toLowerCase(Locale.ROOT);
        for (ImageRule rule : TITLE_IMAGE_RULES) {
            if (rule.matches(name)) return rule.image();
        }
        for (ImageRule rule : CATEGORY_IMAGE_RULES) {
            if (rule.matches(theme)) return rule.image();
        }
        return "hero-bg.jpg";
    }

    public record EventCard(long id, String title, String description, String venue, String category,
                            String start, String date, String time, String price, String image, Integer availablePlaces,
                            int publicRemaining, int totalRemaining, boolean quotasActive,
                            String priorityCode, String priorityLabel) {
        public long getId() { return id; }
        public String getTitle() { return title; }
        public String getDescription() { return description; }
        public String getVenue() { return venue; }
        public String getCategory() { return category; }
        public String getStart() { return start; }
        public String getDate() { return date; }
        public String getTime() { return time; }
        public String getPrice() { return price; }
        public String getImage() { return image; }
        public boolean isFictional() {
            return description != null && description.contains("Événement fictif du catalogue Evently.");
        }
        public Integer getAvailablePlaces() { return availablePlaces; }
        public int getPublicRemaining() { return publicRemaining; }
        public int getTotalRemaining() { return totalRemaining; }
        public boolean isQuotasActive() { return quotasActive; }
        public String getPriorityCode() { return priorityCode; }
        public String getPriorityLabel() { return priorityLabel; }

        boolean matches(String query, String selectedCategory) {
            return (selectedCategory.isEmpty() || category.equals(selectedCategory))
                    && (title.toLowerCase(Locale.ROOT).contains(query) || venue.toLowerCase(Locale.ROOT).contains(query)
                    || category.toLowerCase(Locale.ROOT).contains(query));
        }
    }
}
