package com.eventbooking.model;

/**
 * État du suivi administratif du remboursement théorique.
 */
public enum RefundStatus {
    NOT_APPLICABLE("Non applicable"),
    PENDING("À traiter"),
    PROCESSED_MANUALLY("Traitement manuel déclaré"),
    NOT_REFUNDABLE("Non remboursable");

    private final String label;

    RefundStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
