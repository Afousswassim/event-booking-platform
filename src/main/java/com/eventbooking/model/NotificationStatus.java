package com.eventbooking.model;

/**
 * État du cycle de vie d'une notification dans la file Outbox.
 */
public enum NotificationStatus {
    PENDING("En attente"),
    PROCESSING("En traitement"),
    SENT("Acceptée par fournisseur"),
    DELIVERED("Livrée"),
    FAILED("Échec"),
    SIMULATED("Simulée"),
    SKIPPED("Ignorée"),
    CANCELLED("Annulée");

    private final String label;

    NotificationStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
