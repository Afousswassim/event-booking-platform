package com.eventbooking.repository;

import com.eventbooking.model.Event;
import com.eventbooking.model.PriorityLevel;
import com.eventbooking.model.Reservation;
import com.eventbooking.model.ReservationSource;
import com.eventbooking.model.Ticket;
import com.eventbooking.model.TicketStatus;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityGraph;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.Transactional;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Repository JPA pour la gestion des tickets numériques.
 */
@ApplicationScoped
public class TicketRepository {

    @PersistenceContext(unitName = "eventBookingPU")
    private EntityManager em;

    public Ticket findById(Long id) {
        if (id == null) return null;
        return em.find(Ticket.class, id);
    }

    public Ticket findByIdWithLock(Long id) {
        if (id == null) return null;
        return em.find(Ticket.class, id, LockModeType.PESSIMISTIC_WRITE);
    }

    public Long[] findLockScopeIdsByCodeUnique(String codeUnique) {
        if (codeUnique == null || codeUnique.isBlank()) return null;
        Object[] row = em.createQuery(
                "SELECT t.id, r.id, e.id FROM Ticket t LEFT JOIN t.reservation r LEFT JOIN r.event e WHERE t.codeUnique = :codeUnique",
                Object[].class)
                .setParameter("codeUnique", codeUnique)
                .getSingleResultOrNull();
        if (row == null || row[0] == null) return null;
        return new Long[]{(Long) row[0], (Long) row[1], (Long) row[2]};
    }

    public Ticket findByCodeUnique(String codeUnique) {
        return em.createQuery(
                "SELECT t FROM Ticket t WHERE t.codeUnique = :codeUnique",
                Ticket.class)
                 .setParameter("codeUnique", codeUnique)
                 .setHint("jakarta.persistence.loadgraph", eventGraph())
                 .getSingleResultOrNull();
    }

    /**
     * Recherche d'un ticket avec verrouillage pessimiste pour empêcher deux agents
     * de valider simultanément le même ticket numérique.
     */
    public Ticket findByCodeUniqueWithLock(String codeUnique) {
        return em.createQuery(
                "SELECT t FROM Ticket t JOIN FETCH t.reservation WHERE t.codeUnique = :codeUnique",
                Ticket.class)
                 .setParameter("codeUnique", codeUnique)
                 .setLockMode(LockModeType.PESSIMISTIC_WRITE)
                 .getSingleResultOrNull();
    }

    public List<Ticket> findByReservation(Long reservationId) {
        return em.createQuery(
                "SELECT t FROM Ticket t WHERE t.reservation.id = :reservationId ORDER BY t.id ASC",
                Ticket.class)
                 .setParameter("reservationId", reservationId)
                 .getResultList();
    }

    public List<Ticket> findByReservationWithLock(Long reservationId) {
        return em.createQuery(
                "SELECT t FROM Ticket t WHERE t.reservation.id = :reservationId ORDER BY t.id ASC",
                Ticket.class)
                 .setParameter("reservationId", reservationId)
                 .setLockMode(LockModeType.PESSIMISTIC_WRITE)
                 .getResultList();
    }

    public boolean existsUsedTicketForReservation(Long reservationId) {
        if (reservationId == null) return false;
        Long count = em.createQuery(
                "SELECT COUNT(t) FROM Ticket t WHERE t.reservation.id = :resId AND t.statut = :used",
                Long.class)
                .setParameter("resId", reservationId)
                .setParameter("used", TicketStatus.UTILISE)
                .getSingleResult();
        return count != null && count > 0L;
    }

    public Set<Long> findReservationIdsWithUsedTickets(List<Long> reservationIds) {
        if (reservationIds == null || reservationIds.isEmpty()) {
            return Set.of();
        }
        List<Long> ids = em.createQuery(
                "SELECT DISTINCT t.reservation.id FROM Ticket t WHERE t.reservation.id IN :ids AND t.statut = :used",
                Long.class)
                .setParameter("ids", reservationIds)
                .setParameter("used", TicketStatus.UTILISE)
                .getResultList();
        return new HashSet<>(ids);
    }

