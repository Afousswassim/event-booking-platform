package com.eventbooking.model;

/**
 * Mode technique de traitement des notifications.
 */
public enum NotificationMode {
    DEMO("Démonstration (Simulée)"),
    REAL("E-mail réel (Brevo)");

    private final String label;

    NotificationMode(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
