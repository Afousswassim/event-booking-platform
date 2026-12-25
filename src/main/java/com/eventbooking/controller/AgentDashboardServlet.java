package com.eventbooking.controller;

import com.eventbooking.model.Reservation;
import com.eventbooking.security.AuthSession;
import com.eventbooking.service.AgentDashboardService;
import com.eventbooking.service.AgentDashboardService.AgentSnapshot;
import com.eventbooking.service.AgentDashboardService.CounterEventOption;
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
 * Contrôleur du tableau de bord de l'espace agent (/agent).
 */
@WebServlet("/agent")
public class AgentDashboardServlet extends HttpServlet {

    private static final String VIEW = "/WEB-INF/views/agent/dashboard.jsp";

    @Inject
    private AgentDashboardService agentDashboardService;

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        AdminWebHelper.preparePage(request, "dashboard");
        request.setAttribute("agentTab", "dashboard");

        var identity = AuthSession.identity(request.getSession(false));
        AgentSnapshot snapshot = agentDashboardService.getSnapshot(identity.id());

        List<RecentDistributionRow> recentRows = snapshot.recentDistributions().stream()
                .map(AgentDashboardServlet::toRecentRow)
                .toList();
        List<EventCounterRow> eventRows = snapshot.counterEvents().stream()
                .map(AgentDashboardServlet::toEventRow)
                .toList();

        request.setAttribute("snapshot", snapshot);
        request.setAttribute("recentDistributions", recentRows);
        request.setAttribute("counterEvents", eventRows);
        request.getRequestDispatcher(VIEW).forward(request, response);
    }

    private static RecentDistributionRow toRecentRow(Reservation r) {
        BigDecimal total = r.getEvent() != null && r.getEvent().getPrix() != null
                ? r.getEvent().getPrix().multiply(BigDecimal.valueOf(r.getQuantite()))
                : BigDecimal.ZERO;
        return new RecentDistributionRow(
                r.getId() != null ? r.getId() : 0L,
                r.getDisplayBeneficiaryName(),
                r.getUser() != null,
                r.getEvent() != null ? r.getEvent().getTitre() : "",
                r.getQuantite(),
                AdminWebHelper.formatAmount(total),
                AdminWebHelper.formatDateTime(r.getDateReservation()),
                r.getStatut().name(),
                AdminWebHelper.reservationStatusLabel(r.getStatut())
        );
    }

    private static EventCounterRow toEventRow(CounterEventOption ev) {
        return new EventCounterRow(
                ev.id(),
                ev.titre(),
                ev.category(),
                AdminWebHelper.formatDate(ev.dateDebut()),
                AdminWebHelper.formatTime(ev.dateDebut()),
                ev.lieu(),
                AdminWebHelper.formatPriceLabel(ev.prix()),
                ev.capacite(),
                ev.availablePlaces(),
                ev.counterAllowed(),
                ev.unavailableReason(),
                ev.maxCounterTickets()
        );
    }

    public record RecentDistributionRow(
            long id,
            String beneficiaryName,
            boolean registeredClient,
            String eventTitle,
            int quantity,
            String total,
            String distributedAt,
            String statusCode,
            String statusLabel
    ) {
        public long getId() { return id; }
        public String getBeneficiaryName() { return beneficiaryName; }
        public boolean isRegisteredClient() { return registeredClient; }
        public String getEventTitle() { return eventTitle; }
        public int getQuantity() { return quantity; }
        public String getTotal() { return total; }
        public String getDistributedAt() { return distributedAt; }
        public String getStatusCode() { return statusCode; }
        public String getStatusLabel() { return statusLabel; }
    }

    public record EventCounterRow(
            long id,
            String title,
            String category,
            String date,
            String time,
            String venue,
            String price,
            int capacity,
            int availablePlaces,
            boolean counterAllowed,
            String unavailableReason,
            int maxCounterTickets
    ) {
        public long getId() { return id; }
        public String getTitle() { return title; }
        public String getCategory() { return category; }
        public String getDate() { return date; }
        public String getTime() { return time; }
        public String getVenue() { return venue; }
        public String getPrice() { return price; }
        public String getImage() { return EventServlet.imageFor(title, category); }
        public int getCapacity() { return capacity; }
        public int getAvailablePlaces() { return availablePlaces; }
        public boolean isCounterAllowed() { return counterAllowed; }
        public String getUnavailableReason() { return unavailableReason; }
        public int getMaxCounterTickets() { return maxCounterTickets; }
    }
}
