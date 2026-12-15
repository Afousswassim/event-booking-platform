package com.eventbooking.controller;

import com.eventbooking.model.*;
import com.eventbooking.service.EventService;
import com.eventbooking.service.NotificationService;
import com.eventbooking.service.NotificationService.CycleReport;
import com.eventbooking.service.NotificationService.NotificationKpi;
import com.eventbooking.service.PhoneUtils;
import jakarta.inject.Inject;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;

/**
 * Contrôleur administratif pour le suivi des notifications, la boîte de démonstration locale
 * et les paramètres techniques DEMO / REAL (/admin/notifications).
 */
@WebServlet({"/admin/notifications", "/admin/notifications/*"})
public class AdminNotificationServlet extends HttpServlet {

    private static final String LIST_VIEW = "/WEB-INF/views/admin/notifications.jsp";
    private static final String DEMO_VIEW = "/WEB-INF/views/admin/notification-demo.jsp";
    private static final String SETTINGS_VIEW = "/WEB-INF/views/admin/notification-settings.jsp";
    private static final String DETAIL_VIEW = "/WEB-INF/views/admin/notification-detail.jsp";

    @Inject
    private NotificationService notificationService;

    @Inject
    private EventService eventService;

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        AdminWebHelper.preparePage(request, "notifications");
        String path = request.getPathInfo();

