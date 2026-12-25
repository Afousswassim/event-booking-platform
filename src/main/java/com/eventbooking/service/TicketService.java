package com.eventbooking.service;

import com.eventbooking.model.EventStatus;
import com.eventbooking.model.PriorityLevel;
import com.eventbooking.model.Reservation;
import com.eventbooking.model.ReservationStatus;
import com.eventbooking.model.Ticket;
import com.eventbooking.model.TicketStatus;
import com.eventbooking.repository.EventRepository;
import com.eventbooking.repository.ReservationRepository;
import com.eventbooking.repository.TicketRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Service métier pour la gestion et la validation sécurisée des tickets numériques.
 */
@ApplicationScoped
public class TicketService {

    @Inject
    private TicketRepository ticketRepository;

    @Inject
    private ReservationRepository reservationRepository;

    @Inject
    private EventRepository eventRepository;

    public TicketService() {
    }

    public TicketService(TicketRepository ticketRepository) {
        this(ticketRepository, null, null);
    }

    public TicketService(TicketRepository ticketRepository,
                         ReservationRepository reservationRepository,
                         EventRepository eventRepository) {
        this.ticketRepository = ticketRepository;
        this.reservationRepository = reservationRepository;
        this.eventRepository = eventRepository;
    }

    /**
     * Crée un nouveau ticket avec un code UUID unique associé à une réservation.
     */
    @Transactional
    public Ticket createTicket(Reservation reservation) {
        Ticket ticket = issueTicket(reservation);
        return ticketRepository.save(ticket);
    }

    /**
     * Génère et rattache un ticket numérique unique à une réservation dans le contexte d'une transaction existante.
     */
    public Ticket issueTicket(Reservation reservation) {
        if (reservation == null) {
            throw new IllegalArgumentException("La réservation associée est obligatoire.");
        }
        String codeUnique = UUID.randomUUID().toString();
        Ticket ticket = new Ticket(codeUnique, reservation);
        ticket.setConsumedBucket(PriorityLevel.STANDARD);
        reservation.addTicket(ticket);
        return ticket;
    }

    /**
     * Génère et rattache un ticket numérique unique à une réservation avec traçabilité du compartiment de quota consommé.
     */
    public Ticket issueTicket(Reservation reservation, PriorityLevel consumedBucket) {
        Ticket ticket = issueTicket(reservation);
        if (ticket != null && consumedBucket != null) {
            ticket.setConsumedBucket(consumedBucket);
        }
        return ticket;
    }

    public Ticket getTicketById(Long id) {
        if (id == null) return null;
        return ticketRepository.findById(id);
    }

    public Ticket getTicketByCode(String codeUnique) {
        if (codeUnique == null || codeUnique.trim().isEmpty()) {
            throw new IllegalArgumentException("Le code du ticket est obligatoire.");
        }
        return ticketRepository.findByCodeUnique(codeUnique.trim());
    }

    public List<Ticket> getTicketsByReservation(Long reservationId) {
        if (reservationId == null) {
            throw new IllegalArgumentException("L'identifiant de réservation est obligatoire.");
        }
        return ticketRepository.findByReservation(reservationId);
    }

    public boolean hasUsedTicketForReservation(Long reservationId) {
        return ticketRepository != null && ticketRepository.existsUsedTicketForReservation(reservationId);
    }

    public Set<Long> findReservationIdsWithUsedTickets(List<Long> reservationIds) {
        return ticketRepository != null
                ? ticketRepository.findReservationIdsWithUsedTickets(reservationIds)
                : Set.of();
    }

    public List<Ticket> getTicketsByUser(long userId) {
        return ticketRepository.findByUser(userId);
    }

    public Ticket getTicketForUser(long ticketId, long userId) {
        return ticketRepository.findByIdForUser(ticketId, userId);
    }

    public Ticket getTicketForAgent(long ticketId, long agentId) {
        return ticketRepository.findByIdForAgent(ticketId, agentId);
    }

    /**
     * Valide un ticket lors de l'entrée à l'événement.
     * Cette méthode acquiert un verrou pessimiste d'écriture pour interdire formellement
     * que deux agents scannent et valident simultanément le même code de ticket.
     *
     * @param codeUnique Le code unique du ticket (lu par le lecteur QR Code)
     * @return Le ticket mis à jour avec le statut UTILISE et sa date d'utilisation
     */
    @Transactional
    public Ticket validerTicket(String codeUnique) {
        if (codeUnique == null || codeUnique.trim().isEmpty()) {
            throw new IllegalArgumentException("Le code du ticket ne peut pas être vide.");
        }

        String trimmed = codeUnique.trim();
        Ticket ticket;
        if (reservationRepository != null && eventRepository != null) {
            Long[] scope = ticketRepository.findLockScopeIdsByCodeUnique(trimmed);
            if (scope == null) {
                throw new IllegalArgumentException("Ticket invalide : aucun ticket trouvé avec le code " + codeUnique);
            }
            // Ordre canonique des verrous : Event -> Reservation -> Ticket (sans préchargement L1 ni deadlock)
            if (scope[2] != null) {
                eventRepository.findByIdWithLock(scope[2]);
            }
            if (scope[1] != null) {
                reservationRepository.findByIdWithLock(scope[1]);
            }
            ticket = ticketRepository.findByIdWithLock(scope[0]);
        } else {
            ticket = ticketRepository.findByCodeUniqueWithLock(trimmed);
        }
        if (ticket == null) {
            throw new IllegalArgumentException("Ticket invalide : aucun ticket trouvé avec le code " + codeUnique);
        }

        // Vérification de l'événement et de la réservation associée
        if (ticket.getReservation() != null && ticket.getReservation().getEvent() != null
                && ticket.getReservation().getEvent().getStatut() == EventStatus.ANNULE) {
            throw new IllegalStateException("Validation refusée : l’événement associé à ce ticket a été annulé.");
        }
        if (ticket.getReservation() != null && ticket.getReservation().getStatut() == ReservationStatus.ANNULEE) {
            throw new IllegalStateException("Validation refusée : la réservation associée à ce ticket a été annulée.");
        }

        // Vérification du statut actuel du ticket
        if (ticket.getStatut() == TicketStatus.UTILISE) {
            throw new IllegalStateException(
                "Validation refusée : ce ticket a déjà été utilisé le " + ticket.getDateUtilisation()
            );
        }

        if (ticket.getStatut() == TicketStatus.ANNULE) {
            throw new IllegalStateException("Validation refusée : ce ticket a été annulé.");
        }

        // Validation réussie : passage à UTILISE et horodatage
        ticket.setStatut(TicketStatus.UTILISE);
        ticket.setDateUtilisation(LocalDateTime.now());

        Ticket updated = ticketRepository.update(ticket);
        if (updated != null && updated.getReservation() != null) {
            updated.getReservation().getDisplayBeneficiaryName();
            if (updated.getReservation().getEvent() != null) {
                updated.getReservation().getEvent().getTitre();
            }
        }
        return updated;
    }
}
