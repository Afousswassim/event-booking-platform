package com.eventbooking.service;

/**
 * Résultat structuré d'un fournisseur d'envoi E-mail ou SMS.
 */
public record ProviderResult(
        boolean success,
        boolean simulated,
        boolean delivered,
        boolean permanentFailure,
        boolean uncertainOutcome,
        FailureKind kind,
        String externalId,
        String errorMessage
) {
    public enum FailureKind {
        NONE,
        TEMPORARY_PROVIDER_ERROR,
        NETWORK_TIMEOUT,
        INVALID_EMAIL,
        INVALID_PHONE,
        INVALID_CREDENTIALS,
        PROVIDER_NOT_CONFIGURED,
        CHANNEL_DISABLED,
        MISSING_RECIPIENT
    }

    public static ProviderResult simulated(String simId) {
        return new ProviderResult(true, true, false, false, false, FailureKind.NONE, simId, null);
    }

    public static ProviderResult accepted(String externalId) {
        return new ProviderResult(true, false, false, false, false, FailureKind.NONE, externalId, null);
    }

    public static ProviderResult temporaryFailure(FailureKind kind, String message, boolean uncertain) {
        return new ProviderResult(false, false, false, false, uncertain,
                kind != null ? kind : FailureKind.TEMPORARY_PROVIDER_ERROR, null, truncate(message));
    }

    public static ProviderResult permanentFailure(FailureKind kind, String message) {
        return new ProviderResult(false, false, false, true, false,
                kind != null ? kind : FailureKind.PROVIDER_NOT_CONFIGURED, null, truncate(message));
    }

    private static String truncate(String msg) {
        if (msg == null) return null;
        String clean = msg.replace('\r', ' ').replace('\n', ' ').strip();
        return clean.length() > 480 ? clean.substring(0, 480) : clean;
    }
}
