package com.eventbooking.controller;

import com.eventbooking.model.CancellationMode;
import com.eventbooking.model.Event;
import com.eventbooking.model.RefundPolicy;
import com.eventbooking.service.BookingRulesService;
import com.eventbooking.service.BookingRulesService.EffectiveBookingRules;
import com.eventbooking.service.BookingRulesService.RuleUpdate;
import com.eventbooking.service.EventService;
import jakarta.inject.Inject;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Contrôleur administratif pour la configuration dynamique des règles de gestion (/admin/rules).
 */
@WebServlet("/admin/rules")
public class AdminRulesServlet extends HttpServlet {

    private static final String VIEW = "/WEB-INF/views/admin/rules.jsp";
    private static final int EVENTS_PAGE_SIZE = 10;
    private static final Set<String> VALID_TABS = Set.of(
            "online", "counter", "invites", "priority", "cancel", "notifications");

    @Inject
    private BookingRulesService rulesService;

    @Inject
    private EventService eventService;

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        AdminWebHelper.preparePage(request, "rules");

        EffectiveBookingRules globalRules = rulesService.getGlobalRules();
        List<Event> allEvents = eventService.getAllEvents();
        Map<Long, EffectiveBookingRules> overrides = rulesService.getOverridesByEventId();

        List<EventRuleSummary> eventSummaries = allEvents.stream()
                .map(ev -> {
                    EffectiveBookingRules effective = overrides.getOrDefault(ev.getId(), globalRules);
                    boolean customized = overrides.containsKey(ev.getId());
                    return new EventRuleSummary(
                            ev.getId(),
                            ev.getTitre(),
                            ev.getCategory() != null ? ev.getCategory().getNom() : "",
                            AdminWebHelper.formatDate(ev.getDateDebut()),
                            ev.getStatut().name(),
                            AdminWebHelper.eventStatusLabel(ev.getStatut()),
                            customized,
                            effective.reservationsEnabled(),
                            effective.maxTicketsPerReservation(),
                            effective.reservationCutoffHours(),
                            effective.cancellationsEnabled(),
                            effective.cancellationCutoffHours(),
                            effective.cancellationMode().name(),
                            effective.cancellationMode().getLabel(),
                            effective.cancellationReasonRequired(),
                            effective.invitationCancellationsEnabled(),
                            effective.refundPolicy().name(),
                            effective.refundPolicy().getLabel(),
                            effective.refundRatePercent(),
                            effective.counterDistributionEnabled(),
                            effective.counterMaxTicketsPerOperation(),
                            effective.invitationsEnabled(),
                            effective.invitationValidityHours(),
                            effective.invitationMaxUses(),
                            effective.priorityBookingEnabled(),
                            effective.priorityVipQuota(),
                            effective.priorityQuota(),
                            effective.priorityWindowHours(),
                            effective.notificationsEnabled(),
                            effective.emailNotificationsEnabled(),
                            effective.smsNotificationsEnabled(),
                            effective.bookingConfirmationNotifEnabled(),
                            effective.counterNotifEnabled(),
                            effective.invitationNotifEnabled(),
                            effective.cancellationNotifEnabled(),
                            effective.eventChangeNotifEnabled(),
                            effective.priorityNotifEnabled(),
                            effective.remindersEnabled(),
                            effective.reminderHoursBefore(),
                            BookingRulesService.computeSeatsFromPercent(ev.getCapacite(), globalRules.priorityVipQuota()),
                            BookingRulesService.computeSeatsFromPercent(ev.getCapacite(), globalRules.priorityQuota()),
                            ev.getCapacite()
                    );
                })
                .toList();

        Long selectedEventId = AdminWebHelper.positiveId(request.getParameter("eventId"));
        if (selectedEventId != null) {
            Event selected = eventService.getEventWithCategory(selectedEventId);
            if (selected == null) {
                request.setAttribute("adminError", "Événement introuvable pour la configuration spécifique.");
            } else {
                EffectiveBookingRules effective = rulesService.getEffectiveRules(selectedEventId);
                request.setAttribute("selectedEvent", selected);
                request.setAttribute("selectedEventDate", AdminWebHelper.formatDateTime(selected.getDateDebut()));
                request.setAttribute("selectedEventStatusLabel", AdminWebHelper.eventStatusLabel(selected.getStatut()));
                request.setAttribute("selectedRules", effective);
                request.setAttribute("selectedCutoffConflict", BookingRulesService.hasCutoffConflictWithRelease(effective));
            }
        }

