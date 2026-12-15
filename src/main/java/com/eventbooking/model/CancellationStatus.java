package com.eventbooking.model;

/**
 * Cycle de vie d'une demande ou décision d'annulation.
 */
public enum CancellationStatus {
    PENDING("En attente"),
    APPROVED("Acceptée"),
    REJECTED("Refusée"),
    WITHDRAWN("Retirée"),
    EXPIRED("Expirée");

    private final String label;

    CancellationStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
