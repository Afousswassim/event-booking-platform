package com.eventbooking.service;

import java.util.Objects;

/**
 * Lit exclusivement les variables d'environnement ou propriétés système JVM
 * pour les fournisseurs SMTP et SMS (Twilio). Aucun secret n'est codé en dur
 * ni stocké dans la base de données ou les vues JSP.
 */
public class ProviderConfiguration {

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

    public String getBaseUrlOverride() { return read("EVENTLY_BASE_URL", "evently.baseUrl"); }

    public boolean isSmtpConfigured() {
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
        return new ConfigSummary(
                isSmtpConfigured(),
                nonBlank(getSmtpHost()) ? getSmtpHost() + ":" + getSmtpPort() : (nonBlank(getSmtpJndiName()) ? "JNDI" : "Non défini"),
                nonBlank(getSmtpFrom()) ? getSmtpFrom() : "Non défini",
                isSmtpTlsEnabled(),
                isSmsConfigured(),
                maskSid(getSmsAccountSid()),
                nonBlank(getSmsFrom()) ? getSmsFrom() : "Non défini"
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
            String smsFrom
    ) {
        public boolean isSmtpConfigured() { return smtpConfigured; }
        public String getSmtpTarget() { return Objects.toString(smtpTarget, ""); }
        public String getSmtpFrom() { return Objects.toString(smtpFrom, ""); }
        public boolean isSmtpTlsEnabled() { return smtpTlsEnabled; }
        public boolean isSmsConfigured() { return smsConfigured; }
        public String getMaskedSmsSid() { return Objects.toString(maskedSmsSid, ""); }
        public String getSmsFrom() { return Objects.toString(smsFrom, ""); }
    }
}
