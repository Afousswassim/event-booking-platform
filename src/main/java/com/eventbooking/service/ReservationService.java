package com.eventbooking.service;

import com.eventbooking.model.*;
import com.eventbooking.repository.EventRepository;
import com.eventbooking.repository.InvitationRepository;
import com.eventbooking.repository.ReservationRepository;
import com.eventbooking.repository.TicketRepository;
import com.eventbooking.repository.UserRepository;
import com.eventbooking.service.PriorityService.EffectivePriority;
import com.eventbooking.service.PriorityService.EventQuotaState;
import com.eventbooking.service.PriorityService.QuotaAllocation;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.LockModeType;
import jakarta.transaction.Transactional;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Service métier pour la gestion des réservations avec garantie de concurrence stricte
 * via verrouillage pessimiste au niveau de la base de données.
 */
@ApplicationScoped
public class ReservationService {

    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "[a-z0-9_+%-]+(?:\\.[a-z0-9_+%-]+)*@"
            + "[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?"
            + "(?:\\.[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?)+");

    @Inject
    private ReservationRepository reservationRepository;

    @Inject
    private EventRepository eventRepository;

    @Inject
    private UserRepository userRepository;

    @Inject
    private BookingRulesService bookingRulesService;

    @Inject
    private TicketService ticketService;

    @Inject
    private InvitationRepository invitationRepository;

    @Inject
    private PriorityService priorityService;

    @Inject
    private TicketRepository ticketRepository;

    @Inject
    private NotificationService notificationService;

    public ReservationService() {
    }

    public ReservationService(ReservationRepository reservationRepository,
                              EventRepository eventRepository,
                              UserRepository userRepository) {
        this(reservationRepository, eventRepository, userRepository, new BookingRulesService(), new TicketService(), null, null);
    }

    public ReservationService(ReservationRepository reservationRepository,
                              EventRepository eventRepository,
                              UserRepository userRepository,
                              BookingRulesService bookingRulesService) {
        this(reservationRepository, eventRepository, userRepository, bookingRulesService, new TicketService(), null, null);
    }

    public ReservationService(ReservationRepository reservationRepository,
                              EventRepository eventRepository,
                              UserRepository userRepository,
                              BookingRulesService bookingRulesService,
                              TicketService ticketService) {
        this(reservationRepository, eventRepository, userRepository, bookingRulesService, ticketService, null, null);
    }

    public ReservationService(ReservationRepository reservationRepository,
                              EventRepository eventRepository,
                              UserRepository userRepository,
                              BookingRulesService bookingRulesService,
                              TicketService ticketService,
                              InvitationRepository invitationRepository) {
        this(reservationRepository, eventRepository, userRepository, bookingRulesService, ticketService, invitationRepository, null);
    }

    public ReservationService(ReservationRepository reservationRepository,
                              EventRepository eventRepository,
                              UserRepository userRepository,
                              BookingRulesService bookingRulesService,
                              TicketService ticketService,
                              InvitationRepository invitationRepository,
                              PriorityService priorityService) {
        this.reservationRepository = reservationRepository;
        this.eventRepository = eventRepository;
        this.userRepository = userRepository;
        this.bookingRulesService = bookingRulesService;
        this.ticketService = ticketService;
        this.invitationRepository = invitationRepository;
        this.priorityService = priorityService;
    }

    public ReservationService(ReservationRepository reservationRepository,
                              EventRepository eventRepository,
                              UserRepository userRepository,
                              BookingRulesService bookingRulesService,
                              TicketService ticketService,
                              InvitationRepository invitationRepository,
                              PriorityService priorityService,
                              NotificationService notificationService) {
        this(reservationRepository, eventRepository, userRepository, bookingRulesService,
                ticketService, invitationRepository, priorityService);
        this.notificationService = notificationService;
    }

    public void setNotificationService(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    private BookingRulesService rulesService() {
        return bookingRulesService != null ? bookingRulesService : new BookingRulesService();
    }

    private TicketService ticketService() {
        return ticketService != null ? ticketService : new TicketService();
    }

    private PriorityService priorityService() {
        return priorityService != null
                ? priorityService
                : new PriorityService(null, userRepository, eventRepository, reservationRepository, rulesService(), Clock.systemDefaultZone());
    }

    /**
     * Effectue une réservation de places en ligne pour un utilisateur et un événement donné.
     * Utilise un verrouillage pessimiste d'écriture sur l'événement pour interdire toute surréservation.
     */
    @Transactional
    public Reservation reserver(Long userId, Long eventId, int quantite) {
        return reserver(userId, eventId, quantite, null);
    }

    @Transactional
    public Reservation reserver(Long userId, Long eventId, int quantite, BigDecimal prixAttendu) {
        if (userId == null) {
            throw new IllegalArgumentException("L'identifiant de l'utilisateur est obligatoire.");
        }
        User user = userRepository.findById(userId);
        if (user == null) {
            throw new IllegalArgumentException("Utilisateur introuvable avec l'identifiant : " + userId);
        }
        return createBooking(
                user,
                null,
                null,
                user.getNom(),
                user.getEmail(),
                null,
                eventId,
                quantite,
                prixAttendu,
                ReservationSource.ONLINE
        );
    }

    /**
     * Effectue une réservation via un lien d'invitation pour un client authentifié.
     * Acquiert les verrous pessimistes dans l'ordre strict (Event puis EventInvitation)
     * afin d'éviter tout deadlock tout en empêchant la surréservation et le dépassement
     * des utilisations de l'invitation.
     */
    @Transactional
    public Reservation reserverViaInvitation(Long userId, String token, int quantite) {
        return reserverViaInvitation(userId, token, quantite, null);
    }

    @Transactional
    public Reservation reserverViaInvitation(Long userId, String token, int quantite, BigDecimal prixAttendu) {
        if (userId == null) {
            throw new IllegalArgumentException("L'identifiant de l'utilisateur est obligatoire.");
        }
        if (!InvitationService.isValidTokenFormat(token)) {
            throw new IllegalArgumentException("Ce lien d'invitation est invalide ou introuvable.");
        }
        if (invitationRepository == null) {
            throw new IllegalStateException("Le module des invitations n'est pas configuré.");
        }
        User user = userRepository.findById(userId);
        if (user == null) {
            throw new IllegalArgumentException("Utilisateur introuvable avec l'identifiant : " + userId);
        }
        if (user.getRole() != Role.CLIENT) {
            throw new IllegalStateException("Seul un compte client peut utiliser un lien d'invitation.");
        }
        InvitationRepository.LockTarget target = invitationRepository.findLockTargetByToken(token);
        if (target == null || target.invitationId() == null || target.eventId() == null) {
            throw new IllegalArgumentException("Ce lien d'invitation est invalide ou introuvable.");
        }
        return createBooking(
                user,
                null,
                target.invitationId(),
                user.getNom(),
                user.getEmail(),
                null,
                target.eventId(),
                quantite,
                prixAttendu,
                ReservationSource.INVITATION
        );
    }

    /**
     * Effectue une distribution de tickets au guichet par un agent authentifié,
     * soit pour un client existant (clientUserId), soit pour un bénéficiaire sans compte.
     * Partage la même transaction, le même verrouillage pessimiste PESSIMISTIC_WRITE
     * et le même contrôle de capacité que les réservations en ligne.
     */
    @Transactional
    public Reservation distribuerAuGuichet(long agentId, Long eventId, Long clientUserId,
                                            String beneficiaryName, String beneficiaryEmail,
                                            String beneficiaryPhone, int quantite) {
        User agent = userRepository.findById(agentId);
        if (agent == null || agent.getRole() != Role.AGENT) {
            throw new IllegalStateException("Seul un agent authentifié peut distribuer des tickets au guichet.");
        }

        User clientUser = null;
        String finalName;
        String finalEmail;
        String finalPhone;

        if (clientUserId != null) {
            clientUser = userRepository.findById(clientUserId);
            if (clientUser == null || clientUser.getRole() != Role.CLIENT) {
                throw new IllegalArgumentException("Client sélectionné introuvable.");
            }
            finalName = clientUser.getNom();
            finalEmail = clientUser.getEmail();
            finalPhone = null;
        } else {
            finalName = validateBeneficiaryName(beneficiaryName);
            finalEmail = validateOptionalEmail(beneficiaryEmail);
            finalPhone = validateOptionalPhone(beneficiaryPhone);
        }

        return createBooking(
                clientUser,
                agent,
                null,
                finalName,
                finalEmail,
                finalPhone,
                eventId,
                quantite,
                null,
                ReservationSource.GUICHET
        );
    }

    private Reservation createBooking(User clientUser,
                                      User agentUser,
                                      Long invitationId,
                                      String beneficiaryName,
                                      String beneficiaryEmail,
                                      String beneficiaryPhone,
                                      Long eventId,
                                      int quantite,
                                      BigDecimal prixAttendu,
                                      ReservationSource source) {
        if (eventId == null) {
            throw new IllegalArgumentException("L'identifiant de l'événement est obligatoire.");
        }
        if (quantite <= 0) {
            throw new IllegalArgumentException("La quantité de places réservées doit être strictement positive.");
        }

        // Ordre strict des verrous : Event en premier, puis EventInvitation si canal INVITATION (sans deadlock)
        Event event = eventRepository.findByIdWithLock(eventId);
        if (event == null) {
            throw new IllegalArgumentException("Événement introuvable avec l'identifiant : " + eventId);
        }

        EventInvitation lockedInvitation = null;
        if (source == ReservationSource.INVITATION) {
            if (invitationId == null || invitationRepository == null) {
                throw new IllegalArgumentException("Ce lien d'invitation est invalide ou introuvable.");
            }
            lockedInvitation = invitationRepository.findByIdWithLock(invitationId);
            if (lockedInvitation == null || lockedInvitation.getEvent() == null
                    || !event.getId().equals(lockedInvitation.getEvent().getId())) {
                throw new IllegalArgumentException("Ce lien d'invitation ne correspond pas à cet événement.");
            }
        }

        // Vérification de l'état, de la date et des règles dynamiques sous verrou
        PriorityService priorities = priorityService();
        LocalDateTime now = priorities.now();
        if (event.getStatut() != EventStatus.PUBLIE) {
            throw new IllegalStateException("Impossible de réserver : l'événement n'est pas ouvert aux réservations (statut actuel : " + event.getStatut() + ").");
        }
        if (event.getDateDebut().isBefore(now)) {
            throw new IllegalStateException("Impossible de réserver : la date de l'événement est déjà passée.");
        }

        BookingRulesService.EffectiveBookingRules rules = rulesService().getEffectiveRules(eventId);
        if (!rules.reservationsEnabled()) {
            throw new IllegalStateException("Les réservations sont temporairement désactivées pour cet événement.");
        }
        if (source == ReservationSource.GUICHET && !rules.counterDistributionEnabled()) {
            throw new IllegalStateException("La distribution au guichet est désactivée pour cet événement.");
        }
        if (source == ReservationSource.INVITATION && !rules.invitationsEnabled()) {
            throw new IllegalStateException("Les réservations par lien d'invitation sont actuellement désactivées pour cet événement.");
        }
        if (BookingRulesService.isPastCutoff(event.getDateDebut(), rules.reservationCutoffHours(), now)) {
            throw new IllegalStateException(
                    "Le délai limite de réservation (" + rules.reservationCutoffHours() + " h avant le début) est dépassé.");
        }
        if (prixAttendu != null && prixAttendu.compareTo(event.getPrix()) != 0) {
            throw new IllegalStateException("Le prix du billet a changé. Vérifiez le nouveau montant avant de confirmer.");
        }

        if (lockedInvitation != null) {
            if (lockedInvitation.isRevoked()) {
                throw new IllegalStateException("Ce lien d'invitation a été révoqué par l'administrateur.");
            }
            if (!lockedInvitation.getExpiresAt().isAfter(now)) {
                throw new IllegalStateException("Ce lien d'invitation a expiré.");
            }
            if (lockedInvitation.getUsedCount() >= lockedInvitation.getMaxUses()) {
                throw new IllegalStateException("Ce lien d'invitation a atteint son nombre maximal d'utilisations.");
            }
            if (clientUser != null && reservationRepository.existsByInvitationAndUser(lockedInvitation.getId(), clientUser.getId())) {
                throw new IllegalStateException("Vous avez déjà utilisé cette invitation pour cet événement.");
            }
        }

        // Résolution du niveau de priorité effectif (client sans compte au guichet -> STANDARD)
        EffectivePriority effectivePriority = priorities.resolveEffectivePriority(
                clientUser != null ? clientUser.getId() : null,
                eventId,
                now
        );

        // Calcul de la capacité commune et allocation déterministe des quotas sous verrou
        EventQuotaState quotaState = priorities.getQuotaState(event, rules, now);
        QuotaAllocation allocation = priorities.allocateSeats(quotaState, effectivePriority.level(), quantite);

        // Vérification du plafond par commande
        int maxAllowed = source == ReservationSource.GUICHET
                ? rules.counterMaxTicketsPerOperation()
                : rules.maxTicketsPerReservation();
        if (quantite > maxAllowed) {
            throw new IllegalStateException(source == ReservationSource.GUICHET
                    ? "Vous ne pouvez pas distribuer plus de " + maxAllowed + " billet(s) par opération au guichet."
                    : "Vous ne pouvez pas réserver plus de " + maxAllowed + " billet(s) par réservation.");
        }

        // Création de la réservation avec traçabilité du canal, du bénéficiaire, de l'invitation et de la priorité
        Reservation reservation = new Reservation(clientUser, event, quantite);
        reservation.setSource(source);
        reservation.setAgent(agentUser);
        reservation.setInvitation(lockedInvitation);
        reservation.setBeneficiaryName(beneficiaryName);
        reservation.setBeneficiaryEmail(beneficiaryEmail);
        reservation.setBeneficiaryPhone(beneficiaryPhone);
        reservation.setPriorityLevel(effectivePriority.level());
        reservation.setPrioritySource(effectivePriority.source());
        reservation.setAllocatedVipPlaces(allocation.vipPlaces());
        reservation.setAllocatedPriorityPlaces(allocation.priorityPlaces());
        reservation.setAllocatedPublicPlaces(allocation.publicPlaces());

        BigDecimal unitPriceSnapshot = event.getPrix() != null
                ? event.getPrix().setScale(2, java.math.RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(2, java.math.RoundingMode.HALF_UP);
        reservation.setUnitPrice(unitPriceSnapshot);
        reservation.setTotalAmount(unitPriceSnapshot.multiply(BigDecimal.valueOf(quantite)).setScale(2, java.math.RoundingMode.HALF_UP));

        // Génération des tickets numériques uniques via TicketService avec traçabilité du compartiment consommé
        TicketService tickets = ticketService();
        for (int i = 0; i < allocation.vipPlaces(); i++) {
            Ticket ticket = tickets.issueTicket(reservation);
            if (ticket != null) ticket.setConsumedBucket(PriorityLevel.VIP);
        }
        for (int i = 0; i < allocation.priorityPlaces(); i++) {
            Ticket ticket = tickets.issueTicket(reservation);
            if (ticket != null) ticket.setConsumedBucket(PriorityLevel.PRIORITY);
        }
        for (int i = 0; i < allocation.publicPlaces(); i++) {
            Ticket ticket = tickets.issueTicket(reservation);
            if (ticket != null) ticket.setConsumedBucket(PriorityLevel.STANDARD);
        }

        Reservation saved = reservationRepository.save(reservation);

        // Consommation de l'invitation uniquement après succès de création et génération des billets
        if (lockedInvitation != null) {
            lockedInvitation.setUsedCount(lockedInvitation.getUsedCount() + 1);
            invitationRepository.update(lockedInvitation);
        }

        if (notificationService != null) {
            notificationService.enqueueBookingConfirmation(saved);
        }

        return saved;
    }

    /**
     * Annule une réservation existante et invalide ses tickets non utilisés.
     */
    @Transactional
    public Reservation annulerReservation(Long reservationId) {
        if (reservationId == null) {
            throw new IllegalArgumentException("L'identifiant de réservation est obligatoire.");
        }

        Reservation reservation = reservationRepository.findById(reservationId);
        if (reservation == null) {
            throw new IllegalArgumentException("Réservation introuvable avec l'identifiant : " + reservationId);
        }
        return cancel(reservation);
    }

    @Transactional
    public boolean annulerReservationPourClient(long reservationId, long clientId) {
        var reservation = reservationRepository.findByIdForUser(reservationId, clientId, LockModeType.PESSIMISTIC_WRITE);
        if (reservation == null) return false;
        cancel(reservation);
        return true;
    }

    public Reservation getReservationForClient(long reservationId, long clientId) {
        return reservationRepository.findByIdForUser(reservationId, clientId, LockModeType.NONE);
    }

    private Reservation cancel(Reservation reservation) {
        if (reservation.getEvent() != null && reservation.getEvent().getId() != null) {
            eventRepository.findByIdWithLock(reservation.getEvent().getId());
        }
        LocalDateTime now = priorityService().now();
        BookingRulesService.CancellationAvailability availability =
                rulesService().checkCancellationAvailability(reservation, now);
        if (!availability.allowed()) {
            throw new IllegalStateException(availability.reason());
        }
        return confirmCancellationInternal(reservation, reservation.getUser(), null, false, now);
    }

    /**
     * Logique métier commune de confirmation d'une annulation (utilisée par les annulations client,
     * l'approbation/décision administrative et l'annulation complète d'un événement).
     * Doit être appelée dans une transaction active après verrouillage de l'événement et de la réservation.
     */
    public Reservation confirmCancellationInternal(Reservation reservation,
                                                   User actor,
                                                   String reason,
                                                   boolean rejectIfUsedTickets,
                                                   LocalDateTime at) {
        if (reservation == null) {
            throw new IllegalArgumentException("Réservation introuvable.");
        }
        if (reservation.getStatut() == ReservationStatus.ANNULEE) {
            throw new IllegalStateException("Cette réservation est déjà annulée.");
        }

        List<Ticket> associatedTickets = (ticketRepository != null && reservation.getId() != null)
                ? ticketRepository.findByReservationWithLock(reservation.getId())
                : reservation.getTickets();

        if (rejectIfUsedTickets && associatedTickets != null) {
            boolean hasUsed = associatedTickets.stream().anyMatch(t -> t.getStatut() == TicketStatus.UTILISE);
            if (hasUsed) {
                throw new IllegalStateException(
                        "Impossible d’annuler cette réservation : au moins un billet a déjà été utilisé à l’entrée.");
            }
        }

        LocalDateTime cancelledAt = at != null ? at : priorityService().now();
        reservation.setStatut(ReservationStatus.ANNULEE);
        reservation.setCancelledAt(cancelledAt);
        reservation.setCancelledBy(actor);
        if (reason != null && !reason.isBlank()) {
            reservation.setCancellationReason(reason.strip());
        }

        if (associatedTickets != null) {
            for (Ticket ticket : associatedTickets) {
                if (ticket.getStatut() == TicketStatus.VALIDE) {
                    ticket.setStatut(TicketStatus.ANNULE);
                }
            }
        }

        return reservationRepository.update(reservation);
    }

    public List<Reservation> getReservationsByUser(Long userId) {
        if (userId == null) {
            throw new IllegalArgumentException("L'identifiant de l'utilisateur est obligatoire.");
        }
        return reservationRepository.findByUser(userId);
    }

    public List<Reservation> getReservationsByEvent(Long eventId) {
        if (eventId == null) {
            throw new IllegalArgumentException("L'identifiant de l'événement est obligatoire.");
        }
        return reservationRepository.findByEvent(eventId);
    }

    public List<Reservation> getReservationsByEventWithDetails(Long eventId) {
        if (eventId == null) {
            throw new IllegalArgumentException("L'identifiant de l'événement est obligatoire.");
        }
        return reservationRepository.findByEventWithDetails(eventId);
    }

    public List<Reservation> getAllReservationsWithDetails() {
        return reservationRepository.findAllWithDetails();
    }

    public List<Reservation> searchReservations(String query, Long eventId, Long clientId,
                                                ReservationStatus status, LocalDate dateFrom, LocalDate dateTo) {
        return searchReservations(query, eventId, clientId, status, null, dateFrom, dateTo);
    }

    public List<Reservation> searchReservations(String query, Long eventId, Long clientId,
                                                ReservationStatus status, ReservationSource source,
                                                LocalDate dateFrom, LocalDate dateTo) {
        return searchReservations(query, eventId, clientId, status, source, null, dateFrom, dateTo);
    }

    public List<Reservation> searchReservations(String query, Long eventId, Long clientId,
                                                ReservationStatus status, ReservationSource source,
                                                PriorityLevel priorityLevel,
                                                LocalDate dateFrom, LocalDate dateTo) {
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        return reservationRepository.findAllWithDetails().stream()
                .filter(r -> eventId == null || (r.getEvent() != null && eventId.equals(r.getEvent().getId())))
                .filter(r -> clientId == null || (r.getUser() != null && clientId.equals(r.getUser().getId())))
                .filter(r -> status == null || r.getStatut() == status)
                .filter(r -> source == null || r.getSource() == source)
                .filter(r -> priorityLevel == null || r.getPriorityLevel() == priorityLevel)
                .filter(r -> dateFrom == null || !r.getDateReservation().toLocalDate().isBefore(dateFrom))
                .filter(r -> dateTo == null || !r.getDateReservation().toLocalDate().isAfter(dateTo))
                .filter(r -> matchesReservationQuery(r, needle))
                .toList();
    }

    public List<Reservation> getDistributionsByAgent(long agentId) {
        return reservationRepository.findByAgentWithDetails(agentId);
    }

    public List<Reservation> searchDistributionsByAgent(long agentId, String query, Long eventId,
                                                        ReservationStatus status, LocalDate dateFrom, LocalDate dateTo) {
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        return reservationRepository.findByAgentWithDetails(agentId).stream()
                .filter(r -> eventId == null || (r.getEvent() != null && eventId.equals(r.getEvent().getId())))
                .filter(r -> status == null || r.getStatut() == status)
                .filter(r -> dateFrom == null || !r.getDateReservation().toLocalDate().isBefore(dateFrom))
                .filter(r -> dateTo == null || !r.getDateReservation().toLocalDate().isAfter(dateTo))
                .filter(r -> matchesReservationQuery(r, needle))
                .toList();
    }

    public Reservation getDistributionForAgent(long reservationId, long agentId) {
        return reservationRepository.findByIdForAgent(reservationId, agentId);
    }

    public Reservation getReservationWithDetails(Long reservationId) {
        if (reservationId == null) return null;
        return reservationRepository.findByIdWithDetails(reservationId);
    }

    public Reservation getReservationById(Long reservationId) {
        if (reservationId == null) {
            throw new IllegalArgumentException("L'identifiant de la réservation est obligatoire.");
        }
        return reservationRepository.findById(reservationId);
    }

    private static boolean matchesReservationQuery(Reservation r, String needle) {
        if (needle.isEmpty()) return true;
        String ref = "evt-" + r.getId();
        if (ref.contains(needle) || String.valueOf(r.getId()).equals(needle)) return true;
        String bName = r.getDisplayBeneficiaryName();
        if (bName != null && bName.toLowerCase(Locale.ROOT).contains(needle)) return true;
        String bEmail = r.getDisplayBeneficiaryEmail();
        if (bEmail != null && bEmail.toLowerCase(Locale.ROOT).contains(needle)) return true;
        if (r.getBeneficiaryPhone() != null && r.getBeneficiaryPhone().toLowerCase(Locale.ROOT).contains(needle)) return true;
        if (r.getAgent() != null && r.getAgent().getNom() != null
                && r.getAgent().getNom().toLowerCase(Locale.ROOT).contains(needle)) return true;
        if (r.getInvitation() != null && r.getInvitation().getLabel() != null
                && r.getInvitation().getLabel().toLowerCase(Locale.ROOT).contains(needle)) return true;
        if (r.getEvent() != null) {
            if (r.getEvent().getTitre() != null && r.getEvent().getTitre().toLowerCase(Locale.ROOT).contains(needle)) return true;
            if (r.getEvent().getLieu() != null && r.getEvent().getLieu().toLowerCase(Locale.ROOT).contains(needle)) return true;
        }
        return false;
    }

    private static String validateBeneficiaryName(String name) {
        String trimmed = name == null ? "" : name.strip();
        if (trimmed.isEmpty() || trimmed.length() > 100 || trimmed.codePoints().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Le nom complet du bénéficiaire est obligatoire (100 caractères max).");
        }
        return trimmed;
    }

    private static String validateOptionalEmail(String email) {
        if (email == null || email.trim().isEmpty()) {
            return null;
        }
        String normalized = email.strip().toLowerCase(Locale.ROOT);
        if (normalized.length() > 150 || !EMAIL_PATTERN.matcher(normalized).matches()) {
            throw new IllegalArgumentException("L'adresse e-mail du bénéficiaire est invalide.");
        }
        return normalized;
    }

    private static String validateOptionalPhone(String phone) {
        if (phone == null || phone.trim().isEmpty()) {
            return null;
        }
        String e164 = PhoneUtils.normalizeToE164(phone);
        if (e164 == null) {
            throw new IllegalArgumentException("Le numéro de téléphone du bénéficiaire est invalide (format +212 / E.164 attendu).");
        }
        return e164;
    }
}
