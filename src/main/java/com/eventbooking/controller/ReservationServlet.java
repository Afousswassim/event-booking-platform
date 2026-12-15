package com.eventbooking.controller;

import com.eventbooking.model.CancellationMode;
import com.eventbooking.model.CancellationRequest;
import com.eventbooking.model.CancellationStatus;
import com.eventbooking.model.EventStatus;
import com.eventbooking.model.PriorityLevel;
import com.eventbooking.model.Reservation;
import com.eventbooking.model.ReservationSource;
import com.eventbooking.model.ReservationStatus;
import com.eventbooking.model.Role;
import com.eventbooking.model.Ticket;
import com.eventbooking.model.TicketStatus;
import com.eventbooking.repository.ReservationRepository.QuotaUsageSummary;
import com.eventbooking.security.AuthSession;
import com.eventbooking.service.BookingRulesService;
import com.eventbooking.service.CancellationService;
import com.eventbooking.service.EventService;
import com.eventbooking.service.PriorityService;
import com.eventbooking.service.PriorityService.EffectivePriority;
import com.eventbooking.service.PriorityService.EventQuotaState;
import com.eventbooking.service.ReservationService;
import com.eventbooking.service.TicketService;
import com.eventbooking.service.UserService;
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
import java.text.NumberFormat;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@WebServlet("/my-reservations")
public class ReservationServlet extends HttpServlet {
    private static final String HISTORY = "/WEB-INF/views/reservations.jsp";
    private static final String BOOKING = "/WEB-INF/views/booking.jsp";
    private static final String STATE = ReservationServlet.class.getName() + ".checkouts";

    @Inject
    private ReservationService reservations;

    @Inject
    private EventService events;

    @Inject
    private UserService users;

    @Inject
    private BookingRulesService bookingRules;

    @Inject
    private PriorityService priorities;

    @Inject
    private CancellationService cancellationService;

    @Inject
    private TicketService ticketService;

    private BookingRulesService rulesService() {
        return bookingRules != null ? bookingRules : new BookingRulesService();
    }

    private PriorityService priorityService() {
        return priorities != null ? priorities : new PriorityService();
    }

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        var session = request.getSession(false);
        var client = AuthSession.identity(session);
        consumeClientCancellationFlash(request, session);
        String confirmation = request.getParameter("confirmation");
        String event = request.getParameter("eventId");
        if (confirmation != null) {
            Checkout checkout;
            synchronized (client) {
                checkout = checkouts(session).get(confirmation);
            }
            if (checkout == null || checkout.receipt() == null) {
                response.setStatus(HttpServletResponse.SC_NOT_FOUND);
                request.setAttribute("bookingError", "Cette confirmation a expiré. Retrouvez vos réservations dans votre espace.");
            } else {
                request.setAttribute("receipt", checkout.receipt());
            }
            request.getRequestDispatcher(BOOKING).forward(request, response);
        } else if (event != null) {
            showCheckout(request, response, positiveId(event), 1, null, HttpServletResponse.SC_OK);
        } else if (request.getParameter("reservationId") != null) {
            showReservation(request, response, client.id(), positiveId(request.getParameter("reservationId")));
        } else {
            var now = LocalDateTime.now();
            var rules = rulesService();
            List<Reservation> ownList = reservations.getReservationsByUser(client.id());
            List<Long> ids = ownList.stream().map(Reservation::getId).toList();
            Map<Long, CancellationRequest> latestCancelMap = cancellationService != null
                    ? cancellationService.getLatestByReservationIds(ids) : Map.of();
            Set<Long> usedSet = ticketService != null
                    ? ticketService.findReservationIdsWithUsedTickets(ids) : Set.of();

            var bookings = ownList.stream()
                    .map(reservation -> BookingCard.from(reservation, now, rules,
                            latestCancelMap.get(reservation.getId()), usedSet.contains(reservation.getId())))
                    .sorted(Comparator.comparing(BookingCard::group).reversed()
                            .thenComparing(card -> card.group().equals("upcoming") ? card.event().start() : "")
                            .thenComparing(BookingCard::bookedAt, Comparator.reverseOrder()))
                    .toList();
            request.setAttribute("reservations", bookings);
            request.setAttribute("upcomingCount", bookings.stream().filter(card -> card.group().equals("upcoming")).count());
            request.setAttribute("finishedCount", bookings.stream().filter(card -> card.group().equals("finished")).count());
            request.setAttribute("cancelledCount", bookings.stream().filter(card -> card.group().equals("cancelled")).count());
            request.getRequestDispatcher(HISTORY).forward(request, response);
        }
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        var session = request.getSession(false);
        var client = AuthSession.identity(session);
        String cancellation = request.getParameter("cancelReservation");
        if (cancellation != null) {
            cancelReservation(request, response, client.id(), positiveId(cancellation));
            return;
        }
        var token = request.getParameter("checkoutToken");
        Long eventId = positiveId(request.getParameter("eventId"));
        Long count = positiveId(request.getParameter("quantity"));
        int maxAllowed = rulesService().getEffectiveRules(eventId).maxTicketsPerReservation();
        int quantity = count != null && count <= maxAllowed ? count.intValue() : 1;

