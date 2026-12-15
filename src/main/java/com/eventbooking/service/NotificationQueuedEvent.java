package com.eventbooking.service;

import java.util.List;

/**
 * Événement CDI interne émis dans la transaction métier lorsqu'au moins une notification
 * est ajoutée à la file Outbox ; consommé après commit réussi (AFTER_SUCCESS).
 */
public record NotificationQueuedEvent(List<Long> notificationIds) {
}
