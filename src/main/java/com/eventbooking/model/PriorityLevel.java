package com.eventbooking.model;

/**
 * Niveau de priorité métier attribué à un client indépendamment de son rôle
 * d'authentification et du canal de réservation utilisé.
 */
public enum PriorityLevel {
    STANDARD("Standard", 0),
    PRIORITY("Prioritaire", 1),
    VIP("VIP", 2);

    private final String label;
    private final int rank;

    PriorityLevel(String label, int rank) {
        this.label = label;
        this.rank = rank;
    }

    public String getLabel() {
        return label;
    }

    public int getRank() {
        return rank;
    }

    /**
     * Indique si ce niveau peut accéder aux places d'un compartiment protégé donné.
     */
    public boolean canAccess(PriorityLevel quotaBucket) {
        if (quotaBucket == null || quotaBucket == STANDARD) {
            return true;
        }
        return this.rank >= quotaBucket.rank;
    }
}
