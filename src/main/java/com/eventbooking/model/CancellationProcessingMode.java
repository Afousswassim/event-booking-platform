package com.eventbooking.model;

/**
 * Canal ou mode d'exécution enregistré sur une demande ou décision d'annulation.
 */
public enum CancellationProcessingMode {
    AUTOMATIC("Automatique (client)"),
    ADMIN_APPROVAL("Validation administrative"),
    ADMIN_DIRECT("Annulation directe admin"),
    EVENT_CANCELLATION("Annulation d’événement");

    private final String label;

    CancellationProcessingMode(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
