package com.eventbooking.service;

import com.eventbooking.model.Event;
import com.eventbooking.model.EventInvitation;
import com.eventbooking.model.EventStatus;
import com.eventbooking.model.InvitationStatus;
import com.eventbooking.model.PriorityLevel;
import com.eventbooking.model.Reservation;
import com.eventbooking.model.Role;
import com.eventbooking.model.User;
import com.eventbooking.repository.EventRepository;
import com.eventbooking.repository.InvitationRepository;
import com.eventbooking.repository.ReservationRepository;
import com.eventbooking.repository.UserRepository;
import com.eventbooking.service.BookingRulesService.BookingAvailability;
import com.eventbooking.service.BookingRulesService.EffectiveBookingRules;
import com.eventbooking.service.PriorityService.EffectivePriority;
import com.eventbooking.service.PriorityService.EventQuotaState;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Service métier centralisant la création sécurisée, la validation,
 * la révocation et le suivi des liens d'invitation.
 *
 * <p>Stratégie de sécurité des jetons : chaque jeton est généré sur 256 bits
 * aléatoires via {@link SecureRandom} et encodé en Base64URL sans remplissage
 * (43 caractères URL-safe), ce qui rend toute énumération ou prédiction
 * impossible. Les jetons ne sont jamais journalisés ni exposés dans les messages d'erreur.</p>
 */
