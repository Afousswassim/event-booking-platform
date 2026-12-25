package com.eventbooking.service;

import com.eventbooking.model.Notification;
import com.eventbooking.model.ReservationStatus;
import com.eventbooking.model.Ticket;
import com.eventbooking.model.TicketStatus;
import com.eventbooking.repository.TicketRepository;
import com.eventbooking.service.ProviderResult.FailureKind;
import com.eventbooking.util.QrCodeService;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Helpers partagés entre les fournisseurs E-mail (SMTP et Brevo HTTPS) pour la validation
 * des destinataires, la génération des pièces jointes QR et le nettoyage des erreurs.
 */
final class EmailSupport {

    private static final Set<String> DEMO_RECIPIENTS = Set.of(
            "ensiasd@admin.com", "ensiasd@agent.com", "ensiasd@client.com"
    );

    private EmailSupport() {
    }

    static RecipientValidation validateRecipient(Notification notification, String restrictedTestRecipient) {
        if (notification == null) {
            return RecipientValidation.invalid(
                    ProviderResult.permanentFailure(FailureKind.MISSING_RECIPIENT, "Notification absente."));
        }
        String recipient = PhoneUtils.normalizeValidEmail(notification.getRecipient());
        if (recipient == null) {
            return RecipientValidation.invalid(
                    ProviderResult.permanentFailure(FailureKind.INVALID_EMAIL,
                            "Adresse e-mail destinataire absente ou invalide."));
        }
        if (DEMO_RECIPIENTS.contains(recipient)) {
            return RecipientValidation.invalid(
                    ProviderResult.permanentFailure(FailureKind.INVALID_EMAIL,
                            "Envoi bloqué : adresse d’un compte fictif ENSIASD."));
        }
        if (restrictedTestRecipient != null && !restrictedTestRecipient.isBlank()) {
            String normalizedAllowed = PhoneUtils.normalizeValidEmail(restrictedTestRecipient);
            if (normalizedAllowed == null || !recipient.equalsIgnoreCase(normalizedAllowed)) {
                return RecipientValidation.invalid(
                        ProviderResult.permanentFailure(FailureKind.INVALID_EMAIL,
                                "Envoi bloqué : cette instance de test accepte uniquement le destinataire autorisé."));
            }
        }
        return RecipientValidation.valid(recipient);
    }

    static List<QrAttachment> buildQrAttachments(Notification notification, TicketRepository tickets) throws IOException {
        List<Ticket> validTickets = validTicketsFor(notification, tickets);
        if (validTickets.isEmpty()) {
            return List.of();
        }
        List<QrAttachment> attachments = new ArrayList<>(validTickets.size());
        for (Ticket ticket : validTickets) {
            ByteArrayOutputStream image = new ByteArrayOutputStream();
            QrCodeService.writePng(ticket.getCodeUnique(), image);
            attachments.add(new QrAttachment("Evently-billet-" + ticket.getId() + ".png", image.toByteArray()));
        }
        return attachments;
    }

    static List<Ticket> validTicketsFor(Notification notification, TicketRepository tickets) {
        var reservation = notification != null ? notification.getReservation() : null;
        if (tickets == null || reservation == null || reservation.getStatut() != ReservationStatus.CONFIRMEE
                || notification.getType() == null) {
            return List.of();
        }
        return switch (notification.getType()) {
            case BOOKING_CONFIRMED, COUNTER_TICKETS_ISSUED, INVITATION_BOOKING_CONFIRMED ->
                    tickets.findByReservation(reservation.getId()).stream()
                            .filter(ticket -> ticket.getStatut() == TicketStatus.VALIDE)
                            .toList();
            default -> List.of();
        };
    }

    static String sanitizeErrorMessage(String raw, String fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        String sanitized = raw.replaceAll("(?i)(api[-_]?key|password|token|secret|authorization)\\s*[:=]\\s*\\S+", "$1=***");
        sanitized = sanitized.replaceAll("xkeysib-[A-Za-z0-9\\-]+", "xkeysib-***");
        return sanitized;
    }

    record RecipientValidation(String email, ProviderResult failure) {
        static RecipientValidation valid(String email) {
            return new RecipientValidation(email, null);
        }

        static RecipientValidation invalid(ProviderResult failure) {
            return new RecipientValidation(null, failure);
        }

        boolean isValid() {
            return email != null && failure == null;
        }
    }

    record QrAttachment(String fileName, byte[] pngBytes) {
    }
}