        if (path == null || "/".equals(path)) {
            showList(request, response, false);
            return;
        }
        if ("/demo".equals(path)) {
            showList(request, response, true);
            return;
        }
        if ("/settings".equals(path)) {
            showSettings(request, response);
            return;
        }
        Long id = AdminWebHelper.pathId(path);
        if (id == null) {
            AdminWebHelper.forwardNotFound(request, response);
            return;
        }
        showDetail(request, response, id);
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        String action = AdminWebHelper.trimToNull(request.getParameter("action"));
        if (action == null) {
            response.sendError(HttpServletResponse.SC_BAD_REQUEST);
            return;
        }
        switch (action) {
            case "updateSettings" -> handleUpdateSettings(request, response);
            case "runCycle" -> handleRunCycle(request, response);
            case "retry" -> handleRetry(request, response);
            case "cancel" -> handleCancel(request, response);
            default -> response.sendError(HttpServletResponse.SC_BAD_REQUEST);
        }
    }

    private void showList(HttpServletRequest request, HttpServletResponse response, boolean demoOnly)
            throws ServletException, IOException {
        String query = AdminWebHelper.trimToNull(request.getParameter("q"));
        NotificationChannel channel = parseChannel(request.getParameter("channel"));
        NotificationType type = parseType(request.getParameter("type"));
        NotificationStatus status = demoOnly ? NotificationStatus.SIMULATED : parseStatus(request.getParameter("status"));
        Long eventId = AdminWebHelper.positiveId(request.getParameter("eventId"));
        LocalDate dateFrom = parseDate(request.getParameter("dateFrom"));
        LocalDate dateTo = parseDate(request.getParameter("dateTo"));

        List<Notification> rows = notificationService.searchAdminNotifications(
                query, channel, type, status, eventId, dateFrom, dateTo, demoOnly);
        NotificationKpi kpi = notificationService.getKpiSummary();
        NotificationSettings settings = notificationService.getSettings();

        request.setAttribute("notifications", rows.stream().map(AdminNotificationServlet::toRow).toList());
        request.setAttribute("kpi", kpi);
        request.setAttribute("settings", settings);
        request.setAttribute("activeModeLabel", AdminWebHelper.notificationModeLabel(settings.getMode()));
        request.setAttribute("events", eventService.getAllEvents());
        request.setAttribute("channels", NotificationChannel.values());
        request.setAttribute("types", NotificationType.values());
        request.setAttribute("statuses", NotificationStatus.values());
        request.setAttribute("query", query != null ? query : "");
        request.setAttribute("selectedChannel", channel != null ? channel.name() : "");
        request.setAttribute("selectedType", type != null ? type.name() : "");
        request.setAttribute("selectedStatus", status != null ? status.name() : "");
        request.setAttribute("selectedEventId", eventId);
        request.setAttribute("dateFrom", dateFrom != null ? dateFrom.toString() : "");
        request.setAttribute("dateTo", dateTo != null ? dateTo.toString() : "");
        request.getRequestDispatcher(demoOnly ? DEMO_VIEW : LIST_VIEW).forward(request, response);
    }

    private void showSettings(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        NotificationSettings settings = notificationService.getSettings();
        request.setAttribute("settings", settings);
        request.setAttribute("activeModeLabel", AdminWebHelper.notificationModeLabel(settings.getMode()));
        request.setAttribute("modes", NotificationMode.values());
        request.setAttribute("providerSummary", notificationService.getProviderConfigSummary());
        request.setAttribute("kpi", notificationService.getKpiSummary());
        request.getRequestDispatcher(SETTINGS_VIEW).forward(request, response);
    }

    private void showDetail(HttpServletRequest request, HttpServletResponse response, Long id)
            throws ServletException, IOException {
        Notification n = notificationService.getById(id);
        if (n == null) {
            AdminWebHelper.forwardNotFound(request, response);
            return;
        }
        NotificationRow row = toRow(n);
        request.setAttribute("notif", row);
        request.setAttribute("htmlContent", n.getHtmlContent());
        request.setAttribute("textContent", n.getTextContent());
        request.setAttribute("canRetry",
                n.getStatus() == NotificationStatus.FAILED || n.getStatus() == NotificationStatus.PENDING);
        request.setAttribute("needsConfirmResend",
                n.getStatus() == NotificationStatus.SENT
                        || n.getStatus() == NotificationStatus.DELIVERED
                        || n.getStatus() == NotificationStatus.SIMULATED);
        request.setAttribute("canCancel",
                n.getStatus() == NotificationStatus.PENDING || n.getStatus() == NotificationStatus.FAILED);
        request.getRequestDispatcher(DETAIL_VIEW).forward(request, response);
    }

    private void handleUpdateSettings(HttpServletRequest request, HttpServletResponse response) throws IOException {
        try {
            NotificationMode mode = NotificationMode.valueOf(request.getParameter("mode"));
            String baseUrl = request.getParameter("baseUrl");
            int maxRetries = Integer.parseInt(request.getParameter("maxRetryAttempts").trim());
            notificationService.updateSettings(mode, baseUrl, maxRetries);
            AdminWebHelper.flashSuccess(request,
                    "Paramètres techniques enregistrés : mode actif = " + AdminWebHelper.notificationModeLabel(mode) + ".");
        } catch (IllegalArgumentException failure) {
            AdminWebHelper.flashError(request, failure.getMessage());
        } catch (Exception failure) {
            AdminWebHelper.flashError(request, "Valeurs de configuration invalides.");
        }
        AdminWebHelper.seeOther(request, response, "/admin/notifications/settings");
    }

    private void handleRunCycle(HttpServletRequest request, HttpServletResponse response) throws IOException {
        CycleReport report = notificationService.runScheduledCycle();
        AdminWebHelper.flashSuccess(request,
                "Cycle exécuté : " + report.generatedReminders() + " rappel(s) généré(s), "
                        + report.dispatchedNotifications() + " notification(s) traitée(s).");
        String returnTo = AdminWebHelper.trimToNull(request.getParameter("returnTo"));
        AdminWebHelper.seeOther(request, response,
                "settings".equals(returnTo) ? "/admin/notifications/settings" : "/admin/notifications");
    }

    private void handleRetry(HttpServletRequest request, HttpServletResponse response) throws IOException {
        Long id = AdminWebHelper.positiveId(request.getParameter("id"));
        if (id == null) {
            AdminWebHelper.forwardNotFound(request, response);
            return;
        }
        try {
            boolean confirmResend = "yes".equals(request.getParameter("confirmResend"));
            notificationService.retryNotification(id, confirmResend);
            AdminWebHelper.flashSuccess(request, "Notification NOTIF-" + id + " replacée en file pour envoi.");
        } catch (IllegalArgumentException | IllegalStateException failure) {
            AdminWebHelper.flashError(request, failure.getMessage());
        }
        AdminWebHelper.seeOther(request, response, "/admin/notifications/" + id);
    }

    private void handleCancel(HttpServletRequest request, HttpServletResponse response) throws IOException {
        Long id = AdminWebHelper.positiveId(request.getParameter("id"));
        if (id == null) {
            AdminWebHelper.forwardNotFound(request, response);
            return;
        }
        try {
            notificationService.cancelPendingNotification(id);
            AdminWebHelper.flashSuccess(request, "Notification NOTIF-" + id + " annulée.");
        } catch (IllegalArgumentException | IllegalStateException failure) {
            AdminWebHelper.flashError(request, failure.getMessage());
        }
        AdminWebHelper.seeOther(request, response, "/admin/notifications/" + id);
    }

    static NotificationRow toRow(Notification n) {
        String text = n.getTextContent() != null ? n.getTextContent() : "";
        String preview = text.length() > 140 ? text.substring(0, 137) + "…" : text;
        return new NotificationRow(
                n.getId() != null ? n.getId() : 0L,
                n.getType().name(),
                AdminWebHelper.notificationTypeLabel(n.getType()),
                n.getChannel().name(),
                AdminWebHelper.notificationChannelLabel(n.getChannel()),
                n.getStatus().name(),
                AdminWebHelper.notificationStatusLabel(n.getStatus()),
                n.getInitialMode().name(),
                AdminWebHelper.notificationModeLabel(n.getInitialMode()),
                n.getMode().name(),
                AdminWebHelper.notificationModeLabel(n.getMode()),
                n.getRecipient() != null ? n.getRecipient() : "Non renseigné",
                n.getRecipientName() != null ? n.getRecipientName() : "",
                n.getSubject() != null ? n.getSubject() : "",
                preview,
                text,
                n.getReferenceCode() != null ? n.getReferenceCode() : "",
                n.getEvent() != null && n.getEvent().getId() != null ? n.getEvent().getId() : 0L,
                n.getEvent() != null ? n.getEvent().getTitre() : "",
                n.getReservation() != null && n.getReservation().getId() != null ? n.getReservation().getId() : 0L,
                n.getInvitation() != null && n.getInvitation().getId() != null ? n.getInvitation().getId() : 0L,
                n.getCancellationRequest() != null && n.getCancellationRequest().getId() != null ? n.getCancellationRequest().getId() : 0L,
                n.getAttempts(),
                n.getMaxAttempts(),
                AdminWebHelper.formatDateTime(n.getCreatedAt()),
                n.getSentAt() != null ? AdminWebHelper.formatDateTime(n.getSentAt()) : "",
                n.getNextRetryAt() != null ? AdminWebHelper.formatDateTime(n.getNextRetryAt()) : "",
                n.getLastError() != null ? n.getLastError() : "",
                n.getProviderMessageId() != null ? n.getProviderMessageId() : "",
                text.length(),
                n.getChannel() == NotificationChannel.SMS ? PhoneUtils.estimateSmsSegments(text) : 0
        );
    }

    private static NotificationChannel parseChannel(String raw) {
        String s = AdminWebHelper.trimToNull(raw);
        if (s == null) return null;
        try { return NotificationChannel.valueOf(s); } catch (IllegalArgumentException ignored) { return null; }
    }

    private static NotificationType parseType(String raw) {
        String s = AdminWebHelper.trimToNull(raw);
        if (s == null) return null;
        try { return NotificationType.valueOf(s); } catch (IllegalArgumentException ignored) { return null; }
    }

    private static NotificationStatus parseStatus(String raw) {
        String s = AdminWebHelper.trimToNull(raw);
        if (s == null) return null;
        try { return NotificationStatus.valueOf(s); } catch (IllegalArgumentException ignored) { return null; }
    }

    private static LocalDate parseDate(String raw) {
        String s = AdminWebHelper.trimToNull(raw);
        if (s == null) return null;
        try { return LocalDate.parse(s); } catch (DateTimeParseException ignored) { return null; }
    }

    public record NotificationRow(
            long id,
            String typeCode,
            String typeLabel,
            String channelCode,
            String channelLabel,
            String statusCode,
            String statusLabel,
            String initialModeCode,
            String initialModeLabel,
            String modeCode,
            String modeLabel,
            String recipient,
            String recipientName,
            String subject,
            String preview,
            String fullText,
            String referenceCode,
            long eventId,
            String eventTitle,
            long reservationId,
            long invitationId,
            long cancellationRequestId,
            int attempts,
            int maxAttempts,
            String createdAt,
            String sentAt,
            String nextRetryAt,
            String lastError,
            String providerMessageId,
            int charCount,
            int smsSegments
    ) {
        public long getId() { return id; }
        public String getTypeCode() { return typeCode; }
        public String getTypeLabel() { return typeLabel; }
        public String getChannelCode() { return channelCode; }
        public String getChannelLabel() { return channelLabel; }
        public String getStatusCode() { return statusCode; }
        public String getStatusLabel() { return statusLabel; }
        public String getInitialModeCode() { return initialModeCode; }
        public String getInitialModeLabel() { return initialModeLabel; }
        public String getModeCode() { return modeCode; }
        public String getModeLabel() { return modeLabel; }
        public String getRecipient() { return recipient; }
        public String getRecipientName() { return recipientName; }
        public String getSubject() { return subject; }
        public String getPreview() { return preview; }
        public String getFullText() { return fullText; }
        public String getReferenceCode() { return referenceCode; }
        public long getEventId() { return eventId; }
        public String getEventTitle() { return eventTitle; }
        public long getReservationId() { return reservationId; }
        public long getInvitationId() { return invitationId; }
        public long getCancellationRequestId() { return cancellationRequestId; }
        public int getAttempts() { return attempts; }
        public int getMaxAttempts() { return maxAttempts; }
        public String getCreatedAt() { return createdAt; }
        public String getSentAt() { return sentAt; }
        public String getNextRetryAt() { return nextRetryAt; }
        public String getLastError() { return lastError; }
        public String getProviderMessageId() { return providerMessageId; }
        public int getCharCount() { return charCount; }
        public int getSmsSegments() { return smsSegments; }
    }
}
