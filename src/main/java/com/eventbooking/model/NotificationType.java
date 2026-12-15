package com.eventbooking.model;

/**
 * Types métier de notifications pris en charge par la plateforme Evently.
 */
public enum NotificationType {
    BOOKING_CONFIRMED("Confirmation de réservation"),
    COUNTER_TICKETS_ISSUED("Confirmation de distribution au guichet"),
    INVITATION_SENT("Envoi d’un lien d’invitation"),
    INVITATION_BOOKING_CONFIRMED("Confirmation de réservation par invitation"),
    EVENT_REMINDER("Rappel avant événement"),
    EVENT_UPDATED("Modification importante d’événement"),
    CANCELLATION_REQUESTED("Demande d’annulation enregistrée"),
    CANCELLATION_APPROVED("Demande d’annulation acceptée"),
    CANCELLATION_REJECTED("Demande d’annulation refusée"),
    CANCELLATION_WITHDRAWN("Demande d’annulation retirée"),
    RESERVATION_CANCELLED("Confirmation d’annulation"),
    EVENT_CANCELLED("Événement annulé"),
    REFUND_STATUS_UPDATED("Mise à jour du suivi de remboursement"),
    PRIORITY_ASSIGNED("Attribution de priorité");

    private final String label;

    NotificationType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
