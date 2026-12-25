package com.eventbooking.controller;

import com.eventbooking.model.Reservation;
import com.eventbooking.model.Role;
import com.eventbooking.model.Ticket;
import com.eventbooking.security.AuthSession;
import com.eventbooking.service.BookingRulesService;
import com.eventbooking.service.InvitationService;
import com.eventbooking.service.InvitationService.PublicInvitationCheck;
import com.eventbooking.service.ReservationService;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Contrôleur public du parcours invité (/invite/{token}).
 * Permet de consulter l'événement invité sans consommer d'utilisation, de poursuivre
 * l'authentification (connexion / inscription) avec reprise automatique, puis de confirmer
 * une réservation par invitation côté serveur.
 */
@WebServlet("/invite/*")
public class InviteServlet extends HttpServlet {

    private static final String VIEW = "/WEB-INF/views/invite.jsp";
    private static final String STATE = InviteServlet.class.getName() + ".checkouts";

    @Inject
    private InvitationService invitationService;

    @Inject
    private ReservationService reservationService;

    @Inject
    private UserService users;

    @Inject
    private BookingRulesService bookingRules;

    private BookingRulesService rulesService() {
        return bookingRules != null ? bookingRules : new BookingRulesService();
    }

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        applySecurityHeaders(response);
        String token = extractToken(request.getPathInfo());
        if (!InvitationService.isValidTokenFormat(token)) {
            response.setStatus(HttpServletResponse.SC_NOT_FOUND);
            request.setAttribute("inviteFound", false);
            request.setAttribute("inviteError", "Ce lien d’invitation est invalide ou introuvable.");
            request.getRequestDispatcher(VIEW).forward(request, response);
            return;
        }

        HttpSession session = request.getSession(false);
        AuthSession.Identity identity = AuthSession.identity(session);
        String confirmation = request.getParameter("confirmation");
        if (confirmation != null && session != null && identity != null && identity.role() == Role.CLIENT) {
            InviteCheckout checkout;
            synchronized (identity) {
                checkout = checkouts(session).get(confirmation);
            }
            if (checkout == null || checkout.receipt() == null || !token.equals(checkout.inviteToken())) {
                response.setStatus(HttpServletResponse.SC_NOT_FOUND);
                request.setAttribute("inviteError", "Cette confirmation a expiré. Retrouvez vos réservations dans votre espace client.");
            } else {
                request.setAttribute("receipt", checkout.receipt());
            }
            request.setAttribute("inviteFound", true);
            request.setAttribute("inviteToken", token);
            request.getRequestDispatcher(VIEW).forward(request, response);
            return;
        }

        Long userId = identity != null ? identity.id() : null;
        Role role = identity != null ? identity.role() : null;
        PublicInvitationCheck view = invitationService.evaluateForPublicView(token, userId, role);

        if (!view.found()) {
            response.setStatus(HttpServletResponse.SC_NOT_FOUND);
            request.setAttribute("inviteFound", false);
            request.setAttribute("inviteError", view.blockReason());
            request.getRequestDispatcher(VIEW).forward(request, response);
            return;
        }

