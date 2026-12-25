package com.eventbooking.service;

import com.eventbooking.model.CancellationStatus;
import com.eventbooking.model.Event;
import com.eventbooking.model.EventStatus;
import com.eventbooking.model.PriorityLevel;
import com.eventbooking.model.RefundStatus;
import com.eventbooking.model.Reservation;
import com.eventbooking.model.ReservationSource;
import com.eventbooking.model.ReservationStatus;
import com.eventbooking.model.Role;
import com.eventbooking.model.TicketStatus;
import com.eventbooking.repository.CancellationRepository;
import com.eventbooking.repository.CategoryRepository;
import com.eventbooking.repository.EventRepository;
import com.eventbooking.repository.InvitationRepository;
import com.eventbooking.repository.ReservationRepository;
import com.eventbooking.repository.ReservationRepository.QuotaUsageSummary;
import com.eventbooking.repository.TicketRepository;
import com.eventbooking.repository.UserRepository;
import com.eventbooking.service.BookingRulesService.EffectiveBookingRules;
import com.eventbooking.service.PriorityService.EventQuotaState;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.IntStream;

/**
 * Service métier fournissant les indicateurs et statistiques temps réel pour l'espace administrateur.
 */
@ApplicationScoped
public class AdminDashboardService {

    @Inject
    private EventRepository eventRepository;

    @Inject
    private CategoryRepository categoryRepository;

    @Inject
    private ReservationRepository reservationRepository;

    @Inject
    private TicketRepository ticketRepository;

    @Inject
    private UserRepository userRepository;

    @Inject
    private InvitationRepository invitationRepository;

    @Inject
    private BookingRulesService bookingRulesService;

    @Inject
    private CancellationRepository cancellationRepository;

    public AdminDashboardService() {
    }

    public AdminDashboardService(EventRepository eventRepository,
                                 CategoryRepository categoryRepository,
                                 ReservationRepository reservationRepository,
                                 TicketRepository ticketRepository,
                                 UserRepository userRepository) {
        this(eventRepository, categoryRepository, reservationRepository, ticketRepository, userRepository, null, null, null);
    }

    public AdminDashboardService(EventRepository eventRepository,
                                 CategoryRepository categoryRepository,
                                 ReservationRepository reservationRepository,
                                 TicketRepository ticketRepository,
                                 UserRepository userRepository,
                                 InvitationRepository invitationRepository) {
        this(eventRepository, categoryRepository, reservationRepository, ticketRepository, userRepository, invitationRepository, null, null);
    }

    public AdminDashboardService(EventRepository eventRepository,
                                 CategoryRepository categoryRepository,
                                 ReservationRepository reservationRepository,
                                 TicketRepository ticketRepository,
                                 UserRepository userRepository,
                                 InvitationRepository invitationRepository,
                                 BookingRulesService bookingRulesService) {
        this(eventRepository, categoryRepository, reservationRepository, ticketRepository, userRepository,
                invitationRepository, bookingRulesService, null);
    }

    public AdminDashboardService(EventRepository eventRepository,
                                 CategoryRepository categoryRepository,
                                 ReservationRepository reservationRepository,
                                 TicketRepository ticketRepository,
                                 UserRepository userRepository,
                                 InvitationRepository invitationRepository,
                                 BookingRulesService bookingRulesService,
                                 CancellationRepository cancellationRepository) {
        this.eventRepository = eventRepository;
        this.categoryRepository = categoryRepository;
        this.reservationRepository = reservationRepository;
        this.ticketRepository = ticketRepository;
        this.userRepository = userRepository;
        this.invitationRepository = invitationRepository;
        this.bookingRulesService = bookingRulesService;
        this.cancellationRepository = cancellationRepository;
    }

