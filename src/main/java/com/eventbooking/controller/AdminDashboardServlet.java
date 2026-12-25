package com.eventbooking.controller;

import com.eventbooking.model.EventStatus;
import com.eventbooking.model.Reservation;
import com.eventbooking.service.AdminDashboardService;
import com.eventbooking.service.AdminDashboardService.ChartValue;
import com.eventbooking.service.AdminDashboardService.DashboardSnapshot;
import com.eventbooking.service.AdminDashboardService.EventStat;
import jakarta.inject.Inject;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.time.LocalDateTime;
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
        List<RecentReservationRow> recentRows = snapshot.recentReservations().stream()
                .limit(5)
                .map(AdminDashboardServlet::toRecentRow)
                .toList();

        request.setAttribute("snapshot", snapshot);
        request.setAttribute("cancellations", snapshot.cancellationOverview());
        request.setAttribute("upcomingEvents", upcomingRows);
        request.setAttribute("recentReservations", recentRows);
        LocalDateTime now = LocalDateTime.now();
        request.setAttribute("upcomingCount", snapshot.eventStats().stream()
                .filter(event -> event.statut() == EventStatus.PUBLIE && !event.dateDebut().isBefore(now)).count());
        addChart(request, "trend", dashboardService.getReservationTrend());
        addChart(request, "channels", List.of(
                new ChartValue("En ligne", snapshot.onlineReservations()),
                new ChartValue("Guichet", snapshot.counterDistributions()),
                new ChartValue("Invitation", snapshot.invitationReservations())));
        request.getRequestDispatcher(DASHBOARD_VIEW).forward(request, response);
    }

    private static void addChart(HttpServletRequest request, String key, List<ChartValue> values) {
        request.setAttribute(key, values);
        request.setAttribute(key + "Max", Math.max(1, values.stream().mapToLong(ChartValue::count).max().orElse(0)));
    }

    private static EventMetricRow toEventMetricRow(EventStat stat) {
        return new EventMetricRow(stat.eventId(), stat.titre(), AdminWebHelper.formatDate(stat.dateDebut()),
                AdminWebHelper.formatTime(stat.dateDebut()), stat.lieu(), EventServlet.imageFor(stat.titre(), stat.category()),
                stat.statut().name(), AdminWebHelper.eventStatusLabel(stat.statut()));
    }

    private static RecentReservationRow toRecentRow(Reservation reservation) {
        return new RecentReservationRow(reservation.getId(), reservation.getDisplayBeneficiaryName(),
                reservation.getEvent().getTitre(), reservation.getQuantite(),
                reservation.getStatut().name(), AdminWebHelper.reservationStatusLabel(reservation.getStatut()),
                AdminWebHelper.sourceLabel(reservation.getSource()));
    }

    public record EventMetricRow(long id, String title, String date, String time, String venue,
                                 String image, String statusCode, String statusLabel) {
        public long getId() { return id; }
        public String getTitle() { return title; }
        public String getDate() { return date; }
        public String getTime() { return time; }
        public String getVenue() { return venue; }
        public String getImage() { return image; }
        public String getStatusCode() { return statusCode; }
        public String getStatusLabel() { return statusLabel; }
    }

    public record RecentReservationRow(long id, String clientName, String eventTitle, int quantity,
                                       String statusCode, String statusLabel, String sourceLabel) {
        public long getId() { return id; }
        public String getClientName() { return clientName; }
        public String getEventTitle() { return eventTitle; }
        public int getQuantity() { return quantity; }
        public String getStatusCode() { return statusCode; }
        public String getStatusLabel() { return statusLabel; }
        public String getSourceLabel() { return sourceLabel; }
    }
}
