<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="ctx" value="${pageContext.request.contextPath}" />
<c:set var="pageTitle" value="Guichet — Distribution de tickets" />
<!doctype html>
<html lang="fr">
<head>
    <%@ include file="/WEB-INF/views/fragments/head.jspf" %>
    <link rel="stylesheet" href="${ctx}/css/client.css">
    <link rel="stylesheet" href="${ctx}/css/admin.css?v=5">
    <script defer src="${ctx}/js/agent-counter.js?v=5"></script>
</head>
<body class="site-page">
    <%@ include file="/WEB-INF/views/fragments/header.jspf" %>
    <main id="main-content">
        <header class="client-hero admin-hero">
            <div class="site-container client-hero-content">
                <div>
                    <p class="site-kicker">Guichet physique Evently</p>
                    <h1>Distribution de tickets.</h1>
                    <p>Sélectionnez un événement, identifiez le bénéficiaire et générez immédiatement les billets avec QR Code.</p>
                </div>
                <a class="button button-outline" href="${ctx}/agent/distributions">Historique du guichet</a>
            </div>
        </header>

        <div class="client-surface">
            <div class="site-container admin-content">
                <div class="admin-shell">
                    <%@ include file="/WEB-INF/views/fragments/agent-sidebar.jspf" %>

                    <div class="admin-main">
                        <%@ include file="/WEB-INF/views/fragments/admin-alerts.jspf" %>

                        <c:if test="${not empty counterError}">
                            <div class="admin-alert admin-alert-error" role="alert">
                                <span><c:out value="${counterError}" /></span>
                            </div>
                        </c:if>

                        <section class="admin-panel" aria-labelledby="counter-event-select-title">
                            <div class="admin-panel-header">
                                <div>
                                    <h2 id="counter-event-select-title">1. Sélection de l’événement</h2>
                                    <p class="admin-panel-subtitle">Seuls les événements publiés respectant les règles de guichet peuvent être distribués.</p>
                                </div>
                            </div>

                            <form class="admin-toolbar" method="get" action="${ctx}/agent/counter">
                                <div class="admin-field admin-field--wide">
                                    <label for="counter-event-id">Événement</label>
                                    <select id="counter-event-id" class="admin-select" name="eventId" required>
                                        <option value="">Choisissez un événement…</option>
                                        <c:forEach var="ev" items="${counterEvents}">
                                            <option value="${ev.id}" ${not empty selectedEvent and selectedEvent.id eq ev.id ? 'selected' : ''}>
                                                <c:out value="${ev.title}" /> — <c:out value="${ev.date}" /> (${ev.availablePlaces} places · ${ev.counterAllowed ? 'Guichet ouvert' : ev.unavailableReason})
                                            </option>
                                        </c:forEach>
                                    </select>
                                </div>
                                <div class="admin-toolbar-actions">
                                    <button class="button button-primary" type="submit">Sélectionner</button>
                                </div>
                            </form>
                        </section>

                        <c:if test="${not empty selectedEvent}">
                            <section class="admin-panel" aria-labelledby="counter-event-info-title">
                                <div class="admin-panel-header">
                                    <div>
                                        <h2 id="counter-event-info-title"><c:out value="${selectedEvent.title}" /></h2>
                                        <p class="admin-panel-subtitle"><c:out value="${selectedEvent.category}" /> · <c:out value="${selectedEvent.venue}" /></p>
                                    </div>
                                    <span class="admin-badge ${selectedEvent.counterAllowed ? 'admin-badge--PUBLIE' : 'admin-badge--ANNULE'}">
                                        ${selectedEvent.counterAllowed ? 'Guichet ouvert' : 'Indisponible'}
                                    </span>
                                </div>
                                <dl class="admin-meta-grid">
                                    <div><dt>Date et heure</dt><dd><c:out value="${selectedEvent.date}" /> à <c:out value="${selectedEvent.time}" /></dd></div>
                                    <div><dt>Tarif unitaire</dt><dd><c:out value="${selectedEvent.unitPrice}" /></dd></div>
                                    <div><dt>Places totales restantes</dt><dd>${selectedEvent.availablePlaces} / ${selectedEvent.capacity}</dd></div>
                                    <c:if test="${not empty quotaState and quotaState.quotasActive}">
                                        <div>
                                            <dt>Répartition quotas</dt>
                                            <dd>Publiques : ${quotaState.publicRemaining} · Prioritaires : ${quotaState.protectedPriorityRemaining} · VIP : ${quotaState.protectedVipRemaining}</dd>
                                        </div>
                                    </c:if>
                                </dl>

                                <c:if test="${not selectedEvent.counterAllowed}">
                                    <div class="admin-alert admin-alert-error" style="margin-top: 1rem;" role="alert">
                                        <span><c:out value="${selectedEvent.unavailableReason}" /></span>
                                    </div>
                                </c:if>
                            </section>

                            <c:if test="${selectedEvent.counterAllowed}">
                                <section class="admin-panel" aria-labelledby="counter-form-title">
                                    <div class="admin-panel-header">
                                        <div>
                                            <h2 id="counter-form-title">2. Bénéficiaire &amp; quantité</h2>
                                            <p class="admin-panel-subtitle">Maximum ${maximum} billet(s) autorisé(s) pour cette opération au guichet.</p>
                                        </div>
                                    </div>

                                    <form id="counter-form" method="post" action="${ctx}/agent/counter"
                                          data-unit-cents="${selectedEvent.unitCents}"
                                          data-base-max="${maximum}"
                                          data-public-remaining="${not empty quotaState ? quotaState.publicRemaining : selectedEvent.availablePlaces}"
                                          data-quotas-active="${not empty quotaState and quotaState.quotasActive}">
                                        <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}' />">
                                        <input type="hidden" name="counterToken" value="<c:out value='${counterToken}' />">
                                        <input type="hidden" name="eventId" value="${selectedEvent.id}">

                                        <div class="admin-grid-2">
                                            <div class="admin-rule-group">
                                                <h3>Identification du bénéficiaire</h3>
                                                <div style="display:flex;gap:1rem;flex-wrap:wrap;">
                                                    <label class="admin-check">
                                                        <input type="radio" name="beneficiaryType" value="existing"
                                                               ${beneficiaryType ne 'walkin' ? 'checked' : ''}>
                                                        <span>Client Evently existant</span>
                                                    </label>
                                                    <label class="admin-check">
                                                        <input type="radio" name="beneficiaryType" value="walkin"
                                                               ${beneficiaryType eq 'walkin' ? 'checked' : ''}>
                                                        <span>Bénéficiaire sans compte</span>
                                                    </label>
                                                </div>

                                                <div id="beneficiary-existing-panel" class="admin-field">
                                                    <label for="counter-client-filter">Rechercher par nom ou e-mail</label>
                                                    <input id="counter-client-filter" class="admin-input" type="search" name="clientQuery"
                                                           placeholder="Filtrer les clients inscrits…" value="<c:out value='${clientQuery}' />">
                                                    <label for="counter-client-select" style="margin-top:.5rem;">Client sélectionné</label>
                                                    <select id="counter-client-select" class="admin-select" name="clientUserId">
                                                        <option value="" data-priority="STANDARD" data-priority-label="Standard" data-accessible="${not empty quotaState ? quotaState.publicRemaining : selectedEvent.availablePlaces}">Choisissez un client…</option>
                                                        <c:forEach var="cl" items="${clients}">
                                                            <option value="${cl.id}"
                                                                    data-priority="${cl.priorityCode}"
                                                                    data-priority-label="${cl.priorityLabel}"
                                                                    data-accessible="${cl.accessiblePlaces}"
                                                                    ${selectedClientId eq cl.id ? 'selected' : ''}>
                                                                <c:out value="${cl.nom}" /> (<c:out value="${cl.email}" />) — <c:out value="${cl.priorityLabel}" /> (${cl.accessiblePlaces} pl.)
                                                            </option>
                                                        </c:forEach>
                                                    </select>
                                                    <p class="admin-field-hint">Les billets apparaîtront automatiquement dans l’espace du client.</p>
                                                    <div id="counter-client-priority-banner" class="admin-alert" style="margin-top:.35rem;background:#f4f2fc;border-color:#d8d3f8;color:#0B1029;" hidden></div>
                                                </div>

                                                <div id="beneficiary-walkin-panel" style="display:grid;gap:.75rem;" hidden>
                                                    <p class="admin-field-hint" style="margin:0;">Statut appliqué aux bénéficiaires sans compte : <strong>Standard</strong> (${not empty quotaState ? quotaState.publicRemaining : selectedEvent.availablePlaces} place(s) publique(s) accessible(s)).</p>
                                                    <div class="admin-field">
                                                        <label for="counter-beneficiary-name">Nom complet du bénéficiaire *</label>
                                                        <input id="counter-beneficiary-name" class="admin-input" name="beneficiaryName" maxlength="100"
                                                               placeholder="Ex. Nadia El Amrani" value="<c:out value='${beneficiaryName}' />">
                                                    </div>
                                                    <div class="admin-field">
                                                        <label for="counter-beneficiary-email">Adresse e-mail (optionnelle)</label>
                                                        <input id="counter-beneficiary-email" class="admin-input" name="beneficiaryEmail" type="email" maxlength="150"
                                                               placeholder="nadia@exemple.com" value="<c:out value='${beneficiaryEmail}' />">
                                                    </div>
                                                    <div class="admin-field">
                                                        <label for="counter-beneficiary-phone">Téléphone (optionnel)</label>
                                                        <input id="counter-beneficiary-phone" class="admin-input" name="beneficiaryPhone" maxlength="30"
                                                               placeholder="+212 6 00 00 00 00" value="<c:out value='${beneficiaryPhone}' />">
                                                    </div>
                                                    <p class="admin-field-hint" style="margin:0;">Les coordonnées facultatives servent uniquement à l’envoi de la confirmation de distribution (aucun compte client n’est créé). Si elles sont absentes, la distribution reste autorisée.</p>
                                                </div>
                                            </div>

                                            <div class="admin-rule-group">
                                                <h3>Quantité &amp; récapitulatif</h3>
                                                <div class="admin-field">
                                                    <label for="counter-quantity">Nombre de billets</label>
                                                    <div style="display:flex;align-items:center;gap:.5rem;">
                                                        <button class="button client-secondary admin-btn-sm" type="button" data-counter-step="-1" hidden>−</button>
                                                        <input id="counter-quantity" class="admin-input" type="number" name="quantity"
                                                               min="1" max="${maximum}" step="1" required value="${quantity}" style="max-width:7rem;text-align:center;">
                                                        <button class="button client-secondary admin-btn-sm" type="button" data-counter-step="1" hidden>+</button>
                                                    </div>
                                                    <p id="counter-qty-hint" class="admin-field-hint">Plafond guichet : ${maximum} billet(s) · ${selectedEvent.availablePlaces} place(s) restante(s).</p>
                                                </div>

                                                <dl class="admin-meta-grid" style="grid-template-columns: repeat(2, minmax(0, 1fr));">
                                                    <div><dt>Prix unitaire</dt><dd><c:out value="${selectedEvent.unitPrice}" /></dd></div>
                                                    <div><dt>Billets</dt><dd data-counter-qty>${quantity}</dd></div>
                                                    <div><dt>Total à encaisser</dt><dd data-counter-total style="color:var(--color-violet);font-size:1.2rem;"><c:out value="${totalAmount}" /></dd></div>
                                                </dl>

                                                <label class="admin-check" for="counter-confirm">
                                                    <input id="counter-confirm" type="checkbox" name="confirmed" value="yes" required>
                                                    <span>Je confirme la distribution au guichet et la génération immédiate des billets.</span>
                                                </label>
                                            </div>
                                        </div>

                                        <div class="action-row" style="margin-top: 1.25rem;">
                                            <button class="button button-primary" type="submit">Confirmer la distribution et générer les QR Codes</button>
                                            <a class="button client-secondary" href="${ctx}/agent">Annuler</a>
                                        </div>
                                    </form>
                                </section>
                            </c:if>
                        </c:if>
                    </div>
                </div>
            </div>
        </div>
    </main>
    <%@ include file="/WEB-INF/views/fragments/footer.jspf" %>
</body>
</html>
