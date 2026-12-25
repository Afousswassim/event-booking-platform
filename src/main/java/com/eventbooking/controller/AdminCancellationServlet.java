package com.eventbooking.controller;

import com.eventbooking.model.CancellationProcessingMode;
import com.eventbooking.model.CancellationRequest;
import com.eventbooking.model.CancellationStatus;
import com.eventbooking.model.PriorityLevel;
import com.eventbooking.model.RefundStatus;
import com.eventbooking.model.Reservation;
import com.eventbooking.model.ReservationSource;
import com.eventbooking.model.Ticket;
import com.eventbooking.model.TicketStatus;
import com.eventbooking.security.AuthSession;
import com.eventbooking.service.BookingRulesService;
import com.eventbooking.service.CancellationService;
import com.eventbooking.service.CancellationService.CancellationKpiSummary;
import com.eventbooking.service.EventService;
import com.eventbooking.service.TicketService;
import jakarta.inject.Inject;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;

/**
 * Contrôleur administratif pour le suivi des demandes d'annulation et des remboursements théoriques
 * (/admin/cancellations et /admin/cancellations/{id}).
 */
@WebServlet({"/admin/cancellations", "/admin/cancellations/*"})
public class AdminCancellationServlet extends HttpServlet {

    private static final String LIST_VIEW = "/WEB-INF/views/admin/cancellations.jsp";
    private static final String DETAIL_VIEW = "/WEB-INF/views/admin/cancellation-detail.jsp";

    @Inject
    private CancellationService cancellationService;

    @Inject
    private EventService eventService;

    @Inject
    private TicketService ticketService;

    @Inject
    private BookingRulesService rulesService;

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        AdminWebHelper.preparePage(request, "cancellations");
        String path = request.getPathInfo();
        if (path != null && !"/".equals(path)) {
            Long id = AdminWebHelper.pathId(path);
            if (id == null) {
                AdminWebHelper.forwardNotFound(request, response);
                return;
            }
            showDetail(request, response, id);
            return;
        }
        Long idParam = AdminWebHelper.positiveId(request.getParameter("id"));
        if (idParam != null) {
            showDetail(request, response, idParam);
            return;
        }
        showList(request, response);
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        var identity = AuthSession.identity(request.getSession(false));
        if (identity == null) {
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
            return;
        }
        String action = AdminWebHelper.trimToNull(request.getParameter("action"));
        Long id = AdminWebHelper.positiveId(request.getParameter("id"));
        if (action == null || id == null) {
            response.sendError(HttpServletResponse.SC_BAD_REQUEST);
            return;
        }

