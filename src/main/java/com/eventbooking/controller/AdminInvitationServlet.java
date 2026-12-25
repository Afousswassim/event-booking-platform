package com.eventbooking.controller;

import com.eventbooking.model.BookingRules;
import com.eventbooking.model.Event;
import com.eventbooking.model.EventInvitation;
import com.eventbooking.model.EventStatus;
import com.eventbooking.model.InvitationStatus;
import com.eventbooking.model.Reservation;
import com.eventbooking.security.AuthSession;
import com.eventbooking.service.BookingRulesService;
import com.eventbooking.service.BookingRulesService.EffectiveBookingRules;
import com.eventbooking.service.EventService;
import com.eventbooking.service.InvitationService;
import com.eventbooking.service.InvitationService.InvitationSummaryStats;
import com.eventbooking.service.NotificationService;
import com.eventbooking.service.NotificationTemplateService.RenderedMessage;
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
import java.util.Map;

/**
 * Contrôleur administratif pour la gestion complète des liens d'invitation (/admin/invitations).
 */
@WebServlet({"/admin/invitations", "/admin/invitations/*"})
public class AdminInvitationServlet extends HttpServlet {

    private static final String LIST_VIEW = "/WEB-INF/views/admin/invitations.jsp";
    private static final String FORM_VIEW = "/WEB-INF/views/admin/invitation-form.jsp";
    private static final String DETAIL_VIEW = "/WEB-INF/views/admin/invitation-detail.jsp";

    @Inject
    private InvitationService invitationService;

    @Inject
    private EventService eventService;

    @Inject
    private BookingRulesService bookingRulesService;

    @Inject
    private NotificationService notificationService;

    private BookingRulesService rulesService() {
        return bookingRulesService != null ? bookingRulesService : new BookingRulesService();
    }

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        AdminWebHelper.preparePage(request, "invitations");
        String path = request.getPathInfo();

