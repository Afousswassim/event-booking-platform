package com.eventbooking.controller;

import com.eventbooking.model.PriorityAssignment;
import com.eventbooking.model.PriorityLevel;
import com.eventbooking.model.Reservation;
import com.eventbooking.security.AuthSession;
import com.eventbooking.service.AdminDashboardService;
import com.eventbooking.service.EventService;
import com.eventbooking.service.PriorityService;
import com.eventbooking.service.ReservationService;
import jakarta.inject.Inject;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;

/**
 * Contrôleur administratif pour la gestion des priorités client (/admin/priorities).
 */
@WebServlet({"/admin/priorities", "/admin/priorities/*"})
public class AdminPriorityServlet extends HttpServlet {

    private static final String LIST_VIEW = "/WEB-INF/views/admin/priorities.jsp";
    private static final String FORM_VIEW = "/WEB-INF/views/admin/priority-form.jsp";
    private static final String DETAIL_VIEW = "/WEB-INF/views/admin/priority-detail.jsp";

    @Inject
    private PriorityService priorityService;

    @Inject
    private AdminDashboardService dashboardService;

    @Inject
    private EventService eventService;

    @Inject
    private ReservationService reservationService;

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        AdminWebHelper.preparePage(request, "priorities");
        String path = request.getPathInfo();

