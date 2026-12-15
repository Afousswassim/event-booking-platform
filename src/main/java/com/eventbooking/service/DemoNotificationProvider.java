package com.eventbooking.service;

import com.eventbooking.model.Notification;
import com.eventbooking.model.NotificationChannel;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.UUID;

/**
 * Fournisseur local de démonstration (aucun appel réseau externe).
 * Marque explicitement les notifications comme simulées.
 */
@ApplicationScoped
public class DemoNotificationProvider implements EmailProvider, SmsProvider {

    @Override
    public ProviderResult sendEmail(Notification notification) {
        if (notification == null || notification.getChannel() != NotificationChannel.EMAIL) {
            return ProviderResult.permanentFailure(ProviderResult.FailureKind.PROVIDER_NOT_CONFIGURED,
                    "Notification e-mail invalide pour le mode démonstration.");
        }
        String valid = PhoneUtils.normalizeValidEmail(notification.getRecipient());
        if (valid == null) {
            return ProviderResult.permanentFailure(ProviderResult.FailureKind.INVALID_EMAIL,
                    "Adresse e-mail destinataire manquante ou invalide.");
        }
        return ProviderResult.simulated("DEMO-MAIL-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
    }

    @Override
    public ProviderResult sendSms(Notification notification) {
        if (notification == null || notification.getChannel() != NotificationChannel.SMS) {
            return ProviderResult.permanentFailure(ProviderResult.FailureKind.PROVIDER_NOT_CONFIGURED,
                    "Notification SMS invalide pour le mode démonstration.");
        }
        String e164 = PhoneUtils.normalizeToE164(notification.getRecipient());
        if (e164 == null) {
            return ProviderResult.permanentFailure(ProviderResult.FailureKind.INVALID_PHONE,
                    "Numéro de téléphone destinataire manquant ou invalide (format E.164 / +212 requis).");
        }
        return ProviderResult.simulated("DEMO-SMS-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
    }
}