    public DashboardSnapshot getSnapshot() {
        LocalDateTime now = LocalDateTime.now();
        List<Event> allEvents = eventRepository.findAll();
        Map<Long, Long> reservedByEvent = reservationRepository.countReservedPlacesByEvent();
        Map<Long, Map<ReservationSource, Long>> reservedByEventAndSource =
                reservationRepository.countReservedPlacesByEventAndSource();
        Map<Long, Long> confirmedCountByEvent = reservationRepository.countConfirmedReservationsByEvent();
        Map<Long, BigDecimal> confirmedAmounts = reservationRepository.confirmedAmountsByEvent();
        Map<Long, Map<TicketStatus, Long>> ticketsByEvent = ticketRepository.countByEventAndStatus();
        Map<TicketStatus, Long> ticketTotals = ticketRepository.countByStatusGroup();
        Map<ReservationSource, Long> ticketsBySource = ticketRepository.countByReservationSource();
        Map<PriorityLevel, Long> reservationsByPriority = reservationRepository.countByPriorityLevel();
        Map<PriorityLevel, Long> ticketsByPriority = ticketRepository.countByPriorityLevel();
        Map<Long, QuotaUsageSummary> quotaUsageByEvent = reservationRepository.countQuotaAllocationsByEvent();
        EffectiveBookingRules globalRules = bookingRulesService != null
                ? bookingRulesService.getGlobalRules()
                : new BookingRulesService().getGlobalRules();
        Map<Long, EffectiveBookingRules> rulesOverrides = bookingRulesService != null
                ? bookingRulesService.getOverridesByEventId()
                : Map.of();

        long publishedCount = allEvents.stream().filter(e -> e.getStatut() == EventStatus.PUBLIE).count();
        long draftCount = allEvents.stream().filter(e -> e.getStatut() == EventStatus.BROUILLON).count();
        long cancelledEventsCount = allEvents.stream().filter(e -> e.getStatut() == EventStatus.ANNULE).count();
        long completedEventsCount = allEvents.stream().filter(e -> e.getStatut() == EventStatus.TERMINE).count();

        long confirmedReservations = reservationRepository.countByStatus(ReservationStatus.CONFIRMEE);
        long cancelledReservations = reservationRepository.countByStatus(ReservationStatus.ANNULEE);
        long totalReservations = confirmedReservations + cancelledReservations;
        long onlineReservations = reservationRepository.countBySource(ReservationSource.ONLINE);
        long counterDistributions = reservationRepository.countBySource(ReservationSource.GUICHET);
        long invitationReservations = reservationRepository.countBySource(ReservationSource.INVITATION);
        long vipReservations = reservationsByPriority.getOrDefault(PriorityLevel.VIP, 0L);
        long priorityReservations = reservationsByPriority.getOrDefault(PriorityLevel.PRIORITY, 0L);
        long standardReservations = reservationsByPriority.getOrDefault(PriorityLevel.STANDARD, 0L);

        long validTickets = ticketTotals.getOrDefault(TicketStatus.VALIDE, 0L);
        long usedTickets = ticketTotals.getOrDefault(TicketStatus.UTILISE, 0L);
        long cancelledTickets = ticketTotals.getOrDefault(TicketStatus.ANNULE, 0L);
        long totalTickets = validTickets + usedTickets + cancelledTickets;
        long onlineTickets = ticketsBySource.getOrDefault(ReservationSource.ONLINE, 0L);
        long counterTickets = ticketsBySource.getOrDefault(ReservationSource.GUICHET, 0L);
        long invitationTickets = ticketsBySource.getOrDefault(ReservationSource.INVITATION, 0L);
        long vipTickets = ticketsByPriority.getOrDefault(PriorityLevel.VIP, 0L);
        long priorityTickets = ticketsByPriority.getOrDefault(PriorityLevel.PRIORITY, 0L);
        long standardTickets = ticketsByPriority.getOrDefault(PriorityLevel.STANDARD, 0L);

        long totalInvitations = invitationRepository != null ? invitationRepository.countAll() : 0L;
        long activeInvitations = invitationRepository != null ? invitationRepository.countActive(now) : 0L;
        long totalInvitationUses = invitationRepository != null ? invitationRepository.countTotalUses() : 0L;

        long totalClients = userRepository.countByRole(Role.CLIENT);
        long totalCategories = categoryRepository.findAll().size();

        List<EventStat> eventStats = allEvents.stream()
                .map(event -> toEventStat(event, reservedByEvent, reservedByEventAndSource,
                        confirmedCountByEvent, confirmedAmounts, ticketsByEvent, quotaUsageByEvent,
                        rulesOverrides.getOrDefault(event.getId(), globalRules), now))
                .sorted(Comparator.comparingInt(EventStat::fillRatePercent).reversed()
                        .thenComparing(EventStat::reservedPlaces, Comparator.reverseOrder()))
                .toList();

        long protectedVipRemainingTotal = eventStats.stream()
                .filter(e -> e.statut() == EventStatus.PUBLIE)
                .mapToLong(EventStat::protectedVipRemaining)
                .sum();
        long protectedPriorityRemainingTotal = eventStats.stream()
                .filter(e -> e.statut() == EventStatus.PUBLIE)
                .mapToLong(EventStat::protectedPriorityRemaining)
                .sum();

        long activeCapacity = allEvents.stream()
                .filter(e -> e.getStatut() == EventStatus.PUBLIE)
                .mapToLong(Event::getCapacite)
                .sum();
        long activeReserved = allEvents.stream()
                .filter(e -> e.getStatut() == EventStatus.PUBLIE)
                .mapToLong(e -> Math.min(e.getCapacite(), reservedByEvent.getOrDefault(e.getId(), 0L)))
                .sum();
        int globalFillRate = activeCapacity > 0
                ? (int) Math.min(100, Math.round((activeReserved * 100.0) / activeCapacity))
                : 0;

        List<EventStat> upcomingEvents = eventRepository.findUpcomingPublished(now, 6).stream()
                .map(event -> toEventStat(event, reservedByEvent, reservedByEventAndSource,
                        confirmedCountByEvent, confirmedAmounts, ticketsByEvent, quotaUsageByEvent,
                        rulesOverrides.getOrDefault(event.getId(), globalRules), now))
                .toList();

        List<Reservation> recentReservations = reservationRepository.findRecentWithDetails(6);
        CancellationOverview cancellationOverview = buildCancellationOverview();

        return new DashboardSnapshot(
                allEvents.size(),
                publishedCount,
                draftCount,
                cancelledEventsCount,
                completedEventsCount,
                totalCategories,
                totalReservations,
                confirmedReservations,
                cancelledReservations,
                onlineReservations,
                counterDistributions,
                invitationReservations,
                vipReservations,
                priorityReservations,
                standardReservations,
                totalTickets,
                validTickets,
                usedTickets,
                cancelledTickets,
                onlineTickets,
                counterTickets,
                invitationTickets,
                vipTickets,
                priorityTickets,
                standardTickets,
                totalInvitations,
                activeInvitations,
                totalInvitationUses,
                protectedVipRemainingTotal,
                protectedPriorityRemainingTotal,
                totalClients,
                activeCapacity,
                activeReserved,
                globalFillRate,
                eventStats,
                upcomingEvents,
                recentReservations,
                cancellationOverview
        );
    }

