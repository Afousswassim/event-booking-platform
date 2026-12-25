package com.eventbooking.service;

import com.eventbooking.model.Notification;
import com.eventbooking.repository.TicketRepository;
import com.eventbooking.service.EmailSupport.QrAttachment;
import com.eventbooking.service.EmailSupport.RecipientValidation;
import com.eventbooking.service.ProviderResult.FailureKind;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.json.Json;
import jakarta.json.JsonArrayBuilder;
import jakarta.json.JsonObject;
import jakarta.json.JsonObjectBuilder;
import jakarta.json.JsonReader;

import java.io.IOException;
import java.io.StringReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.List;

/**
 * Fournisseur réel d'envoi d'e-mails via l'API REST HTTPS Brevo (port 443).
 * Indépendant de SMTP (non affecté par EVENTLY_DISABLE_SMTP=true),
 * ne bascule jamais silencieusement en mode DEMO et ne journalise jamais la clé API.
 */
@ApplicationScoped
public class BrevoEmailProvider implements EmailProvider {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(8);
    private static final Duration DEFAULT_REQUEST_TIMEOUT = Duration.ofSeconds(10);

    private final ProviderConfiguration configuration;
    private final HttpClient httpClient;
    private final Duration requestTimeout;

    @Inject
    private TicketRepository tickets;

    public BrevoEmailProvider() {
        this(new ProviderConfiguration(), null, null, DEFAULT_REQUEST_TIMEOUT);
    }

    public BrevoEmailProvider(ProviderConfiguration configuration) {
        this(configuration, null, null, DEFAULT_REQUEST_TIMEOUT);
    }

    public BrevoEmailProvider(ProviderConfiguration configuration, HttpClient httpClient) {
        this(configuration, httpClient, null, DEFAULT_REQUEST_TIMEOUT);
    }

    BrevoEmailProvider(ProviderConfiguration configuration, HttpClient httpClient, TicketRepository tickets) {
        this(configuration, httpClient, tickets, DEFAULT_REQUEST_TIMEOUT);
    }

    BrevoEmailProvider(ProviderConfiguration configuration, HttpClient httpClient, TicketRepository tickets, Duration requestTimeout) {
        this.configuration = configuration != null ? configuration : new ProviderConfiguration();
        this.httpClient = httpClient != null ? httpClient : HttpClient.newBuilder()
                .connectTimeout(CONNECT_TIMEOUT)
                .build();
        this.tickets = tickets;
        this.requestTimeout = requestTimeout != null ? requestTimeout : DEFAULT_REQUEST_TIMEOUT;
    }

    @Override
    public ProviderResult sendEmail(Notification notification) {
        RecipientValidation validation = EmailSupport.validateRecipient(notification, configuration.getSmtpTestRecipient());
        if (!validation.isValid()) {
            return validation.failure();
        }
        if (!configuration.isBrevoConfigured()) {
            return ProviderResult.permanentFailure(FailureKind.PROVIDER_NOT_CONFIGURED,
                    "Configuration Brevo incomplète (BREVO_API_KEY et BREVO_SENDER_EMAIL valides requis).");
        }

        String apiUrl = configuration.getBrevoApiUrl();
        if (!apiUrl.startsWith("https://") && !apiUrl.startsWith("http://")) {
            return ProviderResult.permanentFailure(FailureKind.PROVIDER_NOT_CONFIGURED,
                    "URL API Brevo invalide.");
        }

        String payload;
        try {
            payload = buildJsonPayload(validation.email(), notification);
        } catch (Exception ex) {
            return ProviderResult.temporaryFailure(FailureKind.TEMPORARY_PROVIDER_ERROR,
                    "Erreur lors de la préparation de l’e-mail Brevo : "
                            + EmailSupport.sanitizeErrorMessage(ex.getMessage(), ex.getClass().getSimpleName()),
                    false);
        }

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(apiUrl))
                .timeout(requestTimeout)
                .header("accept", "application/json")
                .header("content-type", "application/json")
                .header("api-key", configuration.getBrevoApiKey())
                .POST(HttpRequest.BodyPublishers.ofString(payload, StandardCharsets.UTF_8))
                .build();

        try {
            HttpResponse<String> response = httpClient.send(
                    request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            return interpretResponse(response.statusCode(), response.body());
        } catch (HttpTimeoutException timeoutEx) {
            return ProviderResult.temporaryFailure(FailureKind.NETWORK_TIMEOUT,
                    "Délai d’attente dépassé lors de l’appel à l’API Brevo (statut externe incertain).",
                    true);
        } catch (InterruptedException interruptedEx) {
            Thread.currentThread().interrupt();
            return ProviderResult.temporaryFailure(FailureKind.NETWORK_TIMEOUT,
                    "Appel API Brevo interrompu (statut externe incertain).",
                    true);
        } catch (IOException ioEx) {
            return ProviderResult.temporaryFailure(FailureKind.NETWORK_TIMEOUT,
                    "Erreur réseau lors de l’envoi via Brevo : "
                            + EmailSupport.sanitizeErrorMessage(ioEx.getMessage(), ioEx.getClass().getSimpleName()),
                    false);
        } catch (Exception ex) {
            return ProviderResult.temporaryFailure(FailureKind.TEMPORARY_PROVIDER_ERROR,
                    "Erreur technique lors de l’envoi via Brevo : "
                            + EmailSupport.sanitizeErrorMessage(ex.getMessage(), ex.getClass().getSimpleName()),
                    false);
        }
    }