@ApplicationScoped
public class InvitationService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final int TOKEN_BYTE_LENGTH = 32;
    private static final Pattern TOKEN_PATTERN = Pattern.compile("[A-Za-z0-9_-]{16,64}");

    @Inject
    private InvitationRepository invitationRepository;

    @Inject
    private EventRepository eventRepository;

    @Inject
    private ReservationRepository reservationRepository;

    @Inject
    private UserRepository userRepository;

    @Inject
    private BookingRulesService bookingRulesService;

    @Inject
    private PriorityService priorityService;

    public InvitationService() {
    }

    public InvitationService(InvitationRepository invitationRepository,
                             EventRepository eventRepository,
                             ReservationRepository reservationRepository,
                             UserRepository userRepository,
                             BookingRulesService bookingRulesService) {
        this(invitationRepository, eventRepository, reservationRepository, userRepository, bookingRulesService, null);
    }

    public InvitationService(InvitationRepository invitationRepository,
                             EventRepository eventRepository,
                             ReservationRepository reservationRepository,
                             UserRepository userRepository,
                             BookingRulesService bookingRulesService,
                             PriorityService priorityService) {
        this.invitationRepository = invitationRepository;
        this.eventRepository = eventRepository;
        this.reservationRepository = reservationRepository;
        this.userRepository = userRepository;
        this.bookingRulesService = bookingRulesService;
        this.priorityService = priorityService;
    }

    private BookingRulesService rulesService() {
        return bookingRulesService != null ? bookingRulesService : new BookingRulesService();
    }

    private PriorityService priorityService() {
        return priorityService != null
                ? priorityService
                : new PriorityService(null, userRepository, eventRepository, reservationRepository, rulesService(), Clock.systemDefaultZone());
    }

    public static boolean isValidTokenFormat(String token) {
        return token != null && TOKEN_PATTERN.matcher(token).matches();
    }

    @Transactional
    public EventInvitation createInvitation(long adminId, Long eventId, String label, int maxUses, int validityHours) {
        return createInvitation(adminId, eventId, label, maxUses, validityHours, null);
    }

    @Transactional
    public EventInvitation createInvitation(long adminId, Long eventId, String label, int maxUses,
                                            Integer validityHours, LocalDateTime explicitExpiresAt) {
        User admin = userRepository.findById(adminId);
        if (admin == null || admin.getRole() != Role.ADMIN) {
            throw new IllegalStateException("Seul un administrateur authentifié peut créer une invitation.");
        }
        if (eventId == null) {
            throw new IllegalArgumentException("Sélectionnez un événement valide.");
        }

        Event event = eventRepository.findByIdWithCategory(eventId);
        if (event == null) {
            throw new IllegalArgumentException("Événement introuvable.");
        }
        LocalDateTime now = priorityService().now();
        if (event.getStatut() != EventStatus.PUBLIE) {
            throw new IllegalStateException("Une invitation ne peut être créée que pour un événement publié.");
        }
        if (!event.getDateDebut().isAfter(now)) {
            throw new IllegalStateException("Impossible de créer une invitation pour un événement déjà commencé ou terminé.");
        }

        EffectiveBookingRules rules = rulesService().getEffectiveRules(eventId);
        if (!rules.reservationsEnabled()) {
            throw new IllegalStateException("Les réservations sont actuellement désactivées pour cet événement.");
        }
        if (!rules.invitationsEnabled()) {
            throw new IllegalStateException("Les invitations sont désactivées pour cet événement dans les règles de gestion.");
        }

        String normalizedLabel = validateLabel(label);
        if (maxUses < 1 || maxUses > rules.invitationMaxUses()) {
            throw new IllegalArgumentException(
                    "Le nombre maximal d'utilisations doit être compris entre 1 et " + rules.invitationMaxUses()
                            + " selon les règles de cet événement.");
        }

        LocalDateTime maxAllowedExpiry = now.plusHours(rules.invitationValidityHours());
        LocalDateTime resolvedExpiry;
        if (explicitExpiresAt != null) {
            if (!explicitExpiresAt.isAfter(now)) {
                throw new IllegalArgumentException("La date d'expiration doit être postérieure à l'heure actuelle.");
            }
            if (explicitExpiresAt.isAfter(maxAllowedExpiry)) {
                throw new IllegalArgumentException(
                        "La date d'expiration dépasse la durée maximale autorisée ("
                                + rules.invitationValidityHours() + " heure(s)).");
            }
            resolvedExpiry = explicitExpiresAt;
        } else {
            int hours = validityHours != null ? validityHours : rules.invitationValidityHours();
            if (hours < 1 || hours > rules.invitationValidityHours()) {
                throw new IllegalArgumentException(
                        "La durée de validité doit être comprise entre 1 et "
                                + rules.invitationValidityHours() + " heure(s) selon les règles de cet événement.");
            }
            resolvedExpiry = now.plusHours(hours);
        }

        String token = generateUniqueToken();
        EventInvitation invitation = new EventInvitation(token, normalizedLabel, event, admin, resolvedExpiry, maxUses);
        return invitationRepository.save(invitation);
    }

    @Transactional
    public EventInvitation revokeInvitation(Long invitationId) {
        if (invitationId == null) {
            throw new IllegalArgumentException("L'identifiant de l'invitation est obligatoire.");
        }
        EventInvitation invitation = invitationRepository.findByIdWithLock(invitationId);
        if (invitation == null) {
            throw new IllegalArgumentException("Invitation introuvable.");
        }
        if (!invitation.isRevoked()) {
            invitation.setRevoked(true);
            invitation.setRevokedAt(LocalDateTime.now());
            invitationRepository.update(invitation);
        }
        return invitation;
    }

    /**
     * Évalue en lecture seule la validité d'un lien d'invitation pour l'affichage public.
     * Ne consomme jamais une utilisation lors de l'ouverture du lien.
     */
    public PublicInvitationCheck evaluateForPublicView(String token, Long currentUserId, Role currentRole) {
        if (!isValidTokenFormat(token)) {
            return PublicInvitationCheck.invalid("Ce lien d’invitation est invalide ou introuvable.");
        }
        EventInvitation inv = invitationRepository.findByTokenWithDetails(token);
        if (inv == null || inv.getEvent() == null) {
            return PublicInvitationCheck.invalid("Ce lien d’invitation est invalide ou introuvable.");
        }

        PriorityService priorities = priorityService();
        LocalDateTime now = priorities.now();
        Event event = inv.getEvent();
        EffectiveBookingRules rules = rulesService().getEffectiveRules(event.getId());
        EffectivePriority effectivePriority = (currentUserId != null && currentRole == Role.CLIENT)
                ? priorities.resolveEffectivePriority(currentUserId, event.getId(), now)
                : EffectivePriority.standard();
        EventQuotaState quotaState = priorities.getQuotaState(event, rules, now);
        int accessiblePlaces = priorities.accessiblePlaces(quotaState, effectivePriority.level());

        InvitationStatus status = inv.getComputedStatus(now);
        BookingAvailability availability = rulesService().checkInvitationAvailability(event, accessiblePlaces, now);

        boolean alreadyUsedByClient = false;
        boolean roleRestricted = false;
        boolean bookable = false;
        String blockReason = null;

        if (status == InvitationStatus.REVOQUEE) {
            blockReason = "Ce lien d’invitation a été révoqué et n’est plus utilisable.";
        } else if (status == InvitationStatus.EPUISEE) {
            blockReason = "Ce lien d’invitation a atteint son nombre maximal d’utilisations.";
        } else if (status == InvitationStatus.EXPIREE) {
            blockReason = "Ce lien d’invitation a expiré.";
        } else if (!availability.allowed()) {
            blockReason = (accessiblePlaces == 0 && quotaState.totalRemaining() > 0)
                    ? priorities.buildUnavailableReason(quotaState, effectivePriority.level())
                    : availability.reason();
        } else if (currentUserId != null && currentRole != Role.CLIENT) {
            roleRestricted = true;
            blockReason = "Les liens d’invitation sont réservés aux comptes clients. Connectez-vous avec un compte client pour réserver.";
        } else if (currentUserId != null && reservationRepository.existsByInvitationAndUser(inv.getId(), currentUserId)) {
            alreadyUsedByClient = true;
            blockReason = "Vous avez déjà utilisé cette invitation pour cet événement.";
        } else {
            bookable = true;
        }

        return new PublicInvitationCheck(
                true,
                inv.getToken(),
                inv.getLabel(),
                status,
                inv.getCreatedAt(),
                inv.getExpiresAt(),
                inv.getMaxUses(),
                inv.getUsedCount(),
                inv.getRemainingUses(),
                event,
                accessiblePlaces,
                quotaState.totalRemaining(),
                effectivePriority.level(),
                availability.maxAllowedPerOrder(),
                bookable,
                alreadyUsedByClient,
                roleRestricted,
                blockReason
        );
    }

    public List<EventInvitation> getAllInvitations() {
        return invitationRepository.findAllWithDetails();
    }

    public List<EventInvitation> searchInvitations(String query, Long eventId, InvitationStatus status,
                                                   LocalDate dateFrom, LocalDate dateTo) {
        LocalDateTime now = LocalDateTime.now();
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        return invitationRepository.findAllWithDetails().stream()
                .filter(inv -> eventId == null || (inv.getEvent() != null && eventId.equals(inv.getEvent().getId())))
                .filter(inv -> status == null || inv.getComputedStatus(now) == status)
                .filter(inv -> dateFrom == null || !inv.getCreatedAt().toLocalDate().isBefore(dateFrom))
                .filter(inv -> dateTo == null || !inv.getCreatedAt().toLocalDate().isAfter(dateTo))
                .filter(inv -> matchesQuery(inv, needle))
                .toList();
    }

    public List<EventInvitation> getInvitationsByEvent(Long eventId) {
        return invitationRepository.findByEventWithDetails(eventId);
    }

    public EventInvitation getInvitationWithDetails(Long id) {
        return invitationRepository.findByIdWithDetails(id);
    }

    public List<Reservation> getReservationsForInvitation(Long invitationId) {
        return reservationRepository.findByInvitationWithDetails(invitationId);
    }

    public InvitationSummaryStats getInvitationSummaryStats() {
        LocalDateTime now = LocalDateTime.now();
        return new InvitationSummaryStats(
                invitationRepository.countAll(),
                invitationRepository.countActive(now),
                invitationRepository.countTotalUses()
        );
    }

    private String generateUniqueToken() {
        for (int attempt = 0; attempt < 5; attempt++) {
            byte[] randomBytes = new byte[TOKEN_BYTE_LENGTH];
            SECURE_RANDOM.nextBytes(randomBytes);
            String candidate = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);
            if (invitationRepository.findByToken(candidate) == null) {
                return candidate;
            }
        }
        throw new IllegalStateException("Impossible de générer un jeton d'invitation unique.");
    }

    private static String validateLabel(String label) {
        String trimmed = label == null ? "" : label.strip();
        if (trimmed.isEmpty() || trimmed.length() > 120 || trimmed.codePoints().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Le libellé de l'invitation est obligatoire (120 caractères maximum).");
        }
        return trimmed;
    }

    private static boolean matchesQuery(EventInvitation inv, String needle) {
        if (needle.isEmpty()) return true;
        if (("inv-" + inv.getId()).contains(needle) || String.valueOf(inv.getId()).equals(needle)) return true;
        if (inv.getLabel() != null && inv.getLabel().toLowerCase(Locale.ROOT).contains(needle)) return true;
        if (inv.getEvent() != null && inv.getEvent().getTitre() != null
                && inv.getEvent().getTitre().toLowerCase(Locale.ROOT).contains(needle)) return true;
        if (inv.getCreatedBy() != null && inv.getCreatedBy().getNom() != null
                && inv.getCreatedBy().getNom().toLowerCase(Locale.ROOT).contains(needle)) return true;
        return false;
    }

    public record PublicInvitationCheck(
            boolean found,
            String token,
            String label,
            InvitationStatus status,
            LocalDateTime createdAt,
            LocalDateTime expiresAt,
            int maxUses,
            int usedCount,
            int remainingUses,
            Event event,
            int availablePlaces,
            int totalRemainingPlaces,
            PriorityLevel priorityLevel,
            int maxTicketsAllowed,
            boolean bookable,
            boolean alreadyUsedByClient,
            boolean roleRestricted,
            String blockReason
    ) {
        static PublicInvitationCheck invalid(String reason) {
            return new PublicInvitationCheck(false, null, null, null, null, null,
                    0, 0, 0, null, 0, 0, PriorityLevel.STANDARD, 0, false, false, false, reason);
        }
    }

    public record InvitationSummaryStats(long totalInvitations, long activeInvitations, long totalUses) {
        public long getTotalInvitations() { return totalInvitations; }
        public long getActiveInvitations() { return activeInvitations; }
        public long getTotalUses() { return totalUses; }
    }
}
