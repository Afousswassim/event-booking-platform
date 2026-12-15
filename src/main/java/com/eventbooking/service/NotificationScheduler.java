package com.eventbooking.service;

import jakarta.ejb.ConcurrencyManagement;
import jakarta.ejb.ConcurrencyManagementType;
import jakarta.ejb.Schedule;
import jakarta.ejb.Singleton;
import jakarta.ejb.Startup;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import jakarta.inject.Inject;

/**
 * Planificateur Jakarta EE (EJB Timer Service sur WildFly) qui exécute périodiquement :
 * 1) la détection des rappels avant événement (EVENT_REMINDER),
 * 2) la récupération des notifications bloquées en PROCESSING après redémarrage,
 * 3) le traitement asynchrone des notifications en attente ou à retenter.
 *
 * <p>Déclaré NOT_SUPPORTED au niveau EJB afin de ne jamais englober le dispatch réseau
 * et les courtes transactions REQUIRES_NEW dans une transaction longue EJB.</p>
 */
@Singleton
@Startup
@ConcurrencyManagement(ConcurrencyManagementType.BEAN)
@TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
public class NotificationScheduler {

    @Inject
    private NotificationService notificationService;

    @Schedule(second = "*/15", minute = "*", hour = "*", persistent = false)
    public void tick() {
        if (notificationService != null) {
            notificationService.runScheduledCycle();
        }
    }
}
