package com.eventbooking.service;

import com.eventbooking.model.Event;
import com.eventbooking.model.EventStatus;
import com.eventbooking.model.PriorityAssignment;
import com.eventbooking.model.PriorityLevel;
import com.eventbooking.model.Role;
import com.eventbooking.model.User;
import com.eventbooking.repository.EventRepository;
import com.eventbooking.repository.PriorityAssignmentRepository;
import com.eventbooking.repository.ReservationRepository;
import com.eventbooking.repository.ReservationRepository.QuotaUsageSummary;
import com.eventbooking.repository.UserRepository;
import com.eventbooking.service.BookingRulesService.EffectiveBookingRules;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Service métier centralisé pour :
 * <ul>
 *     <li>L'attribution et le suivi administratif des priorités (globales et par événement).</li>
 *     <li>La résolution du niveau de priorité effectif d'un client (avec priorité événement > globale et gestion des expirations).</li>
 *     <li>Le calcul dynamique des quotas protégés, des places accessibles par niveau et de la libération automatique avant l'événement.</li>
 *     <li>L'allocation déterministe des places (quota propre -> autres quotas accessibles -> places publiques).</li>
 * </ul>
 */
@ApplicationScoped
public class PriorityService {

    @Inject
    private PriorityAssignmentRepository assignmentRepository;

    @Inject
    private UserRepository userRepository;

    @Inject
    private EventRepository eventRepository;

    @Inject
    private ReservationRepository reservationRepository;

    @Inject
    private BookingRulesService bookingRulesService;

    @Inject
    private NotificationService notificationService;

    private final Clock clock;

    public PriorityService() {
        this.clock = Clock.systemDefaultZone();
    }

    public PriorityService(PriorityAssignmentRepository assignmentRepository,
                           UserRepository userRepository,
                           EventRepository eventRepository,
                           ReservationRepository reservationRepository,
                           BookingRulesService bookingRulesService) {
        this(assignmentRepository, userRepository, eventRepository, reservationRepository,
                bookingRulesService, Clock.systemDefaultZone());
    }

    public PriorityService(PriorityAssignmentRepository assignmentRepository,
                           UserRepository userRepository,
                           EventRepository eventRepository,
                           ReservationRepository reservationRepository,
                           BookingRulesService bookingRulesService,
                           Clock clock) {
        this.assignmentRepository = assignmentRepository;
        this.userRepository = userRepository;
        this.eventRepository = eventRepository;
        this.reservationRepository = reservationRepository;
        this.bookingRulesService = bookingRulesService;
        this.clock = clock != null ? clock : Clock.systemDefaultZone();
    }

