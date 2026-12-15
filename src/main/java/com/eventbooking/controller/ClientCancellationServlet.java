package com.eventbooking.controller;

import com.eventbooking.model.CancellationRequest;
import com.eventbooking.model.CancellationStatus;
import com.eventbooking.security.AuthSession;
import com.eventbooking.service.CancellationService;
import jakarta.inject.Inject;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;

/**
 * Contrôleur client pour la soumission et le retrait des demandes d'annulation (/client/cancellations).
 * Toute mutation exige POST + jeton CSRF (AuthFilter) et vérifie l'identité client en session.
 */
@WebServlet("/client/cancellations")
public class ClientCancellationServlet extends HttpServlet {

    public static final String FLASH_MESSAGE = ClientCancellationServlet.class.getName() + ".flashMessage";
    public static final String FLASH_ERROR = ClientCancellationServlet.class.getName() + ".flashError";

    @Inject
    private CancellationService cancellationService;

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        Long reservationId = ReservationServlet.positiveId(request.getParameter("reservationId"));
        String suffix = reservationId != null ? "?reservationId=" + reservationId + "&confirmCancel=1" : "";
        response.sendRedirect(request.getContextPath() + "/my-reservations" + suffix);
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        var session = request.getSession(false);
        var client = AuthSession.identity(session);
        if (client == null) {
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
            return;
        }
        String action = AdminWebHelper.trimToNull(request.getParameter("action"));
        Long reservationId = ReservationServlet.positiveId(request.getParameter("reservationId"));
        if ("withdraw".equals(action)) {
            handleWithdraw(request, response, client.id(), reservationId);
            return;
        }
        handleSubmit(request, response, client.id(), reservationId);
    }

    private void handleSubmit(HttpServletRequest request, HttpServletResponse response,
                              long clientId, Long reservationId) throws IOException {
        if (reservationId == null) {
            response.sendError(HttpServletResponse.SC_BAD_REQUEST);
            return;
        }
        var session = request.getSession(false);
        if (!"yes".equals(request.getParameter("confirmed"))) {
            session.setAttribute(FLASH_ERROR, "Cochez la confirmation explicite avant de valider votre demande d’annulation.");
            response.setStatus(HttpServletResponse.SC_SEE_OTHER);
            response.setHeader("Location", request.getContextPath() + "/my-reservations?reservationId=" + reservationId + "&confirmCancel=1");
            return;
        }

        String reason = request.getParameter("reason");
        try {
            CancellationRequest result = cancellationService.submitClientCancellation(clientId, reservationId, reason);
            if (result.getStatus() == CancellationStatus.PENDING) {
                session.setAttribute(FLASH_MESSAGE,
                        "Votre demande d’annulation (ANN-" + result.getId()
                                + ") a été transmise à l’administrateur. Vos billets restent valides jusqu’à sa décision.");
            } else {
                session.setAttribute(FLASH_MESSAGE,
                        "Votre réservation EVT-" + reservationId
                                + " a été annulée automatiquement et les billets associés ont été invalidés.");
            }
        } catch (IllegalArgumentException | IllegalStateException refused) {
            session.setAttribute(FLASH_ERROR, refused.getMessage());
        }
        response.setStatus(HttpServletResponse.SC_SEE_OTHER);
        response.setHeader("Location", request.getContextPath() + "/my-reservations?reservationId=" + reservationId);
    }

    private void handleWithdraw(HttpServletRequest request, HttpServletResponse response,
                                long clientId, Long reservationId) throws IOException {
        Long requestId = ReservationServlet.positiveId(request.getParameter("requestId"));
        var session = request.getSession(false);
        try {
            CancellationRequest withdrawn = cancellationService.withdrawClientRequest(clientId, requestId);
            Long targetResId = reservationId != null ? reservationId
                    : (withdrawn.getReservation() != null ? withdrawn.getReservation().getId() : null);
            session.setAttribute(FLASH_MESSAGE,
                    "Votre demande d’annulation ANN-" + withdrawn.getId() + " a été retirée.");
            response.setStatus(HttpServletResponse.SC_SEE_OTHER);
            response.setHeader("Location", request.getContextPath() + "/my-reservations"
                    + (targetResId != null ? "?reservationId=" + targetResId : ""));
        } catch (IllegalArgumentException | IllegalStateException refused) {
            session.setAttribute(FLASH_ERROR, refused.getMessage());
            response.setStatus(HttpServletResponse.SC_SEE_OTHER);
            response.setHeader("Location", request.getContextPath() + "/my-reservations"
                    + (reservationId != null ? "?reservationId=" + reservationId : ""));
        }
    }
}
