package com.eventbooking.controller;

import com.eventbooking.model.EventStatus;
import com.eventbooking.model.Reservation;
import com.eventbooking.model.ReservationStatus;
import com.eventbooking.service.AdminDashboardService;
import com.eventbooking.service.AdminDashboardService.DashboardSnapshot;
import com.eventbooking.service.AdminDashboardService.EventStat;
import jakarta.inject.Inject;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;

/**
 * Contrôleur du tableau de bord administrateur (/admin).
 */
@WebServlet("/admin")
public class AdminDashboardServlet extends HttpServlet {

    private static final String DASHBOARD_VIEW = "/WEB-INF/views/admin/dashboard.jsp";

    @Inject
    private AdminDashboardService dashboardService;

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        AdminWebHelper.preparePage(request, "dashboard");
        DashboardSnapshot snapshot = dashboardService.getSnapshot();

        List<EventMetricRow> upcomingRows = snapshot.upcomingEvents().stream()
                .map(AdminDashboardServlet::toEventMetricRow)
                .toList();
        List<EventMetricRow> eventStatRows = snapshot.eventStats().stream()
                .map(AdminDashboardServlet::toEventMetricRow)
                .toList();
        List<RecentReservationRow> recentRows = snapshot.recentReservations().stream()
                .map(AdminDashboardServlet::toRecentRow)
                .toList();

        long confirmedShare = snapshot.totalReservations() > 0
                ? Math.round((snapshot.confirmedReservations() * 100.0) / snapshot.totalReservations())
                : 0;
        long usedTicketShare = snapshot.totalTickets() > 0
                ? Math.round((snapshot.usedTickets() * 100.0) / snapshot.totalTickets())
                : 0;
        long validTicketShare = snapshot.totalTickets() > 0
                ? Math.round((snapshot.validTickets() * 100.0) / snapshot.totalTickets())
                : 0;

        request.setAttribute("snapshot", snapshot);
        request.setAttribute("cancellations", snapshot.cancellationOverview());
        request.setAttribute("totalRefundableFormatted", AdminWebHelper.formatAmount(snapshot.cancellationOverview().totalRefundableAmount()));
        request.setAttribute("pendingRefundableFormatted", AdminWebHelper.formatAmount(snapshot.cancellationOverview().pendingRefundableAmount()));
        request.setAttribute("upcomingEvents", upcomingRows);
        request.setAttribute("eventStats", eventStatRows);
        request.setAttribute("recentReservations", recentRows);
        request.setAttribute("confirmedShare", confirmedShare);
        request.setAttribute("usedTicketShare", usedTicketShare);
        request.setAttribute("validTicketShare", validTicketShare);
        request.getRequestDispatcher(DASHBOARD_VIEW).forward(request, response);
    }

    private static EventMetricRow toEventMetricRow(EventStat stat) {
        return new EventMetricRow(
                stat.eventId(),
                stat.titre(),
                stat.category(),
                AdminWebHelper.formatDate(stat.dateDebut()),
                AdminWebHelper.formatTime(stat.dateDebut()),
                stat.lieu(),
                stat.statut().name(),
                AdminWebHelper.eventStatusLabel(stat.statut()),
                stat.capacite(),
                stat.reservedPlaces(),
                stat.onlinePlaces(),
                stat.counterPlaces(),
                stat.invitationPlaces(),
                stat.availablePlaces(),
                stat.publicRemaining(),
                stat.protectedVipRemaining(),
                stat.protectedPriorityRemaining(),
                stat.fillRatePercent(),
                stat.confirmedReservations(),
                stat.ticketsGenerated(),
                stat.ticketsUsed(),
                AdminWebHelper.formatAmount(stat.revenue())
        );
    }

    private static RecentReservationRow toRecentRow(Reservation r) {
        BigDecimal total = r.getEvent() != null && r.getEvent().getPrix() != null
                ? r.getEvent().getPrix().multiply(BigDecimal.valueOf(r.getQuantite()))
                : BigDecimal.ZERO;
        return new RecentReservationRow(
                r.getId() != null ? r.getId() : 0L,
                r.getDisplayBeneficiaryName(),
                r.getDisplayBeneficiaryEmail(),
                r.getEvent() != null && r.getEvent().getId() != null ? r.getEvent().getId() : 0L,
                r.getEvent() != null ? r.getEvent().getTitre() : "",
                r.getQuantite(),
                AdminWebHelper.formatAmount(total),
                AdminWebHelper.formatDateTime(r.getDateReservation()),
                r.getStatut().name(),
                AdminWebHelper.reservationStatusLabel(r.getStatut()),
                r.getSource().name(),
                AdminWebHelper.sourceLabel(r.getSource())
        );
    }

    public record EventMetricRow(
            long id,
            String title,
            String category,
            String date,
            String time,
            String venue,
            String statusCode,
            String statusLabel,
            int capacity,
            long reservedPlaces,
            long onlinePlaces,
            long counterPlaces,
            long invitationPlaces,
            int availablePlaces,
            int publicRemaining,
            int protectedVipRemaining,
            int protectedPriorityRemaining,
            int fillRate,
            long confirmedReservations,
            long ticketsGenerated,
            long ticketsUsed,
            String revenue
    ) {
        public long getId() { return id; }
        public String getTitle() { return title; }
        public String getCategory() { return category; }
        public String getDate() { return date; }
        public String getTime() { return time; }
        public String getVenue() { return venue; }
        public String getStatusCode() { return statusCode; }
        public String getStatusLabel() { return statusLabel; }
        public int getCapacity() { return capacity; }
        public long getReservedPlaces() { return reservedPlaces; }
        public long getOnlinePlaces() { return onlinePlaces; }
        public long getCounterPlaces() { return counterPlaces; }
        public long getInvitationPlaces() { return invitationPlaces; }
        public int getAvailablePlaces() { return availablePlaces; }
        public int getPublicRemaining() { return publicRemaining; }
        public int getProtectedVipRemaining() { return protectedVipRemaining; }
        public int getProtectedPriorityRemaining() { return protectedPriorityRemaining; }
        public int getProtectedTotalRemaining() { return protectedVipRemaining + protectedPriorityRemaining; }
        public int getFillRate() { return fillRate; }
        public long getConfirmedReservations() { return confirmedReservations; }
        public long getTicketsGenerated() { return ticketsGenerated; }
        public long getTicketsUsed() { return ticketsUsed; }
        public String getRevenue() { return revenue; }
    }

    public record RecentReservationRow(
            long id,
            String clientName,
            String clientEmail,
            long eventId,
            String eventTitle,
            int quantity,
            String total,
            String bookedAt,
            String statusCode,
            String statusLabel,
            String sourceCode,
            String sourceLabel
    ) {
        public long getId() { return id; }
        public String getClientName() { return clientName; }
        public String getClientEmail() { return clientEmail; }
        public long getEventId() { return eventId; }
        public String getEventTitle() { return eventTitle; }
        public int getQuantity() { return quantity; }
        public String getTotal() { return total; }
        public String getBookedAt() { return bookedAt; }
        public String getStatusCode() { return statusCode; }
        public String getStatusLabel() { return statusLabel; }
        public String getSourceCode() { return sourceCode; }
        public String getSourceLabel() { return sourceLabel; }
    }
}
