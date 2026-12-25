<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<c:set var="ctx" value="${pageContext.request.contextPath}" />
<c:set var="pageTitle" value="Gestion des événements" />
<!doctype html>
<html lang="fr">
<head>
    <%@ include file="/WEB-INF/views/fragments/admin-head.jspf" %>
</head>
<%@ include file="/WEB-INF/views/fragments/admin-layout-start.jspf" %>
        <header class="admin-page-heading">
            <div class="admin-page-heading-inner">
                <div>
                    <h1>Événements</h1>
                    <p>Créez, modifiez, publiez, annulez et suivez la capacité de vos événements en temps réel.</p>
                </div>
                <a class="button button-primary" href="${ctx}/admin/events/new"><svg class="admin-icon" aria-hidden="true"><use href="#admin-icon-plus" /></svg>Nouvel événement</a>
            </div>
        </header>

                    <div class="admin-main">
                        <%@ include file="/WEB-INF/views/fragments/admin-alerts.jspf" %>

                        <section class="admin-panel" aria-label="Filtrer les événements">
                            <form class="admin-toolbar" method="get" action="${ctx}/admin/events">
                                <div class="admin-field admin-field--wide">
                                    <label for="filter-q">Recherche</label>
                                    <input id="filter-q" class="admin-input" type="search" name="q" maxlength="120"
                                           placeholder="Titre, lieu ou catégorie…" value="<c:out value='${query}' />">
                                </div>
                                <div class="admin-field">
                                    <label for="filter-category">Catégorie</label>
                                    <select id="filter-category" class="admin-select" name="categoryId">
                                        <option value="">Toutes les catégories</option>
                                        <c:forEach var="cat" items="${categories}">
                                            <option value="${cat.id}" ${selectedCategoryId eq cat.id ? 'selected' : ''}>
                                                <c:out value="${cat.nom}" />
                                            </option>
                                        </c:forEach>
                                    </select>
                                </div>
                                <div class="admin-field">
                                    <label for="filter-status">Statut</label>
                                    <select id="filter-status" class="admin-select" name="statut">
                                        <option value="">Tous les statuts</option>
                                        <option value="BROUILLON" ${selectedStatus eq 'BROUILLON' ? 'selected' : ''}>Brouillon</option>
                                        <option value="PUBLIE" ${selectedStatus eq 'PUBLIE' ? 'selected' : ''}>Publié</option>
                                        <option value="TERMINE" ${selectedStatus eq 'TERMINE' ? 'selected' : ''}>Terminé</option>
                                        <option value="ANNULE" ${selectedStatus eq 'ANNULE' ? 'selected' : ''}>Annulé</option>
                                    </select>
                                </div>
                                <div class="admin-field">
                                    <label for="filter-sort">Trier par</label>
                                    <select id="filter-sort" class="admin-select" name="sort">
                                        <option value="date-asc" ${selectedSort eq 'date-asc' ? 'selected' : ''}>Date croissante</option>
                                        <option value="date-desc" ${selectedSort eq 'date-desc' ? 'selected' : ''}>Date décroissante</option>
                                        <option value="title" ${selectedSort eq 'title' ? 'selected' : ''}>Titre</option>
                                        <option value="price" ${selectedSort eq 'price' ? 'selected' : ''}>Prix croissant</option>
                                    </select>
                                </div>
                                <div class="admin-toolbar-actions">
                                    <button class="button button-primary" type="submit">Filtrer</button>
                                    <a class="button client-secondary" href="${ctx}/admin/events">Réinitialiser</a>
                                </div>
                            </form>
                        </section>

                        <section class="admin-panel" aria-labelledby="events-list-title">
                            <div class="admin-panel-header">
                                <div>
                                    <h2 id="events-list-title">Liste des événements (${pageTotal})</h2>
                                    <p class="admin-panel-subtitle">Les places réservées sont protégées lors des mises à jour et suppressions.</p>
                                </div>
                                <a class="button button-primary admin-btn-sm" href="${ctx}/admin/events/new"><svg class="admin-icon" aria-hidden="true"><use href="#admin-icon-plus" /></svg>Ajouter</a>
                            </div>

                            <c:choose>
                                <c:when test="${empty events}">
                                    <div class="admin-empty">
                                        <h3>Aucun événement trouvé</h3>
                                        <p>Aucun événement ne correspond aux filtres sélectionnés.</p>
                                    </div>
                                </c:when>
                                <c:otherwise>
                                    <div class="admin-table-wrap">
                                        <table class="admin-table">
                                            <thead>
                                                <tr>
                                                    <th>Événement</th>
                                                    <th>Date &amp; Lieu</th>
                                                    <th>Tarif</th>
                                                    <th>Capacité / Places</th>
                                                    <th>Statut</th>
                                                    <th>Actions</th>
                                                </tr>
                                            </thead>
                                            <tbody>
                                                <c:forEach var="ev" items="${events}">
                                                    <tr>
                                                        <td>
                                                            <div class="admin-event-cell">
                                                                <img src="${ctx}/images/${ev.image}" alt="" width="48" height="38" loading="lazy">
                                                                <div>
                                                                    <a class="admin-cell-title" href="${ctx}/admin/events/${ev.id}"><c:out value="${ev.title}" /></a>
                                                                    <span class="admin-cell-sub"><c:out value="${ev.categoryName}" /></span>
                                                                </div>
                                                            </div>
                                                        </td>
                                                        <td>
                                                            <span><c:out value="${ev.date}" /> · <c:out value="${ev.time}" /></span>
                                                            <span class="admin-cell-sub"><c:out value="${ev.venue}" /></span>
                                                        </td>
                                                        <td><strong><c:out value="${ev.price}" /></strong></td>
                                                        <td>
                                                            <div class="admin-progress">
                                                                <div class="admin-progress-track">
                                                                    <div class="admin-progress-fill ${ev.fillRate ge 80 ? 'admin-progress-fill--high' : ''}" style="width: ${ev.fillRate}%"></div>
                                                                </div>
                                                                <span class="admin-progress-label">
                                                                    ${ev.fillRate}% · ${ev.reservedPlaces}/${ev.capacity} réservées
                                                                </span>
                                                                <span class="admin-cell-sub">${ev.availablePlaces} disponibles · ${ev.publicRemaining} publiques · ${ev.protectedRemaining} protégées</span>
                                                                <span class="admin-cell-sub">${ev.onlinePlaces} en ligne · ${ev.counterPlaces} guichet · ${ev.invitationPlaces} invit.</span>
                                                                <c:if test="${ev.cancelledReservations gt 0 or ev.releasedPlaces gt 0}">
                                                                    <span class="admin-cell-sub">${ev.cancelledReservations} annulée(s) · ${ev.releasedPlaces} place(s) libérée(s)</span>
                                                                </c:if>
                                                            </div>
                                                        </td>
                                                        <td><span class="admin-badge admin-badge--${ev.statusCode}"><c:out value="${ev.statusLabel}" /></span></td>
                                                        <td>
                                                            <details class="admin-action-menu">
                                                                <summary class="button client-secondary admin-btn-sm" aria-label="Actions">
    <svg class="admin-icon" aria-hidden="true"><use href="#admin-icon-more" /></svg>
