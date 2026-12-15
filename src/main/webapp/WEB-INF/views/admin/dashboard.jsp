<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="ctx" value="${pageContext.request.contextPath}" />
<c:set var="pageTitle" value="Tableau de bord administrateur" />
<!doctype html>
<html lang="fr">
<head>
    <%@ include file="/WEB-INF/views/fragments/head.jspf" %>
    <link rel="stylesheet" href="${ctx}/css/client.css">
    <link rel="stylesheet" href="${ctx}/css/admin.css">
    <script defer src="${ctx}/js/admin.js"></script>
</head>
<body class="site-page">
    <%@ include file="/WEB-INF/views/fragments/header.jspf" %>
    <main id="main-content">
        <header class="client-hero admin-hero">
            <div class="site-container client-hero-content">
                <div>
                    <p class="site-kicker">Espace administrateur</p>
                    <h1>Pilotage d’Evently.</h1>
                    <p>Suivez l’activité de la plateforme en temps réel : événements, réservations, billets et remplissage.</p>
                </div>
                <a class="button button-primary" href="${ctx}/admin/events/new">+ Nouvel événement</a>
            </div>
        </header>

        <div class="client-surface">
            <div class="site-container admin-content">
                <div class="admin-shell">
                    <%@ include file="/WEB-INF/views/fragments/admin-sidebar.jspf" %>

                    <div class="admin-main">
                        <%@ include file="/WEB-INF/views/fragments/admin-alerts.jspf" %>

                        <section aria-label="Indicateurs clés">
                            <div class="admin-kpis">
                                <article class="admin-kpi">
                                    <div class="admin-kpi-top">
                                        <span class="admin-kpi-label">Événements</span>
                                        <span class="admin-kpi-icon" aria-hidden="true">✳</span>
                                    </div>
                                    <p class="admin-kpi-value">${snapshot.totalEvents}</p>
                                    <span class="admin-kpi-meta">${snapshot.publishedEvents} publiés · ${snapshot.draftEvents} brouillons</span>
                                </article>

                                <article class="admin-kpi">
                                    <div class="admin-kpi-top">
                                        <span class="admin-kpi-label">Réservations</span>
                                        <span class="admin-kpi-icon" aria-hidden="true">▦</span>
                                    </div>
                                    <p class="admin-kpi-value">${snapshot.totalReservations}</p>
                                    <span class="admin-kpi-meta">${snapshot.onlineReservations} en ligne · ${snapshot.counterDistributions} guichet · ${snapshot.invitationReservations} invit.</span>
                                </article>

                                <article class="admin-kpi admin-kpi--gold">
                                    <div class="admin-kpi-top">
                                        <span class="admin-kpi-label">Billets générés</span>
                                        <span class="admin-kpi-icon" aria-hidden="true">◇</span>
                                    </div>
                                    <p class="admin-kpi-value">${snapshot.totalTickets}</p>
                                    <span class="admin-kpi-meta">${snapshot.onlineTickets} ligne · ${snapshot.counterTickets} guichet · ${snapshot.invitationTickets} invit. (${snapshot.usedTickets} util.)</span>
                                </article>

                                <article class="admin-kpi admin-kpi--coral">
                                    <div class="admin-kpi-top">
                                        <span class="admin-kpi-label">Clients inscrits</span>
                                        <span class="admin-kpi-icon" aria-hidden="true">◎</span>
                                    </div>
                                    <p class="admin-kpi-value">${snapshot.totalClients}</p>
                                    <span class="admin-kpi-meta">Taux de remplissage global : ${snapshot.globalFillRatePercent}%</span>
                                </article>
                            </div>
                        </section>

                        <section class="admin-grid-2" aria-label="Répartition analytique">
                            <article class="admin-panel">
                                <div class="admin-panel-header">
                                    <div>
                                        <h2>Taux de remplissage &amp; réservations</h2>
                                        <p class="admin-panel-subtitle">${snapshot.totalReservedPlaces} / ${snapshot.totalCapacity} places réservées sur les événements publiés</p>
                                    </div>
                                </div>
                                <div class="admin-chart-row">
                                    <svg class="admin-donut" viewBox="0 0 36 36" role="img" aria-label="Taux de confirmation des réservations : ${confirmedShare}%">
                                        <circle cx="18" cy="18" r="15.9155" fill="none" stroke="#eeeaff" stroke-width="4" />
                                        <circle cx="18" cy="18" r="15.9155" fill="none" stroke="#5145E8" stroke-width="4"
                                                stroke-dasharray="${confirmedShare} ${100 - confirmedShare}" stroke-dashoffset="25" stroke-linecap="round" />
                                        <text x="18" y="19.5" text-anchor="middle" font-size="7.2" font-weight="800" fill="#0B1029">${snapshot.globalFillRatePercent}%</text>
                                    </svg>
                                    <ul class="admin-legend">
                                        <li>
                                            <span class="admin-legend-key"><span class="admin-dot admin-dot--violet"></span>Réservations confirmées</span>
                                            <strong>${snapshot.confirmedReservations} (${confirmedShare}%)</strong>
                                        </li>
                                        <li>
                                            <span class="admin-legend-key"><span class="admin-dot admin-dot--coral"></span>Réservations annulées</span>
                                            <strong>${snapshot.cancelledReservations}</strong>
                                        </li>
                                        <li>
                                            <span class="admin-legend-key"><span class="admin-dot admin-dot--gold"></span>Catégories actives</span>
                                            <strong>${snapshot.totalCategories}</strong>
                                        </li>
                                        <li>
                                            <span class="admin-legend-key"><span class="admin-dot admin-dot--violet"></span>Invitations actives / util.</span>
                                            <strong>${snapshot.activeInvitations} / ${snapshot.totalInvitations} (${snapshot.totalInvitationUses} util.)</strong>
                                        </li>
                                        <li>
                                            <span class="admin-legend-key"><span class="admin-dot admin-dot--gold"></span>Places protégées restantes</span>
                                            <strong>${snapshot.protectedVipRemainingTotal} VIP · ${snapshot.protectedPriorityRemainingTotal} Prio</strong>
                                        </li>
                                    </ul>
                                </div>
                            </article>

                            <article class="admin-panel">
                                <div class="admin-panel-header">
                                    <div>
                                        <h2>Cycle de vie des billets</h2>
                                        <p class="admin-panel-subtitle">Répartition en temps réel des billets émis</p>
                                    </div>
                                </div>
                                <div class="admin-chart-row">
                                    <svg class="admin-donut" viewBox="0 0 36 36" role="img" aria-label="Part des billets utilisés : ${usedTicketShare}%">
                                        <circle cx="18" cy="18" r="15.9155" fill="none" stroke="#eeeaff" stroke-width="4" />
                                        <circle cx="18" cy="18" r="15.9155" fill="none" stroke="#5145E8" stroke-width="4"
                                                stroke-dasharray="${validTicketShare} ${100 - validTicketShare}" stroke-dashoffset="25" />
                                        <circle cx="18" cy="18" r="15.9155" fill="none" stroke="#F4856B" stroke-width="4"
                                                stroke-dasharray="${usedTicketShare} ${100 - usedTicketShare}" stroke-dashoffset="${25 - validTicketShare}" />
                                        <text x="18" y="19.5" text-anchor="middle" font-size="7.2" font-weight="800" fill="#0B1029">${snapshot.totalTickets}</text>
                                    </svg>
                                    <ul class="admin-legend">
                                        <li>
                                            <span class="admin-legend-key"><span class="admin-dot admin-dot--violet"></span>Billets valides</span>
                                            <strong>${snapshot.validTickets}</strong>
                                        </li>
                                        <li>
                                            <span class="admin-legend-key"><span class="admin-dot admin-dot--coral"></span>Billets utilisés</span>
                                            <strong>${snapshot.usedTickets} (${usedTicketShare}%)</strong>
                                        </li>
                                        <li>
                                            <span class="admin-legend-key"><span class="admin-dot admin-dot--muted"></span>Billets annulés</span>
                                            <strong>${snapshot.cancelledTickets}</strong>
                                        </li>
                                        <li>
                                            <span class="admin-legend-key"><span class="admin-dot admin-dot--violet"></span>Réservations par priorité</span>
                                            <strong>${snapshot.vipReservations} VIP · ${snapshot.priorityReservations} Prio · ${snapshot.standardReservations} Std</strong>
                                        </li>
                                        <li>
                                            <span class="admin-legend-key"><span class="admin-dot admin-dot--gold"></span>Billets par priorité</span>
                                            <strong>${snapshot.vipTickets} VIP · ${snapshot.priorityTickets} Prio · ${snapshot.standardTickets} Std</strong>
                                        </li>
                                    </ul>
                                </div>
                            </article>
                        </section>

                        <section class="admin-panel" aria-label="Suivi des annulations et remboursements">
                            <div class="admin-panel-header">
                                <div>
                                    <h2>Annulations &amp; suivi administratif des remboursements</h2>
                                    <p class="admin-panel-subtitle">Les montants remboursables sont calculés à titre théorique sur les tarifs historiques (sans transaction bancaire réelle).</p>
                                </div>
                                <a class="button ${cancellations.pendingRequests gt 0 ? 'button-primary' : 'client-secondary'} admin-btn-sm" href="${ctx}/admin/cancellations${cancellations.pendingRequests gt 0 ? '?status=PENDING' : ''}">
                                    <c:choose>
                                        <c:when test="${cancellations.pendingRequests gt 0}">Traiter les demandes (${cancellations.pendingRequests})</c:when>
                                        <c:otherwise>Gérer les annulations</c:otherwise>
                                    </c:choose>
                                </a>
                            </div>
                            <dl class="admin-meta-grid">
                                <div><dt>Demandes en attente</dt><dd><strong>${cancellations.pendingRequests}</strong> (${cancellations.rejectedRequests} refusée(s))</dd></div>
                                <div><dt>Annulations confirmées</dt><dd><strong>${cancellations.approvedCancellations}</strong> (${cancellations.releasedPlaces} place(s) libérée(s))</dd></div>
                                <div><dt>Par canal</dt><dd>${cancellations.approvedOnline} en ligne · ${cancellations.approvedCounter} guichet · ${cancellations.approvedInvitation} invit.</dd></div>
                                <div><dt>Montant théorique total / à traiter</dt><dd><c:out value="${totalRefundableFormatted}" /> · <strong><c:out value="${pendingRefundableFormatted}" /></strong> (${cancellations.pendingRefundsCount} dossier(s))</dd></div>
                            </dl>
                        </section>

                        <section class="admin-grid-2" aria-label="Activité récente et prochaines sorties">
                            <article class="admin-panel">
                                <div class="admin-panel-header">
                                    <h2>Événements à venir</h2>
                                    <a class="client-link" href="${ctx}/admin/events">Tout voir</a>
                                </div>
                                <c:choose>
                                    <c:when test="${empty upcomingEvents}">
                                        <div class="admin-empty">
                                            <h3>Aucun événement publié à venir</h3>
                                            <p>Créez ou publiez un événement pour l’ouvrir aux réservations.</p>
                                        </div>
                                    </c:when>
                                    <c:otherwise>
                                        <div class="admin-table-wrap">
                                            <table class="admin-table">
                                                <thead>
                                                    <tr>
                                                        <th>Événement</th>
                                                        <th>Date</th>
                                                        <th>Remplissage</th>
                                                    </tr>
                                                </thead>
                                                <tbody>
                                                    <c:forEach var="ev" items="${upcomingEvents}">
                                                        <tr>
                                                            <td>
                                                                <a class="admin-cell-title" href="${ctx}/admin/events/${ev.id}"><c:out value="${ev.title}" /></a>
                                                                <span class="admin-cell-sub"><c:out value="${ev.category}" /> · <c:out value="${ev.venue}" /></span>
                                                            </td>
                                                            <td>
                                                                <span><c:out value="${ev.date}" /></span>
                                                                <span class="admin-cell-sub"><c:out value="${ev.time}" /></span>
                                                            </td>
                                                            <td>
                                                                <div class="admin-progress">
                                                                    <div class="admin-progress-track">
                                                                        <div class="admin-progress-fill ${ev.fillRate ge 80 ? 'admin-progress-fill--high' : ''}" style="width: ${ev.fillRate}%"></div>
                                                                    </div>
                                                                    <span class="admin-progress-label">${ev.reservedPlaces}/${ev.capacity} (${ev.fillRate}%)</span>
                                                                </div>
                                                            </td>
                                                        </tr>
                                                    </c:forEach>
                                                </tbody>
                                            </table>
                                        </div>
                                    </c:otherwise>
                                </c:choose>
                            </article>

                            <article class="admin-panel">
                                <div class="admin-panel-header">
                                    <h2>Réservations récentes</h2>
                                    <a class="client-link" href="${ctx}/admin/reservations">Tout voir</a>
                                </div>
                                <c:choose>
                                    <c:when test="${empty recentReservations}">
                                        <div class="admin-empty">
                                            <h3>Aucune réservation enregistrée</h3>
                                            <p>Les réservations effectuées par les clients apparaîtront ici.</p>
                                        </div>
                                    </c:when>
                                    <c:otherwise>
                                        <div class="admin-table-wrap">
                                            <table class="admin-table">
                                                <thead>
                                                    <tr>
                                                        <th>Réf.</th>
                                                        <th>Client &amp; Événement</th>
                                                        <th>Montant</th>
                                                        <th>Statut</th>
                                                    </tr>
                                                </thead>
                                                <tbody>
                                                    <c:forEach var="res" items="${recentReservations}">
                                                        <tr>
                                                            <td>
                                                                <a class="admin-cell-title" href="${ctx}/admin/reservations/${res.id}">EVT-${res.id}</a>
                                                                <span class="admin-cell-sub">${res.quantity} ${res.quantity eq 1 ? 'billet' : 'billets'}</span>
                                                            </td>
                                                            <td>
                                                                <strong><c:out value="${res.clientName}" /></strong>
                                                                <span class="admin-cell-sub"><c:out value="${res.eventTitle}" /></span>
                                                            </td>
                                                            <td><strong><c:out value="${res.total}" /></strong></td>
                                                            <td><span class="admin-badge admin-badge--${res.statusCode}"><c:out value="${res.statusLabel}" /></span></td>
                                                        </tr>
                                                    </c:forEach>
                                                </tbody>
                                            </table>
                                        </div>
                                    </c:otherwise>
                                </c:choose>
                            </article>
                        </section>

                        <section class="admin-panel" aria-labelledby="event-stats-title">
                            <div class="admin-panel-header">
                                <div>
                                    <h2 id="event-stats-title">Statistiques par événement</h2>
                                    <p class="admin-panel-subtitle">Capacité, places réservées, billets scannés et chiffre d’affaires estimé</p>
                                </div>
                                <a class="button client-secondary admin-btn-sm" href="${ctx}/admin/events">Gérer les événements</a>
                            </div>
                            <c:choose>
                                <c:when test="${empty eventStats}">
                                    <div class="admin-empty">
                                        <h3>Aucun événement créé</h3>
                                        <p>Ajoutez un premier événement pour suivre ses performances.</p>
                                    </div>
                                </c:when>
                                <c:otherwise>
                                    <div class="admin-table-wrap">
                                        <table class="admin-table">
                                            <thead>
                                                <tr>
                                                    <th>Événement</th>
                                                    <th>Statut</th>
                                                    <th>Places</th>
                                                    <th>Remplissage</th>
                                                    <th>Billets (utilisés / générés)</th>
                                                    <th>Revenu estimé</th>
                                                </tr>
                                            </thead>
                                            <tbody>
                                                <c:forEach var="ev" items="${eventStats}">
                                                    <tr>
                                                        <td>
                                                            <a class="admin-cell-title" href="${ctx}/admin/events/${ev.id}"><c:out value="${ev.title}" /></a>
                                                            <span class="admin-cell-sub"><c:out value="${ev.category}" /> · <c:out value="${ev.date}" /></span>
                                                        </td>
                                                        <td><span class="admin-badge admin-badge--${ev.statusCode}"><c:out value="${ev.statusLabel}" /></span></td>
                                                        <td>
                                                            ${ev.reservedPlaces} / ${ev.capacity}
                                                            <span class="admin-cell-sub">${ev.onlinePlaces} en ligne · ${ev.counterPlaces} guichet · ${ev.invitationPlaces} invit.</span>
                                                        </td>
                                                        <td>
                                                            <div class="admin-progress">
                                                                <div class="admin-progress-track">
                                                                    <div class="admin-progress-fill ${ev.fillRate ge 80 ? 'admin-progress-fill--high' : ''}" style="width: ${ev.fillRate}%"></div>
                                                                </div>
                                                                <span class="admin-progress-label">${ev.fillRate}% (${ev.publicRemaining} pub. + ${ev.protectedTotalRemaining} prot.)</span>
                                                            </div>
                                                        </td>
                                                        <td>${ev.ticketsUsed} / ${ev.ticketsGenerated}</td>
                                                        <td><strong><c:out value="${ev.revenue}" /></strong></td>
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
