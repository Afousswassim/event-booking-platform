package com.eventbooking.service;

import com.eventbooking.model.Notification;
import com.eventbooking.service.ProviderResult.FailureKind;
import jakarta.enterprise.context.ApplicationScoped;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Fournisseur réel de SMS via l'API HTTPS Twilio (configurable par variables d'environnement).
 * Ne bascule jamais silencieusement en mode DEMO et ne journalise jamais le jeton d'authentification.
 */
@ApplicationScoped
public class TwilioSmsProvider implements SmsProvider {

    private static final Pattern SID_PATTERN = Pattern.compile("\"sid\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern MSG_PATTERN = Pattern.compile("\"message\"\\s*:\\s*\"([^\"]+)\"");

    private final ProviderConfiguration configuration;
    private final HttpClient httpClient;

    public TwilioSmsProvider() {
        this(new ProviderConfiguration(), HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(8))
                .build());
    }

    public TwilioSmsProvider(ProviderConfiguration configuration, HttpClient httpClient) {
        this.configuration = configuration != null ? configuration : new ProviderConfiguration();
        this.httpClient = httpClient != null ? httpClient : HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(8))
                .build();
    }

    @Override
    public ProviderResult sendSms(Notification notification) {
        if (notification == null) {
            return ProviderResult.permanentFailure(FailureKind.MISSING_RECIPIENT, "Notification absente.");
        }
        String to = PhoneUtils.normalizeToE164(notification.getRecipient());
        if (to == null) {
            return ProviderResult.permanentFailure(FailureKind.INVALID_PHONE,
                    "Numéro de téléphone invalide (format international E.164 / +212 requis).");
        }
        if (!configuration.isSmsConfigured()) {
            return ProviderResult.permanentFailure(FailureKind.PROVIDER_NOT_CONFIGURED,
                    "Fournisseur SMS non configuré (SMS_ACCOUNT_SID, SMS_AUTH_TOKEN et SMS_FROM requis en mode REAL).");
        }

        String from = configuration.getSmsFrom();
        if (PhoneUtils.normalizeToE164(from) == null && from.length() > 15) {
            return ProviderResult.permanentFailure(FailureKind.PROVIDER_NOT_CONFIGURED,
                    "Expéditeur SMS_FROM invalide.");
        }

        String sid = configuration.getSmsAccountSid();
        String token = configuration.getSmsAuthToken();
        String baseUrl = configuration.getSmsApiBaseUrl().replaceAll("/+$", "");
        String endpoint = baseUrl + "/2010-04-01/Accounts/" + urlEncode(sid) + "/Messages.json";

        String form = "To=" + urlEncode(to)
                + "&From=" + urlEncode(from)
                + "&Body=" + urlEncode(notification.getTextContent() != null ? notification.getTextContent() : "");

        String basicAuth = Base64.getEncoder().encodeToString((sid + ":" + token).getBytes(StandardCharsets.UTF_8));
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(endpoint))
                .timeout(Duration.ofSeconds(10))
                .header("Authorization", "Basic " + basicAuth)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form, StandardCharsets.UTF_8))
                .build();

        try {
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            int code = resp.statusCode();
            String body = resp.body() != null ? resp.body() : "";
            if (code >= 200 && code < 300) {
                String messageSid = extract(SID_PATTERN, body);
                return ProviderResult.accepted(messageSid != null ? messageSid : "TWILIO-ACCEPTED");
            }
            if (code == 401 || code == 403) {
                return ProviderResult.permanentFailure(FailureKind.INVALID_CREDENTIALS,
                        "Identifiants fournisseur SMS refusés (HTTP " + code + ").");
            }
            String apiMsg = extract(MSG_PATTERN, body);
            if (code >= 400 && code < 500 && code != 429) {
                return ProviderResult.permanentFailure(FailureKind.INVALID_PHONE,
                        "Requête SMS refusée par le fournisseur (HTTP " + code + ")"
                                + (apiMsg != null ? " : " + apiMsg : "."));
            }
            return ProviderResult.temporaryFailure(FailureKind.TEMPORARY_PROVIDER_ERROR,
                    "Erreur temporaire fournisseur SMS (HTTP " + code + ")"
                            + (apiMsg != null ? " : " + apiMsg : "."),
                    false);
        } catch (HttpTimeoutException timeoutEx) {
            return ProviderResult.temporaryFailure(FailureKind.NETWORK_TIMEOUT,
                    "Délai d’attente dépassé lors de l’appel au fournisseur SMS (statut externe incertain).",
                    true);
        } catch (Exception ex) {
            return ProviderResult.temporaryFailure(FailureKind.NETWORK_TIMEOUT,
                    "Erreur réseau lors de l’envoi SMS : " + ex.getClass().getSimpleName(),
                    false);
        }
    }

    private static String urlEncode(String val) {
        return URLEncoder.encode(val != null ? val : "", StandardCharsets.UTF_8);
    }

    private static String extract(Pattern p, String json) {
        Matcher m = p.matcher(json);
        return m.find() ? m.group(1) : null;
    }
}
