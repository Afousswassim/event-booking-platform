package com.eventbooking.service;

import com.eventbooking.BaseJpaTest;
import com.eventbooking.model.*;
import com.eventbooking.repository.*;
import com.eventbooking.service.BookingRulesService.RuleUpdate;
import com.eventbooking.service.ProviderConfiguration.EmailProviderKind;
import com.eventbooking.service.ProviderResult.FailureKind;
import com.sun.net.httpserver.HttpServer;
import jakarta.json.Json;
import jakarta.json.JsonObject;
import jakarta.json.JsonReader;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.io.StringReader;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class BrevoEmailProviderTest extends BaseJpaTest {

    @Test
    @DisplayName("Brevo HTTPS API : envoi HTML/texte + QR Code, headers api-key et parsing messageId")
    void sendsHtmlTextAndQrAttachmentViaBrevoHttpsContract() throws IOException {
        AtomicReference<String> capturedMethod = new AtomicReference<>();
        AtomicReference<String> capturedPath = new AtomicReference<>();
        AtomicReference<String> capturedApiKey = new AtomicReference<>();
        AtomicReference<String> capturedContentType = new AtomicReference<>();
        AtomicReference<String> capturedBody = new AtomicReference<>();

        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v3/smtp/email", exchange -> {
            capturedMethod.set(exchange.getRequestMethod());
            capturedPath.set(exchange.getRequestURI().getPath());
            capturedApiKey.set(exchange.getRequestHeaders().getFirst("api-key"));
            capturedContentType.set(exchange.getRequestHeaders().getFirst("content-type"));
            capturedBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] resp = "{\"messageId\":\"<20261225.brevo-ok@smtp-relay.mailin.fr>\"}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(201, resp.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(resp);
            }
        });
        server.start();
        try {
            String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/v3/smtp/email";
            ProviderConfiguration cfg = new ProviderConfiguration() {
                @Override public String getEmailProviderRaw() { return "BREVO"; }
                @Override public boolean isSmtpDisabled() { return true; }
                @Override public String getBrevoApiKey() { return "xkeysib-secret-test-key"; }
                @Override public String getBrevoSenderEmail() { return "no-reply@evently.ma"; }
                @Override public String getBrevoSenderName() { return "Evently"; }
                @Override public String getBrevoApiUrl() { return url; }
                @Override public String getSmtpTestRecipient() { return null; }
            };

            TicketRepository ticketRepo = mock(TicketRepository.class);
            Reservation reservation = new Reservation();
            reservation.setId(42L);
            reservation.setStatut(ReservationStatus.CONFIRMEE);

            Ticket ticket = new Ticket();
            ticket.setId(77L);
            ticket.setCodeUnique("EVT-QR-77-TEST");
            ticket.setStatut(TicketStatus.VALIDE);
            when(ticketRepo.findByReservation(42L)).thenReturn(List.of(ticket));

            Notification notif = new Notification();
            notif.setType(NotificationType.BOOKING_CONFIRMED);
            notif.setChannel(NotificationChannel.EMAIL);
            notif.setRecipient("client@evently.ma");
            notif.setRecipientName("Sara Client");
            notif.setSubject("Evently — Réservation confirmée (EVT-42)");
            notif.setTextContent("Bonjour Sara Client, votre réservation est confirmée.");
            notif.setHtmlContent("<html><body><h1>Réservation confirmée</h1></body></html>");
            notif.setReservation(reservation);

            BrevoEmailProvider provider = new BrevoEmailProvider(cfg, null, ticketRepo);
            ProviderResult result = provider.sendEmail(notif);

            assertThat(result.success()).isTrue();
            assertThat(result.simulated()).isFalse();
            assertThat(result.externalId()).isEqualTo("<20261225.brevo-ok@smtp-relay.mailin.fr>");
            assertThat(capturedMethod.get()).isEqualTo("POST");
            assertThat(capturedPath.get()).isEqualTo("/v3/smtp/email");
            assertThat(capturedApiKey.get()).isEqualTo("xkeysib-secret-test-key");
            assertThat(capturedContentType.get()).isEqualTo("application/json");

            try (JsonReader reader = Json.createReader(new StringReader(capturedBody.get()))) {
                JsonObject json = reader.readObject();
                assertThat(json.getJsonObject("sender").getString("email")).isEqualTo("no-reply@evently.ma");
                assertThat(json.getJsonObject("sender").getString("name")).isEqualTo("Evently");
                assertThat(json.getJsonArray("to").getJsonObject(0).getString("email")).isEqualTo("client@evently.ma");
                assertThat(json.getJsonArray("to").getJsonObject(0).getString("name")).isEqualTo("Sara Client");
                assertThat(json.getString("subject")).contains("EVT-42");
                assertThat(json.getString("htmlContent")).contains("<h1>Réservation confirmée</h1>");
                assertThat(json.getString("textContent")).contains("réservation est confirmée");
                assertThat(json.getJsonArray("attachment")).hasSize(1);
                assertThat(json.getJsonArray("attachment").getJsonObject(0).getString("name"))
                        .isEqualTo("Evently-billet-77.png");
                assertThat(json.getJsonArray("attachment").getJsonObject(0).getString("content")).isNotBlank();
            }
        } finally {
            server.stop(0);
        }
    }

    @Test
    @DisplayName("Brevo API : gestion erreurs 401/403, 429 quota, 400/500 et blocage destinataires démo sans exposer la clé API")
    void handlesBrevoErrorsQuotasDemoBlockingAndNeverLeaksApiKey() throws IOException {
        AtomicInteger statusCode = new AtomicInteger(401);
        AtomicReference<String> responseJson = new AtomicReference<>("{\"code\":\"unauthorized\",\"message\":\"Key not found xkeysib-should-be-masked\"}");

        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v3/smtp/email", exchange -> {
            byte[] bytes = responseJson.get().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(statusCode.get(), bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        server.start();
        try {
            String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/v3/smtp/email";
            ProviderConfiguration cfg = new ProviderConfiguration() {
                @Override public String getBrevoApiKey() { return "xkeysib-real-secret-value"; }
                @Override public String getBrevoSenderEmail() { return "sender@evently.ma"; }
                @Override public String getBrevoApiUrl() { return url; }
                @Override public String getSmtpTestRecipient() { return null; }
            };
            BrevoEmailProvider provider = new BrevoEmailProvider(cfg);

            Notification demo = new Notification();
            demo.setRecipient("ensiasd@client.com");
            assertThat(provider.sendEmail(demo).kind()).isEqualTo(FailureKind.INVALID_EMAIL);

            Notification notif = new Notification();
            notif.setRecipient("voyageur@evently.ma");
            notif.setSubject("Test");
            notif.setTextContent("Contenu");

            // 401 Unauthorized -> permanent failure, never marked sent, key never exposed
            ProviderResult r401 = provider.sendEmail(notif);
            assertThat(r401.success()).isFalse();
            assertThat(r401.permanentFailure()).isTrue();
            assertThat(r401.kind()).isEqualTo(FailureKind.INVALID_CREDENTIALS);
            assertThat(r401.errorMessage()).doesNotContain("xkeysib-real-secret-value").doesNotContain("xkeysib-should-be-masked");

            // 429 Quota / rate limit -> temporary failure (retryable), never marked sent
            statusCode.set(429);
            responseJson.set("{\"code\":\"too_many_requests\",\"message\":\"Daily quota reached\"}");
            ProviderResult r429 = provider.sendEmail(notif);
            assertThat(r429.success()).isFalse();
            assertThat(r429.permanentFailure()).isFalse();
            assertThat(r429.uncertainOutcome()).isFalse();
            assertThat(r429.kind()).isEqualTo(FailureKind.TEMPORARY_PROVIDER_ERROR);
            assertThat(r429.errorMessage()).contains("429");

            // 400 Invalid sender/payload -> permanent failure, never marked sent
            statusCode.set(400);
            responseJson.set("{\"code\":\"invalid_parameter\",\"message\":\"sender is not validated\"}");
            ProviderResult r400 = provider.sendEmail(notif);
            assertThat(r400.success()).isFalse();
            assertThat(r400.permanentFailure()).isTrue();
            assertThat(r400.errorMessage()).contains("sender is not validated");

            // 503 Server error -> temporary failure, never marked sent
            statusCode.set(503);
            responseJson.set("{\"message\":\"Upstream unavailable\"}");
            ProviderResult r503 = provider.sendEmail(notif);
            assertThat(r503.success()).isFalse();
            assertThat(r503.permanentFailure()).isFalse();
            assertThat(r503.kind()).isEqualTo(FailureKind.TEMPORARY_PROVIDER_ERROR);

            // NonSensitiveSummary must never expose API key
            String summaryText = cfg.nonSensitiveSummary().toString();
            assertThat(summaryText).doesNotContain("xkeysib-real-secret-value");
        } finally {
            server.stop(0);
        }
    }

    @Test
    @DisplayName("Brevo API : gestion timeout réseau sans marquer l'email comme envoyé")
    void handlesBrevoTimeoutWithoutMarkingAsSent() throws IOException {
        java.net.http.HttpClient fastTimeoutClient = java.net.http.HttpClient.newBuilder()
                .connectTimeout(java.time.Duration.ofMillis(200))
                .build();
        HttpServer slowServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        slowServer.createContext("/v3/smtp/email", exchange -> {
            try {
                Thread.sleep(600);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            byte[] resp = "{\"messageId\":\"late\"}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(201, resp.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(resp);
            }
        });
        slowServer.start();
        try {
            String url = "http://127.0.0.1:" + slowServer.getAddress().getPort() + "/v3/smtp/email";
            ProviderConfiguration timeoutCfg = new ProviderConfiguration() {
                @Override public String getBrevoApiKey() { return "xkeysib-test"; }
                @Override public String getBrevoSenderEmail() { return "sender@evently.ma"; }
                @Override public String getBrevoApiUrl() { return url; }
            };
            BrevoEmailProvider timeoutProvider = new BrevoEmailProvider(
                    timeoutCfg, fastTimeoutClient, null, java.time.Duration.ofMillis(150));

            Notification notif = new Notification();
            notif.setRecipient("client@evently.ma");
            notif.setSubject("Timeout Test");
            notif.setTextContent("Body");

            ProviderResult timeoutFail = timeoutProvider.sendEmail(notif);
            assertThat(timeoutFail.success()).isFalse();
            assertThat(timeoutFail.kind()).isEqualTo(FailureKind.NETWORK_TIMEOUT);
            assertThat(timeoutFail.uncertainOutcome()).isTrue();
            assertThat(timeoutFail.errorMessage()).doesNotContain("xkeysib-test");

            ProviderConfiguration unreachableCfg = new ProviderConfiguration() {
                @Override public String getBrevoApiKey() { return "xkeysib-test"; }
                @Override public String getBrevoSenderEmail() { return "sender@evently.ma"; }
                @Override public String getBrevoApiUrl() { return "http://127.0.0.1:1/v3/smtp/email"; }
            };
            BrevoEmailProvider unreachableProvider = new BrevoEmailProvider(unreachableCfg, fastTimeoutClient, null);
            ProviderResult networkFail = unreachableProvider.sendEmail(notif);
            assertThat(networkFail.success()).isFalse();
            assertThat(networkFail.kind()).isEqualTo(FailureKind.NETWORK_TIMEOUT);
            assertThat(networkFail.uncertainOutcome()).isFalse();
            assertThat(networkFail.errorMessage()).doesNotContain("xkeysib-test");
        } finally {
            slowServer.stop(0);
        }
    }

    @Test
    @DisplayName("EVENTLY_DISABLE_SMTP=true désactive uniquement SMTP, conserve Brevo, et résout l'URL publique Railway")
    void disableSmtpOnlyBlocksSmtpWhileBrevoAndRailwayUrlsWork() {
        ProviderConfiguration brevoWithDisabledSmtp = new ProviderConfiguration() {
            @Override public String getEmailProviderRaw() { return "BREVO"; }
            @Override public boolean isSmtpDisabled() { return true; }
            @Override public String getBrevoApiKey() { return "xkeysib-active"; }
            @Override public String getBrevoSenderEmail() { return "contact@evently.ma"; }
            @Override public String getSmtpHost() { return "smtp.gmail.com"; }
            @Override public int getSmtpPort() { return 587; }
            @Override public String getSmtpUsername() { return "contact@evently.ma"; }
            @Override public String getSmtpPassword() { return "app-pass"; }
            @Override public String getSmtpFrom() { return "contact@evently.ma"; }
        };

        assertThat(brevoWithDisabledSmtp.isSmtpConfigured()).isFalse();
        assertThat(brevoWithDisabledSmtp.isBrevoConfigured()).isTrue();
        assertThat(brevoWithDisabledSmtp.resolveEmailProviderKind()).isEqualTo(EmailProviderKind.BREVO);

        SmtpEmailProvider smtpProvider = new SmtpEmailProvider(brevoWithDisabledSmtp);
        Notification n = new Notification();
        n.setRecipient("user@evently.ma");
        ProviderResult smtpDisabledRes = smtpProvider.sendEmail(n);
        assertThat(smtpDisabledRes.success()).isFalse();
        assertThat(smtpDisabledRes.kind()).isEqualTo(FailureKind.CHANNEL_DISABLED);

        NotificationDispatcher dispatcher = new NotificationDispatcher(
                null, null, null, null, Clock.systemDefaultZone(), brevoWithDisabledSmtp);
        assertThat(dispatcher.resolveRealEmailProvider()).isInstanceOf(BrevoEmailProvider.class);

        // Local SMTP compatibility preserved when EMAIL_PROVIDER is unset and SMTP is enabled
        ProviderConfiguration localSmtp = new ProviderConfiguration() {
            @Override public boolean isSmtpDisabled() { return false; }
            @Override public String getSmtpHost() { return "localhost"; }
            @Override public int getSmtpPort() { return 1025; }
            @Override public String getSmtpFrom() { return "local@evently.ma"; }
        };
        assertThat(localSmtp.resolveEmailProviderKind()).isEqualTo(EmailProviderKind.SMTP);
        NotificationDispatcher localDispatcher = new NotificationDispatcher(
                null, null, null, null, Clock.systemDefaultZone(), localSmtp);
        assertThat(localDispatcher.resolveRealEmailProvider()).isInstanceOf(SmtpEmailProvider.class);
    }

    @Test
    @DisplayName("Liens e-mail utilisent l'URL publique Railway (RAILWAY_PUBLIC_DOMAIN / EVENTLY_BASE_URL) au lieu de localhost")
    void emailLinksUseRailwayPublicUrlInsteadOfLocalhost() {
        String prevDomain = System.setProperty("evently.railway.publicDomain", "evently-prod.up.railway.app");
        String prevBase = System.clearProperty("evently.baseUrl");
        try {
            NotificationRepository nr = new NotificationRepository();
            BookingRulesRepository br = new BookingRulesRepository();
            EventRepository er = new EventRepository();
            ReservationRepository rr = new ReservationRepository();
            CategoryRepository cr = new CategoryRepository();
            UserRepository ur = new UserRepository();
            TicketRepository tr = new TicketRepository();
            InvitationRepository ir = new InvitationRepository();
            PriorityAssignmentRepository pr = new PriorityAssignmentRepository();
            for (Object repo : List.of(nr, br, er, rr, cr, ur, tr, ir, pr)) {
                injectEntityManager(repo, em);
            }

            Clock fixedClock = Clock.systemDefaultZone();
            BookingRulesService rulesSvc = new BookingRulesService(br, er, rr);
            PriorityService prioSvc = new PriorityService(pr, ur, er, rr, rulesSvc, fixedClock);
            TicketService ticketSvc = new TicketService(tr, rr, er);
            NotificationDispatcher disp = new NotificationDispatcher(nr, rulesSvc, n -> ProviderResult.accepted("OK"), n -> ProviderResult.accepted("OK"), fixedClock);
            NotificationService notifSvc = new NotificationService(nr, rulesSvc, er, rr, disp, fixedClock);
            ReservationService resSvc = new ReservationService(rr, er, ur, rulesSvc, ticketSvc, ir, prioSvc, notifSvc);

            doInTransaction(() -> {
                em.createQuery("DELETE FROM Notification").executeUpdate();
                em.createQuery("DELETE FROM NotificationSettings").executeUpdate();

                // Even if DB settings still contain localhost, Railway public URL overrides it in emails
                notifSvc.updateSettings(NotificationMode.REAL, "http://localhost:8081/event-booking-platform", 4);
                User client = new User("Railway User", "rail-" + UUID.randomUUID().toString().substring(0, 6) + "@evently.ma", "h", Role.CLIENT);
                ur.save(client);
                Category cat = cr.save(new Category("RailCat-" + UUID.randomUUID().toString().substring(0, 6), null));
                Event ev = new Event("Concert Railway", "Desc", LocalDateTime.now().plusDays(5), "Rabat", 20, new BigDecimal("100.00"), cat);
                ev.setStatut(EventStatus.PUBLIE);
                er.save(ev);

                rulesSvc.saveEventRules(ev.getId(), new RuleUpdate(
                        true, 8, 0,
                        true, 0, CancellationMode.AUTOMATIC, false, true, RefundPolicy.NONE, 0,
                        true, 8, true, 48, 5,
                        false, 0, 0, 24,
                        true, true, false, true, true, true, true, true, false,
                        false, 24
                ));

                Reservation res = resSvc.reserver(client.getId(), ev.getId(), 1);
                List<Notification> created = nr.searchAdmin("EVT-" + res.getId(), NotificationChannel.EMAIL, null, null, ev.getId(), null, null, false);
                assertThat(created).hasSize(1);
                Notification email = created.getFirst();
                assertThat(email.getHtmlContent()).contains("https://evently-prod.up.railway.app/my-reservations?reservationId=" + res.getId());
                assertThat(email.getTextContent()).contains("https://evently-prod.up.railway.app/my-reservations?reservationId=" + res.getId());
                assertThat(email.getHtmlContent()).doesNotContain("localhost");
                assertThat(email.getTextContent()).doesNotContain("localhost");
            });
        } finally {
            if (prevDomain == null) System.clearProperty("evently.railway.publicDomain");
            else System.setProperty("evently.railway.publicDomain", prevDomain);
            if (prevBase != null) System.setProperty("evently.baseUrl", prevBase);
        }
    }
}
