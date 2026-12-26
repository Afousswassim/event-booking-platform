package com.eventbooking.service;

import com.eventbooking.model.Category;
import com.eventbooking.model.Event;
import com.eventbooking.model.EventStatus;
import com.eventbooking.model.NotificationType;
import com.eventbooking.model.ReservationSource;
import com.eventbooking.repository.CategoryRepository;
import com.eventbooking.repository.EventRepository;
import com.eventbooking.repository.ReservationRepository;
import com.eventbooking.repository.ReservationRepository.QuotaUsageSummary;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.HashMap;

/**
 * Service métier pour la gestion des catégories et des événements.
 */
@ApplicationScoped
public class EventService {

    @Inject
    private EventRepository eventRepository;

    @Inject
    private CategoryRepository categoryRepository;

    @Inject
    private ReservationRepository reservationRepository;

    @Inject
    private BookingRulesService bookingRulesService;

    @Inject
    private CancellationService cancellationService;

    @Inject
    private NotificationService notificationService;

    public EventService() {
    }

    public EventService(EventRepository eventRepository,
                        CategoryRepository categoryRepository,
                        ReservationRepository reservationRepository) {
        this(eventRepository, categoryRepository, reservationRepository, null, null);
    }

    public EventService(EventRepository eventRepository,
                        CategoryRepository categoryRepository,
                        ReservationRepository reservationRepository,
                        BookingRulesService bookingRulesService) {
        this(eventRepository, categoryRepository, reservationRepository, bookingRulesService, null);
    }

    public EventService(EventRepository eventRepository,
                        CategoryRepository categoryRepository,
                        ReservationRepository reservationRepository,
                        BookingRulesService bookingRulesService,
                        CancellationService cancellationService) {
        this.eventRepository = eventRepository;
        this.categoryRepository = categoryRepository;
        this.reservationRepository = reservationRepository;
        this.bookingRulesService = bookingRulesService;
        this.cancellationService = cancellationService;
    }