    public void setNotificationService(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    public LocalDateTime now() {
        return LocalDateTime.now(clock);
    }

    private BookingRulesService rulesService() {
        return bookingRulesService != null ? bookingRulesService : new BookingRulesService();
    }

    // =========================================================================
    // Gestion administrative des attributions de priorité
    // =========================================================================

    @Transactional
    public PriorityAssignment assignPriority(long adminId, Long clientId, Long eventId,
                                             PriorityLevel level, LocalDateTime expiresAt, String note) {
        User admin = userRepository.findById(adminId);
        if (admin == null || admin.getRole() != Role.ADMIN) {
            throw new IllegalStateException("Seul un administrateur authentifié peut attribuer une priorité.");
        }
        if (clientId == null) {
            throw new IllegalArgumentException("Sélectionnez un client valide.");
        }
        User client = userRepository.findById(clientId);
        if (client == null || client.getRole() != Role.CLIENT) {
            throw new IllegalArgumentException("Le bénéficiaire sélectionné doit être un client inscrit.");
        }
        if (level == null) {
            throw new IllegalArgumentException("Sélectionnez un niveau de priorité valide.");
        }

        Event event = null;
        if (eventId != null) {
            event = eventRepository.findByIdWithCategory(eventId);
            if (event == null) {
                throw new IllegalArgumentException("Événement introuvable avec l'identifiant : " + eventId);
            }
        }

        LocalDateTime currentTime = now();
        if (expiresAt != null && !expiresAt.isAfter(currentTime)) {
            throw new IllegalArgumentException("La date d'expiration de la priorité doit être postérieure à l'heure actuelle.");
        }
        String cleanNote = normalizeNote(note);

        PriorityAssignment existing = event == null
                ? assignmentRepository.findGlobalForClient(clientId)
                : assignmentRepository.findEventSpecificForClient(clientId, eventId);

        if (existing != null) {
            existing.setLevel(level);
            existing.setAssignedBy(admin);
            existing.setAssignedAt(currentTime);
            existing.setExpiresAt(expiresAt);
            existing.setNote(cleanNote);
            PriorityAssignment updated = assignmentRepository.update(existing);
            if (notificationService != null) notificationService.enqueuePriorityAssigned(updated);
            return updated;
        }

        PriorityAssignment assignment = new PriorityAssignment(
                client, event, level, admin, currentTime, expiresAt, cleanNote);
        PriorityAssignment saved = assignmentRepository.save(assignment);
        if (notificationService != null) notificationService.enqueuePriorityAssigned(saved);
        return saved;
    }

    @Transactional
    public PriorityAssignment updateAssignment(long adminId, Long assignmentId,
                                             PriorityLevel level, LocalDateTime expiresAt, String note) {
        User admin = userRepository.findById(adminId);
        if (admin == null || admin.getRole() != Role.ADMIN) {
            throw new IllegalStateException("Seul un administrateur authentifié peut modifier une priorité.");
        }
        if (assignmentId == null) {
            throw new IllegalArgumentException("L'identifiant de l'attribution est obligatoire.");
        }
        PriorityAssignment existing = assignmentRepository.findByIdWithLock(assignmentId);
        if (existing == null) {
            throw new IllegalArgumentException("Attribution de priorité introuvable.");
        }
        if (level == null) {
            throw new IllegalArgumentException("Sélectionnez un niveau de priorité valide.");
        }
        LocalDateTime currentTime = now();
        if (expiresAt != null && !expiresAt.isAfter(currentTime)) {
            throw new IllegalArgumentException("La date d'expiration doit être postérieure à l'heure actuelle.");
        }
        existing.setLevel(level);
        existing.setAssignedBy(admin);
        existing.setAssignedAt(currentTime);
        existing.setExpiresAt(expiresAt);
        existing.setNote(normalizeNote(note));
        PriorityAssignment updated = assignmentRepository.update(existing);
        if (notificationService != null) notificationService.enqueuePriorityAssigned(updated);
        return updated;
    }

    @Transactional
    public boolean removeAssignment(long adminId, Long assignmentId) {
        User admin = userRepository.findById(adminId);
        if (admin == null || admin.getRole() != Role.ADMIN) {
            throw new IllegalStateException("Seul un administrateur authentifié peut retirer une priorité.");
        }
        if (assignmentId == null) {
            throw new IllegalArgumentException("L'identifiant de l'attribution est obligatoire.");
        }
        return assignmentRepository.delete(assignmentId);
    }

    public PriorityAssignment getAssignmentWithDetails(Long id) {
        return assignmentRepository != null ? assignmentRepository.findByIdWithDetails(id) : null;
    }

    public List<PriorityAssignment> searchAssignments(String query, PriorityLevel level, Long eventId, Boolean activeOnly) {
        if (assignmentRepository == null) return List.of();
        LocalDateTime current = now();
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        return assignmentRepository.findAllWithDetails().stream()
                .filter(p -> level == null || p.getLevel() == level)
                .filter(p -> {
                    if (eventId == null) return true;
                    if (eventId == 0L) return p.getEvent() == null;
                    return p.getEvent() != null && eventId.equals(p.getEvent().getId());
                })
                .filter(p -> {
                    if (activeOnly == null) return true;
                    boolean active = !p.isExpired(current);
                    return activeOnly == active;
                })
                .filter(p -> matchesQuery(p, needle))
                .toList();
    }

    public List<PriorityAssignment> getAssignmentsForClient(Long clientId) {
        return assignmentRepository != null ? assignmentRepository.findByClientWithDetails(clientId) : List.of();
    }

    // =========================================================================
    // Résolution du niveau effectif de priorité
    // =========================================================================

    /**
     * Résout la priorité effective d'un client pour un événement donné à l'instant {@code at}.
     * Une attribution spécifique à l'événement prévaut sur une attribution globale.
     * Une attribution expirée ne confère aucun avantage prioritaire.
     */
    public EffectivePriority resolveEffectivePriority(Long clientId, Long eventId, LocalDateTime at) {
        if (clientId == null || assignmentRepository == null) {
            return EffectivePriority.standard();
        }
        LocalDateTime reference = at != null ? at : now();

        if (eventId != null) {
            PriorityAssignment eventSpecific = assignmentRepository.findEventSpecificForClient(clientId, eventId);
            if (eventSpecific != null) {
                if (!eventSpecific.isExpired(reference)) {
                    return new EffectivePriority(
                            eventSpecific.getLevel(),
                            "EVENT",
                            eventSpecific.getExpiresAt(),
                            eventSpecific.getId(),
                            false
                    );
                }
            }
        }

        PriorityAssignment global = assignmentRepository.findGlobalForClient(clientId);
        if (global != null) {
            if (!global.isExpired(reference)) {
                return new EffectivePriority(
                        global.getLevel(),
                        "GLOBAL",
                        global.getExpiresAt(),
                        global.getId(),
                        false
                );
            }
            return new EffectivePriority(PriorityLevel.STANDARD, "NONE", global.getExpiresAt(), global.getId(), true);
        }

        return EffectivePriority.standard();
    }

    public Map<Long, EffectivePriority> resolveEffectivePriorities(List<Long> clientIds, Long eventId, LocalDateTime at) {
        Map<Long, EffectivePriority> result = new HashMap<>();
        if (clientIds == null || clientIds.isEmpty()) {
            return result;
        }
        for (Long id : clientIds) {
            result.put(id, EffectivePriority.standard());
        }
        if (assignmentRepository == null) {
            return result;
        }
        LocalDateTime reference = at != null ? at : now();
        List<PriorityAssignment> batch = assignmentRepository.findForClientsBatch(clientIds, eventId);
        Map<Long, PriorityAssignment> globals = new HashMap<>();
        Map<Long, PriorityAssignment> specifics = new HashMap<>();
        for (PriorityAssignment p : batch) {
            Long uid = p.getClient().getId();
            if (p.isGlobal()) {
                globals.putIfAbsent(uid, p);
            } else {
                specifics.putIfAbsent(uid, p);
            }
        }
        for (Long uid : clientIds) {
            PriorityAssignment spec = specifics.get(uid);
            if (spec != null && !spec.isExpired(reference)) {
                result.put(uid, new EffectivePriority(spec.getLevel(), "EVENT", spec.getExpiresAt(), spec.getId(), false));
                continue;
            }
            PriorityAssignment glb = globals.get(uid);
            if (glb != null && !glb.isExpired(reference)) {
                result.put(uid, new EffectivePriority(glb.getLevel(), "GLOBAL", glb.getExpiresAt(), glb.getId(), false));
            }
        }
        return result;
    }

    // =========================================================================
    // Calcul dynamique des quotas, disponibilités et allocations
    // =========================================================================

    public EventQuotaState getQuotaState(Event event, EffectiveBookingRules rules, LocalDateTime at) {
        if (event == null) {
            throw new IllegalArgumentException("Événement introuvable.");
        }
        LocalDateTime reference = at != null ? at : now();
        QuotaUsageSummary usage = reservationRepository != null
                ? reservationRepository.sumQuotaAllocations(event.getId())
                : new QuotaUsageSummary(0, 0, 0);
        int totalReserved = reservationRepository != null
                ? reservationRepository.countReservedPlaces(event.getId())
                : usage.totalUsed();
        return computeQuotaState(event, rules, usage, totalReserved, reference);
    }

    public EventQuotaState getQuotaState(Event event, LocalDateTime at) {
        EffectiveBookingRules rules = rulesService().getEffectiveRules(event != null ? event.getId() : null);
        return getQuotaState(event, rules, at);
    }

    public static EventQuotaState computeQuotaState(Event event,
                                                  EffectiveBookingRules rules,
                                                  QuotaUsageSummary usage,
                                                  int totalReserved,
                                                  LocalDateTime at) {
        int capacity = Math.max(0, event.getCapacite());
        boolean published = event.getStatut() == EventStatus.PUBLIE;
        int totalRemaining = published ? Math.max(0, capacity - totalReserved) : 0;

        boolean priorityEnabled = rules != null && rules.priorityBookingEnabled();
        int configuredVip = 0;
        int configuredPri = 0;
        if (priorityEnabled) {
            if (rules.customized()) {
                configuredVip = Math.max(0, Math.min(capacity, rules.priorityVipQuota()));
                configuredPri = Math.max(0, Math.min(capacity - configuredVip, rules.priorityQuota()));
            } else {
                configuredVip = BookingRulesService.computeSeatsFromPercent(capacity, rules.priorityVipQuota());
                configuredPri = Math.min(capacity - configuredVip,
                        BookingRulesService.computeSeatsFromPercent(capacity, rules.priorityQuota()));
            }
        }
        int configuredPublic = Math.max(0, capacity - configuredVip - configuredPri);

        int windowHours = rules != null ? Math.max(0, rules.priorityWindowHours()) : 0;
        LocalDateTime releaseAt = windowHours <= 0
                ? event.getDateDebut()
                : event.getDateDebut().minusHours(windowHours);

        boolean timeReleased = !at.isBefore(releaseAt);
        boolean released = !priorityEnabled || timeReleased;
        boolean quotasActive = published && priorityEnabled && !released && (configuredVip > 0 || configuredPri > 0);

        int protectedVipRemaining = 0;
        int protectedPriorityRemaining = 0;
        int publicRemaining;

        if (quotasActive) {
            protectedVipRemaining = Math.min(totalRemaining, Math.max(0, configuredVip - usage.vipUsed()));
            protectedPriorityRemaining = Math.min(totalRemaining - protectedVipRemaining,
                    Math.max(0, configuredPri - usage.priorityUsed()));
            publicRemaining = Math.max(0, totalRemaining - protectedVipRemaining - protectedPriorityRemaining);
        } else {
            publicRemaining = totalRemaining;
        }

        return new EventQuotaState(
                event.getId() != null ? event.getId() : 0L,
                capacity,
                priorityEnabled,
                quotasActive,
                priorityEnabled && timeReleased,
                releaseAt,
                configuredVip,
                configuredPri,
                configuredPublic,
                usage.vipUsed(),
                usage.priorityUsed(),
                usage.publicUsed(),
                totalReserved,
                totalRemaining,
                protectedVipRemaining,
                protectedPriorityRemaining,
                publicRemaining
        );
    }

    public int accessiblePlaces(EventQuotaState state, PriorityLevel level) {
        if (state == null) return 0;
        if (!state.quotasActive()) {
            return state.totalRemaining();
        }
        PriorityLevel effective = level != null ? level : PriorityLevel.STANDARD;
        return switch (effective) {
            case VIP -> state.totalRemaining();
            case PRIORITY -> state.protectedPriorityRemaining() + state.publicRemaining();
            case STANDARD -> state.publicRemaining();
        };
    }

    /**
     * Répartit de façon déterministe une demande de {@code quantity} places :
     * d'abord le quota propre du niveau, puis les autres quotas accessibles par ordre décroissant
     * de privilège, enfin le compartiment public.
     */
    public QuotaAllocation allocateSeats(EventQuotaState state, PriorityLevel level, int quantity) {
        if (quantity <= 0) {
            throw new IllegalArgumentException("La quantité de places réservées doit être strictement positive.");
        }
        PriorityLevel effective = level != null ? level : PriorityLevel.STANDARD;
        int accessible = accessiblePlaces(state, effective);

        if (quantity > accessible) {
            if (state.totalRemaining() == 0) {
                throw new IllegalStateException("Capacité insuffisante : cet événement est complet.");
            }
            if (effective == PriorityLevel.STANDARD && state.publicRemaining() == 0 && state.protectedTotalRemaining() > 0) {
                throw new IllegalStateException(
                        "Les places accessibles au public sont actuellement épuisées. Des places prioritaires pourront être libérées avant l’événement.");
            }
            if (effective == PriorityLevel.PRIORITY && accessible == 0 && state.protectedVipRemaining() > 0) {
                throw new IllegalStateException(
                        "Les places accessibles pour votre niveau Prioritaire sont actuellement épuisées (les places restantes sont réservées au quota VIP).");
            }
            throw new IllegalStateException(
                    "Capacité insuffisante : seulement " + accessible + " place(s) accessible(s) pour le niveau "
                            + effective.getLabel() + " alors que " + quantity + " ont été demandées.");
        }

        if (!state.quotasActive()) {
            return new QuotaAllocation(0, 0, quantity);
        }

        int remainingToAllocate = quantity;
        int vipAllocated = 0;
        int priAllocated = 0;
        int pubAllocated = 0;

        if (effective == PriorityLevel.VIP) {
            vipAllocated = Math.min(remainingToAllocate, state.protectedVipRemaining());
            remainingToAllocate -= vipAllocated;
            priAllocated = Math.min(remainingToAllocate, state.protectedPriorityRemaining());
            remainingToAllocate -= priAllocated;
            pubAllocated = remainingToAllocate;
        } else if (effective == PriorityLevel.PRIORITY) {
            priAllocated = Math.min(remainingToAllocate, state.protectedPriorityRemaining());
            remainingToAllocate -= priAllocated;
            pubAllocated = remainingToAllocate;
        } else {
            pubAllocated = remainingToAllocate;
        }

        return new QuotaAllocation(vipAllocated, priAllocated, pubAllocated);
    }

    public String buildUnavailableReason(EventQuotaState state, PriorityLevel level) {
        if (state == null || state.totalRemaining() <= 0) {
            return "Cet événement est complet.";
        }
        PriorityLevel effective = level != null ? level : PriorityLevel.STANDARD;
        if (effective == PriorityLevel.STANDARD && state.publicRemaining() == 0 && state.protectedTotalRemaining() > 0) {
            return "Les places accessibles au public sont actuellement épuisées. Des places prioritaires pourront être libérées avant l’événement.";
        }
        if (effective == PriorityLevel.PRIORITY && accessiblePlaces(state, effective) == 0 && state.protectedVipRemaining() > 0) {
            return "Les places accessibles au niveau Prioritaire sont épuisées (places restantes réservées au quota VIP).";
        }
        return "Cet événement est complet.";
    }

    private static String normalizeNote(String note) {
        if (note == null) return null;
        String trimmed = note.strip();
        if (trimmed.isEmpty()) return null;
        if (trimmed.length() > 255) {
            throw new IllegalArgumentException("La note administrative ne doit pas dépasser 255 caractères.");
        }
        if (trimmed.codePoints().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("La note administrative contient des caractères invalides.");
        }
        return trimmed;
    }

    private static boolean matchesQuery(PriorityAssignment p, String needle) {
        if (needle.isEmpty()) return true;
        if (p.getClient() != null) {
            if (p.getClient().getNom() != null && p.getClient().getNom().toLowerCase(Locale.ROOT).contains(needle)) return true;
            if (p.getClient().getEmail() != null && p.getClient().getEmail().toLowerCase(Locale.ROOT).contains(needle)) return true;
        }
        if (p.getEvent() != null && p.getEvent().getTitre() != null
                && p.getEvent().getTitre().toLowerCase(Locale.ROOT).contains(needle)) return true;
        if (p.getNote() != null && p.getNote().toLowerCase(Locale.ROOT).contains(needle)) return true;
        return false;
    }

    public record EffectivePriority(
            PriorityLevel level,
            String source,
            LocalDateTime expiresAt,
            Long assignmentId,
            boolean expiredFallback
    ) {
        public static EffectivePriority standard() {
            return new EffectivePriority(PriorityLevel.STANDARD, "NONE", null, null, false);
        }

        public PriorityLevel getLevel() { return level; }
        public String getSource() { return source; }
        public LocalDateTime getExpiresAt() { return expiresAt; }
        public Long getAssignmentId() { return assignmentId; }
        public boolean isExpiredFallback() { return expiredFallback; }
    }

    public record EventQuotaState(
            long eventId,
            int capacity,
            boolean priorityEnabled,
            boolean quotasActive,
            boolean quotasReleased,
            LocalDateTime releaseAt,
            int configuredVipQuota,
            int configuredPriorityQuota,
            int configuredPublicQuota,
            int usedVipQuota,
            int usedPriorityQuota,
            int usedPublicPool,
            int totalReserved,
            int totalRemaining,
            int protectedVipRemaining,
            int protectedPriorityRemaining,
            int publicRemaining
    ) {
        public int protectedTotalRemaining() {
            return protectedVipRemaining + protectedPriorityRemaining;
        }

        public long getEventId() { return eventId; }
        public int getCapacity() { return capacity; }
        public boolean isPriorityEnabled() { return priorityEnabled; }
        public boolean isQuotasActive() { return quotasActive; }
        public boolean isQuotasReleased() { return quotasReleased; }
        public LocalDateTime getReleaseAt() { return releaseAt; }
        public int getConfiguredVipQuota() { return configuredVipQuota; }
        public int getConfiguredPriorityQuota() { return configuredPriorityQuota; }
        public int getConfiguredPublicQuota() { return configuredPublicQuota; }
        public int getUsedVipQuota() { return usedVipQuota; }
        public int getUsedPriorityQuota() { return usedPriorityQuota; }
        public int getUsedPublicPool() { return usedPublicPool; }
        public int getTotalReserved() { return totalReserved; }
        public int getTotalRemaining() { return totalRemaining; }
        public int getProtectedVipRemaining() { return protectedVipRemaining; }
        public int getProtectedPriorityRemaining() { return protectedPriorityRemaining; }
        public int getPublicRemaining() { return publicRemaining; }
        public int getProtectedTotalRemaining() { return protectedTotalRemaining(); }
    }

    public record QuotaAllocation(int vipPlaces, int priorityPlaces, int publicPlaces) {
        public int total() {
            return vipPlaces + priorityPlaces + publicPlaces;
        }
    }
}
