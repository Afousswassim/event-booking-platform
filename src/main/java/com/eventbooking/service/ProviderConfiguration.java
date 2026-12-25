package com.eventbooking.service;

import java.util.Locale;
import java.util.Objects;

/**
 * Lit exclusivement les variables d'environnement ou propriétés système JVM
 * pour les fournisseurs E-mail (Brevo HTTPS API, SMTP) et SMS (Twilio).
 * Aucun secret n'est codé en dur ni stocké dans la base de données ou les vues JSP.
 */
public class ProviderConfiguration {

    public enum EmailProviderKind {
        BREVO,
        SMTP
    }

    public static final String DEFAULT_BREVO_API_URL = "https://api.brevo.com/v3/smtp/email";

    public String getEmailProviderRaw() { return read("EMAIL_PROVIDER", "evently.email.provider"); }

    public boolean isSmtpDisabled() {
        return "true".equalsIgnoreCase(read("EVENTLY_DISABLE_SMTP", "evently.smtp.disabled"));
    }

    public String getBrevoApiKey() { return read("BREVO_API_KEY", "evently.brevo.apiKey"); }
    public String getBrevoSenderEmail() { return read("BREVO_SENDER_EMAIL", "evently.brevo.senderEmail"); }
    public String getBrevoSenderName() {
        String name = read("BREVO_SENDER_NAME", "evently.brevo.senderName");
        return nonBlank(name) ? name : "Evently";
    }
    public String getBrevoApiUrl() {
        String custom = read("BREVO_API_URL", "evently.brevo.apiUrl");
        return nonBlank(custom) ? custom : DEFAULT_BREVO_API_URL;
    }

    public String getSmtpHost() { return read("SMTP_HOST", "evently.smtp.host"); }
    public int getSmtpPort() { return parseInt(read("SMTP_PORT", "evently.smtp.port"), 587); }
    public String getSmtpUsername() { return read("SMTP_USERNAME", "evently.smtp.username"); }
    public String getSmtpPassword() { return read("SMTP_PASSWORD", "evently.smtp.password"); }
    public String getSmtpFrom() { return read("SMTP_FROM", "evently.smtp.from"); }
    public boolean isSmtpTlsEnabled() {
        String raw = read("SMTP_TLS_ENABLED", "evently.smtp.tls");
        return raw == null || !"false".equalsIgnoreCase(raw.strip());
    }
    public String getSmtpJndiName() { return read("SMTP_JNDI_NAME", "evently.smtp.jndi"); }
    public String getSmtpTestRecipient() { return read("SMTP_TEST_RECIPIENT", "evently.smtp.testRecipient"); }

    public boolean isSmsChannelEnabled() {
        return "true".equalsIgnoreCase(read("EVENTLY_SMS_ENABLED", "evently.sms.enabled"));
    }
    public String getSmsAccountSid() { return read("SMS_ACCOUNT_SID", "evently.sms.accountSid"); }
    public String getSmsAuthToken() { return read("SMS_AUTH_TOKEN", "evently.sms.authToken"); }
    public String getSmsFrom() { return read("SMS_FROM", "evently.sms.from"); }
    public String getSmsApiBaseUrl() {
        String custom = read("SMS_API_BASE_URL", "evently.sms.apiBaseUrl");
        return custom != null && !custom.isBlank() ? custom.strip() : "https://api.twilio.com";
    }

    public String getBaseUrlOverride() {
        String explicit = normalizePublicUrl(read("EVENTLY_BASE_URL", "evently.baseUrl"));
        if (explicit != null) return explicit;
        String railwayStatic = normalizePublicUrl(read("RAILWAY_STATIC_URL", "evently.railway.staticUrl"));
        if (railwayStatic != null) return railwayStatic;
        String railwayDomain = normalizePublicUrl(read("RAILWAY_PUBLIC_DOMAIN", "evently.railway.publicDomain"));
        if (railwayDomain != null) return railwayDomain;
        return normalizePublicUrl(read("RENDER_EXTERNAL_URL", "evently.render.externalUrl"));
    }

    public EmailProviderKind resolveEmailProviderKind() {
        String raw = getEmailProviderRaw();
        if (nonBlank(raw)) {
            String normalized = raw.strip().toUpperCase(Locale.ROOT);
            if ("BREVO".equals(normalized)) {
                return EmailProviderKind.BREVO;
            }
            if ("SMTP".equals(normalized)) {
                return EmailProviderKind.SMTP;
            }
        }
        if (isSmtpConfigured()) {
            return EmailProviderKind.SMTP;
        }
        if (isBrevoConfigured()) {
            return EmailProviderKind.BREVO;
        }
        return EmailProviderKind.SMTP;
    }

