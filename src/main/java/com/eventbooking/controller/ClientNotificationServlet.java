package com.eventbooking.controller;

import com.eventbooking.model.Notification;
import com.eventbooking.model.NotificationStatus;
import com.eventbooking.model.Role;
import com.eventbooking.security.AuthSession;
import com.eventbooking.service.NotificationService;
import jakarta.inject.Inject;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import java.io.IOException;
import java.util.List;

/**
 * Espace client des notifications (/client/notifications).
 * Protégé sur le rôle CLIENT + CSRF via AuthFilter.
 * Ne divulgue jamais les notifications d'autres utilisateurs, ni les secrets ou erreurs techniques.
 */
@WebServlet("/client/notifications")
public class ClientNotificationServlet extends HttpServlet {

    private static final String VIEW = "/WEB-INF/views/client-notifications.jsp";

    @Inject
    private NotificationService notificationService;

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        HttpSession session = request.getSession(false);
        var identity = AuthSession.identity(session);
        if (identity == null || identity.role() != Role.CLIENT) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN);
            return;
        }
        AuthSession.csrfToken(session);

        List<ClientNotificationRow> items = notificationService != null
                ? notificationService.getClientNotifications(identity.id()).stream()
                        .map(ClientNotificationServlet::toClientSafeRow)
                        .toList()
                : List.of();
        long unreadCount = notificationService != null
                ? notificationService.countUnreadForClient(identity.id()) : 0L;

        Object ok = session.getAttribute(ClientCancellationServlet.FLASH_MESSAGE);
        if (ok != null) {
            request.setAttribute("clientSuccess", ok.toString());
            session.removeAttribute(ClientCancellationServlet.FLASH_MESSAGE);
        }
        Object err = session.getAttribute(ClientCancellationServlet.FLASH_ERROR);
        if (err != null) {
            request.setAttribute("clientError", err.toString());
            session.removeAttribute(ClientCancellationServlet.FLASH_ERROR);
        }

        request.setAttribute("notifications", items);
        request.setAttribute("unreadCount", unreadCount);
        request.getRequestDispatcher(VIEW).forward(request, response);
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        HttpSession session = request.getSession(false);
        var identity = AuthSession.identity(session);
        if (identity == null || identity.role() != Role.CLIENT) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN);
            return;
        }
        Long id = AdminWebHelper.positiveId(request.getParameter("notificationId"));
        if (id == null) {
            response.sendError(HttpServletResponse.SC_BAD_REQUEST);
            return;
        }
        try {
            notificationService.markClientNotificationRead(identity.id(), id);
            session.setAttribute(ClientCancellationServlet.FLASH_MESSAGE, "Notification marquée comme lue.");
        } catch (IllegalArgumentException | IllegalStateException failure) {
            session.setAttribute(ClientCancellationServlet.FLASH_ERROR, failure.getMessage());
        }
        response.setStatus(HttpServletResponse.SC_SEE_OTHER);
        response.setHeader("Location", request.getContextPath() + "/client/notifications");
    }

    private static ClientNotificationRow toClientSafeRow(Notification n) {
        // Aucun champ technique (lastError, providerMessageId, notes admin internes) exposé côté client !
        String statusClientLabel = switch (n.getStatus()) {
            case SIMULATED -> "Démonstration (Simulée)";
            case SENT, DELIVERED -> "Envoyée";
            case PENDING, PROCESSING -> "En cours";
            case FAILED -> "Temporairement indisponible";
            case SKIPPED, CANCELLED -> "Non transmise";
        };
        return new ClientNotificationRow(
                n.getId() != null ? n.getId() : 0L,
                n.getType().name(),
                AdminWebHelper.notificationTypeLabel(n.getType()),
                n.getChannel().name(),
                AdminWebHelper.notificationChannelLabel(n.getChannel()),
                n.getEvent() != null && n.getEvent().getId() != null ? n.getEvent().getId() : 0L,
                n.getEvent() != null ? n.getEvent().getTitre() : "",
                n.getReservation() != null && n.getReservation().getId() != null ? n.getReservation().getId() : 0L,
                n.getReferenceCode() != null ? n.getReferenceCode() : "",
                n.getSubject() != null ? n.getSubject() : AdminWebHelper.notificationTypeLabel(n.getType()),
                n.getTextContent() != null ? n.getTextContent() : "",
                AdminWebHelper.formatDateTime(n.getCreatedAt()),
                statusClientLabel,
                n.getStatus() == NotificationStatus.SIMULATED,
                n.isRead()
        );
    }

    public record ClientNotificationRow(
            long id,
            String typeCode,
            String typeLabel,
            String channelCode,
            String channelLabel,
            long eventId,
            String eventTitle,
            long reservationId,
            String referenceCode,
            String subject,
            String summary,
            String dateLabel,
            String statusLabel,
            boolean simulated,
            boolean read
    ) {
        public long getId() { return id; }
        public String getTypeCode() { return typeCode; }
        public String getTypeLabel() { return typeLabel; }
        public String getChannelCode() { return channelCode; }
        public String getChannelLabel() { return channelLabel; }
        public long getEventId() { return eventId; }
        public String getEventTitle() { return eventTitle; }
        public long getReservationId() { return reservationId; }
        public String getReferenceCode() { return referenceCode; }
        public String getSubject() { return subject; }
        public String getSummary() { return summary; }
        public String getDateLabel() { return dateLabel; }
        public String getStatusLabel() { return statusLabel; }
        public boolean isSimulated() { return simulated; }
        public boolean isRead() { return read; }
    }
}