        if (path == null || "/".equals(path)) {
            showList(request, response);
            return;
        }
        if ("/new".equals(path)) {
            showCreateForm(request, response);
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
            case "create" -> handleCreate(request, response);
            case "revoke" -> handleRevoke(request, response);
            case "sendNotification" -> handleSendNotification(request, response);
            default -> response.sendError(HttpServletResponse.SC_BAD_REQUEST);
        }
    }

    private void showList(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        String query = AdminWebHelper.trimToNull(request.getParameter("q"));
        Long eventId = AdminWebHelper.positiveId(request.getParameter("eventId"));
        InvitationStatus status = parseStatus(request.getParameter("statut"));
        LocalDate dateFrom = parseDate(request.getParameter("dateFrom"));
        LocalDate dateTo = parseDate(request.getParameter("dateTo"));

        LocalDateTime now = LocalDateTime.now();
        List<EventInvitation> matching = invitationService.searchInvitations(query, eventId, status, dateFrom, dateTo);
        List<InvitationRow> rows = AdminWebHelper.page(request, matching, "/admin/invitations",
                        "q", "eventId", "statut", "dateFrom", "dateTo").stream()
                .map(inv -> toRow(request, inv, now))
                .toList();

        InvitationSummaryStats stats = invitationService.getInvitationSummaryStats();
        request.setAttribute("invitations", rows);
        request.setAttribute("stats", stats);
        request.setAttribute("events", eventService.getAllEvents());
        request.setAttribute("statuses", InvitationStatus.values());
        request.setAttribute("query", query == null ? "" : query);
        request.setAttribute("selectedEventId", eventId);
        request.setAttribute("selectedStatus", status != null ? status.name() : "");
        request.setAttribute("dateFrom", dateFrom != null ? dateFrom.toString() : "");
        request.setAttribute("dateTo", dateTo != null ? dateTo.toString() : "");
        request.getRequestDispatcher(LIST_VIEW).forward(request, response);
    }

    private void showCreateForm(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        Long preselectedEventId = AdminWebHelper.positiveId(request.getParameter("eventId"));
        populateFormModel(request, preselectedEventId, "", "", "", "", "duration");
        request.getRequestDispatcher(FORM_VIEW).forward(request, response);
    }

    private void showDetail(HttpServletRequest request, HttpServletResponse response, Long id)
            throws ServletException, IOException {
        EventInvitation invitation = invitationService.getInvitationWithDetails(id);
        if (invitation == null) {
            AdminWebHelper.forwardNotFound(request, response);
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        List<Reservation> linkedReservations = invitationService.getReservationsForInvitation(id);
        List<InvitationReservationRow> reservationRows = linkedReservations.stream()
                .map(r -> new InvitationReservationRow(
                        r.getId() != null ? r.getId() : 0L,
                        r.getDisplayBeneficiaryName(),
                        r.getDisplayBeneficiaryEmail(),
                        r.getQuantite(),
                        AdminWebHelper.formatDateTime(r.getDateReservation()),
                        r.getStatut().name(),
                        AdminWebHelper.reservationStatusLabel(r.getStatut())
                ))
                .toList();

        request.setAttribute("invitation", toRow(request, invitation, now));
        request.setAttribute("reservations", reservationRows);
        if (notificationService != null && invitation.getEvent() != null) {
            EffectiveBookingRules invRules = rulesService().getEffectiveRules(invitation.getEvent().getId());
            RenderedMessage preview = notificationService.previewInvitation(invitation, null);
            request.setAttribute("notifRules", invRules);
            request.setAttribute("notifModeLabel", AdminWebHelper.notificationModeLabel(notificationService.getSettings().getMode()));
            request.setAttribute("previewEmailSubject", preview.subject());
            request.setAttribute("previewEmailText", preview.textContent());
            request.setAttribute("previewSmsText", preview.smsContent());
            request.setAttribute("canSendInvitationNotif",
                    invitation.getComputedStatus(now) == InvitationStatus.ACTIVE
                            && invRules.notificationsEnabled()
                            && invRules.invitationNotifEnabled()
                            && (invRules.emailNotificationsEnabled()
                            || (notificationService.getProviderConfiguration().isSmsChannelEnabled() && invRules.smsNotificationsEnabled())));
        }
        request.getRequestDispatcher(DETAIL_VIEW).forward(request, response);
    }

    private void handleCreate(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        var identity = AuthSession.identity(request.getSession(false));
        Long eventId = AdminWebHelper.positiveId(request.getParameter("eventId"));
        String label = request.getParameter("label") != null ? request.getParameter("label") : "";
        String maxUsesRaw = request.getParameter("maxUses") != null ? request.getParameter("maxUses") : "";
        String expiryMode = AdminWebHelper.trimToNull(request.getParameter("expiryMode"));
        if (expiryMode == null) expiryMode = "duration";
        String validityHoursRaw = request.getParameter("validityHours") != null ? request.getParameter("validityHours") : "";
        String expiresAtRaw = request.getParameter("expiresAt") != null ? request.getParameter("expiresAt") : "";

        try {
            int maxUses = parseInt(maxUsesRaw, "Saisissez un nombre maximal d’utilisations valide.");
            Integer validityHours = null;
            LocalDateTime explicitExpiry = null;
            if ("datetime".equals(expiryMode)) {
                try {
                    explicitExpiry = LocalDateTime.parse(expiresAtRaw.trim());
                } catch (DateTimeParseException invalid) {
                    throw new IllegalArgumentException("Saisissez une date et heure d’expiration valides.");
                }
            } else {
                validityHours = parseInt(validityHoursRaw, "Saisissez une durée de validité valide en heures.");
            }
            EventInvitation created = invitationService.createInvitation(
                    identity.id(), eventId, label, maxUses, validityHours, explicitExpiry);
            AdminWebHelper.flashSuccess(request,
                    "Lien d’invitation « " + created.getLabel() + " » créé et prêt à être partagé.");
            AdminWebHelper.seeOther(request, response, "/admin/invitations/" + created.getId());
        } catch (IllegalArgumentException | IllegalStateException failure) {
            AdminWebHelper.preparePage(request, "invitations");
            response.setStatus(failure instanceof IllegalStateException
                    ? HttpServletResponse.SC_CONFLICT
                    : HttpServletResponse.SC_BAD_REQUEST);
            populateFormModel(request, eventId, label, maxUsesRaw, validityHoursRaw, expiresAtRaw, expiryMode);
            request.setAttribute("formError", failure.getMessage());
            request.getRequestDispatcher(FORM_VIEW).forward(request, response);
        }
    }

    private void handleRevoke(HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        Long id = AdminWebHelper.positiveId(request.getParameter("id"));
        if (id == null) {
            AdminWebHelper.forwardNotFound(request, response);
            return;
        }
        try {
            invitationService.revokeInvitation(id);
            AdminWebHelper.flashSuccess(request,
                    "L’invitation a été révoquée. Aucune nouvelle utilisation n’est possible, les réservations existantes sont conservées.");
        } catch (IllegalArgumentException | IllegalStateException failure) {
            AdminWebHelper.flashError(request, failure.getMessage());
        }
        String returnTo = AdminWebHelper.trimToNull(request.getParameter("returnTo"));
        AdminWebHelper.seeOther(request, response, "list".equals(returnTo) ? "/admin/invitations" : "/admin/invitations/" + id);
    }

    private void handleSendNotification(HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        Long id = AdminWebHelper.positiveId(request.getParameter("id"));
        if (id == null) {
            AdminWebHelper.forwardNotFound(request, response);
            return;
        }
        if (notificationService == null) {
            AdminWebHelper.flashError(request, "Le module de notifications n’est pas disponible.");
            AdminWebHelper.seeOther(request, response, "/admin/invitations/" + id);
            return;
        }
        try {
            EventInvitation invitation = invitationService.getInvitationWithDetails(id);
            if (invitation == null) {
                AdminWebHelper.forwardNotFound(request, response);
                return;
            }
            if (!"yes".equals(request.getParameter("confirmed"))) {
                throw new IllegalArgumentException("Cochez la confirmation d’envoi avant de continuer.");
            }
            String channelChoice = AdminWebHelper.trimToNull(request.getParameter("sendChannel"));
            if (channelChoice == null) channelChoice = "EMAIL";
            boolean sendEmail = "EMAIL".equals(channelChoice) || "BOTH".equals(channelChoice);
            boolean sendSms = "SMS".equals(channelChoice) || "BOTH".equals(channelChoice);
            String email = request.getParameter("recipientEmail");
            String phone = request.getParameter("recipientPhone");
            String note = AdminWebHelper.trimToNull(request.getParameter("customNote"));

            var queued = notificationService.sendInvitationNotifications(
                    invitation, email, phone, sendEmail, sendSms, note);
            var mode = notificationService.getSettings().getMode();
            AdminWebHelper.flashSuccess(request,
                    queued.size() + " notification(s) d’invitation mise(s) en file ("
                            + AdminWebHelper.notificationModeLabel(mode)
                            + "). Aucune utilisation de l’invitation n’a été consommée.");
        } catch (IllegalArgumentException | IllegalStateException failure) {
            AdminWebHelper.flashError(request, failure.getMessage());
        }
        AdminWebHelper.seeOther(request, response, "/admin/invitations/" + id);
    }

    private void populateFormModel(HttpServletRequest request, Long selectedEventId, String label,
                                   String maxUsesRaw, String validityHoursRaw, String expiresAtRaw, String expiryMode) {
        LocalDateTime now = LocalDateTime.now();
        BookingRulesService rules = rulesService();
        EffectiveBookingRules globalRules = rules.getGlobalRules();
        Map<Long, EffectiveBookingRules> overrides = rules.getOverridesByEventId();

        List<EventFormOption> options = eventService.getAllEvents().stream()
                .filter(e -> e.getStatut() == EventStatus.PUBLIE && e.getDateDebut().isAfter(now))
                .map(e -> {
                    EffectiveBookingRules eff = overrides.getOrDefault(e.getId(), globalRules);
                    boolean enabled = eff.reservationsEnabled() && eff.invitationsEnabled();
                    return new EventFormOption(
                            e.getId(),
                            e.getTitre(),
                            AdminWebHelper.formatDateTime(e.getDateDebut()),
                            e.getLieu(),
                            enabled,
                            eff.invitationValidityHours(),
                            eff.invitationMaxUses(),
                            eff.customized()
                    );
                })
                .toList();

        EffectiveBookingRules selectedRules = selectedEventId != null
                ? rules.getEffectiveRules(selectedEventId)
                : globalRules;

        request.setAttribute("eventOptions", options);
        request.setAttribute("selectedEventId", selectedEventId);
        request.setAttribute("selectedRules", selectedRules);
        request.setAttribute("label", label);
        request.setAttribute("maxUses", maxUsesRaw.isBlank() ? String.valueOf(selectedRules.invitationMaxUses()) : maxUsesRaw);
        request.setAttribute("validityHours", validityHoursRaw.isBlank() ? String.valueOf(selectedRules.invitationValidityHours()) : validityHoursRaw);
        request.setAttribute("expiresAt", expiresAtRaw.isBlank()
                ? AdminWebHelper.formatInputDateTime(now.plusHours(selectedRules.invitationValidityHours()))
                : expiresAtRaw);
        request.setAttribute("expiryMode", expiryMode);
    }

    private static InvitationRow toRow(HttpServletRequest request, EventInvitation inv, LocalDateTime now) {
        InvitationStatus st = inv.getComputedStatus(now);
        return new InvitationRow(
                inv.getId() != null ? inv.getId() : 0L,
                inv.getLabel(),
                AdminWebHelper.buildInviteUrl(request, inv.getToken()),
                inv.getEvent() != null && inv.getEvent().getId() != null ? inv.getEvent().getId() : 0L,
                inv.getEvent() != null ? inv.getEvent().getTitre() : "",
                inv.getEvent() != null ? AdminWebHelper.formatDateTime(inv.getEvent().getDateDebut()) : "",
                inv.getEvent() != null ? inv.getEvent().getLieu() : "",
                inv.getCreatedBy() != null ? inv.getCreatedBy().getNom() : "",
                AdminWebHelper.formatDateTime(inv.getCreatedAt()),
                AdminWebHelper.formatDateTime(inv.getExpiresAt()),
                inv.isRevoked() ? AdminWebHelper.formatDateTime(inv.getRevokedAt()) : "",
                inv.getMaxUses(),
                inv.getUsedCount(),
                inv.getRemainingUses(),
                st.name(),
                st.getLabel(),
                st == InvitationStatus.ACTIVE,
                st != InvitationStatus.REVOQUEE && st != InvitationStatus.EXPIREE
        );
    }

    private static InvitationStatus parseStatus(String raw) {
        String trimmed = AdminWebHelper.trimToNull(raw);
        if (trimmed == null) return null;
        try {
            return InvitationStatus.valueOf(trimmed);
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

    private static int parseInt(String raw, String message) {
        if (raw == null || raw.trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException invalid) {
            throw new IllegalArgumentException(message);
        }
    }

    public record EventFormOption(long id, String title, String dateTime, String venue,
                                  boolean invitationsEnabled, int maxValidityHours, int maxUses, boolean customized) {
        public long getId() { return id; }
        public String getTitle() { return title; }
        public String getDateTime() { return dateTime; }
        public String getVenue() { return venue; }
        public boolean isInvitationsEnabled() { return invitationsEnabled; }
        public int getMaxValidityHours() { return maxValidityHours; }
        public int getMaxUses() { return maxUses; }
        public boolean isCustomized() { return customized; }
    }

    public record InvitationRow(
            long id,
            String label,
            String inviteUrl,
            long eventId,
            String eventTitle,
            String eventDateTime,
            String eventVenue,
            String creatorName,
            String createdAt,
            String expiresAt,
            String revokedAt,
            int maxUses,
            int usedCount,
            int remainingUses,
            String statusCode,
            String statusLabel,
            boolean active,
            boolean revocable
    ) {
        public long getId() { return id; }
        public String getLabel() { return label; }
        public String getInviteUrl() { return inviteUrl; }
        public long getEventId() { return eventId; }
        public String getEventTitle() { return eventTitle; }
        public String getEventDateTime() { return eventDateTime; }
        public String getEventVenue() { return eventVenue; }
        public String getCreatorName() { return creatorName; }
        public String getCreatedAt() { return createdAt; }
        public String getExpiresAt() { return expiresAt; }
        public String getRevokedAt() { return revokedAt; }
        public int getMaxUses() { return maxUses; }
        public int getUsedCount() { return usedCount; }
        public int getRemainingUses() { return remainingUses; }
        public String getStatusCode() { return statusCode; }
        public String getStatusLabel() { return statusLabel; }
        public boolean isActive() { return active; }
        public boolean isRevocable() { return revocable; }
    }

    public record InvitationReservationRow(
            long id,
            String clientName,
            String clientEmail,
            int quantity,
            String bookedAt,
            String statusCode,
            String statusLabel
    ) {
        public long getId() { return id; }
        public String getClientName() { return clientName; }
        public String getClientEmail() { return clientEmail; }
        public int getQuantity() { return quantity; }
        public String getBookedAt() { return bookedAt; }
        public String getStatusCode() { return statusCode; }
        public String getStatusLabel() { return statusLabel; }
    }
}
