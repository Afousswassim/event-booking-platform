<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="ctx" value="${pageContext.request.contextPath}" />
<c:set var="pageTitle" value="Espace agent" />
<!doctype html>
<html lang="fr">
<head>
    <%@ include file="/WEB-INF/views/fragments/admin-head.jspf" %>
</head>
<%@ include file="/WEB-INF/views/fragments/admin-layout-start.jspf" %>
        <header class="admin-page-heading">
            <div class="admin-page-heading-inner">
                <div>
                    <h1>Tableau de bord</h1>
                </div>
                <div class="action-row">
                    <a class="button button-outline" href="${ctx}/agent/tickets">Valider un billet</a>
                </div>
            </div>
        </header>

        <div class="admin-main">
            <%@ include file="/WEB-INF/views/fragments/admin-alerts.jspf" %>

            <section aria-label="Indicateurs du guichet">
                <div class="admin-kpis">
                    <article class="admin-kpi">
                        <div class="admin-kpi-top">
                            <span class="admin-kpi-label">Billets distribués</span>
                            <span class="admin-kpi-icon" aria-hidden="true"><svg class="admin-icon"><use href="#admin-icon-reservations" /></svg></span>
                        </div>
                        <p class="admin-kpi-value">${snapshot.ticketsDistributedTotal}</p>
                    </article>

                    <article class="admin-kpi admin-kpi--gold">
                        <div class="admin-kpi-top">
                            <span class="admin-kpi-label">Distribués aujourd’hui</span>
                            <span class="admin-kpi-icon" aria-hidden="true"><svg class="admin-icon"><use href="#admin-icon-events" /></svg></span>
                        </div>
                        <p class="admin-kpi-value">${snapshot.ticketsDistributedToday}</p>
                    </article>

                    <article class="admin-kpi admin-kpi--blue">
                        <div class="admin-kpi-top">
                            <span class="admin-kpi-label">Opérations réalisées</span>
                            <span class="admin-kpi-icon" aria-hidden="true"><svg class="admin-icon"><use href="#admin-icon-distributions" /></svg></span>
                        </div>
                        <p class="admin-kpi-value">${snapshot.operationsCount}</p>
                    </article>

                    <article class="admin-kpi admin-kpi--coral">
                        <div class="admin-kpi-top">
                            <span class="admin-kpi-label">Guichets ouverts</span>
                            <span class="admin-kpi-icon" aria-hidden="true"><svg class="admin-icon"><use href="#admin-icon-counter" /></svg></span>
                        </div>
                        <p class="admin-kpi-value">${snapshot.openCounterEventsCount}</p>
                    </article>
                </div>
            </section>

            <c:set var="eventCards" value="${counterEvents}" />
            <%@ include file="/WEB-INF/views/fragments/admin-event-cards.jspf" %>

            <section class="admin-panel" aria-labelledby="recent-dist-title">
                <div class="admin-panel-header">
                    <div>
                        <h2 id="recent-dist-title">Distributions récentes</h2>
                        <p class="admin-panel-subtitle">Vos dernières opérations au guichet</p>
                    </div>
                    <a class="client-link" href="${ctx}/agent/distributions">Tout l’historique</a>
                </div>

                <c:choose>
                    <c:when test="${empty recentDistributions}">
                        <div class="admin-empty">
                            <h3>Aucune distribution enregistrée</h3>
                            <p>Les billets remis depuis votre guichet apparaîtront ici.</p>
                        </div>
                    </c:when>
                    <c:otherwise>
                        <div class="admin-table-wrap">
                            <table class="admin-table">
                                <thead>
                                    <tr>
                                        <th>Référence</th>
                                        <th>Bénéficiaire</th>
                                        <th>Événement</th>
                                        <th>Billets</th>
                                        <th>Statut</th>
                                        <th>Action</th>
                                    </tr>
                                </thead>
                                <tbody>
                                    <c:forEach var="dist" items="${recentDistributions}">
                                        <tr>
                                            <td>
                                                <a class="admin-cell-title" href="${ctx}/agent/distributions/${dist.id}">EVT-${dist.id}</a>
                                                <span class="admin-cell-sub"><c:out value="${dist.distributedAt}" /></span>
                                            </td>
                                            <td>
                                                <strong><c:out value="${dist.beneficiaryName}" /></strong>
                                                <span class="admin-cell-sub">${dist.registeredClient ? 'Compte client' : 'Sans compte'}</span>
                                            </td>
                                            <td><c:out value="${dist.eventTitle}" /></td>
                                            <td>${dist.quantity}</td>
                                            <td><span class="admin-badge admin-badge--${dist.statusCode}"><c:out value="${dist.statusLabel}" /></span></td>
                                            <td>
                                                <a class="button client-secondary admin-btn-sm" href="${ctx}/agent/distributions/${dist.id}">Billets &amp; QR</a>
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
<%@ include file="/WEB-INF/views/fragments/admin-layout-end.jspf" %>
</html>
