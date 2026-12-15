<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="ctx" value="${pageContext.request.contextPath}" />
<c:set var="pageTitle" value="Attribuer une priorité" />
<!doctype html>
<html lang="fr">
<head>
    <%@ include file="/WEB-INF/views/fragments/head.jspf" %>
    <link rel="stylesheet" href="${ctx}/css/client.css">
    <link rel="stylesheet" href="${ctx}/css/admin.css?v=5">
    <script defer src="${ctx}/js/admin.js?v=5"></script>
</head>
<body class="site-page">
    <%@ include file="/WEB-INF/views/fragments/header.jspf" %>
    <main id="main-content">
        <header class="client-hero admin-hero">
            <div class="site-container client-hero-content">
                <div>
                    <p class="site-kicker">Administration · Priorités clients</p>
                    <h1>Attribuer une priorité.</h1>
                    <p>Configurez un niveau Prioritaire ou VIP pour un client inscrit, globalement ou pour un événement donné.</p>
                </div>
                <a class="button button-outline" href="${ctx}/admin/priorities">Retour aux priorités</a>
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
                            <a href="${ctx}/admin/priorities">Priorités</a>
                            <span aria-hidden="true">/</span>
                            <span aria-current="page">Attribuer</span>
                        </nav>

                        <%@ include file="/WEB-INF/views/fragments/admin-alerts.jspf" %>
                        <c:if test="${not empty formError}">
                            <div class="admin-alert admin-alert--error" role="alert"><c:out value="${formError}" /></div>
                        </c:if>

                        <section class="admin-panel" aria-labelledby="prio-form-title">
                            <div class="admin-panel-header">
                                <div>
                                    <h2 id="prio-form-title">Nouvelle attribution ou mise à jour</h2>
                                    <p class="admin-panel-subtitle">Une attribution existante pour le même couple (client, portée) est mise à jour proprement.</p>
                                </div>
                            </div>

                            <form method="post" action="${ctx}/admin/priorities">
                                <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}' />">
                                <input type="hidden" name="action" value="assign">

                                <div class="admin-form-grid">
                                    <div class="admin-field admin-form-full">
                                        <label for="priority-client">Client Evently bénéficiaire</label>
                                        <select id="priority-client" class="admin-select" name="clientId" required>
                                            <option value="">Sélectionnez un client inscrit…</option>
                                            <c:forEach var="cl" items="${clients}">
                                                <option value="${cl.id}" ${selectedClientId eq cl.id ? 'selected' : ''}>
                                                    <c:out value="${cl.nom}" /> (<c:out value="${cl.email}" />)
                                                </option>
                                            </c:forEach>
                                        </select>
                                    </div>

                                    <div class="admin-field">
                                        <label for="priority-level">Niveau attribué</label>
                                        <select id="priority-level" class="admin-select" name="level" required>
                                            <option value="PRIORITY" ${selectedLevel eq 'PRIORITY' ? 'selected' : ''}>Prioritaire (accède au quota Prioritaire + Public)</option>
                                            <option value="VIP" ${selectedLevel eq 'VIP' ? 'selected' : ''}>VIP (accède au quota VIP + Prioritaire + Public)</option>
                                            <option value="STANDARD" ${selectedLevel eq 'STANDARD' ? 'selected' : ''}>Standard (réinitialisation explicite pour la portée)</option>
                                        </select>
                                    </div>

                                    <div class="admin-field">
                                        <label>Portée de la priorité</label>
                                        <div style="display:flex; gap:1rem; padding-top:.35rem; flex-wrap:wrap;">
                                            <label class="admin-check" style="font-weight:600;">
                                                <input type="radio" name="scope" value="global" ${empty selectedEventId ? 'checked' : ''}>
                                                <span>Globale (tous les événements)</span>
                                            </label>
                                            <label class="admin-check" style="font-weight:600;">
                                                <input type="radio" name="scope" value="event" ${not empty selectedEventId ? 'checked' : ''}>
                                                <span>Spécifique à un événement</span>
                                            </label>
                                        </div>
                                    </div>

                                    <div id="priority-event-box" class="admin-field admin-form-full" ${empty selectedEventId ? 'hidden' : ''}>
                                        <label for="priority-event">Événement concerné</label>
                                        <select id="priority-event" class="admin-select" name="eventId">
                                            <option value="">Sélectionnez un événement…</option>
                                            <c:forEach var="ev" items="${events}">
                                                <option value="${ev.id}" ${selectedEventId eq ev.id ? 'selected' : ''}>
                                                    <c:out value="${ev.titre}" />
                                                </option>
                                            </c:forEach>
                                        </select>
                                        <p class="admin-field-hint">La priorité spécifique à un événement prévaut sur la priorité globale.</p>
                                    </div>

                                    <div class="admin-field">
                                        <label for="priority-expires">Date d’expiration (facultative)</label>
                                        <input id="priority-expires" class="admin-input" type="datetime-local" name="expiresAt"
                                               value="<c:out value='${expiresAt}' />">
                                        <p class="admin-field-hint">Laissez vide pour une attribution sans limitation de durée.</p>
                                    </div>

                                    <div class="admin-field">
                                        <label for="priority-note">Motif / note administrative (facultative)</label>
                                        <input id="priority-note" class="admin-input" type="text" name="note" maxlength="255"
                                               placeholder="Ex. Client partenaire, Membre fondateur, VIP soirée…" value="<c:out value='${note}' />">
                                    </div>
                                </div>

                                <div class="action-row" style="margin-top: 1.25rem;">
                                    <button class="button button-primary" type="submit">Enregistrer la priorité</button>
                                    <a class="button client-secondary" href="${ctx}/admin/priorities">Annuler</a>
                                </div>
                            </form>
                        </section>
                    </div>
                </div>
            </div>
        </div>
    </main>
    <%@ include file="/WEB-INF/views/fragments/footer.jspf" %>
</body>
</html>
