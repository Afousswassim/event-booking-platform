package com.eventbooking.model;

/**
 * Canal d'acheminement d'une notification.
 */
public enum NotificationChannel {
    EMAIL("E-mail"),
    SMS("SMS");

    private final String label;

    NotificationChannel(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