        // Recherche, filtre d'origine et pagination pour le tableau compact par événement
        String query = AdminWebHelper.trimToNull(request.getParameter("q"));
        String originParam = AdminWebHelper.trimToNull(request.getParameter("origin"));
        String origin = ("global".equalsIgnoreCase(originParam) || "custom".equalsIgnoreCase(originParam))
                ? originParam.toLowerCase(Locale.ROOT)
                : "all";

        long customCount = eventSummaries.stream().filter(EventRuleSummary::customized).count();
        long globalCount = eventSummaries.size() - customCount;

        List<EventRuleSummary> filtered = eventSummaries.stream()
                .filter(ev -> {
                    if ("custom".equals(origin) && !ev.customized()) return false;
                    if ("global".equals(origin) && ev.customized()) return false;
                    if (query != null) {
                        String needle = query.toLowerCase(Locale.ROOT);
                        boolean matchTitle = ev.title() != null && ev.title().toLowerCase(Locale.ROOT).contains(needle);
                        boolean matchCat = ev.categoryName() != null && ev.categoryName().toLowerCase(Locale.ROOT).contains(needle);
                        return matchTitle || matchCat;
                    }
                    return true;
                })
                .toList();

        int totalFiltered = filtered.size();
        int totalPages = Math.max(1, (int) Math.ceil(totalFiltered / (double) EVENTS_PAGE_SIZE));
        int page = parsePage(request.getParameter("page"), totalPages);
        int fromIndex = (page - 1) * EVENTS_PAGE_SIZE;
        int toIndex = Math.min(fromIndex + EVENTS_PAGE_SIZE, totalFiltered);
        List<EventRuleSummary> pagedSummaries = fromIndex < totalFiltered ? filtered.subList(fromIndex, toIndex) : List.of();

        String scopeParam = AdminWebHelper.trimToNull(request.getParameter("scope"));
        String activeScope = ("event".equalsIgnoreCase(scopeParam)
                || selectedEventId != null
                || query != null
                || !"all".equals(origin)
                || request.getParameter("page") != null)
                ? "event"
                : "global";
        String activeTab = normalizeTab(request.getParameter("tab"));

        request.setAttribute("globalRules", globalRules);
        request.setAttribute("globalCutoffConflict", BookingRulesService.hasCutoffConflictWithRelease(globalRules));
        request.setAttribute("eventSummaries", eventSummaries);
        request.setAttribute("pagedSummaries", pagedSummaries);
        request.setAttribute("totalFilteredEvents", totalFiltered);
        request.setAttribute("customRulesCount", customCount);
        request.setAttribute("globalRulesCount", globalCount);
        request.setAttribute("ruleQuery", query != null ? query : "");
        request.setAttribute("selectedOrigin", origin);
        request.setAttribute("currentPage", page);
        request.setAttribute("totalPages", totalPages);
        request.setAttribute("activeScope", activeScope);
        request.setAttribute("activeTab", activeTab);
        request.setAttribute("selectedEventId", selectedEventId);
        request.getRequestDispatcher(VIEW).forward(request, response);
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        String action = AdminWebHelper.trimToNull(request.getParameter("action"));
        if (action == null) {
            response.sendError(HttpServletResponse.SC_BAD_REQUEST);
            return;
        }

