<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="ctx" value="${pageContext.request.contextPath}" />
<c:set var="pageTitle" value="Espace agent" />
<!doctype html>
<html lang="fr">
<head>
    <%@ include file="/WEB-INF/views/fragments/head.jspf" %>
    <link rel="stylesheet" href="${ctx}/css/client.css">
    <link rel="stylesheet" href="${ctx}/css/admin.css">
</head>
<body class="site-page">
    <%@ include file="/WEB-INF/views/fragments/header.jspf" %>
    <main id="main-content">
        <header class="client-hero admin-hero">
            <div class="site-container client-hero-content">
                <div>
                    <p class="site-kicker">Guichet &amp; contrôle d’accès</p>
                    <h1>Bonjour, <c:out value="${sessionScope.userName}" />.</h1>
                    <p>Distribuez des billets au guichet, imprimez les pass QR Code et validez les entrées en temps réel.</p>
                </div>
                <div class="action-row">
                    <a class="button button-primary" href="${ctx}/agent/counter">Distribuer au guichet</a>
                    <a class="button button-outline" href="${ctx}/agent/tickets">Valider un billet</a>
                </div>
            </div>
        </header>

        <div class="client-surface">
            <div class="site-container admin-content">
                <div class="admin-shell">
                    <%@ include file="/WEB-INF/views/fragments/agent-sidebar.jspf" %>

                    <div class="admin-main">
                        <%@ include file="/WEB-INF/views/fragments/admin-alerts.jspf" %>

                        <section aria-label="Indicateurs du guichet">
                            <div class="admin-kpis">
                                <article class="admin-kpi">
                                    <div class="admin-kpi-top">
                                        <span class="admin-kpi-label">Billets distribués</span>
                                        <span class="admin-kpi-icon" aria-hidden="true">✦</span>
                                    </div>
                                    <p class="admin-kpi-value">${snapshot.ticketsDistributedTotal}</p>
                                    <span class="admin-kpi-meta">Total émis par votre guichet</span>
                                </article>

                                <article class="admin-kpi admin-kpi--gold">
                                    <div class="admin-kpi-top">
                                        <span class="admin-kpi-label">Distribués aujourd’hui</span>
                                        <span class="admin-kpi-icon" aria-hidden="true">✳</span>
                                    </div>
                                    <p class="admin-kpi-value">${snapshot.ticketsDistributedToday}</p>
                                    <span class="admin-kpi-meta">Billets remis ce jour</span>
                                </article>

                                <article class="admin-kpi">
                                    <div class="admin-kpi-top">
                                        <span class="admin-kpi-label">Opérations réalisées</span>
                                        <span class="admin-kpi-icon" aria-hidden="true">▦</span>
                                    </div>
                                    <p class="admin-kpi-value">${snapshot.operationsCount}</p>
                                    <span class="admin-kpi-meta">Dossiers enregistrés au guichet</span>
                                </article>

                                <article class="admin-kpi admin-kpi--coral">
                                    <div class="admin-kpi-top">
                                        <span class="admin-kpi-label">Guichets ouverts</span>
                                        <span class="admin-kpi-icon" aria-hidden="true">◎</span>
                                    </div>
                                    <p class="admin-kpi-value">${snapshot.openCounterEventsCount}</p>
                                    <span class="admin-kpi-meta">Événements accessibles maintenant</span>
                                </article>
                            </div>
                        </section>

                        <section class="admin-panel" aria-labelledby="counter-events-title">
                            <div class="admin-panel-header">
                                <div>
                                    <h2 id="counter-events-title">Événements accessibles au guichet</h2>
                                    <p class="admin-panel-subtitle">Places disponibles en temps réel et plafond par opération configuré</p>
                                </div>
                                <a class="client-link" href="${ctx}/agent/counter">Ouvrir le guichet</a>
                            </div>

                            <c:choose>
                                <c:when test="${empty counterEvents}">
                                    <div class="admin-empty">
                                        <h3>Aucun événement publié à venir</h3>
                                        <p>Aucun événement n’est actuellement disponible.</p>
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
                                                    <th>Disponibilité</th>
                                                    <th>Guichet</th>
                                                </tr>
                                            </thead>
                                            <tbody>
                                                <c:forEach var="ev" items="${counterEvents}">
                                                    <tr>
                                                        <td>
                                                            <strong><c:out value="${ev.title}" /></strong>
                                                            <span class="admin-cell-sub"><c:out value="${ev.category}" /></span>
                                                        </td>
                                                        <td>
                                                            <span><c:out value="${ev.date}" /> · <c:out value="${ev.time}" /></span>
                                                            <span class="admin-cell-sub"><c:out value="${ev.venue}" /></span>
                                                        </td>
                                                        <td><strong><c:out value="${ev.price}" /></strong></td>
                                                        <td>${ev.availablePlaces} / ${ev.capacity} places</td>
                                                        <td>
                                                            <c:choose>
                                                                <c:when test="${ev.counterAllowed}">
                                                                    <a class="button button-primary admin-btn-sm" href="${ctx}/agent/counter?eventId=${ev.id}">
                                                                        Distribuer (max ${ev.maxCounterTickets})
                                                                    </a>
                                                                </c:when>
                                                                <c:otherwise>
                                                                    <span class="admin-badge admin-badge--ANNULEE"><c:out value="${ev.unavailableReason}" /></span>
                                                                </c:otherwise>
                                                            </c:choose>
                                                        </td>
                                                    </tr>
                                                </c:forEach>
                                            </tbody>
                                        </table>
                                    </div>
                                </c:otherwise>
                            </c:choose>
                        </section>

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
                </div>
            </div>
        </div>
    </main>
    <%@ include file="/WEB-INF/views/fragments/footer.jspf" %>
</body>
</html>
