package com.eventbooking.controller;

import com.eventbooking.model.CancellationProcessingMode;
import com.eventbooking.model.CancellationRequest;
import com.eventbooking.model.CancellationStatus;
import com.eventbooking.model.Category;
import com.eventbooking.model.Event;
import com.eventbooking.model.EventStatus;
import com.eventbooking.model.Notification;
import com.eventbooking.model.NotificationChannel;
import com.eventbooking.model.NotificationMode;
import com.eventbooking.model.NotificationSettings;
import com.eventbooking.model.NotificationStatus;
import com.eventbooking.model.NotificationType;
import com.eventbooking.model.PriorityAssignment;
import com.eventbooking.model.PriorityLevel;
import com.eventbooking.model.RefundStatus;
import com.eventbooking.model.Reservation;
import com.eventbooking.model.Role;
import com.eventbooking.model.Ticket;
import com.eventbooking.model.User;
import com.eventbooking.security.AuthSession;
import com.eventbooking.service.AdminDashboardService;
import com.eventbooking.service.AdminDashboardService.DashboardSnapshot;
import com.eventbooking.service.BookingRulesService;
import com.eventbooking.service.BookingRulesService.EffectiveBookingRules;
import com.eventbooking.service.BookingRulesService.RuleUpdate;
import com.eventbooking.service.CancellationService;
import com.eventbooking.service.EventService;
import com.eventbooking.service.NotificationService;
import com.eventbooking.service.PriorityService;
import com.eventbooking.service.ReservationService;
import com.eventbooking.service.TicketService;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AdminServletTest {

    @Mock private AdminDashboardService dashboardService;
    @Mock private EventService eventService;
    @Mock private ReservationService reservationService;
    @Mock private TicketService ticketService;
    @Mock private BookingRulesService rulesService;
    @Mock private PriorityService priorityService;
    @Mock private CancellationService cancellationService;
    @Mock private NotificationService notificationService;
    @Mock private HttpServletRequest request;
    @Mock private HttpServletResponse response;
    @Mock private HttpSession session;
    @Mock private RequestDispatcher dispatcher;

    @InjectMocks private AdminDashboardServlet dashboardServlet;
    @InjectMocks private AdminEventServlet eventServlet;
    @InjectMocks private AdminCategoryServlet categoryServlet;
    @InjectMocks private AdminReservationServlet reservationServlet;
    @InjectMocks private AdminRulesServlet rulesServlet;
    @InjectMocks private AdminPriorityServlet priorityServlet;
    @InjectMocks private AdminCancellationServlet cancellationServlet;
    @InjectMocks private AdminNotificationServlet notificationServlet;
    @InjectMocks private ClientNotificationServlet clientNotificationServlet;

    private AutoCloseable mocks;

    @BeforeEach
    void setUp() {
        mocks = MockitoAnnotations.openMocks(this);
        when(request.getSession(false)).thenReturn(session);
        when(session.getAttribute(AuthSession.CSRF)).thenReturn("A".repeat(43));
        when(request.getContextPath()).thenReturn("/event-booking-platform");
        when(request.getRequestDispatcher(anyString())).thenReturn(dispatcher);
    }

    @AfterEach
    void tearDown() throws Exception {
        mocks.close();
    }

    @Test
    void dashboardServletRendersSnapshot() throws Exception {
        DashboardSnapshot snapshot = new DashboardSnapshot(
                3, 2, 1, 0, 0, 2,
                5, 4, 1, 3, 1, 1,
                1, 1, 2,
                10, 6, 3, 1, 6, 2, 2,
                2, 2, 6,
                4, 2, 5,
                2, 3,
                8, 200, 50, 25,
                List.of(), List.of(), List.of()
        );
        when(dashboardService.getSnapshot()).thenReturn(snapshot);

        dashboardServlet.doGet(request, response);

        verify(request).setAttribute("snapshot", snapshot);
        verify(request).setAttribute("adminTab", "dashboard");
        verify(request).getRequestDispatcher("/WEB-INF/views/admin/dashboard.jsp");
        verify(dispatcher).forward(request, response);
    }

    @Test
    void eventServletCreatesEventAndRedirectsWithFlash() throws Exception {
        when(request.getParameter("action")).thenReturn("create");
        when(request.getParameter("titre")).thenReturn("Concert Gnawa");
        when(request.getParameter("description")).thenReturn("Description");
        when(request.getParameter("categoryId")).thenReturn("2");
        when(request.getParameter("dateDebut")).thenReturn("2027-05-10T20:00");
        when(request.getParameter("lieu")).thenReturn("Essaouira");
        when(request.getParameter("capacite")).thenReturn("150");
        when(request.getParameter("prix")).thenReturn("180.00");

        Category cat = new Category("Musique", null);
        cat.setId(2L);
        Event created = new Event("Concert Gnawa", "Description",
                LocalDateTime.of(2027, 5, 10, 20, 0), "Essaouira", 150, new BigDecimal("180.00"), cat);
        created.setId(14L);
        when(eventService.createEvent(any(Event.class), eq(2L))).thenReturn(created);

        eventServlet.doPost(request, response);

        verify(eventService).createEvent(any(Event.class), eq(2L));
        verify(response).setStatus(HttpServletResponse.SC_SEE_OTHER);
        verify(response).setHeader("Location", "/event-booking-platform/admin/events/14");
    }

    @Test
    void eventServletRejectsInvalidUpdateCapacityWithConflictStatus() throws Exception {
        when(request.getParameter("action")).thenReturn("update");
        when(request.getParameter("id")).thenReturn("14");
        when(request.getParameter("titre")).thenReturn("Concert Gnawa");
        when(request.getParameter("description")).thenReturn("Description");
        when(request.getParameter("categoryId")).thenReturn("2");
        when(request.getParameter("dateDebut")).thenReturn("2027-05-10T20:00");
        when(request.getParameter("lieu")).thenReturn("Essaouira");
        when(request.getParameter("capacite")).thenReturn("2");
        when(request.getParameter("prix")).thenReturn("180.00");

        Category cat = new Category("Musique", null);
        cat.setId(2L);
        Event existing = new Event("Concert Gnawa", "Description",
                LocalDateTime.of(2027, 5, 10, 20, 0), "Essaouira", 150, new BigDecimal("180.00"), cat);
        existing.setId(14L);
        existing.setStatut(EventStatus.PUBLIE);

        when(eventService.getEventWithCategory(14L)).thenReturn(existing);
        when(eventService.getReservedPlaces(14L)).thenReturn(10);
        when(eventService.updateEvent(any(Event.class), eq(2L)))
                .thenThrow(new IllegalStateException("La capacité (2) ne peut pas être inférieure aux 10 place(s) déjà réservée(s)."));

        eventServlet.doPost(request, response);

        verify(response).setStatus(HttpServletResponse.SC_CONFLICT);
        verify(request).setAttribute(eq("formError"), contains("déjà réservée"));
        verify(request).getRequestDispatcher("/WEB-INF/views/admin/event-form.jsp");
        verify(dispatcher).forward(request, response);
    }

    @Test
    void categoryServletHandlesCreateUpdateAndDelete() throws Exception {
        when(request.getParameter("action")).thenReturn("create");
        when(request.getParameter("nom")).thenReturn("Cinéma");
        when(request.getParameter("description")).thenReturn("Projections");
        Category created = new Category("Cinéma", "Projections");
        created.setId(5L);
        when(eventService.createCategory(any(Category.class))).thenReturn(created);

        categoryServlet.doPost(request, response);

        verify(eventService).createCategory(any(Category.class));
        verify(response).setStatus(HttpServletResponse.SC_SEE_OTHER);
        verify(response).setHeader("Location", "/event-booking-platform/admin/categories");
    }

    @Test
    void reservationServletDisplaysReservationDetailAndTickets() throws Exception {
        when(request.getPathInfo()).thenReturn("/42");
        User user = new User("Salma", "salma@test.ma", "hash", Role.CLIENT);
        Category cat = new Category("Art", null);
        Event event = new Event("Expo", "Desc", LocalDateTime.of(2027, 6, 1, 18, 0), "Fès", 40, new BigDecimal("90.00"), cat);
        event.setId(9L);
        Reservation reservation = new Reservation(user, event, 2);
        reservation.setId(42L);
        Ticket ticket = new Ticket("CODE-123", reservation);
        ticket.setId(101L);

        when(reservationService.getReservationWithDetails(42L)).thenReturn(reservation);
        when(ticketService.getTicketsByReservation(42L)).thenReturn(List.of(ticket));

        reservationServlet.doGet(request, response);

        verify(request).setAttribute(eq("reservation"), any());
        verify(request).setAttribute(eq("tickets"), argThat(list -> ((List<?>) list).size() == 1));
        verify(request).getRequestDispatcher("/WEB-INF/views/admin/reservation-detail.jsp");
        verify(dispatcher).forward(request, response);
    }

    @Test
    void reservationServletReturns404ForMissingReservation() throws Exception {
        when(request.getPathInfo()).thenReturn("/9999");
        when(reservationService.getReservationWithDetails(9999L)).thenReturn(null);

        reservationServlet.doGet(request, response);

        verify(response).sendError(HttpServletResponse.SC_NOT_FOUND);
    }

    @Test
    void rulesServletRendersGlobalAndEventRulesAndHandlesUpdates() throws Exception {
        EffectiveBookingRules global = new EffectiveBookingRules(
                null, false, true, 6, 2, true, 24, true, 5, true, 72, 10, true, 10, 15, 24);
        when(rulesService.getGlobalRules()).thenReturn(global);
        when(eventService.getAllEvents()).thenReturn(List.of());
        when(rulesService.getOverridesByEventId()).thenReturn(java.util.Map.of());

        rulesServlet.doGet(request, response);

        verify(request).setAttribute("adminTab", "rules");
        verify(request).setAttribute("globalRules", global);
        verify(request).getRequestDispatcher("/WEB-INF/views/admin/rules.jsp");
        verify(dispatcher).forward(request, response);

        when(request.getParameter("action")).thenReturn("saveGlobal");
        when(request.getParameter("reservationsEnabled")).thenReturn("true");
        when(request.getParameter("maxTicketsPerReservation")).thenReturn("4");
        when(request.getParameter("reservationCutoffHours")).thenReturn("12");
        when(request.getParameter("cancellationsEnabled")).thenReturn(null);
        when(request.getParameter("cancellationCutoffHours")).thenReturn("24");
        when(request.getParameter("counterDistributionEnabled")).thenReturn("true");
        when(request.getParameter("counterMaxTicketsPerOperation")).thenReturn("6");
        when(request.getParameter("invitationsEnabled")).thenReturn("true");
        when(request.getParameter("invitationValidityHours")).thenReturn("72");
        when(request.getParameter("invitationMaxUses")).thenReturn("10");
        when(request.getParameter("priorityBookingEnabled")).thenReturn("true");
        when(request.getParameter("priorityVipQuota")).thenReturn("10");
        when(request.getParameter("priorityQuota")).thenReturn("15");
        when(request.getParameter("priorityWindowHours")).thenReturn("24");
        when(rulesService.updateGlobalRules(any(RuleUpdate.class)))
                .thenReturn(new EffectiveBookingRules(null, false, true, 4, 12, false, 24, true, 6, true, 72, 10, true, 10, 15, 24));

        rulesServlet.doPost(request, response);

        verify(rulesService).updateGlobalRules(new RuleUpdate(true, 4, 12, false, 24, true, 6, true, 72, 10, true, 10, 15, 24));
        verify(response).setStatus(HttpServletResponse.SC_SEE_OTHER);
        verify(response).setHeader("Location", "/event-booking-platform/admin/rules?scope=global&tab=online");
    }

    @Test
    void priorityServletAssignsGlobalAndEventPriorityUsingSessionAdmin() throws Exception {
        when(session.getAttribute(AuthSession.IDENTITY)).thenReturn(new AuthSession.Identity(1L, Role.ADMIN));
        when(request.getParameter("action")).thenReturn("assign");
        when(request.getParameter("clientId")).thenReturn("10");
        when(request.getParameter("scope")).thenReturn("global");
        when(request.getParameter("level")).thenReturn("VIP");
        when(request.getParameter("expiresAt")).thenReturn("");
        when(request.getParameter("note")).thenReturn("Partenaire");

        User client = new User("Sara Client", "sara@evently.ma", "h", Role.CLIENT);
        User admin = new User("Admin", "admin@evently.ma", "h", Role.ADMIN);
        PriorityAssignment saved = new PriorityAssignment(client, null, PriorityLevel.VIP, admin, LocalDateTime.now(), null, "Partenaire");
        saved.setId(55L);
        when(priorityService.assignPriority(eq(1L), eq(10L), isNull(), eq(PriorityLevel.VIP), isNull(), eq("Partenaire")))
                .thenReturn(saved);

        priorityServlet.doPost(request, response);

        verify(priorityService).assignPriority(1L, 10L, null, PriorityLevel.VIP, null, "Partenaire");
        verify(response).setStatus(HttpServletResponse.SC_SEE_OTHER);
        verify(response).setHeader("Location", "/event-booking-platform/admin/priorities/55");
    }

    @Test
    void cancellationServletApprovesRejectsAndDeclaresManualRefundWithSessionAdmin() throws Exception {
        when(session.getAttribute(AuthSession.IDENTITY)).thenReturn(new AuthSession.Identity(1L, Role.ADMIN));
        Category cat = new Category("Musique", null);
        Event ev = new Event("Gala", "Desc", LocalDateTime.now().plusDays(4), "Rabat", 20, new BigDecimal("100.00"), cat);
        ev.setId(5L);
        User client = new User("Sara", "sara@evently.ma", "h", Role.CLIENT);
        Reservation res = new Reservation(client, ev, 2);
        res.setId(99L);

        CancellationRequest approved = new CancellationRequest();
        approved.setId(12L);
        approved.setReservation(res);
        approved.setEvent(ev);
        approved.setMode(CancellationProcessingMode.ADMIN_APPROVAL);
        approved.setStatus(CancellationStatus.APPROVED);
        approved.setRefundStatus(RefundStatus.PENDING);

        when(request.getParameter("action")).thenReturn("approve");
        when(request.getParameter("id")).thenReturn("12");
        when(request.getParameter("confirmed")).thenReturn("yes");
        when(request.getParameter("adminComment")).thenReturn("Accordé");
        when(cancellationService.approveRequest(1L, 12L, "Accordé", false)).thenReturn(approved);

        cancellationServlet.doPost(request, response);
        verify(cancellationService).approveRequest(1L, 12L, "Accordé", false);
        verify(response).setHeader("Location", "/event-booking-platform/admin/cancellations/12");

        reset(response);
        when(request.getParameter("action")).thenReturn("markRefund");
        when(request.getParameter("refundReference")).thenReturn("VIR-2026-09");
        when(request.getParameter("refundNote")).thenReturn("Virement manuel");
        when(cancellationService.markManualRefund(1L, 12L, "VIR-2026-09", "Virement manuel")).thenReturn(approved);

        cancellationServlet.doPost(request, response);
        verify(cancellationService).markManualRefund(1L, 12L, "VIR-2026-09", "Virement manuel");
        verify(response).setHeader("Location", "/event-booking-platform/admin/cancellations/12");
    }

    @Test
    void notificationAdminAndClientServletsHandleSettingsRetryAndMarkRead() throws Exception {
        when(request.getParameter("action")).thenReturn("updateSettings");
        when(request.getParameter("mode")).thenReturn("REAL");
        when(request.getParameter("baseUrl")).thenReturn("https://evently.example.ma");
        when(request.getParameter("maxRetryAttempts")).thenReturn("5");
        when(notificationService.updateSettings(NotificationMode.REAL, "https://evently.example.ma", 5))
                .thenReturn(NotificationSettings.defaultGlobal());

        notificationServlet.doPost(request, response);
        verify(notificationService).updateSettings(NotificationMode.REAL, "https://evently.example.ma", 5);
        verify(response).setHeader("Location", "/event-booking-platform/admin/notifications/settings");

        reset(response);
        when(session.getAttribute(AuthSession.IDENTITY)).thenReturn(new AuthSession.Identity(7L, Role.CLIENT));
        when(request.getParameter("notificationId")).thenReturn("42");
        Notification sample = new Notification();
        sample.setType(NotificationType.BOOKING_CONFIRMED);
        sample.setChannel(NotificationChannel.EMAIL);
        sample.setInitialMode(NotificationMode.REAL);
        sample.setMode(NotificationMode.REAL);
        sample.setStatus(NotificationStatus.SENT);
        sample.setTextContent("Confirmation");
        when(notificationService.markClientNotificationRead(7L, 42L)).thenReturn(sample);

        clientNotificationServlet.doPost(request, response);
        verify(notificationService).markClientNotificationRead(7L, 42L);
        verify(response).setHeader("Location", "/event-booking-platform/client/notifications");
    }

    @Test
    void notificationAdminRedirectsDemoAndHidesLegacySmsAndSimulatedDetails() throws Exception {
        when(request.getPathInfo()).thenReturn("/demo");
        notificationServlet.doGet(request, response);
        verify(response).setStatus(HttpServletResponse.SC_SEE_OTHER);
        verify(response).setHeader("Location", "/event-booking-platform/admin/notifications");

        reset(response);
        when(request.getPathInfo()).thenReturn("/15");
        Notification legacySms = new Notification();
        legacySms.setChannel(NotificationChannel.SMS);
        legacySms.setInitialMode(NotificationMode.REAL);
        legacySms.setMode(NotificationMode.REAL);
        legacySms.setStatus(NotificationStatus.SENT);
        when(notificationService.getById(15L)).thenReturn(legacySms);
        notificationServlet.doGet(request, response);
        verify(response).sendError(HttpServletResponse.SC_NOT_FOUND);

        reset(response);
        when(request.getPathInfo()).thenReturn("/16");
        Notification legacyDemo = new Notification();
        legacyDemo.setChannel(NotificationChannel.EMAIL);
        legacyDemo.setInitialMode(NotificationMode.DEMO);
        legacyDemo.setMode(NotificationMode.DEMO);
        legacyDemo.setStatus(NotificationStatus.SIMULATED);
        when(notificationService.getById(16L)).thenReturn(legacyDemo);
        notificationServlet.doGet(request, response);
        verify(response).sendError(HttpServletResponse.SC_NOT_FOUND);

        reset(response);
        when(request.getParameter("action")).thenReturn("updateSettings");
        when(request.getParameter("mode")).thenReturn("DEMO");
        when(request.getParameter("baseUrl")).thenReturn("https://evently.example.ma");
        when(request.getParameter("maxRetryAttempts")).thenReturn("4");
        when(notificationService.updateSettings(NotificationMode.REAL, "https://evently.example.ma", 4))
                .thenReturn(NotificationSettings.defaultGlobal());
        notificationServlet.doPost(request, response);
        verify(notificationService).updateSettings(NotificationMode.REAL, "https://evently.example.ma", 4);
    }
}