    private CancellationOverview buildCancellationOverview() {
        long releasedPlaces = reservationRepository.sumTotalReleasedPlaces();
        if (cancellationRepository == null) {
            return new CancellationOverview(0, 0, 0, releasedPlaces, 0, 0, 0,
                    BigDecimal.ZERO, BigDecimal.ZERO, 0, 0);
        }
        var byStatus = cancellationRepository.countByStatus();
        var byRefund = cancellationRepository.countByRefundStatus();
        var bySource = cancellationRepository.countApprovedBySource();
        return new CancellationOverview(
                byStatus.getOrDefault(CancellationStatus.PENDING, 0L),
                byStatus.getOrDefault(CancellationStatus.APPROVED, 0L),
                byStatus.getOrDefault(CancellationStatus.REJECTED, 0L),
                releasedPlaces,
                bySource.getOrDefault(ReservationSource.ONLINE, 0L),
                bySource.getOrDefault(ReservationSource.GUICHET, 0L),
                bySource.getOrDefault(ReservationSource.INVITATION, 0L),
                cancellationRepository.sumApprovedRefundableAmount(),
                cancellationRepository.sumPendingRefundableAmount(),
                byRefund.getOrDefault(RefundStatus.PENDING, 0L),
                byRefund.getOrDefault(RefundStatus.PROCESSED_MANUALLY, 0L)
        );
    }