    String buildJsonPayload(String recipientEmail, Notification notification) throws IOException {
        String senderEmail = PhoneUtils.normalizeValidEmail(configuration.getBrevoSenderEmail());
        String senderName = PhoneUtils.sanitizeHeaderValue(configuration.getBrevoSenderName());
        if (senderName.isBlank()) {
            senderName = "Evently";
        }

        JsonObjectBuilder senderBuilder = Json.createObjectBuilder()
                .add("name", senderName)
                .add("email", senderEmail);

        JsonObjectBuilder recipientBuilder = Json.createObjectBuilder()
                .add("email", recipientEmail);
        String recipientName = PhoneUtils.sanitizeHeaderValue(notification.getRecipientName());
        if (!recipientName.isBlank()) {
            recipientBuilder.add("name", recipientName);
        }

        String subject = PhoneUtils.sanitizeHeaderValue(
                notification.getSubject() != null && !notification.getSubject().isBlank()
                        ? notification.getSubject()
                        : "Notification Evently");

        JsonObjectBuilder root = Json.createObjectBuilder()
                .add("sender", senderBuilder)
                .add("to", Json.createArrayBuilder().add(recipientBuilder))
                .add("subject", subject);

        String html = notification.getHtmlContent();
        String text = notification.getTextContent();
        boolean hasHtml = html != null && !html.isBlank();
        boolean hasText = text != null && !text.isBlank();

        if (hasHtml) {
            root.add("htmlContent", html);
        }
        if (hasText) {
            root.add("textContent", text);
        } else if (!hasHtml) {
            root.add("textContent", subject);
        }

        List<QrAttachment> attachments = EmailSupport.buildQrAttachments(notification, tickets);
        if (!attachments.isEmpty()) {
            JsonArrayBuilder arrayBuilder = Json.createArrayBuilder();
            for (QrAttachment att : attachments) {
                arrayBuilder.add(Json.createObjectBuilder()
                        .add("name", att.fileName())
                        .add("content", Base64.getEncoder().encodeToString(att.pngBytes())));
            }
            root.add("attachment", arrayBuilder);
        }

        return root.build().toString();
    }

    private static ProviderResult interpretResponse(int statusCode, String rawBody) {
        JsonObject json = parseJsonObject(rawBody);
        if (statusCode >= 200 && statusCode < 300) {
            String messageId = jsonString(json, "messageId");
            return ProviderResult.accepted(messageId != null && !messageId.isBlank() ? messageId : "BREVO-ACCEPTED");
        }

        String apiCode = jsonString(json, "code");
        String apiMessage = EmailSupport.sanitizeErrorMessage(jsonString(json, "message"), null);
        String detail = apiMessage != null ? " : " + apiMessage : ".";

        if (statusCode == 401 || statusCode == 403) {
            return ProviderResult.permanentFailure(FailureKind.INVALID_CREDENTIALS,
                    "Authentification ou permission API Brevo refusée (HTTP " + statusCode + ")" + detail);
        }

        if (statusCode == 429 || "too_many_requests".equalsIgnoreCase(apiCode)) {
            return ProviderResult.temporaryFailure(FailureKind.TEMPORARY_PROVIDER_ERROR,
                    "Quota ou limite de débit Brevo atteint (HTTP " + statusCode + ")" + detail,
                    false);
        }

        if (statusCode == 402 || "not_enough_credits".equalsIgnoreCase(apiCode)) {
            return ProviderResult.permanentFailure(FailureKind.TEMPORARY_PROVIDER_ERROR,
                    "Quota d’envoi Brevo épuisé (HTTP " + statusCode + ")" + detail);
        }

        if (statusCode >= 500) {
            return ProviderResult.temporaryFailure(FailureKind.TEMPORARY_PROVIDER_ERROR,
                    "Erreur temporaire du serveur Brevo (HTTP " + statusCode + ")" + detail,
                    false);
        }

        FailureKind kind = isInvalidRecipientError(apiCode, apiMessage)
                ? FailureKind.INVALID_EMAIL
                : FailureKind.PROVIDER_NOT_CONFIGURED;
        return ProviderResult.permanentFailure(kind,
                "Requête refusée par l’API Brevo (HTTP " + statusCode + ")" + detail);
    }

    private static boolean isInvalidRecipientError(String apiCode, String apiMessage) {
        String combined = ((apiCode != null ? apiCode : "") + " " + (apiMessage != null ? apiMessage : "")).toLowerCase();
        return combined.contains("recipient") || combined.contains("to[") || combined.contains("invalid email");
    }

    private static JsonObject parseJsonObject(String rawBody) {
        if (rawBody == null || rawBody.isBlank()) {
            return null;
        }
        try (JsonReader reader = Json.createReader(new StringReader(rawBody))) {
            return reader.readObject();
        } catch (Exception ignored) {
            return null;
        }
    }

    private static String jsonString(JsonObject obj, String key) {
        if (obj == null || !obj.containsKey(key) || obj.isNull(key)) {
            return null;
        }
        try {
            return obj.getString(key);
        } catch (ClassCastException ignored) {
            return null;
        }
    }
}
