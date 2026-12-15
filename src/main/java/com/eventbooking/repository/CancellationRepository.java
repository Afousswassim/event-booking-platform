package com.eventbooking.repository;

import com.eventbooking.model.CancellationProcessingMode;
import com.eventbooking.model.CancellationRequest;
import com.eventbooking.model.CancellationStatus;
import com.eventbooking.model.Event;
import com.eventbooking.model.RefundStatus;
import com.eventbooking.model.Reservation;
import com.eventbooking.model.ReservationSource;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityGraph;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.Transactional;

import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Repository JPA pour les demandes et décisions d'annulation et le suivi administratif des remboursements.
 */
@ApplicationScoped
public class CancellationRepository {

    @PersistenceContext(unitName = "eventBookingPU")
    private EntityManager em;

    public CancellationRequest findById(Long id) {
        if (id == null) return null;
        return em.find(CancellationRequest.class, id);
    }

    public CancellationRequest findByIdWithLock(Long id) {
        if (id == null) return null;
        return em.find(CancellationRequest.class, id, LockModeType.PESSIMISTIC_WRITE);
    }

    public CancellationRequest findByIdWithDetails(Long id) {
        if (id == null) return null;
        return em.createQuery(
                "SELECT c FROM CancellationRequest c WHERE c.id = :id",
                CancellationRequest.class)
                .setParameter("id", id)
                .setHint("jakarta.persistence.loadgraph", detailGraph())
                .getSingleResultOrNull();
    }

    public CancellationRequest findActivePendingByReservation(Long reservationId) {
        if (reservationId == null) return null;
        return em.createQuery(
                "SELECT c FROM CancellationRequest c WHERE c.reservation.id = :resId AND c.status = :status",
                CancellationRequest.class)
                .setParameter("resId", reservationId)
                .setParameter("status", CancellationStatus.PENDING)
                .setHint("jakarta.persistence.loadgraph", detailGraph())
                .getSingleResultOrNull();
    }

    public CancellationRequest findActivePendingByReservationWithLock(Long reservationId) {
        if (reservationId == null) return null;
        return em.createQuery(
                "SELECT c FROM CancellationRequest c WHERE c.reservation.id = :resId AND c.status = :status",
                CancellationRequest.class)
                .setParameter("resId", reservationId)
                .setParameter("status", CancellationStatus.PENDING)
                .setLockMode(LockModeType.PESSIMISTIC_WRITE)
                .getSingleResultOrNull();
    }

    public List<CancellationRequest> findPendingByEventWithLock(Long eventId) {
        if (eventId == null) return List.of();
        return em.createQuery(
                "SELECT c FROM CancellationRequest c WHERE c.event.id = :eventId AND c.status = :status ORDER BY c.id ASC",
                CancellationRequest.class)
                .setParameter("eventId", eventId)
                .setParameter("status", CancellationStatus.PENDING)
                .setLockMode(LockModeType.PESSIMISTIC_WRITE)
                .getResultList();
    }

    public List<CancellationRequest> findByReservation(Long reservationId) {
        if (reservationId == null) return List.of();
        return em.createQuery(
                "SELECT c FROM CancellationRequest c WHERE c.reservation.id = :resId ORDER BY c.createdAt DESC, c.id DESC",
                CancellationRequest.class)
                .setParameter("resId", reservationId)
                .setHint("jakarta.persistence.loadgraph", detailGraph())
                .getResultList();
    }

    public Map<Long, CancellationRequest> findLatestByReservationIds(List<Long> reservationIds) {
        Map<Long, CancellationRequest> latest = new HashMap<>();
        if (reservationIds == null || reservationIds.isEmpty()) {
            return latest;
        }
        List<CancellationRequest> rows = em.createQuery(
                "SELECT c FROM CancellationRequest c WHERE c.reservation.id IN :ids ORDER BY c.createdAt DESC, c.id DESC",
                CancellationRequest.class)
                .setParameter("ids", reservationIds)
                .setHint("jakarta.persistence.loadgraph", detailGraph())
                .getResultList();
        for (CancellationRequest cr : rows) {
            if (cr.getReservation() != null && cr.getReservation().getId() != null) {
                latest.putIfAbsent(cr.getReservation().getId(), cr);
            }
        }
        return latest;
    }

    public List<CancellationRequest> findAllWithDetails() {
        return em.createQuery(
                "SELECT c FROM CancellationRequest c ORDER BY c.createdAt DESC, c.id DESC",
                CancellationRequest.class)
                .setHint("jakarta.persistence.loadgraph", detailGraph())
                .getResultList();
    }

    public List<CancellationRequest> findPendingRecent(int limit) {
        return em.createQuery(
                "SELECT c FROM CancellationRequest c WHERE c.status = :status ORDER BY c.createdAt ASC, c.id ASC",
                CancellationRequest.class)
                .setParameter("status", CancellationStatus.PENDING)
                .setHint("jakarta.persistence.loadgraph", detailGraph())
                .setMaxResults(limit)
                .getResultList();
    }

