<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<c:set var="ctx" value="${pageContext.request.contextPath}" />
<c:set var="pageTitle" value="${event.title}" />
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
                    <p class="site-kicker"><c:out value="${event.categoryName}" /></p>
                    <h1><c:out value="${event.title}" /></h1>
                    <p><c:out value="${event.date}" /> à <c:out value="${event.time}" /> · <c:out value="${event.venue}" /></p>
                </div>
                <div class="action-row">
                    <c:if test="${event.editable}">
                        <a class="button button-primary" href="${ctx}/admin/events/edit?id=${event.id}">Modifier</a>
                    </c:if>
                    <a class="button button-outline" href="${ctx}/admin/priorities/new?eventId=${event.id}">Attribuer priorité</a>
                    <a class="button button-outline" href="${ctx}/admin/invitations/new?eventId=${event.id}">Créer une invitation</a>
                    <a class="button button-outline" href="${ctx}/admin/rules?eventId=${event.id}">Règles de gestion</a>
                    <a class="button button-outline" href="${ctx}/admin/events">Tous les événements</a>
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
                            <a href="${ctx}/admin/events">Événements</a>
                            <span aria-hidden="true">/</span>
                            <span aria-current="page"><c:out value="${event.title}" /></span>
                        </nav>

                        <%@ include file="/WEB-INF/views/fragments/admin-alerts.jspf" %>

                        <section class="admin-panel" aria-labelledby="detail-summary">
                            <div class="admin-panel-header">
                                <div>
                                    <h2 id="detail-summary">Fiche de l’événement</h2>
                                    <p class="admin-panel-subtitle">Identifiant #${event.id}</p>
                                </div>
                                <span class="admin-badge admin-badge--${event.statusCode}"><c:out value="${event.statusLabel}" /></span>
                            </div>

                            <dl class="admin-meta-grid">
                                <div><dt>Catégorie</dt><dd><c:out value="${event.categoryName}" /></dd></div>
                                <div><dt>Date et heure</dt><dd><c:out value="${event.dateTime}" /></dd></div>
                                <div><dt>Lieu</dt><dd><c:out value="${event.venue}" /></dd></div>
                                <div><dt>Tarif unitaire</dt><dd><c:out value="${event.price}" /></dd></div>
                                <div><dt>Capacité totale</dt><dd>${event.capacity} places</dd></div>
                                <div><dt>Places réservées / disponibles</dt><dd>${event.reservedPlaces} réservées (${event.onlinePlaces} en ligne · ${event.counterPlaces} guichet · ${event.invitationPlaces} invit.) · ${event.availablePlaces} disponibles</dd></div>
                                <div><dt>Annulations &amp; places libérées</dt><dd>${event.cancelledReservations} réservation(s) annulée(s) · ${event.releasedPlaces} place(s) libérée(s)</dd></div>
                                <div>
                                    <dt>Règles appliquées</dt>
                                    <dd>
                                        <span class="admin-badge ${eventRules.customized ? 'admin-badge--UTILISE' : 'admin-badge--BROUILLON'}">
                                            ${eventRules.customized ? 'Spécifiques à l’événement' : 'Héritées du global'}
                                        </span>
                                        <span class="admin-cell-sub">
                                            Max ${eventRules.maxTicketsPerReservation} billet(s) ·
                                            Réservations ${eventRules.reservationsEnabled ? 'ouvertes' : 'fermées'} ·
                                            Invitations ${eventRules.invitationsEnabled ? 'actives' : 'inactives'} ·
                                            Priorités ${eventRules.priorityBookingEnabled ? 'actives' : 'désactivées'} ·
                                            Annulations ${eventRules.cancellationsEnabled ? 'autorisées' : 'désactivées'} ·
                                            <a class="client-link" href="${ctx}/admin/rules?eventId=${event.id}">Configurer</a> ·
                                            <a class="client-link" href="${ctx}/admin/invitations?eventId=${event.id}">Invitations</a> ·
                                            <a class="client-link" href="${ctx}/admin/priorities?eventId=${event.id}">Priorités</a>
                                        </span>
                                    </dd>
                                </div>
                            </dl>

                            <div class="admin-progress" style="margin-top: 1.15rem;">
                                <div class="admin-progress-track">
                                    <div class="admin-progress-fill ${event.fillRate ge 80 ? 'admin-progress-fill--high' : ''}" style="width: ${event.fillRate}%"></div>
                                </div>
                                <span class="admin-progress-label">Taux de remplissage : ${event.fillRate}%</span>
                            </div>

                            <c:if test="${not empty event.description}">
                                <div style="margin-top: 1.25rem; padding-top: 1rem; border-top: 1px solid var(--client-border);">
                                    <h3 style="margin: 0 0 .35rem; font-size: .95rem;">Description</h3>
                                    <p style="white-space: pre-wrap; color: var(--client-muted);"><c:out value="${event.description}" /></p>
                                </div>
                            </c:if>

                            <div class="action-row" style="margin-top: 1.35rem; padding-top: 1rem; border-top: 1px solid var(--client-border);">
                                <c:if test="${event.publishable}">
                                    <form method="post" action="${ctx}/admin/events">
                                        <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}' />">
                                        <input type="hidden" name="action" value="publish">
                                        <input type="hidden" name="id" value="${event.id}">
                                        <button class="button button-primary" type="submit">Publier l’événement</button>
                                    </form>
                                </c:if>
                                <c:if test="${event.completable}">
                                    <form method="post" action="${ctx}/admin/events" data-confirm="Marquer l’événement comme terminé ?">
                                        <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}' />">
                                        <input type="hidden" name="action" value="complete">
                                        <input type="hidden" name="id" value="${event.id}">
                                        <button class="button client-secondary" type="submit">Marquer terminé</button>
                                    </form>
                                </c:if>
                                <c:if test="${event.cancellable}">
                                    <details id="cancel-event-panel" class="admin-rule-group" style="width:100%;margin-top:.5rem;">
                                        <summary style="cursor:pointer;font-weight:700;color:#993824;">Annuler complètement cet événement</summary>
                                        <form method="post" action="${ctx}/admin/events"
                                              data-confirm="Confirmer l’annulation complète de cet événement, de toutes ses réservations actives et de tous ses billets non utilisés ?"
                                              style="margin-top:.85rem;display:grid;gap:.85rem;">
                                            <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}' />">
                                            <input type="hidden" name="action" value="cancel">
                                            <input type="hidden" name="id" value="${event.id}">
                                            <p class="admin-field-hint" style="margin:0;">
                                                Bloque immédiatement les réservations en ligne, le guichet et les invitations, annule les réservations confirmées, invalide les billets non utilisés (tout en préservant les billets déjà utilisés) et clôture les demandes en attente.
                                            </p>
                                            <div class="admin-field">
                                                <label for="event-cancel-reason">Motif d’annulation *</label>
                                                <textarea id="event-cancel-reason" class="admin-textarea" name="reason" maxlength="500" required
                                                          placeholder="Ex. Report technique / annulation organisateur…"></textarea>
                                            </div>
                                            <label class="admin-check" for="event-cancel-full-refund">
                                                <input id="event-cancel-full-refund" type="checkbox" name="fullRefundDefault" value="true" checked>
                                                <span>Proposer un remboursement théorique intégral (100 %) par défaut pour le suivi administratif</span>
                                            </label>
                                            <label class="admin-check" for="event-cancel-confirm">
                                                <input id="event-cancel-confirm" type="checkbox" name="confirmed" value="yes" required>
                                                <span>Je confirme l’annulation irréversible de cet événement et de ses réservations actives.</span>
                                            </label>
                                            <div class="action-row">
                                                <button class="button admin-btn-danger" type="submit">Confirmer l’annulation de l’événement</button>
                                            </div>
                                        </form>
                                    </details>
                                </c:if>
                                <c:choose>
                                    <c:when test="${hasAnyReservations}">
                                        <span class="admin-field-hint">Suppression désactivée : des réservations sont liées à cet événement.</span>
                                    </c:when>
                                    <c:otherwise>
                                        <form method="post" action="${ctx}/admin/events" data-confirm="Supprimer définitivement cet événement ?">
                                            <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}' />">
                                            <input type="hidden" name="action" value="delete">
                                            <input type="hidden" name="id" value="${event.id}">
                                            <button class="button admin-btn-danger" type="submit">Supprimer</button>
                                        </form>
                                    </c:otherwise>
                                </c:choose>
                            </div>
                        </section>

                        <section class="admin-panel" aria-labelledby="quota-summary-title">
                            <div class="admin-panel-header">
                                <div>
                                    <h2 id="quota-summary-title">Quotas prioritaires &amp; répartition des places</h2>
                                    <p class="admin-panel-subtitle">
                                        Libération automatique le <c:out value="${releaseAtFormatted}" /> (${eventRules.priorityWindowHours} h avant le début)
                                    </p>
                                </div>
                                <span class="admin-badge ${quotaState.quotasActive ? 'admin-badge--VIP' : (quotaState.quotasReleased ? 'admin-badge--BROUILLON' : 'admin-badge--STANDARD')}">
                                    ${quotaState.quotasActive ? 'Protection active' : (quotaState.quotasReleased ? 'Quotas libérés au public' : 'Priorités désactivées')}
                                </span>
                            </div>

                            <c:if test="${cutoffConflict}">
                                <div class="admin-warn-box" style="margin-bottom:1rem;" role="status">
                                    Attention : le délai limite de réservation (${eventRules.reservationCutoffHours} h) empêche toute nouvelle réservation après la libération des quotas (${eventRules.priorityWindowHours} h).
                                </div>
                            </c:if>

                            <c:if test="${event.capacity gt 0}">
                                <div class="admin-quota-bar" style="margin-bottom:1rem;" aria-label="Répartition configurée de la capacité">
                                    <div class="admin-quota-seg--vip" style="width:${(quotaState.configuredVipQuota * 100.0) / event.capacity}%"></div>
                                    <div class="admin-quota-seg--priority" style="width:${(quotaState.configuredPriorityQuota * 100.0) / event.capacity}%"></div>
                                    <div class="admin-quota-seg--public" style="width:${(quotaState.configuredPublicQuota * 100.0) / event.capacity}%"></div>
                                </div>
                            </c:if>

                            <dl class="admin-meta-grid">
                                <div><dt>Quota VIP</dt><dd>${quotaState.configuredVipQuota} configuré · ${quotaState.usedVipQuota} consommée(s) · <strong>${quotaState.protectedVipRemaining} protégée(s)</strong></dd></div>
                                <div><dt>Quota Prioritaire</dt><dd>${quotaState.configuredPriorityQuota} configuré · ${quotaState.usedPriorityQuota} consommée(s) · <strong>${quotaState.protectedPriorityRemaining} protégée(s)</strong></dd></div>
                                <div><dt>Compartiment Public</dt><dd>${quotaState.configuredPublicQuota} initial · ${quotaState.usedPublicPool} consommée(s) · <strong>${quotaState.publicRemaining} accessible(s)</strong></dd></div>
                            </dl>

                            <div class="action-row" style="margin-top:1rem;">
                                <a class="button client-secondary admin-btn-sm" href="${ctx}/admin/rules?eventId=${event.id}">Modifier les quotas</a>
                                <a class="button client-secondary admin-btn-sm" href="${ctx}/admin/priorities/new?eventId=${event.id}">Attribuer une priorité pour cet événement</a>
                            </div>
                        </section>

                        <section class="admin-panel" aria-labelledby="event-bookings-title">
                            <div class="admin-panel-header">
                                <div>
                                    <h2 id="event-bookings-title">Réservations liées (${fn:length(reservations)})</h2>
                                    <p class="admin-panel-subtitle">Historique des réservations effectuées pour cet événement</p>
                                </div>
                                <a class="client-link" href="${ctx}/admin/reservations?eventId=${event.id}">Ouvrir dans Réservations</a>
                            </div>

                            <c:choose>
                                <c:when test="${empty reservations}">
                                    <div class="admin-empty">
                                        <h3>Aucune réservation</h3>
                                        <p>Aucune réservation n’a encore été enregistrée pour cet événement.</p>
                                    </div>
                                </c:when>
                                <c:otherwise>
                                    <div class="admin-table-wrap">
                                        <table class="admin-table">
                                            <thead>
                                                <tr>
                                                    <th>Référence</th>
                                                    <th>Source</th>
                                                    <th>Priorité</th>
                                                    <th>Bénéficiaire</th>
                                                    <th>Date</th>
                                                    <th>Places</th>
                                                    <th>Total</th>
                                                    <th>Statut</th>
                                                </tr>
                                            </thead>
                                            <tbody>
                                                <c:forEach var="res" items="${reservations}">
                                                    <tr>
                                                        <td><a class="admin-cell-title" href="${ctx}/admin/reservations/${res.id}">EVT-${res.id}</a></td>
                                                        <td><span class="admin-badge ${res.sourceCode eq 'GUICHET' ? 'admin-badge--UTILISE' : (res.sourceCode eq 'INVITATION' ? 'admin-badge--INVITATION' : 'admin-badge--BROUILLON')}"><c:out value="${res.sourceLabel}" /></span></td>
                                                        <td><span class="admin-badge admin-badge--${res.priorityCode}"><c:out value="${res.priorityLabel}" /></span></td>
                                                        <td>
                                                            <strong><c:out value="${res.clientName}" /></strong>
                                                            <c:if test="${not empty res.clientEmail}"><span class="admin-cell-sub"><c:out value="${res.clientEmail}" /></span></c:if>
                                                        </td>
                                                        <td><c:out value="${res.bookedAt}" /></td>
                                                        <td>${res.quantity}</td>
                                                        <td><strong><c:out value="${res.total}" /></strong></td>
                                                        <td><span class="admin-badge admin-badge--${res.statusCode}"><c:out value="${res.statusLabel}" /></span></td>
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