    public void setNotificationService(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    // ==========================================
    // Gestion des Catégories
    // ==========================================

    @Transactional
    public Category createCategory(Category category) {
        if (category == null || category.getNom() == null || category.getNom().trim().isEmpty()) {
            throw new IllegalArgumentException("Le nom de la catégorie est obligatoire.");
        }
        String trimmedName = category.getNom().trim();
        if (trimmedName.length() > 100) {
            throw new IllegalArgumentException("Le nom de la catégorie ne doit pas dépasser 100 caractères.");
        }
        if (categoryRepository.findByNameIgnoreCase(trimmedName) != null) {
            throw new IllegalStateException("Une catégorie portant le nom « " + trimmedName + " » existe déjà.");
        }
        category.setNom(trimmedName);
        category.setDescription(normalizeDescription(category.getDescription()));
        return categoryRepository.save(category);
    }

    @Transactional
    public Category updateCategory(Long id, String nom, String description) {
        if (id == null) {
            throw new IllegalArgumentException("L'identifiant de la catégorie est obligatoire.");
        }
        Category existing = categoryRepository.findById(id);
        if (existing == null) {
            throw new IllegalArgumentException("Catégorie introuvable avec l'identifiant : " + id);
        }
        if (nom == null || nom.trim().isEmpty()) {
            throw new IllegalArgumentException("Le nom de la catégorie est obligatoire.");
        }
        String trimmedName = nom.trim();
        if (trimmedName.length() > 100) {
            throw new IllegalArgumentException("Le nom de la catégorie ne doit pas dépasser 100 caractères.");
        }
        Category duplicate = categoryRepository.findByNameIgnoreCase(trimmedName);
        if (duplicate != null && !duplicate.getId().equals(id)) {
            throw new IllegalStateException("Une autre catégorie porte déjà le nom « " + trimmedName + " ».");
        }
        existing.setNom(trimmedName);
        existing.setDescription(normalizeDescription(description));
        return categoryRepository.update(existing);
    }

    @Transactional
    public boolean deleteCategory(Long id) {
        if (id == null) {
            throw new IllegalArgumentException("L'identifiant de la catégorie est obligatoire.");
        }
        Category existing = categoryRepository.findById(id);
        if (existing == null) {
            throw new IllegalArgumentException("Catégorie introuvable avec l'identifiant : " + id);
        }
        long eventCount = categoryRepository.countEventsForCategory(id);
        if (eventCount > 0) {
            throw new IllegalStateException(
                    "Impossible de supprimer cette catégorie : " + eventCount + " événement(s) y sont associés.");
        }
        return categoryRepository.delete(id);
    }

    public List<Category> getAllCategories() {
        return categoryRepository.findAll();
    }

    public List<Category> searchCategories(String query) {
        List<Category> all = categoryRepository.findAll();
        if (query == null || query.trim().isEmpty()) {
            return all;
        }
        String needle = query.trim().toLowerCase(Locale.ROOT);
        return all.stream()
                .filter(cat -> (cat.getNom() != null && cat.getNom().toLowerCase(Locale.ROOT).contains(needle))
                        || (cat.getDescription() != null && cat.getDescription().toLowerCase(Locale.ROOT).contains(needle)))
                .toList();
    }

    public Map<Long, Long> getCategoryEventCounts() {
        return categoryRepository.countEventsByCategory();
    }

    public Category getCategoryById(Long id) {
        return categoryRepository.findById(id);
    }

    // ==========================================
    // Gestion des Événements
    // ==========================================

    @Transactional
    public Event createEvent(Event event, Long categoryId) {
        if (event == null) {
            throw new IllegalArgumentException("L'événement ne peut pas être nul.");
        }
        if (categoryId == null) {
            throw new IllegalArgumentException("L'identifiant de la catégorie est obligatoire.");
        }
        Category category = categoryRepository.findById(categoryId);
        if (category == null) {
            throw new IllegalArgumentException("Catégorie introuvable avec l'identifiant : " + categoryId);
        }

        validateEventData(event);
        event.setCategory(category);
        if (event.getStatut() == null) {
            event.setStatut(EventStatus.BROUILLON);
        }

        Event saved = eventRepository.save(event);
        if (bookingRulesService != null) {
            bookingRulesService.initializeDefaultRulesForNewEvent(saved);
        }
        return saved;
    }

    @Transactional
    public Event updateEvent(Event event) {
        return updateEvent(event, event != null && event.getCategory() != null ? event.getCategory().getId() : null);
    }

    @Transactional
    public Event updateEvent(Event event, Long categoryId) {
        if (event == null || event.getId() == null) {
            throw new IllegalArgumentException("L'événement et son identifiant sont obligatoires pour la mise à jour.");
        }
        Event existing = eventRepository.findByIdWithLock(event.getId());
        if (existing == null) {
            throw new IllegalArgumentException("Événement introuvable avec l'identifiant : " + event.getId());
        }

        if (existing.getStatut() == EventStatus.TERMINE || existing.getStatut() == EventStatus.ANNULE) {
            throw new IllegalStateException("Impossible de modifier un événement terminé ou annulé.");
        }

        validateEventData(event);

        int reserved = reservationRepository.countReservedPlaces(existing.getId());
        if (event.getCapacite() < reserved) {
            throw new IllegalStateException(
                    "La capacité (" + event.getCapacite() + ") ne peut pas être inférieure aux "
                    + reserved + " place(s) déjà réservée(s).");
        }
        if (bookingRulesService != null) {
            bookingRulesService.validateEventCapacityChange(existing, event.getCapacite());
        }

        if (categoryId != null) {
            Category category = categoryRepository.findById(categoryId);
            if (category == null) {
                throw new IllegalArgumentException("Catégorie introuvable avec l'identifiant : " + categoryId);
            }
            existing.setCategory(category);
        } else if (event.getCategory() != null) {
            existing.setCategory(event.getCategory());
        }

        LocalDateTime oldDate = existing.getDateDebut();
        String oldVenue = existing.getLieu() != null ? existing.getLieu().strip() : "";
        String newVenue = event.getLieu().trim();
        boolean dateChanged = !java.util.Objects.equals(oldDate, event.getDateDebut());
        boolean venueChanged = !oldVenue.equals(newVenue);

        existing.setTitre(event.getTitre().trim());
        existing.setDescription(normalizeDescription(event.getDescription()));
        existing.setDateDebut(event.getDateDebut());
        existing.setLieu(newVenue);
        existing.setCapacite(event.getCapacite());
        existing.setPrix(event.getPrix());

        Event updated = eventRepository.update(existing);
        if (notificationService != null && (dateChanged || venueChanged)
                && updated.getStatut() == EventStatus.PUBLIE) {
            notificationService.enqueueEventImportantUpdate(
                    updated, dateChanged, venueChanged,
                    reservationRepository.findByEventWithDetails(updated.getId()));
        }
        return updated;
    }

    public List<Event> getAllEvents() {
        return eventRepository.findAll();
    }

    public List<Event> searchEvents(String query, Long categoryId, EventStatus status) {
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        return eventRepository.findAll().stream()
                .filter(e -> categoryId == null || (e.getCategory() != null && categoryId.equals(e.getCategory().getId())))
                .filter(e -> status == null || e.getStatut() == status)
                .filter(e -> needle.isEmpty()
                        || (e.getTitre() != null && e.getTitre().toLowerCase(Locale.ROOT).contains(needle))
                        || (e.getLieu() != null && e.getLieu().toLowerCase(Locale.ROOT).contains(needle))
                        || (e.getCategory() != null && e.getCategory().getNom() != null
                            && e.getCategory().getNom().toLowerCase(Locale.ROOT).contains(needle)))
                .toList();
    }

    public Event getEventById(Long id) {
        return eventRepository.findById(id);
    }

    public Event getEventWithCategory(Long id) {
        return eventRepository.findByIdWithCategory(id);
    }

    public int getReservedPlaces(Long eventId) {
        if (eventId == null) return 0;
        return reservationRepository.countReservedPlaces(eventId);
    }

    public Map<Long, Long> getReservedPlacesByEvent() {
        return reservationRepository.countReservedPlacesByEvent();
    }

    public Map<Long, Map<ReservationSource, Long>> getReservedPlacesByEventAndSource() {
        return reservationRepository.countReservedPlacesByEventAndSource();
    }

    public Map<Long, QuotaUsageSummary> getQuotaUsageByEvent() {
        return reservationRepository.countQuotaAllocationsByEvent();
    }

    public Map<Long, Long> getCancelledReservationsByEvent() {
        return reservationRepository.countCancelledReservationsByEvent();
    }

    public Map<Long, Long> getReleasedPlacesByEvent() {
        return reservationRepository.sumReleasedPlacesByEvent();
    }

    public List<Event> getEventsByCategory(Long categoryId) {
        return eventRepository.findByCategory(categoryId);
    }

    public List<Event> getPublishedEvents() {
        return eventRepository.findPublishedEvents();
    }

    public Map<Long, Integer> getAvailablePlacesForPublishedEvents(List<Event> published) {
        if (published.isEmpty()) return Map.of();
        var reserved = reservationRepository.countReservedPlacesForPublishedEvents();
        var now = LocalDateTime.now();
        Map<Long, Integer> available = new HashMap<>();
        for (Event event : published) {
            long remaining = event.getCapacite() - reserved.getOrDefault(event.getId(), 0L);
            available.put(event.getId(), event.getDateDebut().isAfter(now) ? (int) Math.max(0, remaining) : 0);
        }
        return available;
    }

    public Event getPublishedEvent(long id) {
        return eventRepository.findPublishedById(id);
    }

    @Transactional
    public Event publishEvent(Long eventId) {
        Event event = eventRepository.findById(eventId);
        if (event == null) {
            throw new IllegalArgumentException("Événement introuvable avec l'identifiant : " + eventId);
        }
        if (event.getStatut() == EventStatus.ANNULE) {
            throw new IllegalStateException("Impossible de publier un événement annulé.");
        }
        if (event.getStatut() == EventStatus.TERMINE) {
            throw new IllegalStateException("Impossible de publier un événement terminé.");
        }
        if (event.getDateDebut().isBefore(LocalDateTime.now())) {
            throw new IllegalStateException("Impossible de publier un événement dont la date est déjà passée.");
        }
        if (event.getCapacite() <= 0) {
            throw new IllegalStateException("Impossible de publier un événement avec une capacité nulle ou négative.");
        }

        event.setStatut(EventStatus.PUBLIE);
        return eventRepository.update(event);
    }

    @Transactional
    public Event cancelEvent(Long eventId) {
        return cancelEvent(null, eventId, "Annulation de l’événement par l’administrateur.", true);
    }

    @Transactional
    public Event cancelEvent(Long adminId, Long eventId, String reason, boolean fullRefundDefault) {
        if (cancellationService != null) {
            return cancellationService.cancelEventWithReservations(adminId, eventId, reason, fullRefundDefault);
        }
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("Le motif d’annulation de l’événement est obligatoire.");
        }
        Event event = eventRepository.findById(eventId);
        if (event == null) {
            throw new IllegalArgumentException("Événement introuvable avec l'identifiant : " + eventId);
        }
        if (event.getStatut() == EventStatus.TERMINE) {
            throw new IllegalStateException("Impossible d'annuler un événement déjà terminé.");
        }
        if (event.getStatut() == EventStatus.ANNULE) {
            throw new IllegalStateException("Cet événement est déjà annulé.");
        }
        event.setStatut(EventStatus.ANNULE);
        return eventRepository.update(event);
    }