        if (path == null || "/".equals(path)) {
            showList(request, response);
            return;
        }
        if ("/new".equals(path)) {
            showCreateForm(request, response);
            return;
        }
        Long id = AdminWebHelper.pathId(path);
        if (id == null) {
            AdminWebHelper.forwardNotFound(request, response);
            return;
        }
        showDetail(request, response, id);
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
            case "assign" -> handleAssign(request, response);
            case "update" -> handleUpdate(request, response);
            case "delete" -> handleDelete(request, response);
            default -> response.sendError(HttpServletResponse.SC_BAD_REQUEST);
        }
    }

    private void showList(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        String query = AdminWebHelper.trimToNull(request.getParameter("q"));
        PriorityLevel level = parseLevel(request.getParameter("level"));
        String eventParam = AdminWebHelper.trimToNull(request.getParameter("eventId"));
        Long eventId = "0".equals(eventParam) ? Long.valueOf(0L) : AdminWebHelper.positiveId(eventParam);
        String stateParam = AdminWebHelper.trimToNull(request.getParameter("state"));
        Boolean activeOnly = "active".equals(stateParam) ? Boolean.TRUE
                : ("expired".equals(stateParam) ? Boolean.FALSE : null);

        LocalDateTime now = priorityService.now();
        List<PriorityAssignment> matching = priorityService.searchAssignments(query, level, eventId, activeOnly);
        List<PriorityRow> rows = AdminWebHelper.page(request, matching, "/admin/priorities",
                        "q", "level", "eventId", "state").stream().map(a -> toRow(a, now)).toList();

        List<PriorityAssignment> all = priorityService.searchAssignments(null, null, null, null);
        long activeVip = all.stream().filter(a -> !a.isExpired(now) && a.getLevel() == PriorityLevel.VIP).count();
        long activePriority = all.stream().filter(a -> !a.isExpired(now) && a.getLevel() == PriorityLevel.PRIORITY).count();
        long expiredCount = all.stream().filter(a -> a.isExpired(now)).count();

        request.setAttribute("assignments", rows);
        request.setAttribute("activeVipCount", activeVip);
        request.setAttribute("activePriorityCount", activePriority);
        request.setAttribute("expiredCount", expiredCount);
        request.setAttribute("events", eventService.getAllEvents());
        request.setAttribute("levels", PriorityLevel.values());
        request.setAttribute("query", query == null ? "" : query);
        request.setAttribute("selectedLevel", level != null ? level.name() : "");
        request.setAttribute("selectedEventFilter", eventParam == null ? "" : eventParam);
        request.setAttribute("selectedState", stateParam == null ? "" : stateParam);
        request.getRequestDispatcher(LIST_VIEW).forward(request, response);
    }

    private void showCreateForm(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        Long clientId = AdminWebHelper.positiveId(request.getParameter("clientId"));
        Long eventId = AdminWebHelper.positiveId(request.getParameter("eventId"));
        request.setAttribute("clients", dashboardService.getClients());
        request.setAttribute("events", eventService.getAllEvents());
        request.setAttribute("selectedClientId", clientId);
        request.setAttribute("selectedEventId", eventId);
        request.setAttribute("selectedLevel", PriorityLevel.PRIORITY.name());
        request.setAttribute("expiresAt", "");
        request.setAttribute("note", "");
        request.getRequestDispatcher(FORM_VIEW).forward(request, response);
    }

    private void showDetail(HttpServletRequest request, HttpServletResponse response, Long id)
            throws ServletException, IOException {
        PriorityAssignment assignment = priorityService.getAssignmentWithDetails(id);
        if (assignment == null) {
            AdminWebHelper.forwardNotFound(request, response);
            return;
        }
        LocalDateTime now = priorityService.now();
        Long clientId = assignment.getClient().getId();
        List<PriorityRow> clientAssignments = priorityService.getAssignmentsForClient(clientId).stream()
                .map(a -> toRow(a, now))
                .toList();
        List<Reservation> clientBookings = reservationService.getReservationsByUser(clientId).stream()
                .limit(10)
                .toList();

        request.setAttribute("assignment", toRow(assignment, now));
        request.setAttribute("expiresAtInput", AdminWebHelper.formatInputDateTime(assignment.getExpiresAt()));
        request.setAttribute("clientAssignments", clientAssignments);
        request.setAttribute("clientBookings", clientBookings);
        request.getRequestDispatcher(DETAIL_VIEW).forward(request, response);
    }

    private void handleAssign(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        var identity = AuthSession.identity(request.getSession(false));
        Long clientId = AdminWebHelper.positiveId(request.getParameter("clientId"));
        String scope = AdminWebHelper.trimToNull(request.getParameter("scope"));
        Long eventId = "event".equals(scope) ? AdminWebHelper.positiveId(request.getParameter("eventId")) : null;
        PriorityLevel level = parseLevel(request.getParameter("level"));
        String expiresAtRaw = request.getParameter("expiresAt") != null ? request.getParameter("expiresAt") : "";
        String note = request.getParameter("note") != null ? request.getParameter("note") : "";

        try {
            if ("event".equals(scope) && eventId == null) {
                throw new IllegalArgumentException("Sélectionnez un événement pour une attribution spécifique.");
            }
            LocalDateTime expiresAt = parseDateTime(expiresAtRaw);
            PriorityAssignment saved = priorityService.assignPriority(
                    identity.id(), clientId, eventId, level, expiresAt, note);
            AdminWebHelper.flashSuccess(request,
                    "Priorité « " + saved.getLevel().getLabel() + " » enregistrée pour "
                            + saved.getClient().getNom() + ".");
            AdminWebHelper.seeOther(request, response, "/admin/priorities/" + saved.getId());
        } catch (IllegalArgumentException | IllegalStateException failure) {
            AdminWebHelper.preparePage(request, "priorities");
            response.setStatus(failure instanceof IllegalStateException
                    ? HttpServletResponse.SC_CONFLICT
                    : HttpServletResponse.SC_BAD_REQUEST);
            request.setAttribute("clients", dashboardService.getClients());
            request.setAttribute("events", eventService.getAllEvents());
            request.setAttribute("selectedClientId", clientId);
            request.setAttribute("selectedEventId", eventId);
            request.setAttribute("selectedLevel", level != null ? level.name() : PriorityLevel.PRIORITY.name());
            request.setAttribute("expiresAt", expiresAtRaw);
            request.setAttribute("note", note);
            request.setAttribute("formError", failure.getMessage());
            request.getRequestDispatcher(FORM_VIEW).forward(request, response);
        }
    }

    private void handleUpdate(HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        var identity = AuthSession.identity(request.getSession(false));
        Long id = AdminWebHelper.positiveId(request.getParameter("id"));
        if (id == null) {
            AdminWebHelper.forwardNotFound(request, response);
            return;
        }
        PriorityLevel level = parseLevel(request.getParameter("level"));
        String expiresAtRaw = request.getParameter("expiresAt") != null ? request.getParameter("expiresAt") : "";
        String note = request.getParameter("note") != null ? request.getParameter("note") : "";
        try {
            LocalDateTime expiresAt = parseDateTime(expiresAtRaw);
            PriorityAssignment updated = priorityService.updateAssignment(identity.id(), id, level, expiresAt, note);
            AdminWebHelper.flashSuccess(request,
                    "Attribution mise à jour au niveau « " + updated.getLevel().getLabel() + " ».");
        } catch (IllegalArgumentException | IllegalStateException failure) {
            AdminWebHelper.flashError(request, failure.getMessage());
        }
        AdminWebHelper.seeOther(request, response, "/admin/priorities/" + id);
    }

    private void handleDelete(HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        var identity = AuthSession.identity(request.getSession(false));
        Long id = AdminWebHelper.positiveId(request.getParameter("id"));
        if (id == null) {
            AdminWebHelper.forwardNotFound(request, response);
            return;
        }
        try {
            boolean removed = priorityService.removeAssignment(identity.id(), id);
            if (removed) {
                AdminWebHelper.flashSuccess(request,
                        "Attribution retirée. Les réservations déjà confirmées conservent leur historique.");
            } else {
                AdminWebHelper.flashError(request, "Attribution introuvable.");
            }
        } catch (IllegalArgumentException | IllegalStateException failure) {
            AdminWebHelper.flashError(request, failure.getMessage());
        }
        AdminWebHelper.seeOther(request, response, "/admin/priorities");
    }

    private static PriorityRow toRow(PriorityAssignment p, LocalDateTime now) {
        boolean expired = p.isExpired(now);
        return new PriorityRow(
                p.getId() != null ? p.getId() : 0L,
                p.getClient() != null && p.getClient().getId() != null ? p.getClient().getId() : 0L,
                p.getClient() != null ? p.getClient().getNom() : "",
                p.getClient() != null ? p.getClient().getEmail() : "",
                p.getLevel().name(),
                p.getLevel().getLabel(),
                p.isGlobal(),
                p.getEvent() != null && p.getEvent().getId() != null ? p.getEvent().getId() : 0L,
                p.getEvent() != null ? p.getEvent().getTitre() : "Tous les événements (Global)",
                p.getAssignedBy() != null ? p.getAssignedBy().getNom() : "",
                AdminWebHelper.formatDateTime(p.getAssignedAt()),
                p.getExpiresAt() != null ? AdminWebHelper.formatDateTime(p.getExpiresAt()) : "Sans expiration",
                expired,
                p.getNote() != null ? p.getNote() : ""
        );
    }

    private static PriorityLevel parseLevel(String raw) {
        String trimmed = AdminWebHelper.trimToNull(raw);
        if (trimmed == null) return null;
        try {
            return PriorityLevel.valueOf(trimmed);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private static LocalDateTime parseDateTime(String raw) {
        String trimmed = AdminWebHelper.trimToNull(raw);
        if (trimmed == null) return null;
        try {
            return LocalDateTime.parse(trimmed);
        } catch (DateTimeParseException invalid) {
            throw new IllegalArgumentException("Format de date d’expiration invalide.");
        }
    }

    public record PriorityRow(
            long id,
            long clientId,
            String clientName,
            String clientEmail,
            String levelCode,
            String levelLabel,
            boolean global,
            long eventId,
            String scopeLabel,
            String adminName,
            String assignedAt,
            String expiresAt,
            boolean expired,
            String note
    ) {
        public long getId() { return id; }
        public long getClientId() { return clientId; }
        public String getClientName() { return clientName; }
        public String getClientEmail() { return clientEmail; }
        public String getLevelCode() { return levelCode; }
        public String getLevelLabel() { return levelLabel; }
        public boolean isGlobal() { return global; }
        public long getEventId() { return eventId; }
        public String getScopeLabel() { return scopeLabel; }
        public String getAdminName() { return adminName; }
        public String getAssignedAt() { return assignedAt; }
        public String getExpiresAt() { return expiresAt; }
        public boolean isExpired() { return expired; }
        public String getNote() { return note; }
    }
}
