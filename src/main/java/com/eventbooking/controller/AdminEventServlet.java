package com.eventbooking.controller;

import com.eventbooking.model.Event;
import com.eventbooking.model.EventStatus;
import com.eventbooking.model.Reservation;
import com.eventbooking.model.ReservationSource;
import com.eventbooking.repository.ReservationRepository.QuotaUsageSummary;
import com.eventbooking.security.AuthSession;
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

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Contrôleur de gestion administrative des événements (/admin/events).
 */
@WebServlet({"/admin/events", "/admin/events/*"})
public class AdminEventServlet extends HttpServlet {

    private static final String LIST_VIEW = "/WEB-INF/views/admin/events.jsp";
    private static final String FORM_VIEW = "/WEB-INF/views/admin/event-form.jsp";
    private static final String DETAIL_VIEW = "/WEB-INF/views/admin/event-detail.jsp";

    @Inject
    private EventService eventService;

    @Inject
    private ReservationService reservationService;

    @Inject
    private BookingRulesService bookingRulesService;

    private BookingRulesService rulesService() {
        return bookingRulesService != null ? bookingRulesService : new BookingRulesService();
    }

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        AdminWebHelper.preparePage(request, "events");
        String path = request.getPathInfo();

        if (path == null || path.equals("/")) {
            showList(request, response);
            return;
        }
        if (path.equals("/new")) {
            showCreateForm(request, response);
            return;
        }
        if (path.equals("/edit")) {
            Long id = AdminWebHelper.positiveId(request.getParameter("id"));
            showEditForm(request, response, id);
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
            case "update" -> handleUpdate(request, response);
            case "publish" -> handleLifecycle(request, response, LifecycleAction.PUBLISH);
            case "cancel" -> handleLifecycle(request, response, LifecycleAction.CANCEL);
            case "complete" -> handleLifecycle(request, response, LifecycleAction.COMPLETE);
            case "delete" -> handleDelete(request, response);
            default -> response.sendError(HttpServletResponse.SC_BAD_REQUEST);
        }
    }

    private void showList(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        String query = AdminWebHelper.trimToNull(request.getParameter("q"));
        Long categoryId = AdminWebHelper.positiveId(request.getParameter("categoryId"));
        EventStatus status = parseStatus(request.getParameter("statut"));
        String sort = request.getParameter("sort");
        if (sort == null || !List.of("date-desc", "title", "price", "date-asc").contains(sort)) sort = "date-asc";

        Comparator<Event> order = switch (sort) {
            case "date-desc" -> Comparator.comparing(Event::getDateDebut).reversed();
            case "title" -> Comparator.comparing(Event::getTitre, String.CASE_INSENSITIVE_ORDER);
            case "price" -> Comparator.comparing(Event::getPrix);
            default -> Comparator.comparing(Event::getDateDebut);
        };
        List<Event> matching = eventService.searchEvents(query, categoryId, status).stream()
                .sorted(order.thenComparing(Event::getId)).toList();
        List<Event> page = AdminWebHelper.page(request, matching, "/admin/events", "q", "categoryId", "statut", "sort");
        Map<Long, Long> reservedMap = eventService.getReservedPlacesByEvent();
        Map<Long, Map<ReservationSource, Long>> bySourceMap = eventService.getReservedPlacesByEventAndSource();
        Map<Long, QuotaUsageSummary> quotaUsageMap = eventService.getQuotaUsageByEvent();
        Map<Long, Long> cancelledResMap = eventService.getCancelledReservationsByEvent();
        Map<Long, Long> releasedPlacesMap = eventService.getReleasedPlacesByEvent();
        EffectiveBookingRules globalRules = rulesService().getGlobalRules();
        Map<Long, EffectiveBookingRules> overrides = rulesService().getOverridesByEventId();
        LocalDateTime now = LocalDateTime.now();

        List<EventRow> rows = page.stream()
                .map(e -> {
                    Map<ReservationSource, Long> bySource = bySourceMap.getOrDefault(e.getId(), Map.of());
                    long reserved = reservedMap.getOrDefault(e.getId(), 0L);
                    EffectiveBookingRules eff = overrides.getOrDefault(e.getId(), globalRules);
                    QuotaUsageSummary usage = quotaUsageMap.getOrDefault(e.getId(), new QuotaUsageSummary(0, 0, 0));
                    EventQuotaState qs = PriorityService.computeQuotaState(e, eff, usage, (int) reserved, now);
                    return toEventRow(e, reserved,
                            bySource.getOrDefault(ReservationSource.ONLINE, 0L),
                            bySource.getOrDefault(ReservationSource.GUICHET, 0L),
                            bySource.getOrDefault(ReservationSource.INVITATION, 0L),
                            cancelledResMap.getOrDefault(e.getId(), 0L),
                            releasedPlacesMap.getOrDefault(e.getId(), 0L),
                            qs);
                })
                .toList();

        request.setAttribute("events", rows);
        request.setAttribute("selectedSort", sort);
        request.setAttribute("categories", eventService.getAllCategories());
        request.setAttribute("statuses", EventStatus.values());
        request.setAttribute("query", query == null ? "" : query);
        request.setAttribute("selectedCategoryId", categoryId);
        request.setAttribute("selectedStatus", status != null ? status.name() : "");
        request.getRequestDispatcher(LIST_VIEW).forward(request, response);
    }

    private void showCreateForm(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        request.setAttribute("formMode", "create");
        request.setAttribute("categories", eventService.getAllCategories());
        request.setAttribute("reservedPlaces", 0);
        request.getRequestDispatcher(FORM_VIEW).forward(request, response);
    }

    private void showEditForm(HttpServletRequest request, HttpServletResponse response, Long id)
            throws ServletException, IOException {
        Event event = id == null ? null : eventService.getEventWithCategory(id);
        if (event == null) {
            AdminWebHelper.forwardNotFound(request, response);
            return;
        }
        if (event.getStatut() == EventStatus.TERMINE || event.getStatut() == EventStatus.ANNULE) {
            AdminWebHelper.flashError(request, "Un événement terminé ou annulé ne peut plus être modifié.");
            AdminWebHelper.seeOther(request, response, "/admin/events/" + id);
            return;
        }

        int reserved = eventService.getReservedPlaces(id);
        request.setAttribute("formMode", "edit");
        request.setAttribute("eventId", event.getId());
        request.setAttribute("eventStatus", event.getStatut().name());
        request.setAttribute("eventStatusLabel", AdminWebHelper.eventStatusLabel(event.getStatut()));
        request.setAttribute("titre", event.getTitre());
        request.setAttribute("description", event.getDescription() != null ? event.getDescription() : "");
        request.setAttribute("categoryId", event.getCategory() != null ? event.getCategory().getId() : null);
        request.setAttribute("dateDebut", AdminWebHelper.formatInputDateTime(event.getDateDebut()));
        request.setAttribute("lieu", event.getLieu());
        request.setAttribute("capacite", String.valueOf(event.getCapacite()));
        request.setAttribute("prix", event.getPrix() != null ? event.getPrix().toPlainString() : "0.00");
        request.setAttribute("reservedPlaces", reserved);
        request.setAttribute("categories", eventService.getAllCategories());
        request.getRequestDispatcher(FORM_VIEW).forward(request, response);
    }

    private void showDetail(HttpServletRequest request, HttpServletResponse response, Long id)
            throws ServletException, IOException {
        Event event = eventService.getEventWithCategory(id);
        if (event == null) {
            AdminWebHelper.forwardNotFound(request, response);
            return;
        }

        long reserved = eventService.getReservedPlaces(id);
        Map<ReservationSource, Long> bySource = eventService.getReservedPlacesByEventAndSource()
                .getOrDefault(id, Map.of());
        EffectiveBookingRules effRules = rulesService().getEffectiveRules(id);
        QuotaUsageSummary usage = eventService.getQuotaUsageByEvent().getOrDefault(id, new QuotaUsageSummary(0, 0, 0));
        LocalDateTime now = LocalDateTime.now();
        EventQuotaState quotaState = PriorityService.computeQuotaState(event, effRules, usage, (int) reserved, now);
        long cancelledReservationsCount = eventService.getCancelledReservationsByEvent().getOrDefault(id, 0L);
        long releasedPlacesCount = eventService.getReleasedPlacesByEvent().getOrDefault(id, 0L);

        EventRow row = toEventRow(event, reserved,
                bySource.getOrDefault(ReservationSource.ONLINE, 0L),
                bySource.getOrDefault(ReservationSource.GUICHET, 0L),
                bySource.getOrDefault(ReservationSource.INVITATION, 0L),
                cancelledReservationsCount,
                releasedPlacesCount,
                quotaState);
        List<Reservation> eventReservations = reservationService.getReservationsByEventWithDetails(id);
        List<EventReservationRow> reservationRows = eventReservations.stream()
                .map(r -> {
                    BigDecimal total = event.getPrix() != null
                            ? event.getPrix().multiply(BigDecimal.valueOf(r.getQuantite()))
                            : BigDecimal.ZERO;
                    return new EventReservationRow(
                            r.getId(),
                            r.getDisplayBeneficiaryName(),
                            r.getDisplayBeneficiaryEmail(),
                            r.getQuantite(),
                            AdminWebHelper.formatAmount(total),
                            AdminWebHelper.formatDateTime(r.getDateReservation()),
                            r.getStatut().name(),
                            AdminWebHelper.reservationStatusLabel(r.getStatut()),
                            r.getSource().name(),
                            AdminWebHelper.sourceLabel(r.getSource()),
                            r.getPriorityLevel().name(),
                            r.getPriorityLevel().getLabel()
                    );
                })
                .toList();

        boolean hasAnyReservations = !eventReservations.isEmpty();
        request.setAttribute("event", row);
        request.setAttribute("eventRules", effRules);
        request.setAttribute("quotaState", quotaState);
        request.setAttribute("releaseAtFormatted", AdminWebHelper.formatDateTime(quotaState.releaseAt()));
        request.setAttribute("cutoffConflict", BookingRulesService.hasCutoffConflictWithRelease(effRules));
        request.setAttribute("hasAnyReservations", hasAnyReservations);
        request.setAttribute("reservations", reservationRows);
        request.getRequestDispatcher(DETAIL_VIEW).forward(request, response);
    }

    private void handleCreate(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        FormInput input = readFormInput(request);
        try {
            Event parsed = buildEventFromInput(input);
            Event created = eventService.createEvent(parsed, input.categoryId());
            if ("true".equals(request.getParameter("publishNow"))) {
                try {
                    eventService.publishEvent(created.getId());
                    AdminWebHelper.flashSuccess(request, "Événement « " + created.getTitre() + " » créé et publié.");
                } catch (IllegalStateException publishIssue) {
                    AdminWebHelper.flashError(request,
                            "Événement créé en brouillon, mais publication impossible : " + publishIssue.getMessage());
                }
            } else {
                AdminWebHelper.flashSuccess(request, "Événement « " + created.getTitre() + " » créé en brouillon.");
            }
            AdminWebHelper.seeOther(request, response, "/admin/events/" + created.getId());
        } catch (IllegalArgumentException | IllegalStateException failure) {
            reRenderFormWithError(request, response, "create", null, null, 0, input, failure.getMessage(),
                    failure instanceof IllegalStateException ? HttpServletResponse.SC_CONFLICT : HttpServletResponse.SC_BAD_REQUEST);
        }
    }

    private void handleUpdate(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        Long id = AdminWebHelper.positiveId(request.getParameter("id"));
        Event existing = id == null ? null : eventService.getEventWithCategory(id);
        if (existing == null) {
            AdminWebHelper.forwardNotFound(request, response);
            return;
        }
        FormInput input = readFormInput(request);
        int reserved = eventService.getReservedPlaces(id);
        try {
            Event updatedPayload = buildEventFromInput(input);
            updatedPayload.setId(id);
            Event updated = eventService.updateEvent(updatedPayload, input.categoryId());
            AdminWebHelper.flashSuccess(request, "Événement « " + updated.getTitre() + " » mis à jour.");
            AdminWebHelper.seeOther(request, response, "/admin/events/" + id);
        } catch (IllegalArgumentException | IllegalStateException failure) {
            reRenderFormWithError(request, response, "edit", id, existing.getStatut(), reserved, input, failure.getMessage(),
                    failure instanceof IllegalStateException ? HttpServletResponse.SC_CONFLICT : HttpServletResponse.SC_BAD_REQUEST);
        }
    }

    private void handleLifecycle(HttpServletRequest request, HttpServletResponse response, LifecycleAction action)
            throws IOException {
        Long id = AdminWebHelper.positiveId(request.getParameter("id"));
        if (id == null) {
            AdminWebHelper.forwardNotFound(request, response);
            return;
        }
        try {
            switch (action) {
                case PUBLISH -> {
                    Event published = eventService.publishEvent(id);
                    AdminWebHelper.flashSuccess(request, "Événement « " + published.getTitre() + " » publié.");
                }
                case CANCEL -> {
                    var identity = AuthSession.identity(request.getSession(false));
                    String reason = request.getParameter("reason");
                    boolean confirmed = "yes".equals(request.getParameter("confirmed"));
                    if (!confirmed) {
                        throw new IllegalArgumentException("Cochez la confirmation explicite avant d’annuler l’événement.");
                    }
                    boolean fullRefund = request.getParameter("fullRefundDefault") == null
                            || "true".equalsIgnoreCase(request.getParameter("fullRefundDefault"))
                            || "on".equalsIgnoreCase(request.getParameter("fullRefundDefault"));
                    Event cancelled = eventService.cancelEvent(identity != null ? identity.id() : null, id, reason, fullRefund);
                    AdminWebHelper.flashSuccess(request,
                            "Événement « " + cancelled.getTitre() + " » annulé : réservations actives et billets non utilisés clôturés.");
                }
                case COMPLETE -> {
                    Event completed = eventService.completeEvent(id);
                    AdminWebHelper.flashSuccess(request, "Événement « " + completed.getTitre() + " » marqué comme terminé.");
                }
            }
        } catch (IllegalArgumentException | IllegalStateException failure) {
            AdminWebHelper.flashError(request, failure.getMessage());
        }
        String returnTo = AdminWebHelper.trimToNull(request.getParameter("returnTo"));
        String target = "list".equals(returnTo) ? "/admin/events" : "/admin/events/" + id;
        AdminWebHelper.seeOther(request, response, target);
    }

    private void handleDelete(HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        Long id = AdminWebHelper.positiveId(request.getParameter("id"));
        if (id == null) {
            AdminWebHelper.forwardNotFound(request, response);
            return;
        }
        try {
            boolean deleted = eventService.deleteEvent(id);
            if (deleted) {
                AdminWebHelper.flashSuccess(request, "L’événement a été supprimé.");
            } else {
                AdminWebHelper.flashError(request, "Événement introuvable.");
            }
            AdminWebHelper.seeOther(request, response, "/admin/events");
        } catch (IllegalArgumentException | IllegalStateException failure) {
            AdminWebHelper.flashError(request, failure.getMessage());
            String returnTo = AdminWebHelper.trimToNull(request.getParameter("returnTo"));
            AdminWebHelper.seeOther(request, response, "list".equals(returnTo) ? "/admin/events" : "/admin/events/" + id);
        }
    }

    private void reRenderFormWithError(HttpServletRequest request, HttpServletResponse response,
                                       String mode, Long eventId, EventStatus status, int reserved,
                                       FormInput input, String error, int httpStatus)
            throws ServletException, IOException {
        AdminWebHelper.preparePage(request, "events");
        response.setStatus(httpStatus);
        request.setAttribute("formMode", mode);
        request.setAttribute("eventId", eventId);
        if (status != null) {
            request.setAttribute("eventStatus", status.name());
            request.setAttribute("eventStatusLabel", AdminWebHelper.eventStatusLabel(status));
        }
        request.setAttribute("titre", input.titre());
        request.setAttribute("description", input.description());
        request.setAttribute("categoryId", input.categoryId());
        request.setAttribute("dateDebut", input.dateDebutRaw());
        request.setAttribute("lieu", input.lieu());
        request.setAttribute("capacite", input.capaciteRaw());
        request.setAttribute("prix", input.prixRaw());
        request.setAttribute("reservedPlaces", reserved);
        request.setAttribute("categories", eventService.getAllCategories());
        request.setAttribute("formError", error);
        request.getRequestDispatcher(FORM_VIEW).forward(request, response);
    }

    private static FormInput readFormInput(HttpServletRequest request) {
        return new FormInput(
                request.getParameter("titre") != null ? request.getParameter("titre") : "",
                request.getParameter("description") != null ? request.getParameter("description") : "",
                AdminWebHelper.positiveId(request.getParameter("categoryId")),
                request.getParameter("dateDebut") != null ? request.getParameter("dateDebut") : "",
                request.getParameter("lieu") != null ? request.getParameter("lieu") : "",
                request.getParameter("capacite") != null ? request.getParameter("capacite") : "",
                request.getParameter("prix") != null ? request.getParameter("prix") : ""
        );
    }

    private static Event buildEventFromInput(FormInput input) {
        if (input.categoryId() == null) {
            throw new IllegalArgumentException("Sélectionnez une catégorie valide.");
        }
        LocalDateTime startsAt;
        try {
            startsAt = LocalDateTime.parse(input.dateDebutRaw().trim());
        } catch (DateTimeParseException invalid) {
            throw new IllegalArgumentException("Saisissez une date et heure de début valides.");
        }
        int capacity;
        try {
            capacity = Integer.parseInt(input.capaciteRaw().trim());
        } catch (NumberFormatException invalid) {
            throw new IllegalArgumentException("Saisissez une capacité entière valide.");
        }
        BigDecimal price;
        try {
            price = new BigDecimal(input.prixRaw().trim().replace(',', '.'));
        } catch (NumberFormatException invalid) {
            throw new IllegalArgumentException("Saisissez un tarif numérique valide.");
        }

        Event event = new Event();
        event.setTitre(input.titre());
        event.setDescription(input.description());
        event.setDateDebut(startsAt);
        event.setLieu(input.lieu());
        event.setCapacite(capacity);
        event.setPrix(price);
        return event;
    }

    private static EventStatus parseStatus(String raw) {
        String trimmed = AdminWebHelper.trimToNull(raw);
        if (trimmed == null) return null;
        try {
            return EventStatus.valueOf(trimmed);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private static EventRow toEventRow(Event event, long reservedPlaces, long onlinePlaces,
                                       long counterPlaces, long invitationPlaces,
                                       long cancelledReservations, long releasedPlaces, EventQuotaState qs) {
        int capacity = event.getCapacite();
        int available = qs != null
                ? qs.totalRemaining()
                : (event.getStatut() == EventStatus.PUBLIE ? (int) Math.max(0, capacity - reservedPlaces) : 0);
        int publicRemaining = qs != null ? qs.publicRemaining() : available;
        int protectedRemaining = qs != null ? qs.protectedTotalRemaining() : 0;
        int fillRate = capacity > 0
                ? (int) Math.min(100, Math.round((reservedPlaces * 100.0) / capacity))
                : 0;
        EventStatus st = event.getStatut();
        boolean editable = st == EventStatus.BROUILLON || st == EventStatus.PUBLIE;
        boolean publishable = st == EventStatus.BROUILLON && event.getDateDebut().isAfter(LocalDateTime.now());
        boolean cancellable = st == EventStatus.BROUILLON || st == EventStatus.PUBLIE;
        boolean completable = st == EventStatus.PUBLIE;
        return new EventRow(
                event.getId(),
                event.getTitre(),
                EventServlet.imageFor(event),
                event.getDescription() != null ? event.getDescription() : "",
                event.getCategory() != null ? event.getCategory().getNom() : "",
                event.getCategory() != null ? event.getCategory().getId() : 0L,
                AdminWebHelper.formatDate(event.getDateDebut()),
                AdminWebHelper.formatTime(event.getDateDebut()),
                AdminWebHelper.formatDateTime(event.getDateDebut()),
                event.getLieu(),
                capacity,
                reservedPlaces,
                onlinePlaces,
                counterPlaces,
                invitationPlaces,
                cancelledReservations,
                releasedPlaces,
                available,
                publicRemaining,
                protectedRemaining,
                fillRate,
                AdminWebHelper.formatPriceLabel(event.getPrix()),
                st.name(),
                AdminWebHelper.eventStatusLabel(st),
                editable,
                publishable,
                cancellable,
                completable
        );
    }

    private enum LifecycleAction { PUBLISH, CANCEL, COMPLETE }

    private record FormInput(String titre, String description, Long categoryId,
                             String dateDebutRaw, String lieu, String capaciteRaw, String prixRaw) {}

    public record EventRow(
            long id,
            String title,
            String image,
            String description,
            String categoryName,
            long categoryId,
            String date,
            String time,
            String dateTime,
            String venue,
            int capacity,
            long reservedPlaces,
            long onlinePlaces,
            long counterPlaces,
            long invitationPlaces,
            long cancelledReservations,
            long releasedPlaces,
            int availablePlaces,
            int publicRemaining,
            int protectedRemaining,
            int fillRate,
            String price,
            String statusCode,
            String statusLabel,
            boolean editable,
            boolean publishable,
            boolean cancellable,
            boolean completable
    ) {
        public long getId() { return id; }
        public String getTitle() { return title; }
        public String getImage() { return image; }
        public String getDescription() { return description; }
        public String getCategoryName() { return categoryName; }
        public long getCategoryId() { return categoryId; }
        public String getDate() { return date; }
        public String getTime() { return time; }
        public String getDateTime() { return dateTime; }
        public String getVenue() { return venue; }
        public int getCapacity() { return capacity; }
        public long getReservedPlaces() { return reservedPlaces; }
        public long getOnlinePlaces() { return onlinePlaces; }
        public long getCounterPlaces() { return counterPlaces; }
        public long getInvitationPlaces() { return invitationPlaces; }
        public long getCancelledReservations() { return cancelledReservations; }
        public long getReleasedPlaces() { return releasedPlaces; }
        public int getAvailablePlaces() { return availablePlaces; }
        public int getPublicRemaining() { return publicRemaining; }
        public int getProtectedRemaining() { return protectedRemaining; }
        public int getFillRate() { return fillRate; }
        public String getPrice() { return price; }
        public String getStatusCode() { return statusCode; }
        public String getStatusLabel() { return statusLabel; }
        public boolean isEditable() { return editable; }
        public boolean isPublishable() { return publishable; }
        public boolean isCancellable() { return cancellable; }
        public boolean isCompletable() { return completable; }
    }

    public record EventReservationRow(
            long id,
            String clientName,
            String clientEmail,
            int quantity,
            String total,
            String bookedAt,
            String statusCode,
            String statusLabel,
            String sourceCode,
            String sourceLabel,
            String priorityCode,
            String priorityLabel
    ) {
        public long getId() { return id; }
        public String getClientName() { return clientName; }
        public String getClientEmail() { return clientEmail; }
        public int getQuantity() { return quantity; }
        public String getTotal() { return total; }
        public String getBookedAt() { return bookedAt; }
        public String getStatusCode() { return statusCode; }
        public String getStatusLabel() { return statusLabel; }
        public String getSourceCode() { return sourceCode; }
        public String getSourceLabel() { return sourceLabel; }
        public String getPriorityCode() { return priorityCode; }
        public String getPriorityLabel() { return priorityLabel; }
    }
}
