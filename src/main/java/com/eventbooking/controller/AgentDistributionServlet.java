package com.eventbooking.controller;

import com.eventbooking.model.Reservation;
import com.eventbooking.model.ReservationStatus;
import com.eventbooking.model.Ticket;
import com.eventbooking.security.AuthSession;
import com.eventbooking.service.EventService;
import com.eventbooking.service.ReservationService;
import com.eventbooking.service.TicketService;
import com.eventbooking.util.QrCodeService;
import jakarta.inject.Inject;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;

/**
 * Contrôleur de consultation et d'impression des distributions au guichet (/agent/distributions).
 */
@WebServlet({"/agent/distributions", "/agent/distributions/*"})
public class AgentDistributionServlet extends HttpServlet {

    private static final String LIST_VIEW = "/WEB-INF/views/agent/distributions.jsp";
    private static final String DETAIL_VIEW = "/WEB-INF/views/agent/distribution-detail.jsp";
    private static final String PRINT_VIEW = "/WEB-INF/views/agent/ticket-print.jsp";

    @Inject
    private ReservationService reservationService;

    @Inject
    private TicketService ticketService;

    @Inject
    private EventService eventService;

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        AdminWebHelper.preparePage(request, "distributions");
        request.setAttribute("agentTab", "distributions");

        var identity = AuthSession.identity(request.getSession(false));
        long agentId = identity.id();

        String qrParam = request.getParameter("qr");
        if (qrParam != null) {
            streamTicketQr(response, agentId, AdminWebHelper.positiveId(qrParam));
            return;
        }

        String printParam = request.getParameter("printTicket");
        if (printParam != null) {
            showSinglePrintableTicket(request, response, agentId, AdminWebHelper.positiveId(printParam));
            return;
        }

        String path = request.getPathInfo();
        if (path != null && !path.equals("/")) {
            Long id = AdminWebHelper.pathId(path);
            if (id == null) {
                AdminWebHelper.forwardNotFound(request, response);
                return;
            }
            showDetail(request, response, agentId, id);
            return;
        }

        Long idParam = AdminWebHelper.positiveId(request.getParameter("id"));
        if (idParam != null) {
            showDetail(request, response, agentId, idParam);
            return;
        }