    public List<ClientSummary> getClients() {
        return userRepository.findByRoleOrderByName(Role.CLIENT).stream()
                .map(u -> new ClientSummary(u.getId(), u.getNom(), u.getEmail()))
                .toList();
    }

    public List<ChartValue> getReservationTrend() {
        YearMonth current = YearMonth.now();
        YearMonth first = current.minusMonths(5);
        Map<YearMonth, Long> counts = reservationRepository.countCreatedByMonth(first, current.plusMonths(1));
        DateTimeFormatter label = DateTimeFormatter.ofPattern("MMM yy", Locale.FRENCH);
        return IntStream.range(0, 6).mapToObj(first::plusMonths)
                .map(month -> new ChartValue(month.format(label), counts.getOrDefault(month, 0L))).toList();
    }

    public record ChartValue(String label, long count) {
        public String getLabel() { return label; }
        public long getCount() { return count; }
    }

    private static EventStat toEventStat(Event event,
                                         Map<Long, Long> reservedByEvent,
                                         Map<Long, Map<ReservationSource, Long>> reservedByEventAndSource,
                                         Map<Long, Long> confirmedCountByEvent,
                                         Map<Long, BigDecimal> confirmedAmounts,
                                         Map<Long, Map<TicketStatus, Long>> ticketsByEvent,
                                         Map<Long, QuotaUsageSummary> quotaUsageByEvent,
                                         EffectiveBookingRules effectiveRules,
                                         LocalDateTime now) {
        long reserved = reservedByEvent.getOrDefault(event.getId(), 0L);
        Map<ReservationSource, Long> bySource = reservedByEventAndSource.getOrDefault(event.getId(), Map.of());
        long onlinePlaces = bySource.getOrDefault(ReservationSource.ONLINE, 0L);
        long counterPlaces = bySource.getOrDefault(ReservationSource.GUICHET, 0L);
        long invitationPlaces = bySource.getOrDefault(ReservationSource.INVITATION, 0L);
        int capacity = event.getCapacite();
        QuotaUsageSummary quotaUsage = quotaUsageByEvent.getOrDefault(event.getId(), new QuotaUsageSummary(0, 0, 0));
        EventQuotaState quotaState = PriorityService.computeQuotaState(event, effectiveRules, quotaUsage, (int) reserved, now);
        int available = quotaState.totalRemaining();
        int fillRate = capacity > 0
                ? (int) Math.min(100, Math.round((reserved * 100.0) / capacity))
                : 0;
        long reservationsCount = confirmedCountByEvent.getOrDefault(event.getId(), 0L);
        Map<TicketStatus, Long> eventTickets = ticketsByEvent.getOrDefault(event.getId(), Map.of());
        long ticketsGenerated = eventTickets.values().stream().mapToLong(Long::longValue).sum();
        long ticketsUsed = eventTickets.getOrDefault(TicketStatus.UTILISE, 0L);
        BigDecimal revenue = confirmedAmounts.getOrDefault(event.getId(), BigDecimal.ZERO);

        return new EventStat(
                event.getId(),
                event.getTitre(),
                event.getCategory() != null ? event.getCategory().getNom() : "",
                event.getDateDebut(),
                event.getLieu(),
                event.getStatut(),
                capacity,
                reserved,
                onlinePlaces,
                counterPlaces,
                invitationPlaces,
                available,
                quotaState.publicRemaining(),
                quotaState.protectedVipRemaining(),
                quotaState.protectedPriorityRemaining(),
                fillRate,
                reservationsCount,
                ticketsGenerated,
                ticketsUsed,
                revenue
        );
    }

    public record ClientSummary(long id, String nom, String email) {
        public long getId() { return id; }
        public String getNom() { return nom; }
        public String getEmail() { return email; }
    }