    public List<Ticket> findByUser(long userId) {
        return em.createQuery(
                "SELECT t FROM Ticket t WHERE t.reservation.user.id = :userId ORDER BY t.id DESC",
                Ticket.class)
                .setParameter("userId", userId)
                .setHint("jakarta.persistence.loadgraph", eventGraph())
                .getResultList();
    }

    public Ticket findByIdForUser(long id, long userId) {
        return em.createQuery(
                "SELECT t FROM Ticket t WHERE t.id = :id AND t.reservation.user.id = :userId", Ticket.class)
                .setParameter("id", id)
                .setParameter("userId", userId)
                .setHint("jakarta.persistence.loadgraph", eventGraph())
                .getSingleResultOrNull();
    }

    public Map<TicketStatus, Long> countByStatusGroup() {
        var rows = em.createQuery(
                "SELECT t.statut, COUNT(t) FROM Ticket t GROUP BY t.statut",
                Object[].class)
                .getResultList();
        Map<TicketStatus, Long> counts = new EnumMap<>(TicketStatus.class);
        for (TicketStatus status : TicketStatus.values()) {
            counts.put(status, 0L);
        }
        for (Object[] row : rows) {
            counts.put((TicketStatus) row[0], (Long) row[1]);
        }
        return counts;
    }

    public Map<Long, Map<TicketStatus, Long>> countByEventAndStatus() {
        var rows = em.createQuery(
                "SELECT t.reservation.event.id, t.statut, COUNT(t) FROM Ticket t GROUP BY t.reservation.event.id, t.statut",
                Object[].class)
                .getResultList();
        Map<Long, Map<TicketStatus, Long>> byEvent = new HashMap<>();
        for (Object[] row : rows) {
            Long eventId = (Long) row[0];
            TicketStatus status = (TicketStatus) row[1];
            Long count = (Long) row[2];
            byEvent.computeIfAbsent(eventId, ignored -> new EnumMap<>(TicketStatus.class)).put(status, count);
        }
        return byEvent;
    }

    public Ticket findByIdForAgent(long id, long agentId) {
        return em.createQuery(
                "SELECT t FROM Ticket t WHERE t.id = :id AND t.reservation.agent.id = :agentId AND t.reservation.source = :source",
                Ticket.class)
                .setParameter("id", id)
                .setParameter("agentId", agentId)
                .setParameter("source", ReservationSource.GUICHET)
                .setHint("jakarta.persistence.loadgraph", eventGraph())
                .getSingleResultOrNull();
    }

    public Map<ReservationSource, Long> countByReservationSource() {
        var rows = em.createQuery(
                "SELECT t.reservation.source, COUNT(t) FROM Ticket t GROUP BY t.reservation.source",
                Object[].class)
                .getResultList();
        Map<ReservationSource, Long> counts = new EnumMap<>(ReservationSource.class);
        for (ReservationSource source : ReservationSource.values()) {
            counts.put(source, 0L);
        }
        for (Object[] row : rows) {
            counts.put((ReservationSource) row[0], (Long) row[1]);
        }
        return counts;
    }

    public Map<PriorityLevel, Long> countByPriorityLevel() {
        var rows = em.createQuery(
                "SELECT t.reservation.priorityLevel, COUNT(t) FROM Ticket t GROUP BY t.reservation.priorityLevel",
                Object[].class)
                .getResultList();
        Map<PriorityLevel, Long> counts = new EnumMap<>(PriorityLevel.class);
        for (PriorityLevel level : PriorityLevel.values()) {
            counts.put(level, 0L);
        }
        for (Object[] row : rows) {
            PriorityLevel level = row[0] != null ? (PriorityLevel) row[0] : PriorityLevel.STANDARD;
            counts.merge(level, (Long) row[1], Long::sum);
        }
        return counts;
    }

    private EntityGraph<Ticket> eventGraph() {
        var graph = em.createEntityGraph(Ticket.class);
        var resGraph = graph.addSubgraph("reservation", Reservation.class);
        resGraph.addAttributeNodes("user", "agent");
        resGraph.addSubgraph("event", Event.class).addAttributeNodes("category");
        return graph;
    }

    @Transactional
    public Ticket save(Ticket ticket) {
        em.persist(ticket);
        return ticket;
    }

    @Transactional
    public Ticket update(Ticket ticket) {
        return em.merge(ticket);
    }
}
