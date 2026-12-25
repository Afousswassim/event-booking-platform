package com.eventbooking.controller;

import com.eventbooking.model.Category;
import com.eventbooking.model.Event;
import com.eventbooking.model.EventInvitation;
import com.eventbooking.model.EventStatus;
import com.eventbooking.model.InvitationStatus;
import com.eventbooking.model.PriorityLevel;
import com.eventbooking.model.Reservation;
import com.eventbooking.model.ReservationSource;
import com.eventbooking.model.Role;
import com.eventbooking.model.Ticket;
import com.eventbooking.model.User;
import com.eventbooking.security.AuthSession;
import com.eventbooking.service.BookingRulesService;
import com.eventbooking.service.BookingRulesService.EffectiveBookingRules;
import com.eventbooking.service.EventService;
import com.eventbooking.service.InvitationService;
import com.eventbooking.service.InvitationService.PublicInvitationCheck;
import com.eventbooking.service.ReservationService;
import com.eventbooking.service.UserService;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class InviteServletTest {

    @Mock private InvitationService invitationService;
    @Mock private ReservationService reservationService;
    @Mock private EventService eventService;
    @Mock private UserService users;
    @Mock private BookingRulesService bookingRules;
    @Mock private HttpServletRequest request;
    @Mock private HttpServletResponse response;
    @Mock private HttpSession session;
    @Mock private RequestDispatcher dispatcher;

    @InjectMocks private InviteServlet inviteServlet;
    @InjectMocks private AdminInvitationServlet adminInvitationServlet;

    private AutoCloseable mocks;

    @BeforeEach
    void setUp() {
        mocks = MockitoAnnotations.openMocks(this);
        when(request.getContextPath()).thenReturn("/event-booking-platform");
        when(request.getRequestDispatcher(anyString())).thenReturn(dispatcher);
    }

    @AfterEach
    void tearDown() throws Exception {
        mocks.close();
    }

    @Test
    void buildInviteUrlUsesRequestConfigurationWithoutHardcodedHost() {
        when(request.getScheme()).thenReturn("https");
        when(request.getServerName()).thenReturn("billetterie.evently.ma");
        when(request.getServerPort()).thenReturn(443);
        when(request.getContextPath()).thenReturn("/app");

        assertEquals("https://billetterie.evently.ma/app/invite/TokEn1234567890Ab",
                AdminWebHelper.buildInviteUrl(request, "TokEn1234567890Ab"));
    }

    @Test
    void publicGetRendersInvitationWithoutConsumingAndSetsNoReferrerPolicy() throws Exception {
        String token = "PublicValidToken_1234567890";
        Category cat = new Category("Musique", null);
        Event ev = new Event("Soirée VIP", "Desc", LocalDateTime.now().plusDays(5), "Casa", 50, BigDecimal.TEN, cat);
        ev.setId(4L);
        ev.setStatut(EventStatus.PUBLIE);

        PublicInvitationCheck view = new PublicInvitationCheck(
                true, token, "Partenaires", InvitationStatus.ACTIVE,
                LocalDateTime.now(), LocalDateTime.now().plusHours(24),
                2, 0, 2, ev, 50, 50, PriorityLevel.STANDARD, 4, true, false, false, null
        );
        when(request.getPathInfo()).thenReturn("/" + token);
        when(invitationService.evaluateForPublicView(token, null, null)).thenReturn(view);

        inviteServlet.doGet(request, response);

        verify(response).setHeader("Referrer-Policy", "no-referrer");
        verify(request).setAttribute("inviteFound", true);
        verify(request).setAttribute("bookable", true);
        verify(request).setAttribute("authenticated", false);
        verify(request).getRequestDispatcher("/WEB-INF/views/invite.jsp");
        verify(dispatcher).forward(request, response);
        verifyNoInteractions(reservationService);
    }

    @Test
    void postRejectsEventIdTamperingAndPreventsDoubleSubmissionReplay() throws Exception {
        String token = "ClientValidToken_1234567890";
        AuthSession.Identity client = new AuthSession.Identity(9L, Role.CLIENT);
        Category cat = new Category("Musique", null);
        Event ev = new Event("Gala", "Desc", LocalDateTime.now().plusDays(5), "Rabat", 50, new BigDecimal("100.00"), cat);
        ev.setId(7L);
        ev.setStatut(EventStatus.PUBLIE);

        PublicInvitationCheck view = new PublicInvitationCheck(
                true, token, "VIP", InvitationStatus.ACTIVE,
                LocalDateTime.now(), LocalDateTime.now().plusHours(24),
                2, 0, 2, ev, 50, 50, PriorityLevel.VIP, 4, true, false, false, null
        );

        java.util.Map<String, Object> sessionStore = new java.util.HashMap<>();
        sessionStore.put(AuthSession.IDENTITY, client);
        sessionStore.put(AuthSession.CSRF, "C".repeat(43));
        when(request.getSession(false)).thenReturn(session);
        when(session.getAttribute(anyString())).thenAnswer(inv -> sessionStore.get(inv.getArgument(0)));
        doAnswer(inv -> {
            sessionStore.put(inv.getArgument(0), inv.getArgument(1));
            return null;
        }).when(session).setAttribute(anyString(), any());

        when(request.getPathInfo()).thenReturn("/" + token);
        when(invitationService.evaluateForPublicView(token, 9L, Role.CLIENT)).thenReturn(view);
        when(users.profile(9L)).thenReturn(new UserService.Profile(9L, "Sara", "sara@evently.ma", Role.CLIENT));
        when(bookingRules.getEffectiveRules(7L)).thenReturn(
                new EffectiveBookingRules(7L, false, true, 4, 0, true, 0, false, 8, true, 48, 2, false, 0, 0, 24));

        // 1. GET initial crée le checkoutToken
        inviteServlet.doGet(request, response);
        org.mockito.ArgumentCaptor<Object> tokenCaptor = org.mockito.ArgumentCaptor.forClass(Object.class);
        verify(request, atLeastOnce()).setAttribute(eq("checkoutToken"), tokenCaptor.capture());
        String checkoutToken = (String) tokenCaptor.getValue();

        // 2. Tentative avec eventId manipulé -> 400 Bad Request sans appeler ReservationService
        when(request.getParameter("eventId")).thenReturn("999");
        when(request.getParameter("checkoutToken")).thenReturn(checkoutToken);
        when(request.getParameter("quantity")).thenReturn("2");
        when(request.getParameter("confirmed")).thenReturn("yes");
        inviteServlet.doPost(request, response);
        verify(response).setStatus(HttpServletResponse.SC_BAD_REQUEST);
        verifyNoInteractions(reservationService);

        // 3. Soumission valide puis rejeu du même checkoutToken -> 1 seule réservation créée
        reset(response);
        when(request.getParameter("eventId")).thenReturn("7");
        Reservation saved = new Reservation(new User("Sara", "sara@evently.ma", "h", Role.CLIENT), ev, 2);
        saved.setId(88L);
        saved.setSource(ReservationSource.INVITATION);
        Ticket t1 = new Ticket("UUID-1", saved);
        t1.setId(501L);
        saved.addTicket(t1);
        when(reservationService.reserverViaInvitation(9L, token, 2, new BigDecimal("100.00"))).thenReturn(saved);

        inviteServlet.doPost(request, response);
        inviteServlet.doPost(request, response);

        verify(reservationService, times(1)).reserverViaInvitation(9L, token, 2, new BigDecimal("100.00"));
        verify(response, times(2)).setHeader("Location",
                "/event-booking-platform/invite/" + token + "?confirmation=" + checkoutToken);
    }

    @Test
    void adminInvitationServletCreatesAndRevokesInvitations() throws Exception {
        AuthSession.Identity admin = new AuthSession.Identity(1L, Role.ADMIN);
        when(request.getSession(false)).thenReturn(session);
        when(session.getAttribute(AuthSession.IDENTITY)).thenReturn(admin);
        when(session.getAttribute(AuthSession.CSRF)).thenReturn("A".repeat(43));

        Category cat = new Category("Musique", null);
        Event ev = new Event("Gala", "Desc", LocalDateTime.now().plusDays(10), "Casa", 50, BigDecimal.TEN, cat);
        ev.setId(3L);
        EventInvitation created = new EventInvitation("SecretToken_1234567890", "VIP", ev,
                new User("Admin", "a@evently.ma", "h", Role.ADMIN), LocalDateTime.now().plusHours(24), 2);
        created.setId(15L);

        when(request.getParameter("action")).thenReturn("create");
        when(request.getParameter("eventId")).thenReturn("3");
        when(request.getParameter("label")).thenReturn("VIP");
        when(request.getParameter("maxUses")).thenReturn("2");
        when(request.getParameter("expiryMode")).thenReturn("duration");
        when(request.getParameter("validityHours")).thenReturn("24");
        when(invitationService.createInvitation(1L, 3L, "VIP", 2, 24, null)).thenReturn(created);

        adminInvitationServlet.doPost(request, response);
        verify(response).setStatus(HttpServletResponse.SC_SEE_OTHER);
        verify(response).setHeader("Location", "/event-booking-platform/admin/invitations/15");

        reset(response);
        when(request.getParameter("action")).thenReturn("revoke");
        when(request.getParameter("id")).thenReturn("15");
        when(request.getParameter("returnTo")).thenReturn(null);
        when(invitationService.revokeInvitation(15L)).thenReturn(created);

        adminInvitationServlet.doPost(request, response);
        verify(invitationService).revokeInvitation(15L);
        verify(response).setHeader("Location", "/event-booking-platform/admin/invitations/15");
    }
}
