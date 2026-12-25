<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="ctx" value="${pageContext.request.contextPath}" />
<c:set var="isEdit" value="${formMode eq 'edit'}" />
<c:set var="pageTitle" value="${isEdit ? 'Modifier un événement' : 'Nouvel événement'}" />
<!doctype html>
<html lang="fr">
<head>
    <%@ include file="/WEB-INF/views/fragments/admin-head.jspf" %>
</head>
<c:set var="adminSubpage" value="${isEdit ? 'Modification' : 'Nouveau'}" />
<%@ include file="/WEB-INF/views/fragments/admin-layout-start.jspf" %>
        <header class="admin-page-heading">
            <div class="admin-page-heading-inner">
                <div>
                    <h1>${isEdit ? 'Modifier l’événement.' : 'Créer un événement.'}</h1>
                    <p>${isEdit ? 'Mettez à jour les informations tout en préservant les réservations existantes.' : 'Renseignez les informations de votre nouvel événement Evently.'}</p>
                </div>
                <a class="button button-outline" href="${ctx}/admin/events">Retour à la liste</a>
            </div>
        </header>

                    <div class="admin-main">
                        <c:if test="${not empty formError}">
                            <div class="admin-alert admin-alert-error" role="alert">
                                <span><c:out value="${formError}" /></span>
                            </div>
                        </c:if>

                        <section class="admin-panel" aria-labelledby="event-form-title">
                            <div class="admin-panel-header">
                                <div>
                                    <h2 id="event-form-title">${isEdit ? 'Informations de l’événement' : 'Détails du nouvel événement'}</h2>
                                    <c:if test="${isEdit}">
                                        <p class="admin-panel-subtitle">
                                            Statut actuel : <span class="admin-badge admin-badge--${eventStatus}"><c:out value="${eventStatusLabel}" /></span>
                                        </p>
                                    </c:if>
                                </div>
                            </div>

                            <form method="post" action="${ctx}/admin/events">
                                <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}' />">
                                <input type="hidden" name="action" value="${isEdit ? 'update' : 'create'}">
                                <c:if test="${isEdit}">
                                    <input type="hidden" name="id" value="${eventId}">
                                </c:if>

                                <fieldset class="admin-form-section">
                                    <legend>Identité</legend>
                                    <div class="admin-form-grid">
                                    <div class="admin-field admin-form-full">
                                        <label for="ev-titre">Titre de l’événement</label>
                                        <input id="ev-titre" class="admin-input" name="titre" maxlength="200" required
                                               placeholder="Ex. Atlas Afterdark" value="<c:out value='${titre}' />">
                                    </div>
                                    <div class="admin-field">
                                        <label for="ev-category">Catégorie</label>
                                        <select id="ev-category" class="admin-select" name="categoryId" required>
                                            <option value="">Sélectionnez une catégorie</option>
                                            <c:forEach var="cat" items="${categories}">
                                                <option value="${cat.id}" ${categoryId eq cat.id ? 'selected' : ''}>
                                                    <c:out value="${cat.nom}" />
                                                </option>
                                            </c:forEach>
                                        </select>
                                        <c:if test="${empty categories}">
                                            <p class="admin-field-hint">Aucune catégorie disponible. <a href="${ctx}/admin/categories">Créer une catégorie d’abord</a>.</p>
                                        </c:if>
                                    </div>
                                    <div class="admin-field admin-form-full">
                                        <label for="ev-description">Description</label>
                                        <textarea id="ev-description" class="admin-textarea" name="description"
                                                  placeholder="Décrivez le programme, l’ouverture des portes et les informations pratiques…"><c:out value="${description}" /></textarea>
                                    </div>
                                    </div>
                                </fieldset>
                                <fieldset class="admin-form-section">
                                    <legend>Date et lieu</legend>
                                    <div class="admin-form-grid">
                                    <div class="admin-field">
                                        <label for="ev-date">Date et heure de début</label>
                                        <input id="ev-date" class="admin-input" name="dateDebut" type="datetime-local" required
                                               value="<c:out value='${dateDebut}' />">
                                    </div>
                                    <div class="admin-field admin-form-full">
                                        <label for="ev-lieu">Lieu</label>
                                        <input id="ev-lieu" class="admin-input" name="lieu" maxlength="255" required
                                               placeholder="Ex. Cour de la Fabrique culturelle, Casablanca" value="<c:out value='${lieu}' />">
                                    </div>
                                    </div>
                                </fieldset>
                                <fieldset class="admin-form-section">
                                    <legend>Capacité, tarif et publication</legend>
                                    <div class="admin-form-grid">
                                    <div class="admin-field">
                                        <label for="ev-capacite">Capacité totale (places)</label>
                                        <input id="ev-capacite" class="admin-input" name="capacite" type="number"
                                               min="${reservedPlaces gt 0 ? reservedPlaces : 1}" step="1" required
                                               value="<c:out value='${capacite}' />">
                                        <c:if test="${reservedPlaces gt 0}">
                                            <p class="admin-field-hint">Minimum autorisé : ${reservedPlaces} (places déjà réservées).</p>
                                        </c:if>
                                    </div>
                                    <div class="admin-field">
                                        <label for="ev-prix">Tarif (MAD / DH)</label>
                                        <input id="ev-prix" class="admin-input" name="prix" type="number" min="0" step="0.01" required
                                               placeholder="0.00" value="<c:out value='${prix}' />">
                                    </div>
                                    <c:if test="${not isEdit}">
                                        <div class="admin-field admin-form-full">
                                            <label class="auth-check" style="display:flex;align-items:center;gap:.5rem;font-weight:700;">
                                                <input type="checkbox" name="publishNow" value="true">
                                                Publier immédiatement après la création (si la date est future)
                                            </label>
                                        </div>
                                    </c:if>
                                    </div>
                                </fieldset>

                                <div class="action-row" style="margin-top: 1.25rem;">
                                    <button class="button button-primary" type="submit">
                                        ${isEdit ? 'Enregistrer les modifications' : 'Créer l’événement'}
                                    </button>
                                    <c:choose>
                                        <c:when test="${isEdit}">
                                            <a class="button client-secondary" href="${ctx}/admin/events/${eventId}">Annuler</a>
                                        </c:when>
                                        <c:otherwise>
                                            <a class="button client-secondary" href="${ctx}/admin/events">Annuler</a>
                                        </c:otherwise>
                                    </c:choose>
                                </div>
                            </form>
                        </section>
                    </div>
<%@ include file="/WEB-INF/views/fragments/admin-layout-end.jspf" %>
</html>
