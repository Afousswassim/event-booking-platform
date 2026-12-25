package com.eventbooking.repository;

import com.eventbooking.model.Event;
import com.eventbooking.model.EventStatus;
import com.eventbooking.model.PriorityLevel;
import com.eventbooking.model.Reservation;
import com.eventbooking.model.ReservationSource;
import com.eventbooking.model.ReservationStatus;
import com.eventbooking.model.TicketStatus;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityGraph;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.Transactional;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.HashMap;

/**
 * Repository JPA pour la gestion des réservations.
 */
@ApplicationScoped
public class ReservationRepository {

    @PersistenceContext(unitName = "eventBookingPU")
    private EntityManager em;

    public Reservation findById(Long id) {
        if (id == null) return null;
        return em.find(Reservation.class, id);
    }

    public Reservation findByIdWithLock(Long id) {
        if (id == null) return null;
        return em.find(Reservation.class, id, LockModeType.PESSIMISTIC_WRITE);
    }

    public List<Reservation> findConfirmedByEventWithLock(Long eventId) {
        if (eventId == null) return List.of();
        return em.createQuery(
                "SELECT r FROM Reservation r WHERE r.event.id = :eventId AND r.statut = :status ORDER BY r.id ASC",
                Reservation.class)
                .setParameter("eventId", eventId)
                .setParameter("status", ReservationStatus.CONFIRMEE)
                .setLockMode(LockModeType.PESSIMISTIC_WRITE)
                .getResultList();
    }

    public List<Reservation> findByUser(Long userId) {
        var graph = em.createEntityGraph(Reservation.class);
        graph.addAttributeNodes("invitation");
        graph.addSubgraph("event", Event.class).addAttributeNodes("category");
        return em.createQuery(
                "SELECT r FROM Reservation r WHERE r.user.id = :userId ORDER BY r.dateReservation DESC",
                Reservation.class)
                 .setParameter("userId", userId)
                 .setHint("jakarta.persistence.loadgraph", graph)
                 .getResultList();
    }

    public Reservation findByIdForUser(long id, long userId, LockModeType lock) {
        var query = em.createQuery("SELECT r FROM Reservation r WHERE r.id = :id AND r.user.id = :userId",
                Reservation.class).setParameter("id", id).setParameter("userId", userId);
        if (lock == LockModeType.NONE) {
            var graph = em.createEntityGraph(Reservation.class);
            graph.addAttributeNodes("invitation");
            graph.addSubgraph("event", Event.class).addAttributeNodes("category");
            query.setHint("jakarta.persistence.loadgraph", graph);
        } else {
            query.setLockMode(lock);
        }
        return query.getSingleResultOrNull();
    }

    public List<Reservation> findByEvent(Long eventId) {
        return em.createQuery(
                "SELECT r FROM Reservation r JOIN FETCH r.user WHERE r.event.id = :eventId ORDER BY r.dateReservation DESC",
                Reservation.class)
                 .setParameter("eventId", eventId)
                 .getResultList();
    }

    /**
     * Calcule le nombre total de places occupées pour un événement donné :
     * toutes les places des réservations confirmées, plus les billets déjà utilisés (UTILISE)
     * d'éventuelles réservations annulées afin de ne jamais libérer une place déjà consommée à l'entrée.
     */
    public int countReservedPlaces(Long eventId) {
        Long confirmed = em.createQuery(
                "SELECT COALESCE(SUM(r.quantite), 0L) FROM Reservation r " +
                "WHERE r.event.id = :eventId AND r.statut = :statut",
                Long.class)
                .setParameter("eventId", eventId)
                .setParameter("statut", ReservationStatus.CONFIRMEE)
                .getSingleResult();
        Long usedOnCancelled = em.createQuery(
                "SELECT COUNT(t) FROM Ticket t " +
                "WHERE t.reservation.event.id = :eventId " +
                "AND t.reservation.statut = :cancelled AND t.statut = :used",
                Long.class)
                .setParameter("eventId", eventId)
                .setParameter("cancelled", ReservationStatus.ANNULEE)
                .setParameter("used", TicketStatus.UTILISE)
                .getSingleResult();
        long total = (confirmed != null ? confirmed : 0L) + (usedOnCancelled != null ? usedOnCancelled : 0L);
        return (int) Math.min(Integer.MAX_VALUE, total);
    }