        switch (action) {
            case "approve" -> handleApprove(request, response, identity.id(), id);
            case "reject" -> handleReject(request, response, identity.id(), id);
            case "markRefund" -> handleMarkRefund(request, response, identity.id(), id);
            default -> response.sendError(HttpServletResponse.SC_BAD_REQUEST);
        }
    }

    private void showList(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        String query = AdminWebHelper.trimToNull(request.getParameter("q"));
        Long eventId = AdminWebHelper.positiveId(request.getParameter("eventId"));
        CancellationStatus status = parseEnum(request.getParameter("status"), CancellationStatus.class);
        CancellationProcessingMode mode = parseEnum(request.getParameter("mode"), CancellationProcessingMode.class);
        ReservationSource source = parseEnum(request.getParameter("source"), ReservationSource.class);
        RefundStatus refundStatus = parseEnum(request.getParameter("refundStatus"), RefundStatus.class);
        LocalDate dateFrom = parseDate(request.getParameter("dateFrom"));
        LocalDate dateTo = parseDate(request.getParameter("dateTo"));

        List<CancellationRequest> matching = cancellationService
                .searchRequests(query, eventId, status, mode, source, refundStatus, dateFrom, dateTo);
        List<CancellationRow> rows = AdminWebHelper.page(request, matching, "/admin/cancellations",
                        "q", "eventId", "status", "mode", "source", "refundStatus", "dateFrom", "dateTo").stream()
                .map(AdminCancellationServlet::toRow)
                .toList();

        CancellationKpiSummary kpi = cancellationService.getKpiSummary();

        request.setAttribute("requests", rows);
        request.setAttribute("kpi", kpi);
        request.setAttribute("totalRefundableFormatted", AdminWebHelper.formatAmount(kpi.totalRefundableAmount()));
        request.setAttribute("pendingRefundableFormatted", AdminWebHelper.formatAmount(kpi.pendingRefundableAmount()));
        request.setAttribute("events", eventService.getAllEvents());
        request.setAttribute("statuses", CancellationStatus.values());
        request.setAttribute("modes", CancellationProcessingMode.values());
        request.setAttribute("sources", ReservationSource.values());
        request.setAttribute("refundStatuses", RefundStatus.values());

        request.setAttribute("query", query != null ? query : "");
        request.setAttribute("selectedEventId", eventId);
        request.setAttribute("selectedStatus", status != null ? status.name() : "");
        request.setAttribute("selectedMode", mode != null ? mode.name() : "");
        request.setAttribute("selectedSource", source != null ? source.name() : "");
        request.setAttribute("selectedRefundStatus", refundStatus != null ? refundStatus.name() : "");
        request.setAttribute("dateFrom", dateFrom != null ? dateFrom.toString() : "");
        request.setAttribute("dateTo", dateTo != null ? dateTo.toString() : "");
        request.getRequestDispatcher(LIST_VIEW).forward(request, response);
    }

    private void showDetail(HttpServletRequest request, HttpServletResponse response, Long id)
            throws ServletException, IOException {
        CancellationRequest cr = cancellationService.getWithDetails(id);
        if (cr == null) {
            AdminWebHelper.forwardNotFound(request, response);
            return;
        }
        Reservation res = cr.getReservation();
        List<Ticket> tickets = res != null && res.getId() != null
                ? ticketService.getTicketsByReservation(res.getId())
                : List.of();
        long usedTicketsCount = tickets.stream().filter(t -> t.getStatut() == TicketStatus.UTILISE).count();

        var effectiveRules = cr.getEvent() != null
                ? rulesService.getEffectiveRules(cr.getEvent().getId())
                : rulesService.getGlobalRules();
        var ruleCheckNow = res != null
                ? rulesService.checkCancellationAvailability(res, LocalDateTime.now())
                : new BookingRulesService.CancellationAvailability(false, "Réservation introuvable.");

        List<AdminReservationServlet.TicketRow> ticketRows = tickets.stream()
                .map(t -> new AdminReservationServlet.TicketRow(
                        t.getId(),
                        t.getCodeUnique(),
                        t.getStatut().name(),
                        AdminWebHelper.ticketStatusLabel(t.getStatut()),
                        AdminWebHelper.formatDateTime(t.getDateUtilisation())))
                .toList();

        List<CancellationRow> historyForRes = res != null && res.getId() != null
                ? cancellationService.getHistoryForReservation(res.getId()).stream()
                        .map(AdminCancellationServlet::toRow)
                        .toList()
                : List.of();

        request.setAttribute("req", toRow(cr));
        request.setAttribute("tickets", ticketRows);
        request.setAttribute("usedTicketsCount", usedTicketsCount);
        request.setAttribute("effectiveRules", effectiveRules);
        request.setAttribute("ruleAllowedNow", ruleCheckNow.allowed());
        request.setAttribute("ruleReasonNow", ruleCheckNow.reason() != null ? ruleCheckNow.reason() : "");
        request.setAttribute("resHistory", historyForRes);
        request.getRequestDispatcher(DETAIL_VIEW).forward(request, response);
    }

    private void handleApprove(HttpServletRequest request, HttpServletResponse response, long adminId, Long id)
            throws IOException {
        if (!"yes".equals(request.getParameter("confirmed"))) {
            AdminWebHelper.flashError(request, "Cochez la confirmation explicite avant d’accepter cette demande.");
            AdminWebHelper.seeOther(request, response, "/admin/cancellations/" + id);
            return;
        }
        String comment = request.getParameter("adminComment");
        boolean allowOverride = "true".equalsIgnoreCase(request.getParameter("allowRuleOverride"))
                || "on".equalsIgnoreCase(request.getParameter("allowRuleOverride"));
        try {
            CancellationRequest updated = cancellationService.approveRequest(adminId, id, comment, allowOverride);
            if (updated.getStatus() == CancellationStatus.EXPIRED) {
                AdminWebHelper.flashError(request,
                        "Demande ANN-" + id + " marquée comme expirée (non traitable) : " + updated.getAdminComment());
            } else {
                AdminWebHelper.flashSuccess(request,
                        "Demande ANN-" + id + " acceptée : la réservation EVT-" + updated.getReservation().getId()
                                + " a été annulée et les places libérées.");
            }
        } catch (IllegalArgumentException | IllegalStateException failure) {
            AdminWebHelper.flashError(request, failure.getMessage());
        }
        AdminWebHelper.seeOther(request, response, "/admin/cancellations/" + id);
    }

    private void handleReject(HttpServletRequest request, HttpServletResponse response, long adminId, Long id)
            throws IOException {
        if (!"yes".equals(request.getParameter("confirmed"))) {
            AdminWebHelper.flashError(request, "Cochez la confirmation explicite avant de refuser cette demande.");
            AdminWebHelper.seeOther(request, response, "/admin/cancellations/" + id);
            return;
        }
        String comment = request.getParameter("adminComment");
        try {
            cancellationService.rejectRequest(adminId, id, comment);
            AdminWebHelper.flashSuccess(request,
                    "Demande ANN-" + id + " refusée : la réservation reste confirmée et ses billets demeurent valides.");
        } catch (IllegalArgumentException | IllegalStateException failure) {
            AdminWebHelper.flashError(request, failure.getMessage());
        }
        AdminWebHelper.seeOther(request, response, "/admin/cancellations/" + id);
    }

    private void handleMarkRefund(HttpServletRequest request, HttpServletResponse response, long adminId, Long id)
            throws IOException {
        String ref = request.getParameter("refundReference");
        String note = request.getParameter("refundNote");
        try {
            cancellationService.markManualRefund(adminId, id, ref, note);
            AdminWebHelper.flashSuccess(request,
                    "Traitement manuel du remboursement théorique déclaré pour ANN-" + id + ".");
        } catch (IllegalArgumentException | IllegalStateException failure) {
            AdminWebHelper.flashError(request, failure.getMessage());
        }
        AdminWebHelper.seeOther(request, response, "/admin/cancellations/" + id);
    }

    static CancellationRow toRow(CancellationRequest c) {
        Reservation res = c.getReservation();
        ReservationSource src = res != null && res.getSource() != null ? res.getSource() : ReservationSource.ONLINE;
        PriorityLevel prio = res != null && res.getPriorityLevel() != null ? res.getPriorityLevel() : PriorityLevel.STANDARD;
        return new CancellationRow(
                c.getId() != null ? c.getId() : 0L,
                res != null && res.getId() != null ? res.getId() : 0L,
                c.getEvent() != null && c.getEvent().getId() != null ? c.getEvent().getId() : 0L,
                c.getEvent() != null ? c.getEvent().getTitre() : "",
                c.getEvent() != null ? AdminWebHelper.formatDateTime(c.getEvent().getDateDebut()) : "",
                c.getEvent() != null ? c.getEvent().getStatut().name() : "",
                c.getEvent() != null ? AdminWebHelper.eventStatusLabel(c.getEvent().getStatut()) : "",
                c.getDisplayBeneficiaryName(),
                c.getDisplayBeneficiaryEmail(),
                res != null && res.getBeneficiaryPhone() != null ? res.getBeneficiaryPhone() : "",
                res != null && res.getUser() != null,
                res != null ? res.getQuantite() : 0,
                res != null ? res.getAllocatedVipPlaces() : 0,
                res != null ? res.getAllocatedPriorityPlaces() : 0,
                res != null ? res.getAllocatedPublicPlaces() : 0,
                src.name(),
                AdminWebHelper.sourceLabel(src),
                prio.name(),
                prio.getLabel(),
                c.getMode().name(),
                c.getMode().getLabel(),
                c.getStatus().name(),
                c.getStatus().getLabel(),
                AdminWebHelper.formatDateTime(c.getCreatedAt()),
                c.getClientReason() != null ? c.getClientReason() : "",
                c.isAdminOverride(),
                c.getOverrideReason() != null ? c.getOverrideReason() : "",
                c.getProcessedByUser() != null ? c.getProcessedByUser().getNom() : "",
                AdminWebHelper.formatDateTime(c.getProcessedAt()),
                c.getAdminComment() != null ? c.getAdminComment() : "",
                AdminWebHelper.formatAmount(c.getInitialAmount()),
                c.getAppliedRefundPercent(),
                AdminWebHelper.formatAmount(c.getRefundableAmount()),
                AdminWebHelper.formatAmount(c.getNonRefundableAmount()),
                c.getRefundStatus().name(),
                c.getRefundStatus().getLabel(),
                c.getRefundReference() != null ? c.getRefundReference() : "",
                c.getRefundNote() != null ? c.getRefundNote() : "",
                c.getRefundUpdatedByUser() != null ? c.getRefundUpdatedByUser().getNom() : "",
                AdminWebHelper.formatDateTime(c.getRefundUpdatedAt())
        );
    }

    private static <E extends Enum<E>> E parseEnum(String raw, Class<E> enumType) {
        String trimmed = AdminWebHelper.trimToNull(raw);
        if (trimmed == null) return null;
        try {
            return Enum.valueOf(enumType, trimmed);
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

    public record CancellationRow(
            long id,
            long reservationId,
            long eventId,
            String eventTitle,
            String eventDateTime,
            String eventStatusCode,
            String eventStatusLabel,
            String beneficiaryName,
            String beneficiaryEmail,
            String beneficiaryPhone,
            boolean registeredClient,
            int quantity,
            int allocatedVipPlaces,
            int allocatedPriorityPlaces,
            int allocatedPublicPlaces,
            String sourceCode,
            String sourceLabel,
            String priorityCode,
            String priorityLabel,
            String modeCode,
            String modeLabel,
            String statusCode,
            String statusLabel,
            String createdAt,
            String clientReason,
            boolean adminOverride,
            String overrideReason,
            String processedByName,
            String processedAt,
            String adminComment,
            String initialAmount,
            int appliedRefundPercent,
            String refundableAmount,
            String nonRefundableAmount,
            String refundStatusCode,
            String refundStatusLabel,
            String refundReference,
            String refundNote,
            String refundUpdatedByName,
            String refundUpdatedAt
    ) {
        public long getId() { return id; }
        public long getReservationId() { return reservationId; }
        public long getEventId() { return eventId; }
        public String getEventTitle() { return eventTitle; }
        public String getEventDateTime() { return eventDateTime; }
        public String getEventStatusCode() { return eventStatusCode; }
        public String getEventStatusLabel() { return eventStatusLabel; }
        public String getBeneficiaryName() { return beneficiaryName; }
        public String getBeneficiaryEmail() { return beneficiaryEmail; }
        public String getBeneficiaryPhone() { return beneficiaryPhone; }
        public boolean isRegisteredClient() { return registeredClient; }
        public int getQuantity() { return quantity; }
        public int getAllocatedVipPlaces() { return allocatedVipPlaces; }
        public int getAllocatedPriorityPlaces() { return allocatedPriorityPlaces; }
        public int getAllocatedPublicPlaces() { return allocatedPublicPlaces; }
        public String getSourceCode() { return sourceCode; }
        public String getSourceLabel() { return sourceLabel; }
        public String getPriorityCode() { return priorityCode; }
        public String getPriorityLabel() { return priorityLabel; }
        public String getModeCode() { return modeCode; }
        public String getModeLabel() { return modeLabel; }
        public String getStatusCode() { return statusCode; }
        public String getStatusLabel() { return statusLabel; }
        public String getCreatedAt() { return createdAt; }
        public String getClientReason() { return clientReason; }
        public boolean isAdminOverride() { return adminOverride; }
        public String getOverrideReason() { return overrideReason; }
        public String getProcessedByName() { return processedByName; }
        public String getProcessedAt() { return processedAt; }
        public String getAdminComment() { return adminComment; }
        public String getInitialAmount() { return initialAmount; }
        public int getAppliedRefundPercent() { return appliedRefundPercent; }
        public String getRefundableAmount() { return refundableAmount; }
        public String getNonRefundableAmount() { return nonRefundableAmount; }
        public String getRefundStatusCode() { return refundStatusCode; }
        public String getRefundStatusLabel() { return refundStatusLabel; }
        public String getRefundReference() { return refundReference; }
        public String getRefundNote() { return refundNote; }
        public String getRefundUpdatedByName() { return refundUpdatedByName; }
        public String getRefundUpdatedAt() { return refundUpdatedAt; }
    }
}
