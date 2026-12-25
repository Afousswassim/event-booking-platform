<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="ctx" value="${pageContext.request.contextPath}" />
<c:set var="pageTitle" value="Tableau de bord administrateur" />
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
                <a class="button client-secondary" href="${ctx}/admin/cancellations?status=PENDING">Annulations en attente <strong>${cancellations.pendingRequests}</strong></a>
            </div>
        </header>

        <div class="admin-main">
            <%@ include file="/WEB-INF/views/fragments/admin-alerts.jspf" %>

            <section aria-label="Indicateurs clés">
                <div class="admin-kpis">
                    <article class="admin-kpi">
                        <div class="admin-kpi-top">
                            <span class="admin-kpi-label">Événements</span>
                            <span class="admin-kpi-icon" aria-hidden="true"><svg class="admin-icon"><use href="#admin-icon-events" /></svg></span>
                        </div>
                        <p class="admin-kpi-value">${snapshot.totalEvents}</p>
                        <span class="admin-kpi-meta">${snapshot.publishedEvents} publiés · ${upcomingCount} à venir</span>
                    </article>

                    <article class="admin-kpi admin-kpi--blue">
                        <div class="admin-kpi-top">
                            <span class="admin-kpi-label">Réservations</span>
                            <span class="admin-kpi-icon" aria-hidden="true"><svg class="admin-icon"><use href="#admin-icon-reservations" /></svg></span>
                        </div>
                        <p class="admin-kpi-value">${snapshot.totalReservations}</p>
                        <span class="admin-kpi-meta">${snapshot.onlineReservations} en ligne · ${snapshot.counterDistributions} guichet · ${snapshot.invitationReservations} invit.</span>
                    </article>

                    <article class="admin-kpi admin-kpi--gold">
                        <div class="admin-kpi-top">
                            <span class="admin-kpi-label">Billets générés</span>
                            <span class="admin-kpi-icon" aria-hidden="true"><svg class="admin-icon"><use href="#admin-icon-tickets" /></svg></span>
                        </div>
                        <p class="admin-kpi-value">${snapshot.totalTickets}</p>
                        <span class="admin-kpi-meta">${snapshot.usedTickets} utilisés</span>
                    </article>

                    <article class="admin-kpi admin-kpi--coral">
                        <div class="admin-kpi-top">
                            <span class="admin-kpi-label">Clients inscrits</span>
                            <span class="admin-kpi-icon" aria-hidden="true"><svg class="admin-icon"><use href="#admin-icon-user" /></svg></span>
                        </div>
                        <p class="admin-kpi-value">${snapshot.totalClients}</p>
                    </article>
                </div>
            </section>

            <section class="admin-analysis" aria-label="Activité de la billetterie">
                <article class="admin-panel">
                    <div class="admin-panel-header">
                        <h2>Réservations par mois</h2>
                        <span class="admin-period">6 derniers mois</span>
                    </div>
                    <ol class="admin-histogram">
                        <c:forEach var="month" items="${trend}">
                            <li>
                                <div class="admin-histogram-track" style="--bar: ${100 * month.count / trendMax}%">
                                    <span class="admin-histogram-bar"></span>
                                    <strong>${month.count}</strong>
                                </div>
                                <span><c:out value="${month.label}" /></span>
                            </li>
                        </c:forEach>
                    </ol>
                </article>
                <article class="admin-panel">
                    <div class="admin-panel-header"><h2>Remplissage</h2></div>
                    <div class="admin-capacity">
                        <c:set var="fill" value="${snapshot.totalCapacity gt 0 ? 100 * snapshot.totalReservedPlaces / snapshot.totalCapacity : 0}" />
                        <c:set var="fillLabel" value="${fill gt 0 and fill lt 1 ? '< 1 %' : snapshot.globalFillRatePercent += ' %'}" />
                        <div class="admin-fill-ring" role="img" aria-label="Remplissage : <c:out value='${fillLabel}' />" style="--fill: ${fill}%">
                            <strong><c:out value="${fillLabel}" /></strong>
                        </div>
                        <dl>
                            <div><dt>Places réservées</dt><dd>${snapshot.totalReservedPlaces}</dd></div>
                            <div><dt>Capacité publiée</dt><dd>${snapshot.totalCapacity}</dd></div>
                        </dl>
                    </div>
                </article>
            </section>

            <c:set var="eventCards" value="${upcomingEvents}" />
            <%@ include file="/WEB-INF/views/fragments/admin-event-cards.jspf" %>

            <section class="admin-analysis admin-analysis-secondary" aria-label="Détail des réservations">
                <article class="admin-panel">
                    <div class="admin-panel-header"><h2>Réservations récentes</h2><a href="${ctx}/admin/reservations">Toutes</a></div>
                    <c:if test="${empty recentReservations}"><p class="admin-empty">Aucune réservation.</p></c:if>
                    <ul class="admin-dashboard-list">
                        <c:forEach var="res" items="${recentReservations}">
                            <li>
                                <div>
                                    <a class="admin-cell-title" href="${ctx}/admin/reservations/${res.id}"><c:out value="${res.eventTitle}" /></a>
                                    <small><c:out value="${res.clientName}" /> · ${res.sourceLabel} · ${res.quantity} billet(s)</small>
                                </div>
                                <span class="admin-badge admin-badge--${res.statusCode}">${res.statusLabel}</span>
                            </li>
                        </c:forEach>
                    </ul>
                </article>
                <c:set var="chartTitle" value="Réservations par canal" />
                <c:set var="chartValues" value="${channels}" />
                <c:set var="chartMax" value="${channelsMax}" />
                <%@ include file="/WEB-INF/views/fragments/admin-chart.jspf" %>
            </section>
        </div>
<%@ include file="/WEB-INF/views/fragments/admin-layout-end.jspf" %>
</html>