    public Map<Long, Long> countReservedPlacesForPublishedEvents() {
        var rows = em.createQuery(
                "SELECT r.event.id, SUM(r.quantite) FROM Reservation r " +
                "WHERE r.statut = :status AND r.event.statut = :eventStatus GROUP BY r.event.id",
                Object[].class)
                .setParameter("status", ReservationStatus.CONFIRMEE)
                .setParameter("eventStatus", EventStatus.PUBLIE)
                .getResultList();
        Map<Long, Long> counts = new HashMap<>();
        for (Object[] row : rows) counts.put((Long) row[0], (Long) row[1]);
        var usedCancelledRows = em.createQuery(
                "SELECT t.reservation.event.id, COUNT(t) FROM Ticket t " +
                "WHERE t.reservation.statut = :cancelled AND t.statut = :used " +
                "AND t.reservation.event.statut = :eventStatus GROUP BY t.reservation.event.id",
                Object[].class)
                .setParameter("cancelled", ReservationStatus.ANNULEE)
                .setParameter("used", TicketStatus.UTILISE)
                .setParameter("eventStatus", EventStatus.PUBLIE)
                .getResultList();
        for (Object[] row : usedCancelledRows) {
            counts.merge((Long) row[0], (Long) row[1], Long::sum);
        }
        return counts;
    }

    public Map<Long, Long> countReservedPlacesByEvent() {
        var rows = em.createQuery(
                "SELECT r.event.id, SUM(r.quantite) FROM Reservation r " +
                "WHERE r.statut = :status GROUP BY r.event.id",
                Object[].class)
                .setParameter("status", ReservationStatus.CONFIRMEE)
                .getResultList();
        Map<Long, Long> counts = new HashMap<>();
        for (Object[] row : rows) counts.put((Long) row[0], (Long) row[1]);
        var usedCancelledRows = em.createQuery(
                "SELECT t.reservation.event.id, COUNT(t) FROM Ticket t " +
                "WHERE t.reservation.statut = :cancelled AND t.statut = :used " +
                "GROUP BY t.reservation.event.id",
                Object[].class)
                .setParameter("cancelled", ReservationStatus.ANNULEE)
                .setParameter("used", TicketStatus.UTILISE)
                .getResultList();
        for (Object[] row : usedCancelledRows) {
            counts.merge((Long) row[0], (Long) row[1], Long::sum);
        }
        return counts;
    }

    public Map<Long, Long> countConfirmedReservationsByEvent() {
        var rows = em.createQuery(
                "SELECT r.event.id, COUNT(r) FROM Reservation r " +
                "WHERE r.statut = :status GROUP BY r.event.id",
                Object[].class)
                .setParameter("status", ReservationStatus.CONFIRMEE)
                .getResultList();
        Map<Long, Long> counts = new HashMap<>();
        for (Object[] row : rows) counts.put((Long) row[0], (Long) row[1]);
        return counts;
    }

    public Map<Long, BigDecimal> confirmedAmountsByEvent() {
        List<Object[]> rows = em.createQuery("""
                SELECT r.event.id, SUM(COALESCE(r.totalAmount, COALESCE(r.unitPrice, r.event.prix) * r.quantite))
                FROM Reservation r WHERE r.statut = :status GROUP BY r.event.id
                """, Object[].class)
                .setParameter("status", ReservationStatus.CONFIRMEE)
                .getResultList();
        Map<Long, BigDecimal> amounts = new HashMap<>();
        for (Object[] row : rows) amounts.put((Long) row[0], (BigDecimal) row[1]);
        return amounts;
    }

    public Map<YearMonth, Long> countCreatedByMonth(YearMonth first, YearMonth afterLast) {
        List<Object[]> rows = em.createQuery("""
                SELECT YEAR(r.dateReservation), MONTH(r.dateReservation), COUNT(r)
                FROM Reservation r
                WHERE r.dateReservation >= :start AND r.dateReservation < :end
                GROUP BY YEAR(r.dateReservation), MONTH(r.dateReservation)
                """, Object[].class)
                .setParameter("start", first.atDay(1).atStartOfDay())
                .setParameter("end", afterLast.atDay(1).atStartOfDay())
                .getResultList();
        Map<YearMonth, Long> counts = new HashMap<>();
        for (Object[] row : rows) counts.put(YearMonth.of((Integer) row[0], (Integer) row[1]), (Long) row[2]);
        return counts;
    }

