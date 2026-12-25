package com.eventbooking.model;

/**
 * État effectif d'un lien d'invitation calculé de manière cohérente.
 */
public enum InvitationStatus {
    ACTIVE("Active"),
    EXPIREE("Expirée"),
    EPUISEE("Épuisée"),
    REVOQUEE("Révoquée");

    private final String label;

    InvitationStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