        // All requests for this login share the identity object. A replay sees the stored receipt.
        synchronized (client) {
            var drafts = checkouts(session);
            var checkout = drafts.get(token);
            if (checkout == null || !Long.valueOf(checkout.eventId()).equals(eventId)) {
                showCheckout(request, response, eventId, quantity, "Cette session de réservation a expiré. Vérifiez les informations avant de confirmer.", 409);
                return;
            }
            if (checkout.receipt() != null) {
                redirectToReceipt(request, response, token);
                return;
            }
            if (count == null || count > maxAllowed || !"yes".equals(request.getParameter("confirmed"))) {
                showCheckout(request, response, eventId, quantity,
                        "Choisissez entre 1 et " + maxAllowed + " billet(s) et cochez la case de confirmation.", 400);
                return;
            }
            if (clientProfile(client.id()) == null) {
                showCheckout(request, response, eventId, quantity, null, 403);
                return;
            }
            try {
                var reservation = reservations.reserver(client.id(), eventId, quantity, checkout.price());
                var receipt = new Receipt(reservation.getId(), checkout.title(), quantity,
                        amount(checkout.price().multiply(BigDecimal.valueOf(quantity))));
                drafts.put(token, new Checkout(eventId, checkout.title(), checkout.price(), receipt));
            } catch (IllegalStateException | IllegalArgumentException unavailable) {
                String message = unavailable.getMessage() != null && !unavailable.getMessage().isBlank()
                        ? unavailable.getMessage()
                        : "La disponibilité ou le prix a changé. Vérifiez votre sélection avant de confirmer.";
                showCheckout(request, response, eventId, quantity, message, 409);
                return;
            }
            redirectToReceipt(request, response, token);
        }
    }

    private void showReservation(HttpServletRequest request, HttpServletResponse response, long clientId, Long id)
            throws ServletException, IOException {
        var reservation = id == null ? null : reservations.getReservationForClient(id, clientId);
        if (reservation == null) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        BookingRulesService rules = rulesService();
        List<CancellationRequest> history = cancellationService != null
                ? cancellationService.getHistoryForReservation(id) : List.of();
        CancellationRequest latest = history.isEmpty() ? null : history.getFirst();
        List<Ticket> resTickets = ticketService != null ? ticketService.getTicketsByReservation(id) : List.of();
        boolean hasUsed = resTickets.stream().anyMatch(t -> t.getStatut() == TicketStatus.UTILISE);

        request.setAttribute("reservationDetail", BookingCard.from(reservation, now, rules, latest, hasUsed));
        request.setAttribute("detailTickets", resTickets.stream()
                .map(t -> new AdminReservationServlet.TicketRow(
                        t.getId(), t.getCodeUnique(), t.getStatut().name(),
                        AdminWebHelper.ticketStatusLabel(t.getStatut()),
                        AdminWebHelper.formatDateTime(t.getDateUtilisation())))
                .toList());
        request.setAttribute("confirmCancelStep", "1".equals(request.getParameter("confirmCancel")));
        request.getRequestDispatcher(HISTORY).forward(request, response);
    }

    private void cancelReservation(HttpServletRequest request, HttpServletResponse response, long clientId, Long id)
            throws ServletException, IOException {
        try {
            if (cancellationService != null && ticketService != null) {
                if (id == null) {
                    response.sendError(HttpServletResponse.SC_NOT_FOUND);
                    return;
                }
                CancellationRequest req = cancellationService.submitClientCancellation(
                        clientId, id, request.getParameter("reason"));
                request.getSession(false).setAttribute(ClientCancellationServlet.FLASH_MESSAGE,
                        req.getStatus() == CancellationStatus.PENDING
                                ? "Votre demande d’annulation a été soumise pour validation."
                                : "Votre réservation a été annulée.");
            } else {
                if (id == null || !reservations.annulerReservationPourClient(id, clientId)) {
                    response.sendError(HttpServletResponse.SC_NOT_FOUND);
                    return;
                }
            }
        } catch (IllegalStateException | IllegalArgumentException refused) {
            response.setStatus(HttpServletResponse.SC_CONFLICT);
            request.setAttribute("cancellationError", refused.getMessage());
            showReservation(request, response, clientId, id);
            return;
        }
        response.setStatus(HttpServletResponse.SC_SEE_OTHER);
        response.setHeader("Location", request.getContextPath() + "/my-reservations?reservationId=" + id);
    }

    private static void consumeClientCancellationFlash(HttpServletRequest request, HttpSession session) {
        if (session == null) return;
        Object ok = session.getAttribute(ClientCancellationServlet.FLASH_MESSAGE);
        if (ok != null) {
            request.setAttribute("cancellationSuccess", ok.toString());
            session.removeAttribute(ClientCancellationServlet.FLASH_MESSAGE);
        }
        Object err = session.getAttribute(ClientCancellationServlet.FLASH_ERROR);
        if (err != null) {
            request.setAttribute("cancellationError", err.toString());
            session.removeAttribute(ClientCancellationServlet.FLASH_ERROR);
        }
    }

    private void showCheckout(HttpServletRequest request, HttpServletResponse response, Long eventId,
                              int quantity, String error, int status) throws ServletException, IOException {
        var event = eventId == null ? null : events.getPublishedEvent(eventId);
        var session = request.getSession(false);
        var client = AuthSession.identity(session);
        if (event == null) {
            status = 404;
            error = "Cet événement est introuvable ou n’est plus publié.";
        } else {
            PriorityService prioritySvc = priorityService();
            LocalDateTime now = prioritySvc.now();
            EffectivePriority effectivePriority = priorities != null
                    ? priorities.resolveEffectivePriority(client.id(), eventId, now)
                    : EffectivePriority.standard();
            EventQuotaState quotaState = priorities != null
                    ? priorities.getQuotaState(event, rulesService().getEffectiveRules(eventId), now)
                    : PriorityService.computeQuotaState(event, rulesService().getEffectiveRules(eventId),
                            new QuotaUsageSummary(0, 0, 0),
                            Math.max(0, event.getCapacite() - events.getAvailablePlaces(eventId)), now);
            int accessible = prioritySvc.accessiblePlaces(quotaState, effectivePriority.level());
            request.setAttribute("event", EventServlet.toCard(
                    event, accessible, quotaState.publicRemaining(), quotaState.totalRemaining(),
                    quotaState.quotasActive(), effectivePriority.level()));
            request.setAttribute("quotaState", quotaState);
            request.setAttribute("clientPriorityCode", effectivePriority.level().name());
            request.setAttribute("clientPriorityLabel", effectivePriority.level().getLabel());
            var availability = rulesService().checkBookingAvailability(event, accessible, now);
            var profile = clientProfile(client.id());
            if (!availability.allowed()) {
                status = 409;
                if (accessible == 0 && quotaState.totalRemaining() > 0
                        && rulesService().checkBookingAvailability(event, quotaState.totalRemaining(), now).allowed()) {
                    error = prioritySvc.buildUnavailableReason(quotaState, effectivePriority.level());
                } else {
                    error = availability.reason();
                }
            } else if (profile == null) {
                status = 403;
                error = "Un compte client avec un nom et une adresse email valides est nécessaire.";
            } else {
                String token;
                synchronized (client) {
                    var drafts = checkouts(session);
                    token = drafts.entrySet().stream()
                            .filter(entry -> entry.getValue().matches(eventId, event.getPrix()))
                            .map(java.util.Map.Entry::getKey).findFirst().orElse(null);
                    if (token == null) {
                        if (drafts.size() >= 32) drafts.pollFirstEntry();
                        token = UUID.randomUUID().toString();
                        drafts.put(token, new Checkout(eventId, event.getTitre(), event.getPrix(), null));
                    }
                }
                int maximum = availability.maxAllowedPerOrder();
                int selected = Math.max(1, Math.min(quantity, maximum));
                request.setAttribute("checkoutToken", token);
                request.setAttribute("csrfToken", AuthSession.csrfToken(session));
                request.setAttribute("clientName", profile.nom());
                request.setAttribute("clientEmail", profile.email());
                request.setAttribute("maximum", maximum);
                request.setAttribute("quantity", selected);
                request.setAttribute("unitPrice", amount(event.getPrix()));
                request.setAttribute("unitCents", event.getPrix().movePointRight(2).longValueExact());
                request.setAttribute("total", amount(event.getPrix().multiply(BigDecimal.valueOf(selected))));
            }
        }
        response.setStatus(status);
        request.setAttribute("bookingError", error);
        request.getRequestDispatcher(BOOKING).forward(request, response);
    }

    private UserService.Profile clientProfile(long id) {
        try {
            var profile = users.profile(id);
            return profile.role() == Role.CLIENT && profile.nom() != null && !profile.nom().isBlank()
                    && profile.email() != null && profile.email().contains("@") ? profile : null;
        } catch (UserService.Failure missing) {
            return null;
        }
    }

    private static CheckoutState checkouts(HttpSession session) {
        if (session.getAttribute(STATE) instanceof CheckoutState state) return state;
        var state = new CheckoutState();
        session.setAttribute(STATE, state);
        return state;
    }

    private static void redirectToReceipt(HttpServletRequest request, HttpServletResponse response, String token) {
        response.setStatus(HttpServletResponse.SC_SEE_OTHER);
        response.setHeader("Location", request.getContextPath() + "/my-reservations?confirmation=" + token);
    }

    static Long positiveId(String input) {
        if (input == null || !input.matches("[1-9][0-9]{0,18}")) return null;
        try {
            return Long.valueOf(input);
        } catch (NumberFormatException invalid) {
            return null;
        }
    }

    private static String amount(BigDecimal price) {
        return NumberFormat.getNumberInstance(Locale.FRANCE).format(price) + " DH";
    }

    private static final class CheckoutState extends LinkedHashMap<String, Checkout> {
        private static final long serialVersionUID = 1L;
    }

    private record Checkout(long eventId, String title, BigDecimal price, Receipt receipt) implements Serializable {
        boolean matches(long event, BigDecimal amount) {
            return receipt == null && eventId == event && price.compareTo(amount) == 0;
        }
    }

    public record BookingCard(long id, int quantity, String group, String status, String bookedAt,
                              String total, boolean cancellable, String cancelReason,
                              String sourceCode, String sourceLabel, String invitationLabel,
                              String priorityCode, String priorityLabel,
                              long cancellationRequestId, String cancellationStatusCode, String cancellationStatusLabel,
                              String cancellationModeCode, String cancellationModeLabel,
                              boolean reasonRequired, String cancellationDeadline,
                              String refundablePreview, int refundRatePercent, String refundPolicyLabel,
                              String refundStatusCode, String refundStatusLabel,
                              String rejectionComment, String cancellationRequestedAt,
                              boolean hasUsedTickets,
                              EventServlet.EventCard event) {
        static BookingCard from(Reservation reservation, LocalDateTime now, BookingRulesService rulesService) {
            return from(reservation, now, rulesService, null, false);
        }

        static BookingCard from(Reservation reservation, LocalDateTime now, BookingRulesService rulesService,
                                CancellationRequest cr, boolean hasUsedTickets) {
            var event = reservation.getEvent();
            boolean cancelled = reservation.getStatut() == ReservationStatus.ANNULEE;
            boolean future = event.getDateDebut().isAfter(now);
            boolean eventCancelled = event.getStatut() == EventStatus.ANNULE;
            boolean ended = !future || event.getStatut() == EventStatus.TERMINE;
            String group = cancelled || eventCancelled ? "cancelled" : (ended ? "finished" : "upcoming");
            String status = cancelled ? "Annulée" : (eventCancelled ? "Événement annulé" : (ended ? "Terminée" : "Confirmée"));

            var effectiveRules = rulesService.getEffectiveRules(event.getId());
            var cancelCheck = rulesService.checkCancellationAvailability(reservation, now);
            boolean hasPending = cr != null && cr.getStatus() == CancellationStatus.PENDING;
            boolean allowed = cancelCheck.allowed() && !hasUsedTickets && !hasPending;
            String cancelReason = cancelCheck.reason();
            if (allowed == false && cancelReason == null) {
                if (hasUsedTickets) {
                    cancelReason = "Un billet de cette réservation a déjà été utilisé à l’entrée : annulation impossible.";
                } else if (hasPending) {
                    cancelReason = "Une demande d’annulation est déjà en attente de validation administrative.";
                }
            }

            ReservationSource source = reservation.getSource() != null ? reservation.getSource() : ReservationSource.ONLINE;
            String invLabel = reservation.getInvitation() != null && reservation.getInvitation().getLabel() != null
                    ? reservation.getInvitation().getLabel() : "";
            PriorityLevel priorityLevel = reservation.getPriorityLevel() != null
                    ? reservation.getPriorityLevel() : PriorityLevel.STANDARD;

            BigDecimal initialTotal = reservation.resolveTotalAmount();
            boolean useHistoricSnapshot = cr != null
                    && (cr.getStatus() == CancellationStatus.PENDING || cr.getStatus() == CancellationStatus.APPROVED);
            var refundPreview = useHistoricSnapshot
                    ? new BookingRulesService.CancellationRefundPreview(
                            cr.getInitialAmount(), cr.getAppliedRefundPercent(),
                            cr.getRefundableAmount(), cr.getNonRefundableAmount(), cr.getRefundStatus())
                    : BookingRulesService.computeTheoreticalRefund(initialTotal, effectiveRules);

            String deadlineText = effectiveRules.cancellationCutoffHours() <= 0
                    ? AdminWebHelper.formatDateTime(event.getDateDebut()) + " (jusqu’au début)"
                    : AdminWebHelper.formatDateTime(event.getDateDebut().minusHours(effectiveRules.cancellationCutoffHours()))
                            + " (" + effectiveRules.cancellationCutoffHours() + " h avant)";
            String rejComment = (cr != null && cr.getStatus() == CancellationStatus.REJECTED && cr.getAdminComment() != null)
                    ? cr.getAdminComment() : "";

            return new BookingCard(
                    reservation.getId(),
                    reservation.getQuantite(),
                    group,
                    status,
                    reservation.getDateReservation().toString(),
                    amount(initialTotal),
                    allowed,
                    cancelReason,
                    source.name(),
                    AdminWebHelper.sourceLabel(source),
                    invLabel,
                    priorityLevel.name(),
                    priorityLevel.getLabel(),
                    cr != null && cr.getId() != null ? cr.getId() : 0L,
                    cr != null ? cr.getStatus().name() : "",
                    cr != null ? cr.getStatus().getLabel() : "",
                    effectiveRules.cancellationMode().name(),
                    effectiveRules.cancellationMode().getLabel(),
                    effectiveRules.cancellationReasonRequired(),
                    deadlineText,
                    amount(refundPreview.refundableAmount()),
                    refundPreview.appliedPercent(),
                    effectiveRules.refundPolicy().getLabel(),
                    refundPreview.defaultStatus().name(),
                    refundPreview.defaultStatus().getLabel(),
                    rejComment,
                    cr != null ? AdminWebHelper.formatDateTime(cr.getCreatedAt()) : "",
                    hasUsedTickets,
                    EventServlet.toCard(event, null));
        }

        public long getId() { return id; }
        public int getQuantity() { return quantity; }
        public String getGroup() { return group; }
        public String getStatus() { return status; }
        public String getBookedAt() { return bookedAt; }
        public String getTotal() { return total; }
        public boolean isCancellable() { return cancellable; }
        public String getCancelReason() { return cancelReason; }
        public String getSourceCode() { return sourceCode; }
        public String getSourceLabel() { return sourceLabel; }
        public String getInvitationLabel() { return invitationLabel; }
        public String getPriorityCode() { return priorityCode; }
        public String getPriorityLabel() { return priorityLabel; }
        public long getCancellationRequestId() { return cancellationRequestId; }
        public String getCancellationStatusCode() { return cancellationStatusCode; }
        public String getCancellationStatusLabel() { return cancellationStatusLabel; }
        public String getCancellationModeCode() { return cancellationModeCode; }
        public String getCancellationModeLabel() { return cancellationModeLabel; }
        public boolean isReasonRequired() { return reasonRequired; }
        public String getCancellationDeadline() { return cancellationDeadline; }
        public String getRefundablePreview() { return refundablePreview; }
        public int getRefundRatePercent() { return refundRatePercent; }
        public String getRefundPolicyLabel() { return refundPolicyLabel; }
        public String getRefundStatusCode() { return refundStatusCode; }
        public String getRefundStatusLabel() { return refundStatusLabel; }
        public String getRejectionComment() { return rejectionComment; }
        public String getCancellationRequestedAt() { return cancellationRequestedAt; }
        public boolean isHasUsedTickets() { return hasUsedTickets; }
        public EventServlet.EventCard getEvent() { return event; }
    }

    public record Receipt(long id, String title, int quantity, String total) implements Serializable {
        public long getId() { return id; }
        public String getTitle() { return title; }
        public int getQuantity() { return quantity; }
        public String getTotal() { return total; }
    }
}
