package com.eventbooking.repository;

import com.eventbooking.model.Event;
import com.eventbooking.model.PriorityAssignment;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityGraph;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.Transactional;

import java.util.List;

/**
 * Repository JPA pour la gestion persistante des attributions de priorité client.
 */
@ApplicationScoped
public class PriorityAssignmentRepository {

    @PersistenceContext(unitName = "eventBookingPU")
    private EntityManager em;

    public PriorityAssignment findById(Long id) {
        if (id == null) return null;
        return em.find(PriorityAssignment.class, id);
    }

    public PriorityAssignment findByIdWithLock(Long id) {
        if (id == null) return null;
        PriorityAssignment entity = em.find(PriorityAssignment.class, id, LockModeType.PESSIMISTIC_WRITE);
        if (entity != null) {
            em.refresh(entity, LockModeType.PESSIMISTIC_WRITE);
        }
        return entity;
    }

    public PriorityAssignment findByIdWithDetails(Long id) {
        if (id == null) return null;
        return em.createQuery(
                "SELECT p FROM PriorityAssignment p WHERE p.id = :id",
                PriorityAssignment.class)
                .setParameter("id", id)
                .setHint("jakarta.persistence.loadgraph", detailGraph())
                .getSingleResultOrNull();
    }

    public PriorityAssignment findGlobalForClient(Long userId) {
        if (userId == null) return null;
        List<PriorityAssignment> rows = em.createQuery(
                "SELECT p FROM PriorityAssignment p WHERE p.client.id = :userId AND p.event IS NULL " +
                "ORDER BY p.assignedAt DESC, p.id DESC",
                PriorityAssignment.class)
                .setParameter("userId", userId)
                .setMaxResults(1)
                .getResultList();
        return rows.isEmpty() ? null : rows.get(0);
    }

    public PriorityAssignment findEventSpecificForClient(Long userId, Long eventId) {
        if (userId == null || eventId == null) return null;
        List<PriorityAssignment> rows = em.createQuery(
                "SELECT p FROM PriorityAssignment p WHERE p.client.id = :userId AND p.event.id = :eventId " +
                "ORDER BY p.assignedAt DESC, p.id DESC",
                PriorityAssignment.class)
                .setParameter("userId", userId)
                .setParameter("eventId", eventId)
                .setMaxResults(1)
                .getResultList();
        return rows.isEmpty() ? null : rows.get(0);
    }

    public List<PriorityAssignment> findByClientWithDetails(Long userId) {
        if (userId == null) return List.of();
        return em.createQuery(
                "SELECT p FROM PriorityAssignment p WHERE p.client.id = :userId " +
                "ORDER BY p.assignedAt DESC, p.id DESC",
                PriorityAssignment.class)
                .setParameter("userId", userId)
                .setHint("jakarta.persistence.loadgraph", detailGraph())
                .getResultList();
    }

    public List<PriorityAssignment> findForClientsBatch(List<Long> userIds, Long eventId) {
        if (userIds == null || userIds.isEmpty()) return List.of();
        if (eventId == null) {
            return em.createQuery(
                    "SELECT p FROM PriorityAssignment p WHERE p.client.id IN :userIds AND p.event IS NULL " +
                    "ORDER BY p.assignedAt DESC, p.id DESC",
                    PriorityAssignment.class)
                    .setParameter("userIds", userIds)
                    .setHint("jakarta.persistence.loadgraph", detailGraph())
                    .getResultList();
        }
        return em.createQuery(
                "SELECT p FROM PriorityAssignment p WHERE p.client.id IN :userIds " +
                "AND (p.event IS NULL OR p.event.id = :eventId) " +
                "ORDER BY p.assignedAt DESC, p.id DESC",
                PriorityAssignment.class)
                .setParameter("userIds", userIds)
                .setParameter("eventId", eventId)
                .setHint("jakarta.persistence.loadgraph", detailGraph())
                .getResultList();
    }

    public List<PriorityAssignment> findAllWithDetails() {
        return em.createQuery(
                "SELECT p FROM PriorityAssignment p ORDER BY p.assignedAt DESC, p.id DESC",
                PriorityAssignment.class)
                .setHint("jakarta.persistence.loadgraph", detailGraph())
                .getResultList();
    }

    @Transactional
    public PriorityAssignment save(PriorityAssignment assignment) {
        em.persist(assignment);
        return assignment;
    }

    @Transactional
    public PriorityAssignment update(PriorityAssignment assignment) {
        return em.merge(assignment);
    }

    @Transactional
    public boolean delete(Long id) {
        PriorityAssignment existing = findById(id);
        if (existing != null) {
            em.remove(existing);
            return true;
        }
        return false;
    }

    private EntityGraph<PriorityAssignment> detailGraph() {
        EntityGraph<PriorityAssignment> graph = em.createEntityGraph(PriorityAssignment.class);
        graph.addAttributeNodes("client", "assignedBy");
        graph.addSubgraph("event", Event.class).addAttributeNodes("category");
        return graph;
    }
}
