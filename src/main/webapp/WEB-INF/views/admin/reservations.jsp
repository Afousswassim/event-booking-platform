<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<c:set var="ctx" value="${pageContext.request.contextPath}" />
<c:set var="pageTitle" value="Suivi des réservations" />
<!doctype html>
<html lang="fr">
<head>
    <%@ include file="/WEB-INF/views/fragments/head.jspf" %>
    <link rel="stylesheet" href="${ctx}/css/client.css">
    <link rel="stylesheet" href="${ctx}/css/admin.css?v=4">
</head>
<body class="site-page">
    <%@ include file="/WEB-INF/views/fragments/header.jspf" %>
    <main id="main-content">
        <header class="client-hero admin-hero">
            <div class="site-container client-hero-content">
                <div>
                    <p class="site-kicker">Suivi administratif</p>
                    <h1>Réservations &amp; billets.</h1>
                    <p>Consultez l’ensemble des réservations clients, filtrez par événement ou période et vérifiez le statut des billets émis.</p>
                </div>
            </div>
        </header>

        <div class="client-surface">
            <div class="site-container admin-content">
                <div class="admin-shell">
                    <%@ include file="/WEB-INF/views/fragments/admin-sidebar.jspf" %>

                    <div class="admin-main">
                        <%@ include file="/WEB-INF/views/fragments/admin-alerts.jspf" %>

                        <section class="admin-panel" aria-label="Filtrer les réservations">
                            <form class="admin-toolbar" method="get" action="${ctx}/admin/reservations">
                                <div class="admin-field admin-field--wide">
                                    <label for="res-q">Recherche</label>
                                    <input id="res-q" class="admin-input" type="search" name="q" maxlength="120"
                                           placeholder="Référence EVT-…, client, email ou événement…" value="<c:out value='${query}' />">
                                </div>
                                <div class="admin-field">
                                    <label for="res-event">Événement</label>
                                    <select id="res-event" class="admin-select" name="eventId">
                                        <option value="">Tous les événements</option>
                                        <c:forEach var="ev" items="${events}">
                                            <option value="${ev.id}" ${selectedEventId eq ev.id ? 'selected' : ''}>
                                                <c:out value="${ev.titre}" />
                                            </option>
                                        </c:forEach>
                                    </select>
                                </div>
                                <div class="admin-field">
                                    <label for="res-client">Client</label>
                                    <select id="res-client" class="admin-select" name="clientId">
                                        <option value="">Tous les clients</option>
                                        <c:forEach var="cl" items="${clients}">
                                            <option value="${cl.id}" ${selectedClientId eq cl.id ? 'selected' : ''}>
                                                <c:out value="${cl.nom}" /> (<c:out value="${cl.email}" />)
                                            </option>
                                        </c:forEach>
                                    </select>
                                </div>
                                <div class="admin-field">
                                    <label for="res-status">Statut</label>
                                    <select id="res-status" class="admin-select" name="statut">
                                        <option value="">Tous les statuts</option>
                                        <option value="CONFIRMEE" ${selectedStatus eq 'CONFIRMEE' ? 'selected' : ''}>Confirmée</option>
                                        <option value="ANNULEE" ${selectedStatus eq 'ANNULEE' ? 'selected' : ''}>Annulée</option>
                                    </select>
                                </div>
                                <div class="admin-field">
                                    <label for="res-source">Source</label>
                                    <select id="res-source" class="admin-select" name="source">
                                        <option value="">Toutes les sources</option>
                                        <option value="ONLINE" ${selectedSource eq 'ONLINE' ? 'selected' : ''}>En ligne</option>
                                        <option value="GUICHET" ${selectedSource eq 'GUICHET' ? 'selected' : ''}>Guichet</option>
                                        <option value="INVITATION" ${selectedSource eq 'INVITATION' ? 'selected' : ''}>Invitation</option>
                                    </select>
                                </div>
                                <div class="admin-field">
                                    <label for="res-priority">Priorité</label>
                                    <select id="res-priority" class="admin-select" name="priority">
                                        <option value="">Tous les niveaux</option>
                                        <c:forEach var="lv" items="${priorities}">
                                            <option value="${lv.name()}" ${selectedPriority eq lv.name() ? 'selected' : ''}>
                                                <c:out value="${lv.label}" />
                                            </option>
                                        </c:forEach>
                                    </select>
                                </div>
                                <div class="admin-field">
                                    <label for="res-cancel-state">État d’annulation</label>
                                    <select id="res-cancel-state" class="admin-select" name="cancelState">
                                        <option value="">Tous</option>
                                        <option value="PENDING" ${selectedCancelState eq 'PENDING' ? 'selected' : ''}>Demande en attente</option>
                                        <option value="CANCELLED" ${selectedCancelState eq 'CANCELLED' ? 'selected' : ''}>Réservation annulée</option>
                                        <option value="REJECTED" ${selectedCancelState eq 'REJECTED' ? 'selected' : ''}>Demande refusée</option>
                                        <option value="NONE" ${selectedCancelState eq 'NONE' ? 'selected' : ''}>Active sans demande</option>
                                    </select>
                                </div>
                                <div class="admin-field">
                                    <label for="res-from">Du</label>
                                    <input id="res-from" class="admin-input" type="date" name="dateFrom" value="<c:out value='${dateFrom}' />">
                                </div>
                                <div class="admin-field">
                                    <label for="res-to">Au</label>
                                    <input id="res-to" class="admin-input" type="date" name="dateTo" value="<c:out value='${dateTo}' />">
                                </div>
                                <div class="admin-toolbar-actions">
                                    <button class="button button-primary" type="submit">Filtrer</button>
                                    <a class="button client-secondary" href="${ctx}/admin/reservations">Réinitialiser</a>
                                </div>
                            </form>
                        </section>

                        <section class="admin-panel" aria-labelledby="res-list-title">
                            <div class="admin-panel-header">
                                <div>
                                    <h2 id="res-list-title">Réservations (${fn:length(reservations)})</h2>
                                    <p class="admin-panel-subtitle">
                                        ${confirmedCount} confirmée(s) (${totalPlaces} places) · ${cancelledCount} annulée(s)
                                    </p>
                                </div>
                            </div>

                            <c:choose>
                                <c:when test="${empty reservations}">
                                    <div class="admin-empty">
                                        <h3>Aucune réservation trouvée</h3>
                                        <p>Aucune réservation ne correspond aux critères sélectionnés.</p>
                                    </div>
                                </c:when>
                                <c:otherwise>
                                    <div class="admin-table-wrap">
                                        <table class="admin-table">
                                            <thead>
                                                <tr>
                                                    <th>Référence</th>
                                                    <th>Source</th>
                                                    <th>Priorité</th>
                                                    <th>Bénéficiaire</th>
                                                    <th>Événement</th>
                                                    <th>Date de réservation</th>
                                                    <th>Billets</th>
                                                    <th>Montant</th>
                                                    <th>Statut</th>
                                                    <th>Action</th>
                                                </tr>
                                            </thead>
                                            <tbody>
                                                <c:forEach var="res" items="${reservations}">
                                                    <tr>
                                                        <td><a class="admin-cell-title" href="${ctx}/admin/reservations/${res.id}">EVT-${res.id}</a></td>
                                                        <td>
                                                            <span class="admin-badge ${res.sourceCode eq 'INVITATION' ? 'admin-badge--INVITATION' : (res.sourceCode eq 'GUICHET' ? 'admin-badge--UTILISE' : 'admin-badge--BROUILLON')}"><c:out value="${res.sourceLabel}" /></span>
                                                            <c:if test="${not empty res.agentName}">
                                                                <span class="admin-cell-sub">Agent : <c:out value="${res.agentName}" /></span>
                                                            </c:if>
                                                            <c:if test="${res.invitationId gt 0}">
                                                                <span class="admin-cell-sub">Lien : <a class="client-link" href="${ctx}/admin/invitations/${res.invitationId}"><c:out value="${res.invitationLabel}" /></a></span>
                                                            </c:if>
                                                        </td>
                                                        <td>
                                                            <span class="admin-badge admin-badge--${res.priorityCode}"><c:out value="${res.priorityLabel}" /></span>
                                                            <span class="admin-cell-sub">${res.allocatedVipPlaces}V · ${res.allocatedPriorityPlaces}P · ${res.allocatedPublicPlaces}Pub</span>
                                                        </td>
                                                        <td>
                                                            <strong><c:out value="${res.clientName}" /></strong>
                                                            <span class="admin-cell-sub">
                                                                ${res.registeredClient ? 'Client inscrit' : 'Sans compte'}
                                                                <c:if test="${not empty res.clientEmail}"> · <c:out value="${res.clientEmail}" /></c:if>
                                                            </span>
                                                        </td>
                                                        <td>
                                                            <a class="admin-cell-title" href="${ctx}/admin/events/${res.eventId}"><c:out value="${res.eventTitle}" /></a>
                                                            <span class="admin-cell-sub"><c:out value="${res.eventCategory}" /> · <c:out value="${res.eventDateTime}" /></span>
                                                        </td>
                                                        <td><c:out value="${res.bookedAt}" /></td>
                                                        <td>${res.quantity}</td>
                                                        <td><strong><c:out value="${res.total}" /></strong></td>
                                                        <td>
                                                            <span class="admin-badge admin-badge--${res.statusCode}"><c:out value="${res.statusLabel}" /></span>
                                                            <c:if test="${res.cancellationRequestId gt 0}">
                                                                <span class="admin-cell-sub">
                                                                    <a class="client-link" href="${ctx}/admin/cancellations/${res.cancellationRequestId}">ANN-${res.cancellationRequestId} · <c:out value="${res.cancellationStatusLabel}" /></a>
                                                                </span>
                                                            </c:if>
                                                        </td>
                                                        <td>
                                                            <a class="button client-secondary admin-btn-sm" href="${ctx}/admin/reservations/${res.id}">Détails</a>
                                                        </td>
                                                    </tr>
                                                </c:forEach>
                                            </tbody>
                                        </table>
                                    </div>
                                </c:otherwise>
                            </c:choose>
                        </section>
                    </div>
                </div>
            </div>
        </div>
    </main>
    <%@ include file="/WEB-INF/views/fragments/footer.jspf" %>
</body>
</html>