    public Map<Long, Long> countCancelledReservationsByEvent() {
        var rows = em.createQuery(
                "SELECT r.event.id, COUNT(r) FROM Reservation r " +
                "WHERE r.statut = :status GROUP BY r.event.id",
                Object[].class)
                .setParameter("status", ReservationStatus.ANNULEE)
                .getResultList();
        Map<Long, Long> counts = new HashMap<>();
        for (Object[] row : rows) counts.put((Long) row[0], (Long) row[1]);
        return counts;
    }

    public Map<Long, Long> sumReleasedPlacesByEvent() {
        var rows = em.createQuery(
                "SELECT r.event.id, SUM(r.quantite) FROM Reservation r " +
                "WHERE r.statut = :cancelled GROUP BY r.event.id",
                Object[].class)
                .setParameter("cancelled", ReservationStatus.ANNULEE)
                .getResultList();
        Map<Long, Long> counts = new HashMap<>();
        for (Object[] row : rows) counts.put((Long) row[0], (Long) row[1]);
        var usedCancelledRows = em.createQuery(
                "SELECT t.reservation.event.id, COUNT(t) FROM Ticket t " +
                "WHERE t.reservation.statut = :cancelled AND t.statut = :used GROUP BY t.reservation.event.id",
                Object[].class)
                .setParameter("cancelled", ReservationStatus.ANNULEE)
                .setParameter("used", TicketStatus.UTILISE)
                .getResultList();
        for (Object[] row : usedCancelledRows) {
            counts.merge((Long) row[0], -((Long) row[1]), Long::sum);
        }
        counts.replaceAll((k, v) -> Math.max(0L, v));
        return counts;
    }

    public long sumTotalReleasedPlaces() {
        Long cancelledQty = em.createQuery(
                "SELECT COALESCE(SUM(r.quantite), 0L) FROM Reservation r WHERE r.statut = :cancelled",
                Long.class)
                .setParameter("cancelled", ReservationStatus.ANNULEE)
                .getSingleResult();
        Long usedOnCancelled = em.createQuery(
                "SELECT COUNT(t) FROM Ticket t WHERE t.reservation.statut = :cancelled AND t.statut = :used",
                Long.class)
                .setParameter("cancelled", ReservationStatus.ANNULEE)
                .setParameter("used", TicketStatus.UTILISE)
                .getSingleResult();
        long released = (cancelledQty != null ? cancelledQty : 0L) - (usedOnCancelled != null ? usedOnCancelled : 0L);
        return Math.max(0L, released);
    }

    public long countAllReservationsForEvent(Long eventId) {
        if (eventId == null) return 0L;
        Long count = em.createQuery(
                "SELECT COUNT(r) FROM Reservation r WHERE r.event.id = :eventId",
                Long.class)
                .setParameter("eventId", eventId)
                .getSingleResult();
        return count != null ? count : 0L;
    }

    public long countByStatus(ReservationStatus status) {
        Long count = em.createQuery(
                "SELECT COUNT(r) FROM Reservation r WHERE r.statut = :status",
                Long.class)
                .setParameter("status", status)
                .getSingleResult();
        return count != null ? count : 0L;
    }

    public List<Reservation> findAllWithDetails() {
        return em.createQuery(
                "SELECT r FROM Reservation r ORDER BY r.dateReservation DESC, r.id DESC",
                Reservation.class)
                .setHint("jakarta.persistence.loadgraph", detailGraph())
                .getResultList();
    }

    public List<Reservation> findRecentWithDetails(int limit) {
        return em.createQuery(
                "SELECT r FROM Reservation r ORDER BY r.dateReservation DESC, r.id DESC",
                Reservation.class)
                .setHint("jakarta.persistence.loadgraph", detailGraph())
                .setMaxResults(limit)
                .getResultList();
    }

    public Reservation findByIdWithDetails(Long id) {
        if (id == null) return null;
        return em.createQuery(
                "SELECT r FROM Reservation r WHERE r.id = :id",
                Reservation.class)
                .setParameter("id", id)
                .setHint("jakarta.persistence.loadgraph", detailGraph())
                .getSingleResultOrNull();
    }