        switch (action) {
            case "saveGlobal" -> handleSaveGlobal(request, response);
            case "saveEvent" -> handleSaveEvent(request, response);
            case "resetEvent" -> handleResetEvent(request, response);
            default -> response.sendError(HttpServletResponse.SC_BAD_REQUEST);
        }
    }

    private void handleSaveGlobal(HttpServletRequest request, HttpServletResponse response) throws IOException {
        Long redirectEventId = AdminWebHelper.positiveId(request.getParameter("selectedEventId"));
        String tab = normalizeTab(request.getParameter("activeTab"));
        try {
            RuleUpdate update = parseRuleUpdate(request);
            rulesService.updateGlobalRules(update);
            AdminWebHelper.flashSuccess(request, "Les règles globales par défaut ont été mises à jour.");
        } catch (IllegalArgumentException | IllegalStateException failure) {
            AdminWebHelper.flashError(request, failure.getMessage());
        }
        String suffix = "?scope=global&tab=" + tab + (redirectEventId != null ? "&eventId=" + redirectEventId : "");
        AdminWebHelper.seeOther(request, response, "/admin/rules" + suffix);
    }

    private void handleSaveEvent(HttpServletRequest request, HttpServletResponse response) throws IOException {
        Long eventId = AdminWebHelper.positiveId(request.getParameter("eventId"));
        String tab = normalizeTab(request.getParameter("activeTab"));
        if (eventId == null) {
            AdminWebHelper.flashError(request, "Sélectionnez un événement valide.");
            AdminWebHelper.seeOther(request, response, "/admin/rules?scope=event");
            return;
        }
        try {
            RuleUpdate update = parseRuleUpdate(request);
            rulesService.saveEventRules(eventId, update);
            AdminWebHelper.flashSuccess(request, "Les règles spécifiques de l’événement ont été enregistrées.");
        } catch (IllegalArgumentException | IllegalStateException failure) {
            AdminWebHelper.flashError(request, failure.getMessage());
        }
        AdminWebHelper.seeOther(request, response, "/admin/rules?scope=event&eventId=" + eventId + "&tab=" + tab);
    }

    private void handleResetEvent(HttpServletRequest request, HttpServletResponse response) throws IOException {
        Long eventId = AdminWebHelper.positiveId(request.getParameter("eventId"));
        if (eventId == null) {
            AdminWebHelper.flashError(request, "Sélectionnez un événement valide.");
            AdminWebHelper.seeOther(request, response, "/admin/rules?scope=event");
            return;
        }
        try {
            boolean removed = rulesService.resetEventRules(eventId);
            if (removed) {
                AdminWebHelper.flashSuccess(request, "Les règles globales ont été rétablies pour cet événement.");
            } else {
                AdminWebHelper.flashSuccess(request, "Cet événement utilise déjà les règles globales.");
            }
        } catch (IllegalArgumentException failure) {
            AdminWebHelper.flashError(request, failure.getMessage());
        }
        AdminWebHelper.seeOther(request, response, "/admin/rules?scope=event&eventId=" + eventId);
    }

    private static String normalizeTab(String raw) {
        String trimmed = AdminWebHelper.trimToNull(raw);
        if (trimmed != null && VALID_TABS.contains(trimmed)) {
            return trimmed;
        }
        return "online";
    }

    private static int parsePage(String raw, int totalPages) {
        if (raw == null || raw.isBlank()) {
            return 1;
        }
        try {
            int p = Integer.parseInt(raw.trim());
            return Math.max(1, Math.min(totalPages, p));
        } catch (NumberFormatException ignored) {
            return 1;
        }
    }

    private static RuleUpdate parseRuleUpdate(HttpServletRequest request) {
        boolean reservationsEnabled = parseBoolean(request.getParameter("reservationsEnabled"));
        boolean cancellationsEnabled = parseBoolean(request.getParameter("cancellationsEnabled"));
        CancellationMode cancellationMode = parseCancellationMode(request.getParameter("cancellationMode"));
        boolean cancellationReasonRequired = parseBoolean(request.getParameter("cancellationReasonRequired"));
        boolean invitationCancellationsEnabled = request.getParameter("invitationCancellationsEnabledPresent") != null
                ? parseBoolean(request.getParameter("invitationCancellationsEnabled"))
                : (request.getParameter("invitationCancellationsEnabled") != null
                        ? parseBoolean(request.getParameter("invitationCancellationsEnabled"))
                        : true);
        RefundPolicy refundPolicy = parseRefundPolicy(request.getParameter("refundPolicy"));
        int refundRatePercent = parseIntOrZero(request.getParameter("refundRatePercent"),
                "Saisissez un taux de remboursement théorique valide (0 à 100 %).");
        boolean counterDistributionEnabled = parseBoolean(request.getParameter("counterDistributionEnabled"));
        boolean invitationsEnabled = parseBoolean(request.getParameter("invitationsEnabled"));
        int maxTickets = parseInt(request.getParameter("maxTicketsPerReservation"),
                "Saisissez un nombre maximal de billets valide.");
        int reservationCutoff = parseInt(request.getParameter("reservationCutoffHours"),
                "Saisissez un délai limite de réservation valide (en heures).");
        int cancellationCutoff = parseInt(request.getParameter("cancellationCutoffHours"),
                "Saisissez un délai limite d’annulation valide (en heures).");
        int counterMaxTickets = parseInt(request.getParameter("counterMaxTicketsPerOperation"),
                "Saisissez un nombre maximal de billets valide pour le guichet.");
        int invitationValidityHours = parseInt(request.getParameter("invitationValidityHours"),
                "Saisissez une durée maximale de validité valide pour les invitations.");
        int invitationMaxUses = parseInt(request.getParameter("invitationMaxUses"),
                "Saisissez un nombre maximal d’utilisations valide pour les invitations.");
        boolean priorityBookingEnabled = parseBoolean(request.getParameter("priorityBookingEnabled"));
        int priorityVipQuota = parseIntOrZero(request.getParameter("priorityVipQuota"),
                "Saisissez un quota VIP valide.");
        int priorityQuota = parseIntOrZero(request.getParameter("priorityQuota"),
                "Saisissez un quota Prioritaire valide.");
        int priorityWindowHours = parseIntOrZero(request.getParameter("priorityWindowHours"),
                "Saisissez un délai de libération des quotas valide (en heures).");

        boolean notificationsSectionPresent = request.getParameter("notificationsSectionPresent") != null;
        boolean notificationsEnabled = notificationsSectionPresent
                ? parseBoolean(request.getParameter("notificationsEnabled"))
                : true;
        boolean emailNotificationsEnabled = parseBoolean(request.getParameter("emailNotificationsEnabled"));
        boolean smsNotificationsEnabled = false;
        boolean bookingConfirmationNotifEnabled = notificationsSectionPresent
                ? parseBoolean(request.getParameter("bookingConfirmationNotifEnabled"))
                : true;
        boolean counterNotifEnabled = notificationsSectionPresent
                ? parseBoolean(request.getParameter("counterNotifEnabled"))
                : true;
        boolean invitationNotifEnabled = notificationsSectionPresent
                ? parseBoolean(request.getParameter("invitationNotifEnabled"))
                : true;
        boolean cancellationNotifEnabled = notificationsSectionPresent
                ? parseBoolean(request.getParameter("cancellationNotifEnabled"))
                : true;
        boolean eventChangeNotifEnabled = notificationsSectionPresent
                ? parseBoolean(request.getParameter("eventChangeNotifEnabled"))
                : true;
        boolean priorityNotifEnabled = parseBoolean(request.getParameter("priorityNotifEnabled"));
        boolean remindersEnabled = parseBoolean(request.getParameter("remindersEnabled"));
        int reminderHoursBefore = request.getParameter("reminderHoursBefore") != null
                ? parseIntOrZero(request.getParameter("reminderHoursBefore"),
                        "Saisissez un délai de rappel valide (en heures).")
                : 24;

        return new RuleUpdate(reservationsEnabled, maxTickets, reservationCutoff,
                cancellationsEnabled, cancellationCutoff,
                cancellationMode, cancellationReasonRequired, invitationCancellationsEnabled,
                refundPolicy, refundRatePercent,
                counterDistributionEnabled, counterMaxTickets,
                invitationsEnabled, invitationValidityHours, invitationMaxUses,
                priorityBookingEnabled, priorityVipQuota, priorityQuota, priorityWindowHours,
                notificationsEnabled, emailNotificationsEnabled, smsNotificationsEnabled,
                bookingConfirmationNotifEnabled, counterNotifEnabled, invitationNotifEnabled,
                cancellationNotifEnabled, eventChangeNotifEnabled, priorityNotifEnabled,
                remindersEnabled, reminderHoursBefore);
    }

    private static CancellationMode parseCancellationMode(String raw) {
        String trimmed = AdminWebHelper.trimToNull(raw);
        if (trimmed == null) return CancellationMode.AUTOMATIC;
        try {
            return CancellationMode.valueOf(trimmed);
        } catch (IllegalArgumentException invalid) {
            throw new IllegalArgumentException("Mode de traitement d’annulation invalide.");
        }
    }

    private static RefundPolicy parseRefundPolicy(String raw) {
        String trimmed = AdminWebHelper.trimToNull(raw);
        if (trimmed == null) return RefundPolicy.NONE;
        try {
            return RefundPolicy.valueOf(trimmed);
        } catch (IllegalArgumentException invalid) {
            throw new IllegalArgumentException("Politique de remboursement théorique invalide.");
        }
    }

    private static int parseIntOrZero(String raw, String errorMessage) {
        if (raw == null || raw.trim().isEmpty()) {
            return 0;
        }
        return parseInt(raw, errorMessage);
    }

    private static boolean parseBoolean(String value) {
        return "true".equalsIgnoreCase(value) || "on".equalsIgnoreCase(value) || "1".equals(value);
    }

    private static int parseInt(String raw, String errorMessage) {
        if (raw == null || raw.trim().isEmpty()) {
            throw new IllegalArgumentException(errorMessage);
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException invalid) {
            throw new IllegalArgumentException(errorMessage);
        }
    }

    public record EventRuleSummary(
            long id,
            String title,
            String categoryName,
            String date,
            String statusCode,
            String statusLabel,
            boolean customized,
            boolean reservationsEnabled,
            int maxTicketsPerReservation,
            int reservationCutoffHours,
            boolean cancellationsEnabled,
            int cancellationCutoffHours,
            String cancellationModeCode,
            String cancellationModeLabel,
            boolean cancellationReasonRequired,
            boolean invitationCancellationsEnabled,
            String refundPolicyCode,
            String refundPolicyLabel,
            int refundRatePercent,
            boolean counterDistributionEnabled,
            int counterMaxTicketsPerOperation,
            boolean invitationsEnabled,
            int invitationValidityHours,
            int invitationMaxUses,
            boolean priorityBookingEnabled,
            int priorityVipQuota,
            int priorityQuota,
            int priorityWindowHours,
            boolean notificationsEnabled,
            boolean emailNotificationsEnabled,
            boolean smsNotificationsEnabled,
            boolean bookingConfirmationNotifEnabled,
            boolean counterNotifEnabled,
            boolean invitationNotifEnabled,
            boolean cancellationNotifEnabled,
            boolean eventChangeNotifEnabled,
            boolean priorityNotifEnabled,
            boolean remindersEnabled,
            int reminderHoursBefore,
            int effectiveGlobalVipSeats,
            int effectiveGlobalPrioritySeats,
            int eventCapacity
    ) {
        public long getId() { return id; }
        public String getTitle() { return title; }
        public String getCategoryName() { return categoryName; }
        public String getDate() { return date; }
        public String getStatusCode() { return statusCode; }
        public String getStatusLabel() { return statusLabel; }
        public boolean isCustomized() { return customized; }
        public boolean isReservationsEnabled() { return reservationsEnabled; }
        public int getMaxTicketsPerReservation() { return maxTicketsPerReservation; }
        public int getReservationCutoffHours() { return reservationCutoffHours; }
        public boolean isCancellationsEnabled() { return cancellationsEnabled; }
        public int getCancellationCutoffHours() { return cancellationCutoffHours; }
        public String getCancellationModeCode() { return cancellationModeCode; }
        public String getCancellationModeLabel() { return cancellationModeLabel; }
        public boolean isCancellationReasonRequired() { return cancellationReasonRequired; }
        public boolean isInvitationCancellationsEnabled() { return invitationCancellationsEnabled; }
        public String getRefundPolicyCode() { return refundPolicyCode; }
        public String getRefundPolicyLabel() { return refundPolicyLabel; }
        public int getRefundRatePercent() { return refundRatePercent; }
        public boolean isCounterDistributionEnabled() { return counterDistributionEnabled; }
        public int getCounterMaxTicketsPerOperation() { return counterMaxTicketsPerOperation; }
        public boolean isInvitationsEnabled() { return invitationsEnabled; }
        public int getInvitationValidityHours() { return invitationValidityHours; }
        public int getInvitationMaxUses() { return invitationMaxUses; }
        public boolean isPriorityBookingEnabled() { return priorityBookingEnabled; }
        public int getPriorityVipQuota() { return priorityVipQuota; }
        public int getPriorityQuota() { return priorityQuota; }
        public int getPriorityWindowHours() { return priorityWindowHours; }
        public boolean isNotificationsEnabled() { return notificationsEnabled; }
        public boolean isEmailNotificationsEnabled() { return emailNotificationsEnabled; }
        public boolean isSmsNotificationsEnabled() { return smsNotificationsEnabled; }
        public boolean isBookingConfirmationNotifEnabled() { return bookingConfirmationNotifEnabled; }
        public boolean isCounterNotifEnabled() { return counterNotifEnabled; }
        public boolean isInvitationNotifEnabled() { return invitationNotifEnabled; }
        public boolean isCancellationNotifEnabled() { return cancellationNotifEnabled; }
        public boolean isEventChangeNotifEnabled() { return eventChangeNotifEnabled; }
        public boolean isPriorityNotifEnabled() { return priorityNotifEnabled; }
        public boolean isRemindersEnabled() { return remindersEnabled; }
        public int getReminderHoursBefore() { return reminderHoursBefore; }
        public int getEffectiveVipSeats() { return customized ? priorityVipQuota : effectiveGlobalVipSeats; }
        public int getEffectivePrioritySeats() { return customized ? priorityQuota : effectiveGlobalPrioritySeats; }
        public int getEventCapacity() { return eventCapacity; }
    }
}