</summary>
                                                                <div class="admin-row-actions">
                                                                <a class="button client-secondary admin-btn-sm" href="${ctx}/admin/events/${ev.id}">Détails</a>
                                                                <a class="button client-secondary admin-btn-sm" href="${ctx}/admin/rules?eventId=${ev.id}">Règles</a>
                                                                <c:if test="${ev.editable}">
                                                                    <a class="button client-secondary admin-btn-sm" href="${ctx}/admin/events/edit?id=${ev.id}">Modifier</a>
                                                                </c:if>
                                                                <c:if test="${ev.publishable}">
                                                                    <form method="post" action="${ctx}/admin/events">
                                                                        <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}' />">
                                                                        <input type="hidden" name="action" value="publish">
                                                                        <input type="hidden" name="id" value="${ev.id}">
                                                                        <input type="hidden" name="returnTo" value="list">
                                                                        <button class="button button-primary admin-btn-sm" type="submit">Publier</button>
                                                                    </form>
                                                                </c:if>
                                                                <c:if test="${ev.cancellable}">
                                                                    <a class="button admin-btn-sm admin-btn-warning" href="${ctx}/admin/events/${ev.id}#cancel-event-panel">Annuler</a>
                                                                </c:if>
                                                                <form method="post" action="${ctx}/admin/events" data-confirm="Supprimer définitivement l’événement « ${fn:escapeXml(ev.title)} » ?">
                                                                    <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}' />">
                                                                    <input type="hidden" name="action" value="delete">
                                                                    <input type="hidden" name="id" value="${ev.id}">
                                                                    <input type="hidden" name="returnTo" value="list">
                                                                    <button class="button admin-btn-sm admin-btn-danger" type="submit">Supprimer</button>
                                                                </form>
                                                                </div>
                                                            </details>
                                                        </td>
                                                    </tr>
                                                </c:forEach>
                                            </tbody>
                                        </table>
                                    </div>
                                    <%@ include file="/WEB-INF/views/fragments/admin-pagination.jspf" %>
                                </c:otherwise>
                            </c:choose>
                        </section>
                    </div>
<%@ include file="/WEB-INF/views/fragments/admin-layout-end.jspf" %>
</html>