    public List<Reservation> findByEventWithDetails(Long eventId) {
        if (eventId == null) return List.of();
        return em.createQuery(
                "SELECT r FROM Reservation r WHERE r.event.id = :eventId ORDER BY r.dateReservation DESC, r.id DESC",
                Reservation.class)
                .setParameter("eventId", eventId)
                .setHint("jakarta.persistence.loadgraph", detailGraph())
                .getResultList();
    }

    private EntityGraph<Reservation> detailGraph() {
        var graph = em.createEntityGraph(Reservation.class);
        graph.addAttributeNodes("user", "agent", "invitation", "cancelledBy");
        graph.addSubgraph("event", Event.class).addAttributeNodes("category");
        return graph;
    }

    public boolean existsByInvitationAndUser(Long invitationId, Long userId) {
        if (invitationId == null || userId == null) return false;
        Long count = em.createQuery(
                "SELECT COUNT(r) FROM Reservation r WHERE r.invitation.id = :invitationId AND r.user.id = :userId",
                Long.class)
                .setParameter("invitationId", invitationId)
                .setParameter("userId", userId)
                .getSingleResult();
        return count != null && count > 0L;
    }

    public List<Reservation> findByInvitationWithDetails(Long invitationId) {
        if (invitationId == null) return List.of();
        return em.createQuery(
                "SELECT r FROM Reservation r WHERE r.invitation.id = :invitationId ORDER BY r.dateReservation DESC, r.id DESC",
                Reservation.class)
                .setParameter("invitationId", invitationId)
                .setHint("jakarta.persistence.loadgraph", detailGraph())
                .getResultList();
    }

    public List<Reservation> findByAgentWithDetails(long agentId) {
        return em.createQuery(
                "SELECT r FROM Reservation r WHERE r.agent.id = :agentId AND r.source = :source " +
                "ORDER BY r.dateReservation DESC, r.id DESC",
                Reservation.class)
                .setParameter("agentId", agentId)
                .setParameter("source", ReservationSource.GUICHET)
                .setHint("jakarta.persistence.loadgraph", detailGraph())
                .getResultList();
    }

    public Reservation findByIdForAgent(long reservationId, long agentId) {
        return em.createQuery(
                "SELECT r FROM Reservation r WHERE r.id = :id AND r.agent.id = :agentId AND r.source = :source",
                Reservation.class)
                .setParameter("id", reservationId)
                .setParameter("agentId", agentId)
                .setParameter("source", ReservationSource.GUICHET)
                .setHint("jakarta.persistence.loadgraph", detailGraph())
                .getSingleResultOrNull();
    }

    public long countBySource(ReservationSource source) {
        Long count = em.createQuery(
                "SELECT COUNT(r) FROM Reservation r WHERE r.source = :source",
                Long.class)
                .setParameter("source", source)
                .getSingleResult();
        return count != null ? count : 0L;
    }

    public Map<Long, Map<ReservationSource, Long>> countReservedPlacesByEventAndSource() {
        var rows = em.createQuery(
                "SELECT r.event.id, r.source, SUM(r.quantite) FROM Reservation r " +
                "WHERE r.statut = :status GROUP BY r.event.id, r.source",
                Object[].class)
                .setParameter("status", ReservationStatus.CONFIRMEE)
                .getResultList();
        Map<Long, Map<ReservationSource, Long>> byEvent = new HashMap<>();
        for (Object[] row : rows) {
            Long eventId = (Long) row[0];
            ReservationSource source = (ReservationSource) row[1];
            Long count = (Long) row[2];
            byEvent.computeIfAbsent(eventId, ignored -> new EnumMap<>(ReservationSource.class)).put(source, count);
        }
        return byEvent;
    }

    public long countDistributionsByAgent(long agentId) {
        Long count = em.createQuery(
                "SELECT COUNT(r) FROM Reservation r WHERE r.agent.id = :agentId AND r.source = :source",
                Long.class)
                .setParameter("agentId", agentId)
                .setParameter("source", ReservationSource.GUICHET)
                .getSingleResult();
        return count != null ? count : 0L;
    }

    public long countDistributedPlacesByAgent(long agentId) {
        Long sum = em.createQuery(
                "SELECT COALESCE(SUM(r.quantite), 0L) FROM Reservation r " +
                "WHERE r.agent.id = :agentId AND r.source = :source AND r.statut = :status",
                Long.class)
                .setParameter("agentId", agentId)
                .setParameter("source", ReservationSource.GUICHET)
                .setParameter("status", ReservationStatus.CONFIRMEE)
                .getSingleResult();
        return sum != null ? sum : 0L;
    }

