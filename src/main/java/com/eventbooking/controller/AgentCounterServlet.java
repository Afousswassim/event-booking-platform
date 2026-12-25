package com.eventbooking.controller;

import com.eventbooking.model.Event;
import com.eventbooking.model.Reservation;
import com.eventbooking.repository.ReservationRepository.QuotaUsageSummary;
import com.eventbooking.security.AuthSession;
import com.eventbooking.service.AgentDashboardService;
import com.eventbooking.service.AgentDashboardService.ClientOption;
import com.eventbooking.service.AgentDashboardService.CounterEventOption;
import com.eventbooking.service.BookingRulesService;
import com.eventbooking.service.BookingRulesService.EffectiveBookingRules;
import com.eventbooking.service.EventService;
import com.eventbooking.service.PriorityService;
import com.eventbooking.service.PriorityService.EventQuotaState;
import com.eventbooking.service.ReservationService;
import jakarta.inject.Inject;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import java.io.IOException;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;

/**
 * Contrôleur de distribution de tickets au guichet (/agent/counter).
 */
@WebServlet("/agent/counter")
public class AgentCounterServlet extends HttpServlet {

    private static final String VIEW = "/WEB-INF/views/agent/counter.jsp";
    private static final String COUNTER_STATE = AgentCounterServlet.class.getName() + ".tokens";

    @Inject
    private AgentDashboardService agentDashboardService;

    @Inject
    private EventService eventService;

    @Inject
    private BookingRulesService rulesService;

    @Inject
    private ReservationService reservationService;

    @Inject
    private PriorityService priorityService;

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        AdminWebHelper.preparePage(request, "counter");
        request.setAttribute("agentTab", "counter");

        Long eventId = AdminWebHelper.positiveId(request.getParameter("eventId"));
        String clientQuery = AdminWebHelper.trimToNull(request.getParameter("clientQuery"));
        showCounter(request, response, eventId, clientQuery, "existing", null, "", "", "", 1, null, HttpServletResponse.SC_OK);
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        AdminWebHelper.preparePage(request, "counter");
        request.setAttribute("agentTab", "counter");

        HttpSession session = request.getSession(false);
        var identity = AuthSession.identity(session);

        String token = AdminWebHelper.trimToNull(request.getParameter("counterToken"));
        Long eventId = AdminWebHelper.positiveId(request.getParameter("eventId"));
        String beneficiaryType = "walkin".equals(request.getParameter("beneficiaryType")) ? "walkin" : "existing";
        Long clientUserId = "existing".equals(beneficiaryType)
                ? AdminWebHelper.positiveId(request.getParameter("clientUserId"))
                : null;
        String beneficiaryName = request.getParameter("beneficiaryName") != null ? request.getParameter("beneficiaryName") : "";
        String beneficiaryEmail = request.getParameter("beneficiaryEmail") != null ? request.getParameter("beneficiaryEmail") : "";
        String beneficiaryPhone = request.getParameter("beneficiaryPhone") != null ? request.getParameter("beneficiaryPhone") : "";
        String clientQuery = AdminWebHelper.trimToNull(request.getParameter("clientQuery"));
        Long count = AdminWebHelper.positiveId(request.getParameter("quantity"));
        int quantity = count != null ? count.intValue() : 1;