        showList(request, response, agentId);
    }

    private void showList(HttpServletRequest request, HttpServletResponse response, long agentId)
            throws ServletException, IOException {
        String query = AdminWebHelper.trimToNull(request.getParameter("q"));
        Long eventId = AdminWebHelper.positiveId(request.getParameter("eventId"));
        ReservationStatus status = parseStatus(request.getParameter("statut"));
        LocalDate dateFrom = parseDate(request.getParameter("dateFrom"));
        LocalDate dateTo = parseDate(request.getParameter("dateTo"));

        List<Reservation> matching = reservationService.searchDistributionsByAgent(
                agentId, query, eventId, status, dateFrom, dateTo);
        List<DistributionRow> rows = matching.stream()
                .map(AgentDistributionServlet::toRow)
                .toList();

        int totalTickets = matching.stream()
                .filter(r -> r.getStatut() == ReservationStatus.CONFIRMEE)
                .mapToInt(Reservation::getQuantite)
                .sum();

        request.setAttribute("distributions", rows);
        request.setAttribute("totalTickets", totalTickets);
        request.setAttribute("events", eventService.getAllEvents());
        request.setAttribute("query", query != null ? query : "");
        request.setAttribute("selectedEventId", eventId);
        request.setAttribute("selectedStatus", status != null ? status.name() : "");
        request.setAttribute("dateFrom", dateFrom != null ? dateFrom.toString() : "");
        request.setAttribute("dateTo", dateTo != null ? dateTo.toString() : "");
        request.getRequestDispatcher(LIST_VIEW).forward(request, response);
    }

    private void showDetail(HttpServletRequest request, HttpServletResponse response, long agentId, Long reservationId)
            throws ServletException, IOException {
        Reservation distribution = reservationService.getDistributionForAgent(reservationId, agentId);
        if (distribution == null) {
            AdminWebHelper.forwardNotFound(request, response);
            return;
        }

        List<Ticket> tickets = ticketService.getTicketsByReservation(reservationId);
        List<AgentTicketPass> passes = tickets.stream()
                .map(t -> toTicketPass(t, distribution))
                .toList();

        request.setAttribute("distribution", toRow(distribution));
        request.setAttribute("tickets", passes);
        request.setAttribute("justCreated", "1".equals(request.getParameter("created")));
        request.getRequestDispatcher(DETAIL_VIEW).forward(request, response);
    }

    private void showSinglePrintableTicket(HttpServletRequest request, HttpServletResponse response,
                                           long agentId, Long ticketId)
            throws ServletException, IOException {
        Ticket ticket = ticketId == null ? null : ticketService.getTicketForAgent(ticketId, agentId);
        if (ticket == null) {
            AdminWebHelper.forwardNotFound(request, response);
            return;
        }
        Reservation distribution = ticket.getReservation();
        request.setAttribute("distribution", toRow(distribution));
        request.setAttribute("pass", toTicketPass(ticket, distribution));
        request.getRequestDispatcher(PRINT_VIEW).forward(request, response);
    }

    private void streamTicketQr(HttpServletResponse response, long agentId, Long ticketId) throws IOException {
        Ticket ticket = ticketId == null ? null : ticketService.getTicketForAgent(ticketId, agentId);
        if (ticket == null) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        response.setContentType("image/png");
        QrCodeService.writePng(ticket.getCodeUnique(), response.getOutputStream());
    }

    private static DistributionRow toRow(Reservation r) {
        BigDecimal unitPrice = r.getEvent() != null && r.getEvent().getPrix() != null
                ? r.getEvent().getPrix() : BigDecimal.ZERO;
        BigDecimal total = unitPrice.multiply(BigDecimal.valueOf(r.getQuantite()));
        return new DistributionRow(
                r.getId() != null ? r.getId() : 0L,
                AdminWebHelper.formatDateTime(r.getDateReservation()),
                r.getQuantite(),
                AdminWebHelper.formatPriceLabel(unitPrice),
                AdminWebHelper.formatAmount(total),
                r.getStatut().name(),
                AdminWebHelper.reservationStatusLabel(r.getStatut()),
                r.getDisplayBeneficiaryName(),
                r.getDisplayBeneficiaryEmail(),
                r.getBeneficiaryPhone() != null ? r.getBeneficiaryPhone() : "",
                r.getUser() != null,
                r.getAgent() != null ? r.getAgent().getNom() : "",
                r.getEvent() != null && r.getEvent().getId() != null ? r.getEvent().getId() : 0L,
                r.getEvent() != null ? r.getEvent().getTitre() : "",
                r.getEvent() != null && r.getEvent().getCategory() != null ? r.getEvent().getCategory().getNom() : "",
                r.getEvent() != null ? AdminWebHelper.formatDate(r.getEvent().getDateDebut()) : "",
                r.getEvent() != null ? AdminWebHelper.formatTime(r.getEvent().getDateDebut()) : "",
                r.getEvent() != null ? r.getEvent().getLieu() : ""
        );
    }

    private static AgentTicketPass toTicketPass(Ticket ticket, Reservation distribution) {
        return new AgentTicketPass(
                ticket.getId() != null ? ticket.getId() : 0L,
                distribution.getId() != null ? distribution.getId() : 0L,
                ticket.getCodeUnique(),
                ticket.getStatut().name(),
                AdminWebHelper.ticketStatusLabel(ticket.getStatut()),
                AdminWebHelper.formatDateTime(ticket.getDateUtilisation()),
                distribution.getDisplayBeneficiaryName(),
                distribution.getEvent() != null ? distribution.getEvent().getTitre() : "",
                distribution.getEvent() != null && distribution.getEvent().getCategory() != null
                        ? distribution.getEvent().getCategory().getNom() : "",
                distribution.getEvent() != null ? AdminWebHelper.formatDate(distribution.getEvent().getDateDebut()) : "",
                distribution.getEvent() != null ? AdminWebHelper.formatTime(distribution.getEvent().getDateDebut()) : "",
                distribution.getEvent() != null ? distribution.getEvent().getLieu() : ""
        );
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

    private static LocalDate parseDate(String raw) {
        String trimmed = AdminWebHelper.trimToNull(raw);
        if (trimmed == null) return null;
        try {
            return LocalDate.parse(trimmed);
        } catch (DateTimeParseException ignored) {
            return null;
        }
    }

    public record DistributionRow(
            long id,
            String distributedAt,
            int quantity,
            String unitPrice,
            String total,
            String statusCode,
            String statusLabel,
            String beneficiaryName,
            String beneficiaryEmail,
            String beneficiaryPhone,
            boolean registeredClient,
            String agentName,
            long eventId,
            String eventTitle,
            String eventCategory,
            String eventDate,
            String eventTime,
            String eventVenue
    ) {
        public long getId() { return id; }
        public String getDistributedAt() { return distributedAt; }
        public int getQuantity() { return quantity; }
        public String getUnitPrice() { return unitPrice; }
        public String getTotal() { return total; }
        public String getStatusCode() { return statusCode; }
        public String getStatusLabel() { return statusLabel; }
        public String getBeneficiaryName() { return beneficiaryName; }
        public String getBeneficiaryEmail() { return beneficiaryEmail; }
        public String getBeneficiaryPhone() { return beneficiaryPhone; }
        public boolean isRegisteredClient() { return registeredClient; }
        public String getAgentName() { return agentName; }
        public long getEventId() { return eventId; }
        public String getEventTitle() { return eventTitle; }
        public String getEventCategory() { return eventCategory; }
        public String getEventDate() { return eventDate; }
        public String getEventTime() { return eventTime; }
        public String getEventVenue() { return eventVenue; }
    }

    public record AgentTicketPass(
            long id,
            long reservationId,
            String code,
            String statusCode,
            String statusLabel,
            String usedAt,
            String beneficiaryName,
            String eventTitle,
            String eventCategory,
            String eventDate,
            String eventTime,
            String eventVenue
    ) {
        public long getId() { return id; }
        public long getReservationId() { return reservationId; }
        public String getCode() { return code; }
        public String getStatusCode() { return statusCode; }
        public String getStatusLabel() { return statusLabel; }
        public String getUsedAt() { return usedAt; }
        public String getBeneficiaryName() { return beneficiaryName; }
        public String getEventTitle() { return eventTitle; }
        public String getEventCategory() { return eventCategory; }
        public String getEventDate() { return eventDate; }
        public String getEventTime() { return eventTime; }
        public String getEventVenue() { return eventVenue; }
    }
}