    public QuotaUsageSummary sumQuotaAllocations(Long eventId) {
        if (eventId == null) return new QuotaUsageSummary(0, 0, 0);
        Object[] row = em.createQuery(
                "SELECT COALESCE(SUM(r.allocatedVipPlaces), 0L), " +
                "COALESCE(SUM(r.allocatedPriorityPlaces), 0L), " +
                "COALESCE(SUM(r.allocatedPublicPlaces), 0L) " +
                "FROM Reservation r WHERE r.event.id = :eventId AND r.statut = :status",
                Object[].class)
                .setParameter("eventId", eventId)
                .setParameter("status", ReservationStatus.CONFIRMEE)
                .getSingleResult();
        int vip = row[0] != null ? ((Number) row[0]).intValue() : 0;
        int pri = row[1] != null ? ((Number) row[1]).intValue() : 0;
        int pub = row[2] != null ? ((Number) row[2]).intValue() : 0;

        // 1) Billets déjà utilisés avec traçabilité exacte du compartiment (consumed_bucket)
        List<Object[]> exactUsedRows = em.createQuery(
                "SELECT t.consumedBucket, COUNT(t) FROM Ticket t " +
                "WHERE t.reservation.event.id = :eventId AND t.reservation.statut = :cancelled " +
                "AND t.statut = :used AND t.consumedBucket IS NOT NULL " +
                "GROUP BY t.consumedBucket",
                Object[].class)
                .setParameter("eventId", eventId)
                .setParameter("cancelled", ReservationStatus.ANNULEE)
                .setParameter("used", TicketStatus.UTILISE)
                .getResultList();
        for (Object[] exact : exactUsedRows) {
            PriorityLevel bucket = (PriorityLevel) exact[0];
            int cnt = ((Number) exact[1]).intValue();
            if (bucket == PriorityLevel.VIP) vip += cnt;
            else if (bucket == PriorityLevel.PRIORITY) pri += cnt;
            else pub += cnt;
        }

        // 2) Rétro-compatibilité pour d'éventuels anciens billets sans consumed_bucket
        List<Object[]> retainedRows = em.createQuery(
                "SELECT r.allocatedVipPlaces, r.allocatedPriorityPlaces, r.allocatedPublicPlaces, COUNT(t) " +
                "FROM Ticket t JOIN t.reservation r " +
                "WHERE r.event.id = :eventId AND r.statut = :cancelled AND t.statut = :used AND t.consumedBucket IS NULL " +
                "GROUP BY r.id, r.allocatedVipPlaces, r.allocatedPriorityPlaces, r.allocatedPublicPlaces",
                Object[].class)
                .setParameter("eventId", eventId)
                .setParameter("cancelled", ReservationStatus.ANNULEE)
                .setParameter("used", TicketStatus.UTILISE)
                .getResultList();
        for (Object[] ret : retainedRows) {
            int rVip = ((Number) ret[0]).intValue();
            int rPri = ((Number) ret[1]).intValue();
            int rPub = ((Number) ret[2]).intValue();
            int used = ((Number) ret[3]).intValue();
            int addVip = Math.min(used, rVip);
            used -= addVip;
            int addPri = Math.min(used, rPri);
            used -= addPri;
            int addPub = Math.min(used, rPub);
            vip += addVip;
            pri += addPri;
            pub += addPub;
        }
        return new QuotaUsageSummary(vip, pri, pub);
    }