        renderInvitationPage(request, response, view, identity, 1, view.blockReason(), HttpServletResponse.SC_OK);
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        applySecurityHeaders(response);
        HttpSession session = request.getSession(false);
        AuthSession.Identity identity = AuthSession.identity(session);
        if (identity == null) {
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
            return;
        }
        if (identity.role() != Role.CLIENT) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN);
            return;
        }

        String token = extractToken(request.getPathInfo());
        PublicInvitationCheck view = invitationService.evaluateForPublicView(token, identity.id(), identity.role());
        if (!view.found() || view.event() == null) {
            response.setStatus(HttpServletResponse.SC_NOT_FOUND);
            request.setAttribute("inviteFound", false);
            request.setAttribute("inviteError", "Ce lien d’invitation est invalide ou introuvable.");
            request.getRequestDispatcher(VIEW).forward(request, response);
            return;
        }

        Long submittedEventId = ReservationServlet.positiveId(request.getParameter("eventId"));
        if (submittedEventId != null && !submittedEventId.equals(view.event().getId())) {
            renderInvitationPage(request, response, view, identity, 1,
                    "L’événement demandé ne correspond pas à cette invitation.", HttpServletResponse.SC_BAD_REQUEST);
            return;
        }

        String checkoutToken = request.getParameter("checkoutToken");
        Long count = ReservationServlet.positiveId(request.getParameter("quantity"));
        int maxTickets = rulesService().getEffectiveRules(view.event().getId()).maxTicketsPerReservation();
        int quantity = count != null && count <= maxTickets ? count.intValue() : 1;

        synchronized (identity) {
            var drafts = checkouts(session);
            InviteCheckout checkout = checkoutToken != null ? drafts.get(checkoutToken) : null;
            if (checkout == null || !token.equals(checkout.inviteToken())) {
                renderInvitationPage(request, response, view, identity, quantity,
                        "Cette session de réservation a expiré. Vérifiez les informations avant de confirmer.", 409);
                return;
            }
            if (checkout.receipt() != null) {
                redirectToReceipt(request, response, token, checkoutToken);
                return;
            }
            if (!view.bookable()) {
                renderInvitationPage(request, response, view, identity, quantity, view.blockReason(), 409);
                return;
            }
            if (count == null || count > maxTickets || !"yes".equals(request.getParameter("confirmed"))) {
                renderInvitationPage(request, response, view, identity, quantity,
                        "Choisissez entre 1 et " + maxTickets + " billet(s) et cochez la case de confirmation.", 400);
                return;
            }
            if (clientProfile(identity.id()) == null) {
                renderInvitationPage(request, response, view, identity, quantity,
                        "Un compte client valide est requis pour confirmer.", 403);
                return;
            }
            try {
                Reservation reservation = reservationService.reserverViaInvitation(
                        identity.id(), token, quantity, checkout.price());
                List<TicketSummary> ticketItems = reservation.getTickets().stream()
                        .map(t -> new TicketSummary(t.getId() != null ? t.getId() : 0L, t.getCodeUnique()))
                        .toList();
                InviteReceipt receipt = new InviteReceipt(
                        reservation.getId(),
                        checkout.title(),
                        view.label(),
                        quantity,
                        amount(checkout.price().multiply(BigDecimal.valueOf(quantity))),
                        ticketItems
                );
                drafts.put(checkoutToken, new InviteCheckout(token, checkout.eventId(), checkout.title(), checkout.price(), receipt));
            } catch (IllegalStateException | IllegalArgumentException failure) {
                PublicInvitationCheck refreshed = invitationService.evaluateForPublicView(token, identity.id(), identity.role());
                String message = failure.getMessage() != null && !failure.getMessage().isBlank()
                        ? failure.getMessage()
                        : "Impossible de confirmer la réservation pour cette invitation.";
                renderInvitationPage(request, response, refreshed, identity, quantity, message, 409);
                return;
            }
            redirectToReceipt(request, response, token, checkoutToken);
        }
    }

    private void renderInvitationPage(HttpServletRequest request,
                                      HttpServletResponse response,
                                      PublicInvitationCheck view,
                                      AuthSession.Identity identity,
                                      int requestedQty,
                                      String error,
                                      int status) throws ServletException, IOException {
        response.setStatus(status);
        request.setAttribute("inviteFound", true);
        request.setAttribute("inviteToken", view.token());
        request.setAttribute("inviteLabel", view.label());
        request.setAttribute("inviteStatusCode", view.status() != null ? view.status().name() : "");
        request.setAttribute("inviteStatusLabel", view.status() != null ? view.status().getLabel() : "");
        request.setAttribute("inviteExpiresAt", AdminWebHelper.formatDateTime(view.expiresAt()));
        request.setAttribute("inviteRemainingUses", view.remainingUses());
        request.setAttribute("inviteMaxUses", view.maxUses());
        request.setAttribute("event", EventServlet.toCard(view.event(), view.availablePlaces()));
        request.setAttribute("totalRemainingPlaces", view.totalRemainingPlaces());
        request.setAttribute("clientPriorityCode", view.priorityLevel() != null ? view.priorityLevel().name() : "STANDARD");
        request.setAttribute("clientPriorityLabel", view.priorityLevel() != null ? view.priorityLevel().getLabel() : "Standard");
        request.setAttribute("unitPrice", AdminWebHelper.formatPriceLabel(view.event().getPrix()));
        request.setAttribute("unitCents", view.event().getPrix().movePointRight(2).longValueExact());
        request.setAttribute("bookable", view.bookable());
        request.setAttribute("alreadyUsedByClient", view.alreadyUsedByClient());
        request.setAttribute("roleRestricted", view.roleRestricted());
        request.setAttribute("inviteError", error);

        boolean authenticated = identity != null;
        boolean authenticatedClient = authenticated && identity.role() == Role.CLIENT;
        request.setAttribute("authenticated", authenticated);
        request.setAttribute("authenticatedClient", authenticatedClient);

        if (authenticatedClient && view.bookable()) {
            HttpSession session = request.getSession(false);
            UserService.Profile profile = clientProfile(identity.id());
            if (profile != null && session != null) {
                String checkoutToken;
                synchronized (identity) {
                    var drafts = checkouts(session);
                    checkoutToken = drafts.entrySet().stream()
                            .filter(e -> e.getValue().matches(view.token(), view.event().getId(), view.event().getPrix()))
                            .map(java.util.Map.Entry::getKey)
                            .findFirst()
                            .orElse(null);
                    if (checkoutToken == null) {
                        if (drafts.size() >= 32) drafts.pollFirstEntry();
                        checkoutToken = UUID.randomUUID().toString();
                        drafts.put(checkoutToken, new InviteCheckout(
                                view.token(), view.event().getId(), view.event().getTitre(), view.event().getPrix(), null));
                    }
                }
                int max = Math.max(1, view.maxTicketsAllowed());
                int selected = Math.max(1, Math.min(requestedQty, max));
                request.setAttribute("checkoutToken", checkoutToken);
                request.setAttribute("csrfToken", AuthSession.csrfToken(session));
                request.setAttribute("clientName", profile.nom());
                request.setAttribute("clientEmail", profile.email());
                request.setAttribute("maximum", max);
                request.setAttribute("quantity", selected);
                request.setAttribute("total", amount(view.event().getPrix().multiply(BigDecimal.valueOf(selected))));
            }
        }
        request.getRequestDispatcher(VIEW).forward(request, response);
    }

    private UserService.Profile clientProfile(long id) {
        try {
            var profile = users.profile(id);
            return profile.role() == Role.CLIENT ? profile : null;
        } catch (UserService.Failure missing) {
            return null;
        }
    }

    private static void applySecurityHeaders(HttpServletResponse response) {
        response.setHeader("Referrer-Policy", "no-referrer");
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("X-Content-Type-Options", "nosniff");
    }

    private static String extractToken(String pathInfo) {
        if (pathInfo == null || pathInfo.length() < 2 || !pathInfo.startsWith("/")) {
            return null;
        }
        String candidate = pathInfo.substring(1);
        return candidate.contains("/") ? null : candidate;
    }

    private static CheckoutMap checkouts(HttpSession session) {
        if (session.getAttribute(STATE) instanceof CheckoutMap state) return state;
        CheckoutMap state = new CheckoutMap();
        session.setAttribute(STATE, state);
        return state;
    }

    private static void redirectToReceipt(HttpServletRequest request, HttpServletResponse response,
                                          String token, String confirmation) {
        response.setStatus(HttpServletResponse.SC_SEE_OTHER);
        response.setHeader("Location", request.getContextPath() + "/invite/" + token + "?confirmation=" + confirmation);
    }

    private static String amount(BigDecimal price) {
        return NumberFormat.getNumberInstance(Locale.FRANCE).format(price) + " DH";
    }

    private static final class CheckoutMap extends LinkedHashMap<String, InviteCheckout> {
        private static final long serialVersionUID = 1L;
    }

    private record InviteCheckout(String inviteToken, long eventId, String title, BigDecimal price,
                                  InviteReceipt receipt) implements Serializable {
        boolean matches(String token, long event, BigDecimal amount) {
            return receipt == null && token.equals(inviteToken) && eventId == event && price.compareTo(amount) == 0;
        }
    }

    public record TicketSummary(long id, String code) implements Serializable {
        public long getId() { return id; }
        public String getCode() { return code; }
    }

    public record InviteReceipt(long id, String title, String invitationLabel, int quantity, String total,
                                List<TicketSummary> tickets) implements Serializable {
        public long getId() { return id; }
        public String getTitle() { return title; }
        public String getInvitationLabel() { return invitationLabel; }
        public int getQuantity() { return quantity; }
        public String getTotal() { return total; }
        public List<TicketSummary> getTickets() { return tickets; }
    }
}
