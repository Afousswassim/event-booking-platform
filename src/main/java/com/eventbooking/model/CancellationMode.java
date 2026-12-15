package com.eventbooking.model;

/**
 * Mode de traitement configuré pour les demandes d'annulation côté client.
 */
public enum CancellationMode {
    AUTOMATIC("Annulation automatique immédiate"),
    ADMIN_APPROVAL("Validation administrative requise");

    private final String label;

    CancellationMode(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
