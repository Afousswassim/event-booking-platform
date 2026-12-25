package com.eventbooking.service;

import com.eventbooking.model.Event;
import com.eventbooking.model.PriorityLevel;
import com.eventbooking.model.Reservation;
import com.eventbooking.model.User;
import com.eventbooking.repository.EventRepository;
import com.eventbooking.repository.ReservationRepository;
import com.eventbooking.repository.ReservationRepository.QuotaUsageSummary;
import com.eventbooking.repository.UserRepository;
import com.eventbooking.service.PriorityService.EffectivePriority;
import com.eventbooking.service.PriorityService.EventQuotaState;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Service fournissant les indicateurs temps réel, événements accessibles au guichet
 * et recherche de clients pour l'espace agent.
 */
@ApplicationScoped
public class AgentDashboardService {

    @Inject
    private ReservationRepository reservationRepository;

    @Inject
    private EventRepository eventRepository;

    @Inject
    private UserRepository userRepository;

    @Inject
    private BookingRulesService rulesService;

    @Inject
    private PriorityService priorityService;

    public AgentDashboardService() {
    }

    public AgentDashboardService(ReservationRepository reservationRepository,
                                 EventRepository eventRepository,
                                 UserRepository userRepository,
                                 BookingRulesService rulesService) {
        this(reservationRepository, eventRepository, userRepository, rulesService, null);
    }

    public AgentDashboardService(ReservationRepository reservationRepository,
                                 EventRepository eventRepository,
                                 UserRepository userRepository,
                                 BookingRulesService rulesService,
                                 PriorityService priorityService) {
        this.reservationRepository = reservationRepository;
        this.eventRepository = eventRepository;
        this.userRepository = userRepository;
        this.rulesService = rulesService;
        this.priorityService = priorityService;
    }

    public AgentSnapshot getSnapshot(long agentId) {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime startOfDay = LocalDate.now().atStartOfDay();

        long totalTickets = reservationRepository.countDistributedPlacesByAgent(agentId);
        long todayTickets = reservationRepository.countDistributedPlacesByAgentSince(agentId, startOfDay);
        long operationsCount = reservationRepository.countDistributionsByAgent(agentId);

        List<Reservation> allByAgent = reservationRepository.findByAgentWithDetails(agentId);
        List<Reservation> recent = allByAgent.stream().limit(5).toList();

        List<CounterEventOption> counterEvents = getCounterEvents(now);
        long openCounterEventsCount = counterEvents.stream().filter(CounterEventOption::counterAllowed).count();

        return new AgentSnapshot(
                totalTickets,
                todayTickets,
                operationsCount,
                openCounterEventsCount,
                recent,
                counterEvents
        );
    }

    public List<CounterEventOption> getCounterEvents(LocalDateTime now) {
        List<Event> upcoming = eventRepository.findUpcomingPublished(now, 50);
        Map<Long, Long> reservedMap = reservationRepository.countReservedPlacesForPublishedEvents();

        return upcoming.stream()
                .map(event -> {
                    long reserved = reservedMap.getOrDefault(event.getId(), 0L);
                    int available = (int) Math.max(0, event.getCapacite() - reserved);
                    var availability = rulesService.checkCounterAvailability(event, available, now);
                    return new CounterEventOption(
                            event.getId(),
                            event.getTitre(),
                            event.getCategory() != null ? event.getCategory().getNom() : "",
                            event.getDateDebut(),
                            event.getLieu(),
                            event.getPrix(),
                            event.getCapacite(),
                            available,
                            availability.allowed(),
                            availability.reason(),
                            availability.maxAllowedPerOrder()
                    );
                })
                .toList();
    }

    public List<ClientOption> searchClients(String query) {
        return searchClientsForEvent(query, null, null);
    }

    public List<ClientOption> searchClientsForEvent(String query, Long eventId, EventQuotaState quotaState) {
        List<User> matched = userRepository.searchClients(query, 25);
        List<Long> ids = matched.stream().map(User::getId).toList();
        Map<Long, EffectivePriority> priorities = (priorityService != null && !ids.isEmpty())
                ? priorityService.resolveEffectivePriorities(ids, eventId, LocalDateTime.now())
                : Map.of();

        return matched.stream()
                .map(u -> {
                    EffectivePriority eff = priorities.getOrDefault(u.getId(), EffectivePriority.standard());
                    PriorityLevel level = eff.level();
                    int accessible = (quotaState != null && priorityService != null)
                            ? priorityService.accessiblePlaces(quotaState, level)
                            : (quotaState != null ? quotaState.totalRemaining() : 0);
                    return new ClientOption(u.getId(), u.getNom(), u.getEmail(),
                            level.name(), level.getLabel(), accessible);
                })
                .toList();
    }

    public record ClientOption(long id, String nom, String email,
                               String priorityCode, String priorityLabel, int accessiblePlaces) {
        public ClientOption(long id, String nom, String email) {
            this(id, nom, email, PriorityLevel.STANDARD.name(), PriorityLevel.STANDARD.getLabel(), 0);
        }

        public long getId() { return id; }
        public String getNom() { return nom; }
        public String getEmail() { return email; }
        public String getPriorityCode() { return priorityCode; }
        public String getPriorityLabel() { return priorityLabel; }
        public int getAccessiblePlaces() { return accessiblePlaces; }
    }

    public record CounterEventOption(
            long id,
            String titre,
            String category,
            LocalDateTime dateDebut,
            String lieu,
            BigDecimal prix,
            int capacite,
            int availablePlaces,
            boolean counterAllowed,
            String unavailableReason,
            int maxCounterTickets
    ) {}

    public record AgentSnapshot(
            long ticketsDistributedTotal,
            long ticketsDistributedToday,
            long operationsCount,
            long openCounterEventsCount,
            List<Reservation> recentDistributions,
            List<CounterEventOption> counterEvents
    ) {
        public long getTicketsDistributedTotal() { return ticketsDistributedTotal; }
        public long getTicketsDistributedToday() { return ticketsDistributedToday; }
        public long getOperationsCount() { return operationsCount; }
        public long getOpenCounterEventsCount() { return openCounterEventsCount; }
        public List<Reservation> getRecentDistributions() { return recentDistributions; }
        public List<CounterEventOption> getCounterEvents() { return counterEvents; }
    }
}
