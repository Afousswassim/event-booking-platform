<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<c:set var="ctx" value="${pageContext.request.contextPath}" />
<c:set var="pageTitle" value="Distribution EVT-${distribution.id}" />
<!doctype html>
<html lang="fr">
<head>
    <%@ include file="/WEB-INF/views/fragments/head.jspf" %>
    <link rel="stylesheet" href="${ctx}/css/client.css">
    <link rel="stylesheet" href="${ctx}/css/tickets.css">
    <link rel="stylesheet" href="${ctx}/css/admin.css">
</head>
<body class="site-page agent-print-scope">
    <%@ include file="/WEB-INF/views/fragments/header.jspf" %>
    <main id="main-content">
        <header class="client-hero admin-hero">
            <div class="site-container client-hero-content">
                <div>
                    <p class="site-kicker">Distribution au guichet</p>
                    <h1>Dossier EVT-${distribution.id}.</h1>
                    <p><c:out value="${distribution.eventTitle}" /> · <c:out value="${distribution.beneficiaryName}" /></p>
                </div>
                <div class="action-row">
                    <button class="button button-primary" type="button" onclick="window.print()">Imprimer tous les billets</button>
                    <a class="button button-outline" href="${ctx}/agent/counter">Nouvelle distribution</a>
                </div>
            </div>
        </header>

        <div class="client-surface">
            <div class="site-container admin-content">
                <div class="admin-shell">
                    <%@ include file="/WEB-INF/views/fragments/agent-sidebar.jspf" %>

                    <div class="admin-main">
                        <nav class="admin-breadcrumb agent-no-print" aria-label="Fil d’Ariane">
                            <a href="${ctx}/agent">Tableau de bord</a>
                            <span aria-hidden="true">/</span>
                            <a href="${ctx}/agent/distributions">Mes distributions</a>
                            <span aria-hidden="true">/</span>
                            <span aria-current="page">EVT-${distribution.id}</span>
                        </nav>

                        <%@ include file="/WEB-INF/views/fragments/admin-alerts.jspf" %>

                        <section class="admin-panel agent-no-print" aria-labelledby="dist-meta-title">
                            <div class="admin-panel-header">
                                <div>
                                    <h2 id="dist-meta-title">Récapitulatif de la distribution</h2>
                                    <p class="admin-panel-subtitle">Distribuée le <c:out value="${distribution.distributedAt}" /></p>
                                </div>
                                <span class="admin-badge admin-badge--${distribution.statusCode}"><c:out value="${distribution.statusLabel}" /></span>
                            </div>
                            <dl class="admin-meta-grid">
                                <div><dt>Référence</dt><dd>EVT-${distribution.id}</dd></div>
                                <div><dt>Canal</dt><dd><span class="admin-badge admin-badge--UTILISE">Guichet</span></dd></div>
                                <div><dt>Agent responsable</dt><dd><c:out value="${distribution.agentName}" /></dd></div>
                                <div>
                                    <dt>Bénéficiaire</dt>
                                    <dd>
                                        <c:out value="${distribution.beneficiaryName}" />
                                        <span class="admin-cell-sub">${distribution.registeredClient ? 'Client Evently inscrit' : 'Bénéficiaire sans compte'}</span>
                                    </dd>
                                </div>
                                <div>
                                    <dt>Coordonnées</dt>
                                    <dd>
                                        <c:if test="${not empty distribution.beneficiaryEmail}"><c:out value="${distribution.beneficiaryEmail}" /><br></c:if>
                                        <c:if test="${not empty distribution.beneficiaryPhone}"><c:out value="${distribution.beneficiaryPhone}" /></c:if>
                                        <c:if test="${empty distribution.beneficiaryEmail and empty distribution.beneficiaryPhone}">Non renseignées</c:if>
                                    </dd>
                                </div>
                                <div><dt>Montant (${distribution.quantity} billet(s))</dt><dd><c:out value="${distribution.total}" /></dd></div>
                            </dl>
                        </section>

                        <section class="admin-panel agent-tickets-printable" aria-labelledby="dist-tickets-title">
                            <div class="admin-panel-header agent-no-print">
                                <div>
                                    <h2 id="dist-tickets-title">Billets générés (${fn:length(tickets)})</h2>
                                    <p class="admin-panel-subtitle">Chaque billet dispose d’un code unique et d’un QR Code compatible avec le contrôle d’entrée.</p>
                                </div>
                                <button class="button button-primary admin-btn-sm" type="button" onclick="window.print()">Imprimer tout</button>
                            </div>

                            <div class="agent-ticket-grid">
                                <c:forEach var="pass" items="${tickets}">
                                    <article class="ticket-pass" aria-labelledby="agent-ticket-${pass.id}">
                                        <div class="ticket-pass-cover">
                                            <div class="ticket-pass-heading">
                                                <span class="ticket-pass-category"><c:out value="${pass.eventCategory}" /></span>
                                                <span class="ticket-reference">EVT-${pass.reservationId} · #${pass.id}</span>
                                                <h3 id="agent-ticket-${pass.id}"><c:out value="${pass.eventTitle}" /></h3>
                                                <p><c:out value="${pass.eventDate}" /> · <c:out value="${pass.eventTime}" /></p>
                                            </div>
                                        </div>
                                        <div class="ticket-pass-body">
                                            <div class="ticket-pass-info">
                                                <span class="ticket-status" data-status="${pass.statusCode}"><c:out value="${pass.statusLabel}" /></span>
                                                <p class="ticket-venue"><c:out value="${pass.eventVenue}" /></p>
                                                <dl>
                                                    <div><dt>Bénéficiaire</dt><dd><c:out value="${pass.beneficiaryName}" /></dd></div>
                                                    <div><dt>Code du billet</dt><dd><code class="ticket-code"><c:out value="${pass.code}" /></code></dd></div>
                                                </dl>
                                                <a class="button client-secondary agent-no-print" href="${ctx}/agent/distributions?printTicket=${pass.id}" target="_blank" rel="noopener">
                                                    Imprimer ce billet
                                                </a>
                                            </div>
                                            <div class="ticket-pass-qr">
                                                <img src="${ctx}/agent/distributions?qr=${pass.id}" alt="QR code du billet ${pass.id}" width="256" height="256">
                                            </div>
                                        </div>
                                    </article>
                                </c:forEach>
                            </div>
                        </section>
                    </div>
                </div>
            </div>
        </div>
    </main>
    <%@ include file="/WEB-INF/views/fragments/footer.jspf" %>
</body>
</html>