    public Map<CancellationStatus, Long> countByStatus() {
        var rows = em.createQuery(
                "SELECT c.status, COUNT(c) FROM CancellationRequest c GROUP BY c.status",
                Object[].class)
                .getResultList();
        Map<CancellationStatus, Long> counts = new EnumMap<>(CancellationStatus.class);
        for (CancellationStatus s : CancellationStatus.values()) {
            counts.put(s, 0L);
        }
        for (Object[] row : rows) {
            counts.put((CancellationStatus) row[0], (Long) row[1]);
        }
        return counts;
    }

    public Map<RefundStatus, Long> countByRefundStatus() {
        var rows = em.createQuery(
                "SELECT c.refundStatus, COUNT(c) FROM CancellationRequest c WHERE c.status = :approved GROUP BY c.refundStatus",
                Object[].class)
                .setParameter("approved", CancellationStatus.APPROVED)
                .getResultList();
        Map<RefundStatus, Long> counts = new EnumMap<>(RefundStatus.class);
        for (RefundStatus rs : RefundStatus.values()) {
            counts.put(rs, 0L);
        }
        for (Object[] row : rows) {
            counts.put((RefundStatus) row[0], (Long) row[1]);
        }
        return counts;
    }

    public Map<ReservationSource, Long> countApprovedBySource() {
        var rows = em.createQuery(
                "SELECT c.reservation.source, COUNT(c) FROM CancellationRequest c WHERE c.status = :approved GROUP BY c.reservation.source",
                Object[].class)
                .setParameter("approved", CancellationStatus.APPROVED)
                .getResultList();
        Map<ReservationSource, Long> counts = new EnumMap<>(ReservationSource.class);
        for (ReservationSource src : ReservationSource.values()) {
            counts.put(src, 0L);
        }
        for (Object[] row : rows) {
            if (row[0] != null) {
                counts.put((ReservationSource) row[0], (Long) row[1]);
            }
        }
        return counts;
    }

    public Map<CancellationProcessingMode, Long> countApprovedByMode() {
        var rows = em.createQuery(
                "SELECT c.mode, COUNT(c) FROM CancellationRequest c WHERE c.status = :approved GROUP BY c.mode",
                Object[].class)
                .setParameter("approved", CancellationStatus.APPROVED)
                .getResultList();
        Map<CancellationProcessingMode, Long> counts = new EnumMap<>(CancellationProcessingMode.class);
        for (CancellationProcessingMode m : CancellationProcessingMode.values()) {
            counts.put(m, 0L);
        }
        for (Object[] row : rows) {
            counts.put((CancellationProcessingMode) row[0], (Long) row[1]);
        }
        return counts;
    }

    public BigDecimal sumApprovedRefundableAmount() {
        BigDecimal total = em.createQuery(
                "SELECT COALESCE(SUM(c.refundableAmount), 0) FROM CancellationRequest c WHERE c.status = :approved",
                BigDecimal.class)
                .setParameter("approved", CancellationStatus.APPROVED)
                .getSingleResult();
        return total != null ? total : BigDecimal.ZERO;
    }

    public BigDecimal sumPendingRefundableAmount() {
        BigDecimal total = em.createQuery(
                "SELECT COALESCE(SUM(c.refundableAmount), 0) FROM CancellationRequest c " +
                "WHERE c.status = :approved AND c.refundStatus = :pendingRefund",
                BigDecimal.class)
                .setParameter("approved", CancellationStatus.APPROVED)
                .setParameter("pendingRefund", RefundStatus.PENDING)
                .getSingleResult();
        return total != null ? total : BigDecimal.ZERO;
    }

    private EntityGraph<CancellationRequest> detailGraph() {
        var graph = em.createEntityGraph(CancellationRequest.class);
        graph.addAttributeNodes("beneficiaryUser", "requestedByUser", "processedByUser", "refundUpdatedByUser");
        var resGraph = graph.addSubgraph("reservation", Reservation.class);
        resGraph.addAttributeNodes("user", "agent", "invitation", "cancelledBy");
        graph.addSubgraph("event", Event.class).addAttributeNodes("category");
        return graph;
    }

    public Long[] findEventAndReservationIds(Long requestId) {
        if (requestId == null) return null;
        Object[] row = em.createQuery(
                "SELECT c.event.id, c.reservation.id FROM CancellationRequest c WHERE c.id = :id",
                Object[].class)
                .setParameter("id", requestId)
                .getSingleResultOrNull();
        if (row == null || row[0] == null || row[1] == null) return null;
        return new Long[]{(Long) row[0], (Long) row[1]};
    }

    @Transactional
    public CancellationRequest save(CancellationRequest request) {
        em.persist(request);
        return request;
    }

    @Transactional
    public CancellationRequest update(CancellationRequest request) {
        return em.merge(request);
    }
}