        synchronized (identity) {
            CounterState drafts = counterTokens(session);
            CounterDraft draft = token == null ? null : drafts.get(token);

            if (draft == null || !Long.valueOf(draft.eventId()).equals(eventId)) {
                showCounter(request, response, eventId, clientQuery, beneficiaryType, clientUserId,
                        beneficiaryName, beneficiaryEmail, beneficiaryPhone, quantity,
                        "Cette session de guichet a expiré. Vérifiez les informations avant de confirmer.",
                        HttpServletResponse.SC_CONFLICT);
                return;
            }

            if (draft.reservationId() != null) {
                AdminWebHelper.seeOther(request, response, "/agent/distributions/" + draft.reservationId() + "?created=1");
                return;
            }

            if (!"yes".equals(request.getParameter("confirmed"))) {
                showCounter(request, response, eventId, clientQuery, beneficiaryType, clientUserId,
                        beneficiaryName, beneficiaryEmail, beneficiaryPhone, quantity,
                        "Cochez la case de confirmation pour finaliser la distribution au guichet.",
                        HttpServletResponse.SC_BAD_REQUEST);
                return;
            }

            if ("existing".equals(beneficiaryType) && clientUserId == null) {
                showCounter(request, response, eventId, clientQuery, beneficiaryType, null,
                        beneficiaryName, beneficiaryEmail, beneficiaryPhone, quantity,
                        "Sélectionnez un client existant ou basculez vers le mode sans compte.",
                        HttpServletResponse.SC_BAD_REQUEST);
                return;
            }

            if (count == null || count > Integer.MAX_VALUE) {
                showCounter(request, response, eventId, clientQuery, beneficiaryType, clientUserId,
                        beneficiaryName, beneficiaryEmail, beneficiaryPhone, 1,
                        "Saisissez un nombre de billets valide.",
                        HttpServletResponse.SC_BAD_REQUEST);
                return;
            }

            try {
                Reservation created = reservationService.distribuerAuGuichet(
                        identity.id(),
                        eventId,
                        clientUserId,
                        beneficiaryName,
                        beneficiaryEmail,
                        beneficiaryPhone,
                        quantity
                );
                drafts.put(token, new CounterDraft(eventId, created.getId()));
                AdminWebHelper.flashSuccess(request,
                        "Distribution EVT-" + created.getId() + " confirmée (" + quantity + " billet(s) généré(s)).");
                AdminWebHelper.seeOther(request, response, "/agent/distributions/" + created.getId() + "?created=1");
            } catch (IllegalArgumentException | IllegalStateException failure) {
                int status = failure instanceof IllegalStateException
                        ? HttpServletResponse.SC_CONFLICT
                        : HttpServletResponse.SC_BAD_REQUEST;
                showCounter(request, response, eventId, clientQuery, beneficiaryType, clientUserId,
                        beneficiaryName, beneficiaryEmail, beneficiaryPhone, quantity,
                        failure.getMessage(), status);
            }
        }
    }

    private void showCounter(HttpServletRequest request, HttpServletResponse response, Long eventId,
                             String clientQuery, String beneficiaryType, Long clientUserId,
                             String beneficiaryName, String beneficiaryEmail, String beneficiaryPhone,
                             int quantity, String error, int status) throws ServletException, IOException {
        LocalDateTime now = LocalDateTime.now();
        List<CounterEventOption> options = agentDashboardService.getCounterEvents(now);
        List<AgentDashboardServlet.EventCounterRow> eventRows = options.stream()
                .map(ev -> new AgentDashboardServlet.EventCounterRow(
                        ev.id(), ev.titre(), ev.category(),
                        AdminWebHelper.formatDate(ev.dateDebut()),
                        AdminWebHelper.formatTime(ev.dateDebut()),
                        ev.lieu(),
                        AdminWebHelper.formatPriceLabel(ev.prix()),
                        ev.capacite(), ev.availablePlaces(),
                        ev.counterAllowed(), ev.unavailableReason(), ev.maxCounterTickets()))
                .toList();
        request.setAttribute("counterEvents", eventRows);

        if (eventId != null) {
            Event selected = eventService.getEventWithCategory(eventId);
            if (selected == null) {
                status = HttpServletResponse.SC_NOT_FOUND;
                error = "Événement introuvable.";
            } else {
                int remaining = eventService.getAvailablePlaces(eventId);
                EffectiveBookingRules effectiveRules = rulesService.getEffectiveRules(eventId);
                EventQuotaState quotaState = priorityService != null
                        ? priorityService.getQuotaState(selected, effectiveRules, now)
                        : PriorityService.computeQuotaState(
                                selected,
                                effectiveRules,
                                new QuotaUsageSummary(0, 0, 0),
                                Math.max(0, selected.getCapacite() - remaining),
                                now);
                var availability = rulesService.checkCounterAvailability(selected, remaining, now);
                EventDetailView detailView = new EventDetailView(
                        selected.getId(),
                        selected.getTitre(),
                        selected.getCategory() != null ? selected.getCategory().getNom() : "",
                        AdminWebHelper.formatDate(selected.getDateDebut()),
                        AdminWebHelper.formatTime(selected.getDateDebut()),
                        selected.getLieu(),
                        AdminWebHelper.formatPriceLabel(selected.getPrix()),
                        selected.getPrix() != null ? selected.getPrix().movePointRight(2).longValueExact() : 0L,
                        selected.getCapacite(),
                        remaining,
                        availability.allowed(),
                        availability.reason(),
                        availability.maxAllowedPerOrder()
                );
                request.setAttribute("selectedEvent", detailView);
                request.setAttribute("quotaState", quotaState);

                if (availability.allowed()) {
                    HttpSession session = request.getSession(false);
                    var identity = AuthSession.identity(session);
                    String token;
                    synchronized (identity) {
                        CounterState drafts = counterTokens(session);
                        token = drafts.entrySet().stream()
                                .filter(e -> e.getValue().isPendingFor(eventId))
                                .map(java.util.Map.Entry::getKey)
                                .findFirst()
                                .orElse(null);
                        if (token == null) {
                            if (drafts.size() >= 32) drafts.pollFirstEntry();
                            token = UUID.randomUUID().toString();
                            drafts.put(token, new CounterDraft(eventId, null));
                        }
                    }
                    int maximum = availability.maxAllowedPerOrder();
                    int selectedQty = Math.max(1, Math.min(quantity, maximum));
                    BigDecimal unitPrice = selected.getPrix() != null ? selected.getPrix() : BigDecimal.ZERO;

                    List<ClientOption> clientOptions = priorityService != null
                            ? agentDashboardService.searchClientsForEvent(clientQuery, eventId, quotaState)
                            : agentDashboardService.searchClients(clientQuery);

                    request.setAttribute("counterToken", token);
                    request.setAttribute("maximum", maximum);
                    request.setAttribute("quantity", selectedQty);
                    request.setAttribute("totalAmount", AdminWebHelper.formatAmount(unitPrice.multiply(BigDecimal.valueOf(selectedQty))));
                    request.setAttribute("clients", clientOptions);
                }
            }
        }

        request.setAttribute("clientQuery", clientQuery != null ? clientQuery : "");
        request.setAttribute("beneficiaryType", beneficiaryType);
        request.setAttribute("selectedClientId", clientUserId);
        request.setAttribute("beneficiaryName", beneficiaryName);
        request.setAttribute("beneficiaryEmail", beneficiaryEmail);
        request.setAttribute("beneficiaryPhone", beneficiaryPhone);
        request.setAttribute("counterError", error);
        response.setStatus(status);
        request.getRequestDispatcher(VIEW).forward(request, response);
    }

    private static CounterState counterTokens(HttpSession session) {
        if (session.getAttribute(COUNTER_STATE) instanceof CounterState state) {
            return state;
        }
        CounterState state = new CounterState();
        session.setAttribute(COUNTER_STATE, state);
        return state;
    }

    private static final class CounterState extends LinkedHashMap<String, CounterDraft> {
        private static final long serialVersionUID = 1L;
    }

    private record CounterDraft(long eventId, Long reservationId) implements Serializable {
        boolean isPendingFor(long targetEventId) {
            return reservationId == null && eventId == targetEventId;
        }
    }

    public record EventDetailView(
            long id,
            String title,
            String category,
            String date,
            String time,
            String venue,
            String unitPrice,
            long unitCents,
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
        public String getUnitPrice() { return unitPrice; }
        public long getUnitCents() { return unitCents; }
        public int getCapacity() { return capacity; }
        public int getAvailablePlaces() { return availablePlaces; }
        public boolean isCounterAllowed() { return counterAllowed; }
        public String getUnavailableReason() { return unavailableReason; }
        public int getMaxCounterTickets() { return maxCounterTickets; }
    }
}
