<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<c:set var="ctx" value="${pageContext.request.contextPath}" />
<c:set var="pageTitle" value="Gestion des annulations" />
<!doctype html>
<html lang="fr">
<head>
    <%@ include file="/WEB-INF/views/fragments/admin-head.jspf" %>
</head>
<%@ include file="/WEB-INF/views/fragments/admin-layout-start.jspf" %>
        <header class="admin-page-heading">
            <div class="admin-page-heading-inner">
                <div>
                    <h1>Annulations et remboursements</h1>
                    <p>Traitez les demandes en attente, consultez l’historique automatique/administratif et suivez les montants théoriquement remboursables.</p>
                </div>
                <a class="button button-outline" href="${ctx}/admin/rules">Règles d’annulation</a>
            </div>
        </header>

                    <div class="admin-main">
                        <%@ include file="/WEB-INF/views/fragments/admin-alerts.jspf" %>
                        <nav class="admin-section-nav" aria-label="Suivi des annulations">
                            <a href="${ctx}/admin/cancellations" ${empty selectedStatus ? 'aria-current="page"' : ''}>Toutes les demandes</a>
                            <c:forEach var="state" items="${['PENDING', 'APPROVED', 'REJECTED']}">
                                <a href="${ctx}/admin/cancellations?status=${state}" ${selectedStatus eq state ? 'aria-current="page"' : ''}>
                                    ${state eq 'PENDING' ? 'En attente' : (state eq 'APPROVED' ? 'Acceptées' : 'Refusées')}
                                </a>
                            </c:forEach>
                            <a href="${ctx}/admin/reservations?statut=ANNULEE">Réservations annulées</a>
                        </nav>

                        <section aria-label="Indicateurs d’annulation">
                            <div class="admin-kpis">
                                <article class="admin-kpi admin-kpi--gold">
                                    <div class="admin-kpi-top">
                                        <span class="admin-kpi-label">Demandes en attente</span>
                                        <span class="admin-kpi-icon" aria-hidden="true">◔</span>
                                    </div>
                                    <p class="admin-kpi-value">${kpi.pendingCount}</p>
                                    <span class="admin-kpi-meta">Places encore réservées jusqu’à décision</span>
                                </article>

                                <article class="admin-kpi">
                                    <div class="admin-kpi-top">
                                        <span class="admin-kpi-label">Annulations acceptées</span>
                                        <span class="admin-kpi-icon" aria-hidden="true">✓</span>
                                    </div>
                                    <p class="admin-kpi-value">${kpi.approvedCount}</p>
                                    <span class="admin-kpi-meta">${kpi.releasedPlacesCount} place(s) libérée(s) · ${kpi.rejectedCount} refusée(s)</span>
                                </article>

                                <article class="admin-kpi admin-kpi--coral">
                                    <div class="admin-kpi-top">
                                        <span class="admin-kpi-label">Montants théoriques</span>
                                        <span class="admin-kpi-icon" aria-hidden="true">◇</span>
                                    </div>
                                    <p class="admin-kpi-value" style="font-size:clamp(1.25rem, 2.2vw, 1.7rem);"><c:out value="${totalRefundableFormatted}" /></p>
                                    <span class="admin-kpi-meta">Suivi administratif (sans passerelle bancaire)</span>
                                </article>

                                <article class="admin-kpi">
                                    <div class="admin-kpi-top">
                                        <span class="admin-kpi-label">Remboursements à traiter</span>
                                        <span class="admin-kpi-icon" aria-hidden="true">▤</span>
                                    </div>
                                    <p class="admin-kpi-value">${kpi.pendingRefundsCount}</p>
                                    <span class="admin-kpi-meta"><c:out value="${pendingRefundableFormatted}" /> à traiter · ${kpi.manuallyProcessedRefundsCount} déclaré(s)</span>
                                </article>
                            </div>
                        </section>

                        <section class="admin-panel" aria-label="Filtrer les demandes et annulations">
                            <form class="admin-toolbar" method="get" action="${ctx}/admin/cancellations">
                                <div class="admin-field admin-field--wide">
                                    <label for="cancel-q">Recherche</label>
                                    <input id="cancel-q" class="admin-input" type="search" name="q" maxlength="120"
                                           placeholder="ANN-…, EVT-…, client, email ou événement…" value="<c:out value='${query}' />">
                                </div>
                                <div class="admin-field">
                                    <label for="cancel-event">Événement</label>
                                    <select id="cancel-event" class="admin-select" name="eventId">
                                        <option value="">Tous les événements</option>
                                        <c:forEach var="ev" items="${events}">
                                            <option value="${ev.id}" ${selectedEventId eq ev.id ? 'selected' : ''}>
                                                <c:out value="${ev.titre}" />
                                            </option>
                                        </c:forEach>
                                    </select>
                                </div>
                                <div class="admin-field">
                                    <label for="cancel-status">Statut demande</label>
                                    <select id="cancel-status" class="admin-select" name="status">
                                        <option value="">Tous les statuts</option>
                                        <c:forEach var="st" items="${statuses}">
                                            <option value="${st.name()}" ${selectedStatus eq st.name() ? 'selected' : ''}>
                                                <c:out value="${st.label}" />
                                            </option>
                                        </c:forEach>
                                    </select>
                                </div>
                                <div class="admin-field">
                                    <label for="cancel-mode">Mode</label>
                                    <select id="cancel-mode" class="admin-select" name="mode">
                                        <option value="">Tous les modes</option>
                                        <c:forEach var="m" items="${modes}">
                                            <option value="${m.name()}" ${selectedMode eq m.name() ? 'selected' : ''}>
                                                <c:out value="${m.label}" />
                                            </option>
                                        </c:forEach>
                                    </select>
                                </div>
                                <div class="admin-field">
                                    <label for="cancel-source">Canal</label>
                                    <select id="cancel-source" class="admin-select" name="source">
                                        <option value="">Tous les canaux</option>
                                        <c:forEach var="src" items="${sources}">
                                            <option value="${src.name()}" ${selectedSource eq src.name() ? 'selected' : ''}>
                                                ${src.name() eq 'ONLINE' ? 'En ligne' : (src.name() eq 'GUICHET' ? 'Guichet' : 'Invitation')}
                                            </option>
                                        </c:forEach>
                                    </select>
                                </div>
                                <div class="admin-field">
                                    <label for="cancel-refund">Remboursement théorique</label>
                                    <select id="cancel-refund" class="admin-select" name="refundStatus">
                                        <option value="">Tous les états</option>
                                        <c:forEach var="rs" items="${refundStatuses}">
                                            <option value="${rs.name()}" ${selectedRefundStatus eq rs.name() ? 'selected' : ''}>
                                                <c:out value="${rs.label}" />
                                            </option>
                                        </c:forEach>
                                    </select>
                                </div>
                                <div class="admin-field">
                                    <label for="cancel-from">Du</label>
                                    <input id="cancel-from" class="admin-input" type="date" name="dateFrom" value="<c:out value='${dateFrom}' />">
                                </div>
                                <div class="admin-field">
                                    <label for="cancel-to">Au</label>
                                    <input id="cancel-to" class="admin-input" type="date" name="dateTo" value="<c:out value='${dateTo}' />">
                                </div>
                                <div class="admin-toolbar-actions">
                                    <button class="button button-primary" type="submit">Filtrer</button>
                                    <a class="button client-secondary" href="${ctx}/admin/cancellations">Réinitialiser</a>
                                </div>
                            </form>
                        </section>

                        <section class="admin-panel" aria-labelledby="cancel-list-title">
                            <div class="admin-panel-header">
                                <div>
                                    <h2 id="cancel-list-title">Demandes et décisions d’annulation (${pageTotal})</h2>
                                    <p class="admin-panel-subtitle">Les montants remboursables affichés constituent un suivi administratif théorique (aucun paiement réel n’est exécuté automatiquement).</p>
                                </div>
                            </div>

                            <c:choose>
                                <c:when test="${empty requests}">
                                    <div class="admin-empty">
                                        <h3>Aucune demande d’annulation trouvée</h3>
                                        <p>Aucune demande ou décision ne correspond aux critères sélectionnés.</p>
                                    </div>
                                </c:when>
                                <c:otherwise>
                                    <div class="admin-table-wrap">
                                        <table class="admin-table">
                                            <thead>
                                                <tr>
                                                    <th>Dossier</th>
                                                    <th>Réservation &amp; Canal</th>
                                                    <th>Bénéficiaire</th>
                                                    <th>Événement</th>
                                                    <th>Mode &amp; Statut</th>
                                                    <th>Suivi remboursement</th>
                                                    <th>Action</th>
                                                </tr>
                                            </thead>
                                            <tbody>
                                                <c:forEach var="item" items="${requests}">
                                                    <tr>
                                                        <td>
                                                            <a class="admin-cell-title" href="${ctx}/admin/cancellations/${item.id}">ANN-${item.id}</a>
                                                            <span class="admin-cell-sub"><c:out value="${item.createdAt}" /></span>
                                                        </td>
                                                        <td>
                                                            <a class="admin-cell-title" href="${ctx}/admin/reservations/${item.reservationId}">EVT-${item.reservationId}</a>
                                                            <span class="admin-cell-sub">${item.quantity} billet(s) · <c:out value="${item.sourceLabel}" /> · <c:out value="${item.priorityLabel}" /></span>
                                                        </td>
                                                        <td>
                                                            <strong><c:out value="${item.beneficiaryName}" /></strong>
                                                            <c:if test="${not empty item.beneficiaryEmail}">
                                                                <span class="admin-cell-sub"><c:out value="${item.beneficiaryEmail}" /></span>
                                                            </c:if>
                                                        </td>
                                                        <td>
                                                            <a class="admin-cell-title" href="${ctx}/admin/events/${item.eventId}"><c:out value="${item.eventTitle}" /></a>
                                                            <span class="admin-cell-sub"><c:out value="${item.eventStatusLabel}" /> · <c:out value="${item.eventDateTime}" /></span>
                                                        </td>
                                                        <td>
                                                            <span class="admin-badge admin-badge--${item.statusCode}"><c:out value="${item.statusLabel}" /></span>
                                                            <span class="admin-cell-sub"><c:out value="${item.modeLabel}" /></span>
                                                        </td>
                                                        <td>
                                                            <span class="admin-badge admin-badge--${item.refundStatusCode}"><c:out value="${item.refundStatusLabel}" /></span>
                                                            <span class="admin-cell-sub"><c:out value="${item.refundableAmount}" /> (${item.appliedRefundPercent}% de <c:out value="${item.initialAmount}" />)</span>
                                                        </td>
                                                        <td>
                                                            <a class="button client-secondary admin-btn-sm" href="${ctx}/admin/cancellations/${item.id}">
                                                                ${item.statusCode eq 'PENDING' ? 'Traiter' : 'Détails'}
                                                            </a>
                                                        </td>
                                                    </tr>
                                                </c:forEach>
                                            </tbody>
                                        </table>
                                    </div>
                                </c:otherwise>
                            </c:choose>
                            <%@ include file="/WEB-INF/views/fragments/admin-pagination.jspf" %>
                        </section>
                    </div>
<%@ include file="/WEB-INF/views/fragments/admin-layout-end.jspf" %>
</html>