    public record EventStat(long eventId, String titre, String category, LocalDateTime dateDebut, String lieu,
                            EventStatus statut, int capacite, long reservedPlaces, long onlinePlaces, long counterPlaces,
                            long invitationPlaces, int availablePlaces, int publicRemaining,
                            int protectedVipRemaining, int protectedPriorityRemaining, int fillRatePercent,
                            long confirmedReservations, long ticketsGenerated, long ticketsUsed, BigDecimal revenue) {
        public long getEventId() { return eventId; }
        public String getTitre() { return titre; }
        public String getCategory() { return category; }
        public LocalDateTime getDateDebut() { return dateDebut; }
        public String getLieu() { return lieu; }
        public EventStatus getStatut() { return statut; }
        public int getCapacite() { return capacite; }
        public long getReservedPlaces() { return reservedPlaces; }
        public long getOnlinePlaces() { return onlinePlaces; }
        public long getCounterPlaces() { return counterPlaces; }
        public long getInvitationPlaces() { return invitationPlaces; }
        public int getAvailablePlaces() { return availablePlaces; }
        public int getPublicRemaining() { return publicRemaining; }
        public int getProtectedVipRemaining() { return protectedVipRemaining; }
        public int getProtectedPriorityRemaining() { return protectedPriorityRemaining; }
        public int getFillRatePercent() { return fillRatePercent; }
        public long getConfirmedReservations() { return confirmedReservations; }
        public long getTicketsGenerated() { return ticketsGenerated; }
        public long getTicketsUsed() { return ticketsUsed; }
        public BigDecimal getRevenue() { return revenue; }
    }

