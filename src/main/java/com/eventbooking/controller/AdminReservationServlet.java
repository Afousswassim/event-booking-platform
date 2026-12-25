package com.eventbooking.controller;

import com.eventbooking.model.CancellationRequest;
import com.eventbooking.model.CancellationStatus;
import com.eventbooking.model.PriorityLevel;
import com.eventbooking.model.Reservation;
import com.eventbooking.model.ReservationSource;
import com.eventbooking.model.ReservationStatus;
import com.eventbooking.model.Ticket;
import com.eventbooking.model.TicketStatus;
import com.eventbooking.security.AuthSession;
import com.eventbooking.service.AdminDashboardService;
import com.eventbooking.service.BookingRulesService;
import com.eventbooking.service.CancellationService;
import com.eventbooking.service.EventService;
import com.eventbooking.service.ReservationService;
import com.eventbooking.service.TicketService;
import jakarta.inject.Inject;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;

/**
 * Contrôleur de suivi administratif des réservations et billets (/admin/reservations).
 */
@WebServlet({"/admin/reservations", "/admin/reservations/*"})
public class AdminReservationServlet extends HttpServlet {

    private static final String LIST_VIEW = "/WEB-INF/views/admin/reservations.jsp";
    private static final String DETAIL_VIEW = "/WEB-INF/views/admin/reservation-detail.jsp";

    @Inject
    private ReservationService reservationService;

    @Inject
    private TicketService ticketService;

    @Inject
    private EventService eventService;

    @Inject
    private AdminDashboardService dashboardService;

    @Inject
    private CancellationService cancellationService;

    @Inject
    private BookingRulesService rulesService;

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        AdminWebHelper.preparePage(request, "reservations");
        String path = request.getPathInfo();

        if (path != null && !path.equals("/")) {
            Long id = AdminWebHelper.pathId(path);
            if (id == null) {
                AdminWebHelper.forwardNotFound(request, response);
                return;
            }
            showDetail(request, response, id);
            return;
        }

        Long detailIdParam = AdminWebHelper.positiveId(request.getParameter("id"));
        if (detailIdParam != null) {
            showDetail(request, response, detailIdParam);
            return;
        }

