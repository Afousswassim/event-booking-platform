<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<c:set var="ctx" value="${pageContext.request.contextPath}" />
<c:set var="pageTitle" value="Boîte de démonstration — Notifications" />
<!doctype html>
<html lang="fr">
<head>
    <%@ include file="/WEB-INF/views/fragments/head.jspf" %>
    <link rel="stylesheet" href="${ctx}/css/client.css">
    <link rel="stylesheet" href="${ctx}/css/admin.css?v=7">
</head>
<body class="site-page">
    <%@ include file="/WEB-INF/views/fragments/header.jspf" %>
    <main id="main-content">
        <header class="client-hero admin-hero">
            <div class="site-container client-hero-content">
                <div>
                    <p class="site-kicker">Soutenance &amp; Démonstration locale · Mode actif : <c:out value="${activeModeLabel}" /></p>
                    <h1>Boîte de démonstration Evently.</h1>
                    <p>Visualisez les e-mails HTML et SMS générés par les opérations métier avec le statut « Simulée » (sans aucun envoi externe réel).</p>
                </div>
                <div class="action-row">
                    <a class="button button-primary" href="${ctx}/admin/notifications">Toutes les notifications</a>
                    <a class="button button-outline" href="${ctx}/admin/notifications/settings">Mode DEMO / REAL</a>
                </div>
            </div>
        </header>

        <div class="client-surface">
            <div class="site-container admin-content">
                <div class="admin-shell">
                    <%@ include file="/WEB-INF/views/fragments/admin-sidebar.jspf" %>

                    <div class="admin-main">
                        <nav class="admin-breadcrumb" aria-label="Fil d’Ariane">
                            <a href="${ctx}/admin">Tableau de bord</a>
                            <span aria-hidden="true">/</span>
                            <a href="${ctx}/admin/notifications">Notifications</a>
                            <span aria-hidden="true">/</span>
                            <span aria-current="page">Boîte de démonstration</span>
                        </nav>

                        <%@ include file="/WEB-INF/views/fragments/admin-alerts.jspf" %>

                        <section class="admin-panel">
                            <form class="admin-toolbar" method="get" action="${ctx}/admin/notifications/demo">
                                <div class="admin-field admin-field--wide">
                                    <label for="demo-q">Rechercher dans la boîte démo</label>
                                    <input id="demo-q" class="admin-input" type="search" name="q" placeholder="EVT-..., destinataire, événement ou objet…" value="<c:out value='${query}' />">
                                </div>
                                <div class="admin-field">
                                    <label for="demo-ch">Canal</label>
                                    <select id="demo-ch" class="admin-select" name="channel">
                                        <option value="">E-mail &amp; SMS</option>
                                        <c:forEach var="ch" items="${channels}">
                                            <option value="${ch.name()}" ${selectedChannel eq ch.name() ? 'selected' : ''}><c:out value="${ch.label}" /></option>
                                        </c:forEach>
                                    </select>
                                </div>
                                <div class="admin-field">
                                    <label for="demo-ev">Événement</label>
                                    <select id="demo-ev" class="admin-select" name="eventId">
                                        <option value="">Tous</option>
                                        <c:forEach var="ev" items="${events}">
                                            <option value="${ev.id}" ${selectedEventId eq ev.id ? 'selected' : ''}><c:out value="${ev.titre}" /></option>
                                        </c:forEach>
                                    </select>
                                </div>
                                <div class="admin-toolbar-actions">
                                    <button class="button button-primary" type="submit">Filtrer</button>
                                    <a class="button client-secondary" href="${ctx}/admin/notifications/demo">Réinitialiser</a>
                                </div>
                            </form>
                        </section>

                        <c:choose>
                            <c:when test="${empty notifications}">
                                <section class="admin-panel">
                                    <div class="admin-empty">
                                        <h3>Boîte de démonstration vide</h3>
                                        <p>Aucune notification simulée pour le moment. Effectuez une réservation, distribution au guichet, envoi d’invitation ou annulation avec les canaux activés.</p>
                                    </div>
                                </section>
                            </c:when>
                            <c:otherwise>
                                <c:forEach var="n" items="${notifications}">
                                    <article class="admin-panel">
                                        <div class="admin-panel-header">
                                            <div>
                                                <p class="site-kicker" style="margin:0 0 .25rem;">
                                                    <span class="admin-badge admin-badge--${n.channelCode eq 'EMAIL' ? 'ONLINE' : 'GUICHET'}"><c:out value="${n.channelLabel}" /></span>
                                                    <span class="admin-badge admin-badge--SIMULATED">Simulée</span>
                                                    · <c:out value="${n.typeLabel}" /> · <c:out value="${n.referenceCode}" />
                                                </p>
                                                <h2 style="margin:.15rem 0 0;">
                                                    <c:choose>
                                                        <c:when test="${not empty n.subject}"><c:out value="${n.subject}" /></c:when>
                                                        <c:otherwise>SMS vers <c:out value="${n.recipient}" /></c:otherwise>
                                                    </c:choose>
                                                </h2>
                                                <p class="admin-panel-subtitle">
                                                    Destinataire : <strong><c:out value="${n.recipient}" /></strong> · Créée le <c:out value="${n.createdAt}" />
                                                </p>
                                            </div>
                                            <a class="button client-secondary admin-btn-sm" href="${ctx}/admin/notifications/${n.id}">Message complet ↗</a>
                                        </div>

                                        <c:choose>
                                            <c:when test="${n.channelCode eq 'SMS'}">
                                                <div class="notif-sms-phone">
                                                    <div class="notif-sms-header">
                                                        <span>Evently · SMS simulé</span>
                                                        <span><c:out value="${n.recipient}" /></span>
                                                    </div>
                                                    <div class="notif-sms-bubble"><c:out value="${n.fullText}" /></div>
                                                    <div class="notif-sms-meta">
                                                        <span>${n.charCount} caractère(s)</span>
                                                        <span>${n.smsSegments} segment(s) SMS</span>
                                                    </div>
                                                </div>
                                            </c:when>
                                            <c:otherwise>
                                                <pre class="notif-pre"><c:out value="${n.preview}" /></pre>
                                            </c:otherwise>
                                        </c:choose>
                                    </article>
                                </c:forEach>
                            </c:otherwise>
                        </c:choose>
                    </div>
                </div>
            </div>
        </div>
    </main>
    <%@ include file="/WEB-INF/views/fragments/footer.jspf" %>
</body>
</html>
