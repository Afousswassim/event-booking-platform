package com.eventbooking.repository;

import com.eventbooking.model.BookingRules;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.Transactional;
import java.util.List;

/**
 * Repository JPA pour la gestion des règles métier globales et par événement.
 */
@ApplicationScoped
public class BookingRulesRepository {

    @PersistenceContext(unitName = "eventBookingPU")
    private EntityManager em;

    public BookingRules findGlobal() {
        return em.createQuery(
                "SELECT r FROM BookingRules r WHERE r.ruleKey = :key", BookingRules.class)
                .setParameter("key", BookingRules.GLOBAL_KEY)
                .getSingleResultOrNull();
    }

    public BookingRules findByEventId(Long eventId) {
        if (eventId == null) return null;
        return em.createQuery(
                "SELECT r FROM BookingRules r WHERE r.event.id = :eventId", BookingRules.class)
                .setParameter("eventId", eventId)
                .getSingleResultOrNull();
    }

    public List<BookingRules> findAllEventOverrides() {
        return em.createQuery(
                "SELECT r FROM BookingRules r WHERE r.event IS NOT NULL", BookingRules.class)
                .getResultList();
    }

    @Transactional
    public BookingRules save(BookingRules rules) {
        em.persist(rules);
        return rules;
    }

    @Transactional
    public BookingRules update(BookingRules rules) {
        return em.merge(rules);
    }

    @Transactional
    public boolean deleteByEventId(Long eventId) {
        BookingRules override = findByEventId(eventId);
        if (override != null) {
            em.remove(override);
            return true;
        }
        return false;
    }
}