    public Map<Long, QuotaUsageSummary> countQuotaAllocationsByEvent() {
        List<Object[]> rows = em.createQuery(
                "SELECT r.event.id, COALESCE(SUM(r.allocatedVipPlaces), 0L), " +
                "COALESCE(SUM(r.allocatedPriorityPlaces), 0L), " +
                "COALESCE(SUM(r.allocatedPublicPlaces), 0L) " +
                "FROM Reservation r WHERE r.statut = :status GROUP BY r.event.id",
                Object[].class)
                .setParameter("status", ReservationStatus.CONFIRMEE)
                .getResultList();
        Map<Long, int[]> acc = new HashMap<>();
        for (Object[] row : rows) {
            Long eventId = (Long) row[0];
            acc.put(eventId, new int[]{
                    ((Number) row[1]).intValue(),
                    ((Number) row[2]).intValue(),
                    ((Number) row[3]).intValue()
            });
        }
        List<Object[]> exactUsedRows = em.createQuery(
                "SELECT r.event.id, t.consumedBucket, COUNT(t) FROM Ticket t JOIN t.reservation r " +
                "WHERE r.statut = :cancelled AND t.statut = :used AND t.consumedBucket IS NOT NULL " +
                "GROUP BY r.event.id, t.consumedBucket",
                Object[].class)
                .setParameter("cancelled", ReservationStatus.ANNULEE)
                .setParameter("used", TicketStatus.UTILISE)
                .getResultList();
        for (Object[] row : exactUsedRows) {
            Long eventId = (Long) row[0];
            PriorityLevel b = (PriorityLevel) row[1];
            int cnt = ((Number) row[2]).intValue();
            int[] bucket = acc.computeIfAbsent(eventId, ignored -> new int[3]);
            if (b == PriorityLevel.VIP) bucket[0] += cnt;
            else if (b == PriorityLevel.PRIORITY) bucket[1] += cnt;
            else bucket[2] += cnt;
        }
        List<Object[]> retainedRows = em.createQuery(
                "SELECT r.event.id, r.allocatedVipPlaces, r.allocatedPriorityPlaces, r.allocatedPublicPlaces, COUNT(t) " +
                "FROM Ticket t JOIN t.reservation r " +
                "WHERE r.statut = :cancelled AND t.statut = :used AND t.consumedBucket IS NULL " +
                "GROUP BY r.event.id, r.id, r.allocatedVipPlaces, r.allocatedPriorityPlaces, r.allocatedPublicPlaces",
                Object[].class)
                .setParameter("cancelled", ReservationStatus.ANNULEE)
                .setParameter("used", TicketStatus.UTILISE)
                .getResultList();
        for (Object[] ret : retainedRows) {
            Long eventId = (Long) ret[0];
            int rVip = ((Number) ret[1]).intValue();
            int rPri = ((Number) ret[2]).intValue();
            int rPub = ((Number) ret[3]).intValue();
            int used = ((Number) ret[4]).intValue();
            int addVip = Math.min(used, rVip);
            used -= addVip;
            int addPri = Math.min(used, rPri);
            used -= addPri;
            int addPub = Math.min(used, rPub);
            int[] bucket = acc.computeIfAbsent(eventId, ignored -> new int[3]);
            bucket[0] += addVip;
            bucket[1] += addPri;
            bucket[2] += addPub;
        }
        Map<Long, QuotaUsageSummary> result = new HashMap<>();
        acc.forEach((id, vals) -> result.put(id, new QuotaUsageSummary(vals[0], vals[1], vals[2])));
        return result;
    }

    public Map<PriorityLevel, Long> countByPriorityLevel() {
        var rows = em.createQuery(
                "SELECT r.priorityLevel, COUNT(r) FROM Reservation r GROUP BY r.priorityLevel",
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

    public record QuotaUsageSummary(int vipUsed, int priorityUsed, int publicUsed) {
        public int totalUsed() {
            return vipUsed + priorityUsed + publicUsed;
        }
    }

    public long countDistributedPlacesByAgentSince(long agentId, LocalDateTime since) {
        Long sum = em.createQuery(
                "SELECT COALESCE(SUM(r.quantite), 0L) FROM Reservation r " +
                "WHERE r.agent.id = :agentId AND r.source = :source AND r.statut = :status AND r.dateReservation >= :since",
                Long.class)
                .setParameter("agentId", agentId)
                .setParameter("source", ReservationSource.GUICHET)
                .setParameter("status", ReservationStatus.CONFIRMEE)
                .setParameter("since", since)
                .getSingleResult();
        return sum != null ? sum : 0L;
    }

    public Long[] findEventAndUserIds(Long reservationId) {
        if (reservationId == null) return null;
        Object[] row = em.createQuery(
                "SELECT r.event.id, u.id FROM Reservation r LEFT JOIN r.user u WHERE r.id = :id",
                Object[].class)
                .setParameter("id", reservationId)
                .getSingleResultOrNull();
        if (row == null || row[0] == null) return null;
        return new Long[]{(Long) row[0], (Long) row[1]};
    }

    @Transactional
    public Reservation save(Reservation reservation) {
        em.persist(reservation);
        return reservation;
    }

    @Transactional
    public Reservation update(Reservation reservation) {
        return em.merge(reservation);
    }
}