    @Transactional
    public Event completeEvent(Long eventId) {
        Event event = eventRepository.findById(eventId);
        if (event == null) {
            throw new IllegalArgumentException("Événement introuvable avec l'identifiant : " + eventId);
        }
        if (event.getStatut() != EventStatus.PUBLIE) {
            throw new IllegalStateException("Seul un événement publié peut être marqué comme terminé.");
        }
        event.setStatut(EventStatus.TERMINE);
        return eventRepository.update(event);
    }

    /**
     * Calcule le nombre de places restantes disponibles à la réservation pour un événement.
     */
    public int getAvailablePlaces(Long eventId) {
        Event event = eventRepository.findById(eventId);
        if (event == null) {
            throw new IllegalArgumentException("Événement introuvable avec l'identifiant : " + eventId);
        }
        if (event.getStatut() != EventStatus.PUBLIE) {
            return 0;
        }
        int reserved = reservationRepository.countReservedPlaces(eventId);
        return Math.max(0, event.getCapacite() - reserved);
    }

    @Transactional
    public boolean deleteEvent(Long id) {
        if (id == null) {
            throw new IllegalArgumentException("L'identifiant de l'événement est obligatoire.");
        }
        Event existing = eventRepository.findByIdWithLock(id);
        if (existing == null) {
            throw new IllegalArgumentException("Événement introuvable avec l'identifiant : " + id);
        }
        long reservationCount = reservationRepository.countAllReservationsForEvent(id);
        if (reservationCount > 0) {
            throw new IllegalStateException(
                    "Impossible de supprimer un événement possédant " + reservationCount + " réservation(s) enregistrée(s).");
        }
        return eventRepository.delete(id);
    }

    private void validateEventData(Event event) {
        if (event.getTitre() == null || event.getTitre().trim().isEmpty()) {
            throw new IllegalArgumentException("Le titre de l'événement est obligatoire.");
        }
        if (event.getTitre().trim().length() > 200) {
            throw new IllegalArgumentException("Le titre de l'événement ne doit pas dépasser 200 caractères.");
        }
        if (event.getLieu() == null || event.getLieu().trim().isEmpty()) {
            throw new IllegalArgumentException("Le lieu de l'événement est obligatoire.");
        }
        if (event.getLieu().trim().length() > 255) {
            throw new IllegalArgumentException("Le lieu de l'événement ne doit pas dépasser 255 caractères.");
        }
        if (event.getDateDebut() == null) {
            throw new IllegalArgumentException("La date de début de l'événement est obligatoire.");
        }
        if (event.getCapacite() <= 0) {
            throw new IllegalArgumentException("La capacité de l'événement doit être strictement positive.");
        }
        if (event.getPrix() == null || event.getPrix().compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Le prix de l'événement doit être supérieur ou égal à zéro.");
        }
    }

    private static String normalizeDescription(String description) {
        if (description == null) return null;
        String trimmed = description.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
