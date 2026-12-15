package com.eventbooking.repository;

import com.eventbooking.model.Event;
import com.eventbooking.model.EventInvitation;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityGraph;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Repository JPA pour la gestion persistante des liens d'invitation.
 */
@ApplicationScoped
public class InvitationRepository {

    @PersistenceContext(unitName = "eventBookingPU")
    private EntityManager em;

    public EventInvitation findById(Long id) {
        if (id == null) return null;
        return em.find(EventInvitation.class, id);
    }

    public EventInvitation findByIdWithLock(Long id) {
        if (id == null) return null;
        EventInvitation entity = em.find(EventInvitation.class, id, LockModeType.PESSIMISTIC_WRITE);
        if (entity != null) {
            em.refresh(entity, LockModeType.PESSIMISTIC_WRITE);
        }
        return entity;
    }

    /**
     * Charge uniquement les identifiants (sans mettre d'entité en cache L1)
     * afin de permettre l'acquisition des verrous dans l'ordre strict Event -> Invitation.
     */
    public LockTarget findLockTargetByToken(String token) {
        if (token == null || token.isBlank()) return null;
        Object[] row = em.createQuery(
                "SELECT i.id, i.event.id FROM EventInvitation i WHERE i.token = :token",
                Object[].class)
                .setParameter("token", token)
                .getSingleResultOrNull();
        if (row == null) return null;
        return new LockTarget((Long) row[0], (Long) row[1]);
    }

    public record LockTarget(Long invitationId, Long eventId) {
    }

    public EventInvitation findByIdWithDetails(Long id) {
        if (id == null) return null;
        return em.createQuery(
                "SELECT i FROM EventInvitation i WHERE i.id = :id",
                EventInvitation.class)
                .setParameter("id", id)
                .setHint("jakarta.persistence.loadgraph", detailGraph())
                .getSingleResultOrNull();
    }

    public EventInvitation findByToken(String token) {
        if (token == null || token.isBlank()) return null;
        return em.createQuery(
                "SELECT i FROM EventInvitation i WHERE i.token = :token",
                EventInvitation.class)
                .setParameter("token", token)
                .getSingleResultOrNull();
    }

    public EventInvitation findByTokenWithDetails(String token) {
        if (token == null || token.isBlank()) return null;
        return em.createQuery(
                "SELECT i FROM EventInvitation i WHERE i.token = :token",
                EventInvitation.class)
                .setParameter("token", token)
                .setHint("jakarta.persistence.loadgraph", detailGraph())
                .getSingleResultOrNull();
    }

    public EventInvitation findByTokenWithLock(String token) {
        if (token == null || token.isBlank()) return null;
        return em.createQuery(
                "SELECT i FROM EventInvitation i WHERE i.token = :token",
                EventInvitation.class)
                .setParameter("token", token)
                .setLockMode(LockModeType.PESSIMISTIC_WRITE)
                .getSingleResultOrNull();
    }

    public List<EventInvitation> findAllWithDetails() {
        return em.createQuery(
                "SELECT i FROM EventInvitation i ORDER BY i.createdAt DESC, i.id DESC",
                EventInvitation.class)
                .setHint("jakarta.persistence.loadgraph", detailGraph())
                .getResultList();
    }

    public List<EventInvitation> findByEventWithDetails(Long eventId) {
        if (eventId == null) return List.of();
        return em.createQuery(
                "SELECT i FROM EventInvitation i WHERE i.event.id = :eventId ORDER BY i.createdAt DESC, i.id DESC",
                EventInvitation.class)
                .setParameter("eventId", eventId)
                .setHint("jakarta.persistence.loadgraph", detailGraph())
                .getResultList();
    }

    public long countAll() {
        Long count = em.createQuery("SELECT COUNT(i) FROM EventInvitation i", Long.class)
                .getSingleResult();
        return count != null ? count : 0L;
    }

    public long countActive(LocalDateTime now) {
        Long count = em.createQuery(
                "SELECT COUNT(i) FROM EventInvitation i " +
                "WHERE i.revoked = false AND i.usedCount < i.maxUses AND i.expiresAt > :now",
                Long.class)
                .setParameter("now", now != null ? now : LocalDateTime.now())
                .getSingleResult();
        return count != null ? count : 0L;
    }

    public long countTotalUses() {
        Long sum = em.createQuery(
                "SELECT COALESCE(SUM(i.usedCount), 0L) FROM EventInvitation i",
                Long.class)
                .getSingleResult();
        return sum != null ? sum : 0L;
    }

    @Transactional
    public EventInvitation save(EventInvitation invitation) {
        em.persist(invitation);
        return invitation;
    }

    @Transactional
    public EventInvitation update(EventInvitation invitation) {
        return em.merge(invitation);
    }

    private EntityGraph<EventInvitation> detailGraph() {
        EntityGraph<EventInvitation> graph = em.createEntityGraph(EventInvitation.class);
        graph.addAttributeNodes("createdBy");
        graph.addSubgraph("event", Event.class).addAttributeNodes("category");
        return graph;
    }
}
