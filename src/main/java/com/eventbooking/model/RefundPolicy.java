package com.eventbooking.model;

/**
 * Politique de remboursement théorique configurée pour les annulations (suivi administratif sans paiement réel).
 */
public enum RefundPolicy {
    NONE("Aucun remboursement (0 %)"),
    PARTIAL("Remboursement partiel (%)"),
    FULL("Remboursement intégral (100 %)");

    private final String label;

    RefundPolicy(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
