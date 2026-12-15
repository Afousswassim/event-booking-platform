<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="ctx" value="${pageContext.request.contextPath}" />
<c:set var="pageTitle" value="Nouvelle invitation" />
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
                    <p class="site-kicker">Administration · Accès privilégié</p>
                    <h1>Créer une invitation.</h1>
                    <p>Générez un lien cryptographiquement sécurisé respectant les règles effectives de l’événement.</p>
                </div>
                <a class="button button-outline" href="${ctx}/admin/invitations">Retour aux invitations</a>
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
                            <a href="${ctx}/admin/invitations">Invitations</a>
                            <span aria-hidden="true">/</span>
                            <span aria-current="page">Créer</span>
                        </nav>

                        <%@ include file="/WEB-INF/views/fragments/admin-alerts.jspf" %>
                        <c:if test="${not empty formError}">
                            <div class="admin-alert admin-alert--error" role="alert"><c:out value="${formError}" /></div>
                        </c:if>

                        <section class="admin-panel" aria-labelledby="inv-create-title">
                            <div class="admin-panel-header">
                                <div>
                                    <h2 id="inv-create-title">Paramètres du lien d’invitation</h2>
                                    <p class="admin-panel-subtitle">Les plafonds ci-dessous reflètent les règles configurées pour l’événement sélectionné.</p>
                                </div>
                            </div>

                            <c:choose>
                                <c:when test="${empty eventOptions}">
                                    <div class="admin-empty">
                                        <h3>Aucun événement publié à venir</h3>
                                        <p>Publiez d’abord un événement futur et activez les invitations dans les règles de gestion.</p>
                                        <a class="button button-primary" href="${ctx}/admin/events">Voir les événements</a>
                                    </div>
                                </c:when>
                                <c:otherwise>
                                    <div id="inv-rule-warning" class="admin-alert admin-alert--error" hidden>
                                        Les invitations ou réservations sont actuellement désactivées pour cet événement.
                                        <a class="client-link" href="${ctx}/admin/rules">Activer dans les règles de gestion</a>
                                    </div>

                                    <form method="post" action="${ctx}/admin/invitations">
                                        <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}' />">
                                        <input type="hidden" name="action" value="create">

                                        <div class="admin-form-grid">
                                            <div class="admin-field admin-form-full">
                                                <label for="inv-event">Événement concerné</label>
                                                <select id="inv-event" class="admin-select" name="eventId" required>
                                                    <c:forEach var="ev" items="${eventOptions}">
                                                        <option value="${ev.id}"
                                                                data-enabled="${ev.invitationsEnabled}"
                                                                data-max-uses="${ev.maxUses}"
                                                                data-validity-hours="${ev.maxValidityHours}"
                                                                ${selectedEventId eq ev.id ? 'selected' : ''}>
                                                            <c:out value="${ev.title}" /> · <c:out value="${ev.dateTime}" />
                                                            — ${ev.invitationsEnabled ? 'Invitations actives' : 'Invitations désactivées'}
                                                            (max ${ev.maxUses} util., ${ev.maxValidityHours}h)
                                                        </option>
                                                    </c:forEach>
                                                </select>
                                            </div>

                                            <div class="admin-field admin-form-full">
                                                <label for="inv-label">Libellé administratif</label>
                                                <input id="inv-label" class="admin-input" type="text" name="label"
                                                       maxlength="120" required
                                                       placeholder="Ex. Invités partenaires, Presse culturelle, Club VIP…"
                                                       value="<c:out value='${label}' />">
                                                <p class="admin-field-hint">Ce libellé vous permet d’identifier facilement le lien et ses réservations.</p>
                                            </div>

                                            <div class="admin-field">
                                                <label for="inv-max-uses">Nombre maximal d’utilisations</label>
                                                <input id="inv-max-uses" class="admin-input" type="number" name="maxUses"
                                                       min="1" max="${selectedRules.invitationMaxUses}" required
                                                       value="<c:out value='${maxUses}' />">
                                                <p id="inv-max-uses-hint" class="admin-field-hint">
                                                    Plafond configuré pour cet événement : ${selectedRules.invitationMaxUses} utilisation(s) maximum.
                                                </p>
                                            </div>

                                            <div class="admin-field">
                                                <label>Mode d’expiration</label>
                                                <div style="display:flex; gap:1rem; padding-top:.35rem;">
                                                    <label class="admin-check" style="font-weight:600;">
                                                        <input type="radio" name="expiryMode" value="duration" ${expiryMode ne 'datetime' ? 'checked' : ''}>
                                                        <span>Durée en heures</span>
                                                    </label>
                                                    <label class="admin-check" style="font-weight:600;">
                                                        <input type="radio" name="expiryMode" value="datetime" ${expiryMode eq 'datetime' ? 'checked' : ''}>
                                                        <span>Date et heure exacte</span>
                                                    </label>
                                                </div>
                                            </div>

                                            <div id="inv-duration-box" class="admin-field" ${expiryMode eq 'datetime' ? 'hidden' : ''}>
                                                <label for="inv-validity-hours">Durée de validité (en heures)</label>
                                                <input id="inv-validity-hours" class="admin-input" type="number" name="validityHours"
                                                       min="1" max="${selectedRules.invitationValidityHours}"
                                                       value="<c:out value='${validityHours}' />">
                                                <p id="inv-validity-hint" class="admin-field-hint">
                                                    Durée maximale autorisée : ${selectedRules.invitationValidityHours} heure(s).
                                                </p>
                                            </div>

                                            <div id="inv-datetime-box" class="admin-field" ${expiryMode eq 'datetime' ? '' : 'hidden'}>
                                                <label for="inv-expires-at">Date et heure d’expiration</label>
                                                <input id="inv-expires-at" class="admin-input" type="datetime-local" name="expiresAt"
                                                       value="<c:out value='${expiresAt}' />">
                                                <p class="admin-field-hint">Doit être future et dans la limite configurée pour l’événement.</p>
                                            </div>

                                            <div class="admin-rule-group admin-form-full">
                                                <h3>Règles de fonctionnement des invitations</h3>
                                                <p class="admin-field-hint">
                                                    Une utilisation correspond à une réservation confirmée. Un même client Evently ne peut consommer
                                                    une invitation donnée qu’une seule fois. L’invitation reste soumise aux places disponibles,
                                                    au tarif de l’événement, au plafond de billets et au délai limite de réservation.
                                                </p>
                                            </div>
                                        </div>

                                        <div class="action-row" style="margin-top: 1.25rem;">
                                            <button id="inv-submit" class="button button-primary" type="submit">Générer le lien d’invitation</button>
                                            <a class="button client-secondary" href="${ctx}/admin/invitations">Annuler</a>
                                        </div>
                                    </form>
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