    public record DashboardSnapshot(
            long totalEvents,
            long publishedEvents,
            long draftEvents,
            long cancelledEvents,
            long completedEvents,
            long totalCategories,
            long totalReservations,
            long confirmedReservations,
            long cancelledReservations,
            long onlineReservations,
            long counterDistributions,
            long invitationReservations,
            long vipReservations,
            long priorityReservations,
            long standardReservations,
            long totalTickets,
            long validTickets,
            long usedTickets,
            long cancelledTickets,
            long onlineTickets,
            long counterTickets,
            long invitationTickets,
            long vipTickets,
            long priorityTickets,
            long standardTickets,
            long totalInvitations,
            long activeInvitations,
            long totalInvitationUses,
            long protectedVipRemainingTotal,
            long protectedPriorityRemainingTotal,
            long totalClients,
            long totalCapacity,
            long totalReservedPlaces,
            int globalFillRatePercent,
            List<EventStat> eventStats,
            List<EventStat> upcomingEvents,
            List<Reservation> recentReservations,
            CancellationOverview cancellationOverview
    ) {
        public DashboardSnapshot(
                long totalEvents, long publishedEvents, long draftEvents, long cancelledEvents,
                long completedEvents, long totalCategories, long totalReservations, long confirmedReservations,
                long cancelledReservations, long onlineReservations, long counterDistributions,
                long invitationReservations, long vipReservations, long priorityReservations,
                long standardReservations, long totalTickets, long validTickets, long usedTickets,
                long cancelledTickets, long onlineTickets, long counterTickets, long invitationTickets,
                long vipTickets, long priorityTickets, long standardTickets, long totalInvitations,
                long activeInvitations, long totalInvitationUses, long protectedVipRemainingTotal,
                long protectedPriorityRemainingTotal, long totalClients, long totalCapacity,
                long totalReservedPlaces, int globalFillRatePercent, List<EventStat> eventStats,
                List<EventStat> upcomingEvents, List<Reservation> recentReservations) {
            this(totalEvents, publishedEvents, draftEvents, cancelledEvents, completedEvents, totalCategories,
                    totalReservations, confirmedReservations, cancelledReservations, onlineReservations,
                    counterDistributions, invitationReservations, vipReservations, priorityReservations,
                    standardReservations, totalTickets, validTickets, usedTickets, cancelledTickets,
                    onlineTickets, counterTickets, invitationTickets, vipTickets, priorityTickets,
                    standardTickets, totalInvitations, activeInvitations, totalInvitationUses,
                    protectedVipRemainingTotal, protectedPriorityRemainingTotal, totalClients,
                    totalCapacity, totalReservedPlaces, globalFillRatePercent, eventStats,
                    upcomingEvents, recentReservations, CancellationOverview.empty());
        }

        public long getTotalEvents() { return totalEvents; }
        public long getPublishedEvents() { return publishedEvents; }
        public long getDraftEvents() { return draftEvents; }
        public long getCancelledEvents() { return cancelledEvents; }
        public long getCompletedEvents() { return completedEvents; }
        public long getTotalCategories() { return totalCategories; }
        public long getTotalReservations() { return totalReservations; }
        public long getConfirmedReservations() { return confirmedReservations; }
        public long getCancelledReservations() { return cancelledReservations; }
        public long getOnlineReservations() { return onlineReservations; }
        public long getCounterDistributions() { return counterDistributions; }
        public long getInvitationReservations() { return invitationReservations; }
        public long getVipReservations() { return vipReservations; }
        public long getPriorityReservations() { return priorityReservations; }
        public long getStandardReservations() { return standardReservations; }
        public long getTotalTickets() { return totalTickets; }
        public long getValidTickets() { return validTickets; }
        public long getUsedTickets() { return usedTickets; }
        public long getCancelledTickets() { return cancelledTickets; }
        public long getOnlineTickets() { return onlineTickets; }
        public long getCounterTickets() { return counterTickets; }
        public long getInvitationTickets() { return invitationTickets; }
        public long getVipTickets() { return vipTickets; }
        public long getPriorityTickets() { return priorityTickets; }
        public long getStandardTickets() { return standardTickets; }
        public long getTotalInvitations() { return totalInvitations; }
        public long getActiveInvitations() { return activeInvitations; }
        public long getTotalInvitationUses() { return totalInvitationUses; }
        public long getProtectedVipRemainingTotal() { return protectedVipRemainingTotal; }
        public long getProtectedPriorityRemainingTotal() { return protectedPriorityRemainingTotal; }
        public long getTotalClients() { return totalClients; }
        public long getTotalCapacity() { return totalCapacity; }
        public long getTotalReservedPlaces() { return totalReservedPlaces; }
        public int getGlobalFillRatePercent() { return globalFillRatePercent; }
        public List<EventStat> getEventStats() { return eventStats; }
        public List<EventStat> getUpcomingEvents() { return upcomingEvents; }
        public List<Reservation> getRecentReservations() { return recentReservations; }
        public CancellationOverview getCancellationOverview() { return cancellationOverview; }
    }

    public record CancellationOverview(
            long pendingRequests,
            long approvedCancellations,
            long rejectedRequests,
            long releasedPlaces,
            long approvedOnline,
            long approvedCounter,
            long approvedInvitation,
            BigDecimal totalRefundableAmount,
            BigDecimal pendingRefundableAmount,
            long pendingRefundsCount,
            long manuallyProcessedRefundsCount
    ) {
        public static CancellationOverview empty() {
            return new CancellationOverview(0, 0, 0, 0, 0, 0, 0, BigDecimal.ZERO, BigDecimal.ZERO, 0, 0);
        }
        public long getPendingRequests() { return pendingRequests; }
        public long getApprovedCancellations() { return approvedCancellations; }
        public long getRejectedRequests() { return rejectedRequests; }
        public long getReleasedPlaces() { return releasedPlaces; }
        public long getApprovedOnline() { return approvedOnline; }
        public long getApprovedCounter() { return approvedCounter; }
        public long getApprovedInvitation() { return approvedInvitation; }
        public BigDecimal getTotalRefundableAmount() { return totalRefundableAmount; }
        public BigDecimal getPendingRefundableAmount() { return pendingRefundableAmount; }
        public long getPendingRefundsCount() { return pendingRefundsCount; }
        public long getManuallyProcessedRefundsCount() { return manuallyProcessedRefundsCount; }
    }
}