    public boolean isBrevoConfigured() {
        return nonBlank(getBrevoApiKey()) && PhoneUtils.normalizeValidEmail(getBrevoSenderEmail()) != null;
    }

    public boolean isSmtpConfigured() {
        if (isSmtpDisabled()) {
            return false;
        }
        String host = getSmtpHost();
        String from = getSmtpFrom();
        if (nonBlank(host)) {
            if (!nonBlank(from)) return false;
            if ("smtp.gmail.com".equalsIgnoreCase(host)) {
                return getSmtpPort() == 587 && isSmtpTlsEnabled()
                        && nonBlank(getSmtpUsername()) && nonBlank(getSmtpPassword());
            }
            return true;
        }
        return nonBlank(getSmtpJndiName());
    }

    public boolean isEmailConfigured() {
        return resolveEmailProviderKind() == EmailProviderKind.BREVO
                ? isBrevoConfigured()
                : isSmtpConfigured();
    }

    public boolean isSmsConfigured() {
        return nonBlank(getSmsAccountSid()) && nonBlank(getSmsAuthToken()) && nonBlank(getSmsFrom());
    }

    private static String read(String envName, String sysProp) {
        String prop = System.getProperty(sysProp);
        if (prop != null && !prop.isBlank()) {
            return prop.strip();
        }
        String env = System.getenv(envName);
        return env != null && !env.isBlank() ? env.strip() : null;
    }

    private static String normalizePublicUrl(String raw) {
        if (!nonBlank(raw)) return null;
        String trimmed = raw.strip().replaceAll("/+$", "");
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            return trimmed;
        }
        return "https://" + trimmed;
    }

    private static boolean nonBlank(String s) {
        return s != null && !s.isBlank();
    }

    private static int parseInt(String raw, int fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        try {
            int parsed = Integer.parseInt(raw.strip());
            return parsed > 0 && parsed <= 65535 ? parsed : fallback;
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    /**
     * Vue non sensible de la configuration technique affichable dans l'administration.
     */
    public ConfigSummary nonSensitiveSummary() {
        EmailProviderKind activeKind = resolveEmailProviderKind();
        String brevoSender = nonBlank(getBrevoSenderEmail())
                ? getBrevoSenderName() + " <" + getBrevoSenderEmail() + ">"
                : "Non défini";
        return new ConfigSummary(
                isSmtpConfigured(),
                isSmtpDisabled() ? "Désactivé (EVENTLY_DISABLE_SMTP)"
                        : (nonBlank(getSmtpHost()) ? getSmtpHost() + ":" + getSmtpPort()
                        : (nonBlank(getSmtpJndiName()) ? "JNDI" : "Non défini")),
                nonBlank(getSmtpFrom()) ? getSmtpFrom() : "Non défini",
                isSmtpTlsEnabled(),
                isSmsConfigured(),
                maskSid(getSmsAccountSid()),
                nonBlank(getSmsFrom()) ? getSmsFrom() : "Non défini",
                activeKind.name(),
                isBrevoConfigured(),
                brevoSender,
                isSmtpDisabled(),
                nonBlank(getBaseUrlOverride()) ? getBaseUrlOverride() : "Paramètre base de données"
        );
    }

    private static String maskSid(String sid) {
        if (!nonBlank(sid)) return "Non défini";
        if (sid.length() <= 6) return "••••••";
        return sid.substring(0, 4) + "••••" + sid.substring(sid.length() - 4);
    }

    public record ConfigSummary(
            boolean smtpConfigured,
            String smtpTarget,
            String smtpFrom,
            boolean smtpTlsEnabled,
            boolean smsConfigured,
            String maskedSmsSid,
            String smsFrom,
            String activeEmailProvider,
            boolean brevoConfigured,
            String brevoSender,
            boolean smtpDisabled,
            String effectiveBaseUrlOverride
    ) {
        public boolean isSmtpConfigured() { return smtpConfigured; }
        public String getSmtpTarget() { return Objects.toString(smtpTarget, ""); }
        public String getSmtpFrom() { return Objects.toString(smtpFrom, ""); }
        public boolean isSmtpTlsEnabled() { return smtpTlsEnabled; }
        public boolean isSmsConfigured() { return smsConfigured; }
        public String getMaskedSmsSid() { return Objects.toString(maskedSmsSid, ""); }
        public String getSmsFrom() { return Objects.toString(smsFrom, ""); }
        public String getActiveEmailProvider() { return Objects.toString(activeEmailProvider, "SMTP"); }
        public boolean isBrevoConfigured() { return brevoConfigured; }
        public String getBrevoSender() { return Objects.toString(brevoSender, "Non défini"); }
        public boolean isSmtpDisabled() { return smtpDisabled; }
        public String getEffectiveBaseUrlOverride() { return Objects.toString(effectiveBaseUrlOverride, ""); }
    }
}