        showList(request, response);
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        String action = AdminWebHelper.trimToNull(request.getParameter("action"));
        if (!"adminCancel".equals(action)) {
            response.sendError(HttpServletResponse.SC_BAD_REQUEST);
            return;
        }
        Long id = AdminWebHelper.positiveId(request.getParameter("id"));
        if (id == null) {
            AdminWebHelper.forwardNotFound(request, response);
            return;
        }
        var identity = AuthSession.identity(request.getSession(false));
        if (identity == null) {
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
            return;
        }
        if (!"yes".equals(request.getParameter("confirmed"))) {
            AdminWebHelper.flashError(request, "Cochez la confirmation explicite avant d’annuler cette réservation.");
            AdminWebHelper.seeOther(request, response, "/admin/reservations/" + id);
            return;
        }
        String reason = request.getParameter("reason");
        boolean allowOverride = "true".equalsIgnoreCase(request.getParameter("allowOverride"))
                || "on".equalsIgnoreCase(request.getParameter("allowOverride"));
        try {
            CancellationRequest req = cancellationService.adminCancelReservation(identity.id(), id, reason, allowOverride);
            AdminWebHelper.flashSuccess(request,
                    "Réservation EVT-" + id + " annulée administrativement (suivi ANN-" + req.getId() + ").");
        } catch (IllegalArgumentException | IllegalStateException failure) {
            AdminWebHelper.flashError(request, failure.getMessage());
        }
        AdminWebHelper.seeOther(request, response, "/admin/reservations/" + id);
    }

    private void showList(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        String query = AdminWebHelper.trimToNull(request.getParameter("q"));
        Long eventId = AdminWebHelper.positiveId(request.getParameter("eventId"));
        Long clientId = AdminWebHelper.positiveId(request.getParameter("clientId"));
        ReservationStatus status = parseStatus(request.getParameter("statut"));
        ReservationSource source = parseSource(request.getParameter("source"));
        PriorityLevel priorityLevel = parsePriority(request.getParameter("priority"));
        String cancelState = AdminWebHelper.trimToNull(request.getParameter("cancelState"));
        LocalDate dateFrom = parseDate(request.getParameter("dateFrom"));
        LocalDate dateTo = parseDate(request.getParameter("dateTo"));

        List<Reservation> matching = reservationService.searchReservations(
                query, eventId, clientId, status, source, priorityLevel, dateFrom, dateTo);
        Map<Long, CancellationRequest> latestByRes = cancellationService != null && !matching.isEmpty()
                ? cancellationService.getLatestByReservationIds(matching.stream().map(Reservation::getId).toList())
                : Map.of();

        List<Reservation> filtered = matching.stream()
                .filter(r -> {
                    if (cancelState == null) return true;
                    CancellationRequest cr = latestByRes.get(r.getId());
                    return switch (cancelState) {
                        case "PENDING" -> cr != null && cr.getStatus() == CancellationStatus.PENDING;
                        case "CANCELLED" -> r.getStatut() == ReservationStatus.ANNULEE;
                        case "REJECTED" -> cr != null && cr.getStatus() == CancellationStatus.REJECTED;
                        case "NONE" -> cr == null && r.getStatut() == ReservationStatus.CONFIRMEE;
                        default -> true;
                    };
                })
                .toList();

        List<ReservationRow> rows = AdminWebHelper.page(request, filtered, "/admin/reservations",
                        "q", "eventId", "clientId", "statut", "source", "priority", "cancelState", "dateFrom", "dateTo").stream()
                .map(r -> toReservationRow(r, latestByRes.get(r.getId())))
                .toList();

        long confirmedCount = filtered.stream().filter(r -> r.getStatut() == ReservationStatus.CONFIRMEE).count();
        long cancelledCount = filtered.stream().filter(r -> r.getStatut() == ReservationStatus.ANNULEE).count();
        int totalPlaces = filtered.stream()
                .filter(r -> r.getStatut() == ReservationStatus.CONFIRMEE)
                .mapToInt(Reservation::getQuantite)
                .sum();

        request.setAttribute("reservations", rows);
        request.setAttribute("confirmedCount", confirmedCount);
        request.setAttribute("cancelledCount", cancelledCount);
        request.setAttribute("totalPlaces", totalPlaces);
        request.setAttribute("events", eventService.getAllEvents());
        request.setAttribute("clients", dashboardService.getClients());
        request.setAttribute("statuses", ReservationStatus.values());
        request.setAttribute("sources", ReservationSource.values());
        request.setAttribute("priorities", PriorityLevel.values());
        request.setAttribute("query", query == null ? "" : query);
        request.setAttribute("selectedEventId", eventId);
        request.setAttribute("selectedClientId", clientId);
        request.setAttribute("selectedStatus", status != null ? status.name() : "");
        request.setAttribute("selectedSource", source != null ? source.name() : "");
        request.setAttribute("selectedPriority", priorityLevel != null ? priorityLevel.name() : "");
        request.setAttribute("selectedCancelState", cancelState != null ? cancelState : "");
        request.setAttribute("dateFrom", dateFrom != null ? dateFrom.toString() : "");
        request.setAttribute("dateTo", dateTo != null ? dateTo.toString() : "");
        request.getRequestDispatcher(LIST_VIEW).forward(request, response);
    }

    private void showDetail(HttpServletRequest request, HttpServletResponse response, Long id)
            throws ServletException, IOException {
        Reservation reservation = reservationService.getReservationWithDetails(id);
        if (reservation == null) {
            AdminWebHelper.forwardNotFound(request, response);
            return;
        }

        List<Ticket> tickets = ticketService.getTicketsByReservation(id);
        List<TicketRow> ticketRows = tickets.stream()
                .map(t -> new TicketRow(
                        t.getId(),
                        t.getCodeUnique(),
                        t.getStatut().name(),
                        AdminWebHelper.ticketStatusLabel(t.getStatut()),
                        AdminWebHelper.formatDateTime(t.getDateUtilisation())))
                .toList();

        boolean hasUsedTickets = tickets.stream().anyMatch(t -> t.getStatut() == TicketStatus.UTILISE);
        List<CancellationRequest> cancelHistory = cancellationService != null
                ? cancellationService.getHistoryForReservation(id)
                : List.of();
        CancellationRequest latestReq = cancelHistory.isEmpty() ? null : cancelHistory.getFirst();
        BookingRulesService.CancellationAvailability standardCheck = rulesService != null
                ? rulesService.checkCancellationAvailability(reservation, LocalDateTime.now())
                : new BookingRulesService.CancellationAvailability(true, null);

        request.setAttribute("reservation", toReservationRow(reservation, latestReq));
        request.setAttribute("tickets", ticketRows);
        request.setAttribute("cancellationHistory", cancelHistory.stream()
                .map(AdminCancellationServlet::toRow)
                .toList());
        request.setAttribute("hasUsedTickets", hasUsedTickets);
        request.setAttribute("canAdminCancel", reservation.getStatut() == ReservationStatus.CONFIRMEE && !hasUsedTickets);
        boolean stdAllowed = standardCheck == null || standardCheck.allowed();
        String stdReason = standardCheck != null && standardCheck.reason() != null ? standardCheck.reason() : "";
        request.setAttribute("standardRuleAllowed", stdAllowed);
        request.setAttribute("standardRuleReason", stdReason);
        request.getRequestDispatcher(DETAIL_VIEW).forward(request, response);
    }

    private static ReservationRow toReservationRow(Reservation r, CancellationRequest cr) {
        BigDecimal unitPrice = r.resolveUnitPrice();
        BigDecimal total = r.resolveTotalAmount();
        return new ReservationRow(
                r.getId() != null ? r.getId() : 0L,
                AdminWebHelper.formatDateTime(r.getDateReservation()),
                r.getQuantite(),
                AdminWebHelper.formatPriceLabel(unitPrice),
                AdminWebHelper.formatAmount(total),
                r.getStatut().name(),
                AdminWebHelper.reservationStatusLabel(r.getStatut()),
                r.getSource().name(),
                AdminWebHelper.sourceLabel(r.getSource()),
                r.getUser() != null && r.getUser().getId() != null ? r.getUser().getId() : 0L,
                r.getUser() != null,
                r.getDisplayBeneficiaryName(),
                r.getDisplayBeneficiaryEmail(),
                r.getBeneficiaryPhone() != null ? r.getBeneficiaryPhone() : "",
                r.getAgent() != null ? r.getAgent().getNom() : "",
                r.getInvitation() != null && r.getInvitation().getId() != null ? r.getInvitation().getId() : 0L,
                r.getInvitation() != null && r.getInvitation().getLabel() != null ? r.getInvitation().getLabel() : "",
                r.getPriorityLevel().name(),
                r.getPriorityLevel().getLabel(),
                AdminWebHelper.prioritySourceLabel(r.getPrioritySource()),
                r.getAllocatedVipPlaces(),
                r.getAllocatedPriorityPlaces(),
                r.getAllocatedPublicPlaces(),
                r.getEvent() != null && r.getEvent().getId() != null ? r.getEvent().getId() : 0L,
                r.getEvent() != null ? r.getEvent().getTitre() : "",
                r.getEvent() != null && r.getEvent().getCategory() != null ? r.getEvent().getCategory().getNom() : "",
                r.getEvent() != null ? AdminWebHelper.formatDateTime(r.getEvent().getDateDebut()) : "",
                r.getEvent() != null ? r.getEvent().getLieu() : "",
                r.getEvent() != null ? r.getEvent().getStatut().name() : "",
                r.getEvent() != null ? AdminWebHelper.eventStatusLabel(r.getEvent().getStatut()) : "",
                AdminWebHelper.formatDateTime(r.getCancelledAt()),
                r.getCancelledBy() != null ? r.getCancelledBy().getNom() : "",
                r.getCancellationReason() != null ? r.getCancellationReason() : "",
                cr != null && cr.getId() != null ? cr.getId() : 0L,
                cr != null ? cr.getStatus().name() : "",
                cr != null ? cr.getStatus().getLabel() : "",
                cr != null ? cr.getRefundStatus().name() : "",
                cr != null ? cr.getRefundStatus().getLabel() : ""
        );
    }

    private static ReservationSource parseSource(String raw) {
        String trimmed = AdminWebHelper.trimToNull(raw);
        if (trimmed == null) return null;
        try {
            return ReservationSource.valueOf(trimmed);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private static ReservationStatus parseStatus(String raw) {
        String trimmed = AdminWebHelper.trimToNull(raw);
        if (trimmed == null) return null;
        try {
            return ReservationStatus.valueOf(trimmed);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private static PriorityLevel parsePriority(String raw) {
        String trimmed = AdminWebHelper.trimToNull(raw);
        if (trimmed == null) return null;
        try {
            return PriorityLevel.valueOf(trimmed);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private static LocalDate parseDate(String raw) {
        String trimmed = AdminWebHelper.trimToNull(raw);
        if (trimmed == null) return null;
        try {
            return LocalDate.parse(trimmed);
        } catch (DateTimeParseException ignored) {
            return null;
        }
    }

    public record ReservationRow(
            long id,
            String bookedAt,
            int quantity,
            String unitPrice,
            String total,
            String statusCode,
            String statusLabel,
            String sourceCode,
            String sourceLabel,
            long clientId,
            boolean registeredClient,
            String clientName,
            String clientEmail,
            String beneficiaryPhone,
            String agentName,
            long invitationId,
            String invitationLabel,
            String priorityCode,
            String priorityLabel,
            String prioritySourceLabel,
            int allocatedVipPlaces,
            int allocatedPriorityPlaces,
            int allocatedPublicPlaces,
            long eventId,
            String eventTitle,
            String eventCategory,
            String eventDateTime,
            String eventVenue,
            String eventStatusCode,
            String eventStatusLabel,
            String cancelledAt,
            String cancelledByName,
            String cancellationReason,
            long cancellationRequestId,
            String cancellationStatusCode,
            String cancellationStatusLabel,
            String refundStatusCode,
            String refundStatusLabel
    ) {
        public long getId() { return id; }
        public String getBookedAt() { return bookedAt; }
        public int getQuantity() { return quantity; }
        public String getUnitPrice() { return unitPrice; }
        public String getTotal() { return total; }
        public String getStatusCode() { return statusCode; }
        public String getStatusLabel() { return statusLabel; }
        public String getSourceCode() { return sourceCode; }
        public String getSourceLabel() { return sourceLabel; }
        public long getClientId() { return clientId; }
        public boolean isRegisteredClient() { return registeredClient; }
        public String getClientName() { return clientName; }
        public String getClientEmail() { return clientEmail; }
        public String getBeneficiaryPhone() { return beneficiaryPhone; }
        public String getAgentName() { return agentName; }
        public long getInvitationId() { return invitationId; }
        public String getInvitationLabel() { return invitationLabel; }
        public String getPriorityCode() { return priorityCode; }
        public String getPriorityLabel() { return priorityLabel; }
        public String getPrioritySourceLabel() { return prioritySourceLabel; }
        public int getAllocatedVipPlaces() { return allocatedVipPlaces; }
        public int getAllocatedPriorityPlaces() { return allocatedPriorityPlaces; }
        public int getAllocatedPublicPlaces() { return allocatedPublicPlaces; }
        public long getEventId() { return eventId; }
        public String getEventTitle() { return eventTitle; }
        public String getEventCategory() { return eventCategory; }
        public String getEventDateTime() { return eventDateTime; }
        public String getEventVenue() { return eventVenue; }
        public String getEventStatusCode() { return eventStatusCode; }
        public String getEventStatusLabel() { return eventStatusLabel; }
        public String getCancelledAt() { return cancelledAt; }
        public String getCancelledByName() { return cancelledByName; }
        public String getCancellationReason() { return cancellationReason; }
        public long getCancellationRequestId() { return cancellationRequestId; }
        public String getCancellationStatusCode() { return cancellationStatusCode; }
        public String getCancellationStatusLabel() { return cancellationStatusLabel; }
        public String getRefundStatusCode() { return refundStatusCode; }
        public String getRefundStatusLabel() { return refundStatusLabel; }
    }

    public record TicketRow(long id, String code, String statusCode, String statusLabel, String usedAt) {
        public long getId() { return id; }
        public String getCode() { return code; }
        public String getStatusCode() { return statusCode; }
        public String getStatusLabel() { return statusLabel; }
        public String getUsedAt() { return usedAt; }
    }
}
