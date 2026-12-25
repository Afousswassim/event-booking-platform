package com.eventbooking.service;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Validation et normalisation des adresses e-mail et numéros de téléphone E.164
 * (avec prise en charge des numéros marocains +212 et formats internationaux).
 */
public final class PhoneUtils {

    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "[a-z0-9_+%-]+(?:\\.[a-z0-9_+%-]+)*@"
                    + "[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?"
                    + "(?:\\.[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?)+");

    private static final Pattern E164_PATTERN = Pattern.compile("^\\+[1-9][0-9]{6,14}$");

    private PhoneUtils() {
    }

    /**
     * Normalise et valide une adresse e-mail en empêchant toute injection CR/LF d'en-tête.
     */
    public static String normalizeValidEmail(String raw) {
        if (raw == null) return null;
        if (raw.indexOf('\r') >= 0 || raw.indexOf('\n') >= 0) return null;
        String trimmed = raw.strip().toLowerCase(Locale.ROOT);
        if (trimmed.isEmpty() || trimmed.length() > 150) return null;
        int at = trimmed.indexOf('@');
        if (at <= 0 || at > 64) return null;
        return EMAIL_PATTERN.matcher(trimmed).matches() ? trimmed : null;
    }

    /**
     * Normalise un numéro marocain ou international vers le format strict E.164 (ex. +212612345678).
     * Retourne {@code null} si invalide ou vide.
     */
    public static String normalizeToE164(String raw) {
        if (raw == null) return null;
        if (raw.indexOf('\r') >= 0 || raw.indexOf('\n') >= 0) return null;
        String stripped = raw.strip().replaceAll("[\\s().-]+", "");
        if (stripped.isEmpty()) return null;

        if (stripped.startsWith("00")) {
            stripped = "+" + stripped.substring(2);
        } else if (stripped.matches("^0[5-7][0-9]{8}$")) {
            // Format local marocain 05 / 06 / 07 -> +212...
            stripped = "+212" + stripped.substring(1);
        } else if (stripped.matches("^212[5-7][0-9]{8}$")) {
            stripped = "+" + stripped;
        }
        return E164_PATTERN.matcher(stripped).matches() ? stripped : null;
    }

    public static String sanitizeHeaderValue(String value) {
        if (value == null) return "";
        return value.replace('\r', ' ').replace('\n', ' ').strip();
    }

    /**
     * Calcule le nombre de segments SMS (GSM-7 : 160 / 153 ; UCS-2 avec accents : 70 / 67).
     */
    public static int estimateSmsSegments(String text) {
        if (text == null || text.isEmpty()) return 0;
        boolean asciiGsm = text.chars().allMatch(ch -> ch <= 0x7F);
        int singleLimit = asciiGsm ? 160 : 70;
        int concatLimit = asciiGsm ? 153 : 67;
        int len = text.length();
        if (len <= singleLimit) return 1;
        return (int) Math.ceil((double) len / concatLimit);
    }
}
