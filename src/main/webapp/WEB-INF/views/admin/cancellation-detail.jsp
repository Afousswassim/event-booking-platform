<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<c:set var="ctx" value="${pageContext.request.contextPath}" />
<c:set var="pageTitle" value="Demande ANN-${req.id}" />
<!doctype html>
<html lang="fr">
<head>
    <%@ include file="/WEB-INF/views/fragments/head.jspf" %>
    <link rel="stylesheet" href="${ctx}/css/client.css">
    <link rel="stylesheet" href="${ctx}/css/admin.css?v=6">
    <script defer src="${ctx}/js/admin.js?v=6"></script>
</head>
<body class="site-page">
    <%@ include file="/WEB-INF/views/fragments/header.jspf" %>
    <main id="main-content">
        <header class="client-hero admin-hero">
            <div class="site-container client-hero-content">
                <div>
                    <p class="site-kicker">Instruction administrative</p>
                    <h1>Dossier ANN-${req.id} · EVT-${req.reservationId}</h1>
                    <p><c:out value="${req.eventTitle}" /> · <c:out value="${req.beneficiaryName}" /></p>
                </div>
                <div class="action-row">
                    <a class="button button-outline" href="${ctx}/admin/reservations/${req.reservationId}">Voir réservation EVT-${req.reservationId}</a>
                    <a class="button button-outline" href="${ctx}/admin/cancellations">Toutes les annulations</a>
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
                            <a href="${ctx}/admin/cancellations">Annulations</a>
                            <span aria-hidden="true">/</span>
                            <span aria-current="page">ANN-${req.id}</span>
                        </nav>

                        <%@ include file="/WEB-INF/views/fragments/admin-alerts.jspf" %>

                        <div class="admin-grid-2">
                            <section class="admin-panel" aria-labelledby="cancel-req-summary">
                                <div class="admin-panel-header">
                                    <div>
                                        <h2 id="cancel-req-summary">Demande &amp; réservation</h2>
                                        <p class="admin-panel-subtitle">Créée le <c:out value="${req.createdAt}" /></p>
                                    </div>
                                    <span class="admin-badge admin-badge--${req.statusCode}"><c:out value="${req.statusLabel}" /></span>
                                </div>
                                <dl class="admin-meta-grid" style="grid-template-columns: repeat(2, minmax(0, 1fr));">
                                    <div><dt>Mode de traitement</dt><dd><c:out value="${req.modeLabel}" /></dd></div>
                                    <div><dt>Canal d’origine</dt><dd><c:out value="${req.sourceLabel}" /></dd></div>
                                    <div><dt>Bénéficiaire</dt><dd><c:out value="${req.beneficiaryName}" /><span class="admin-cell-sub"><c:out value="${req.beneficiaryEmail}" /></span></dd></div>
                                    <div>
                                        <dt>Événement</dt>
                                        <dd><a class="admin-cell-title" href="${ctx}/admin/events/${req.eventId}"><c:out value="${req.eventTitle}" /></a><span class="admin-cell-sub"><c:out value="${req.eventDateTime}" /> · <c:out value="${req.eventStatusLabel}" /></span></dd>
                                    </div>
                                    <div>
                                        <dt>Priorité &amp; impact quotas</dt>
                                        <dd>
                                            <span class="admin-badge admin-badge--${req.priorityCode}"><c:out value="${req.priorityLabel}" /></span>
                                            <span class="admin-cell-sub">${req.allocatedVipPlaces} VIP · ${req.allocatedPriorityPlaces} Prio · ${req.allocatedPublicPlaces} Public</span>
                                        </dd>
                                    </div>
                                    <div>
                                        <dt>Règles actuelles de l’événement</dt>
                                        <dd>
                                            ${effectiveRules.cancellationsEnabled ? 'Annulations actives' : 'Annulations fermées'} · Délai ${effectiveRules.cancellationCutoffHours} h
                                            <c:if test="${not ruleAllowedNow}">
                                                <span class="admin-cell-sub" style="color:#993824;"><c:out value="${ruleReasonNow}" /></span>
                                            </c:if>
                                        </dd>
                                    </div>
                                </dl>
                                <div style="margin-top:1rem;padding-top:1rem;border-top:1px solid var(--client-border);">
                                    <h3 style="margin:0 0 .35rem;font-size:.95rem;">Motif du demandeur</h3>
                                    <p style="margin:0;color:var(--client-muted);white-space:pre-wrap;">
                                        <c:out value="${empty req.clientReason ? 'Aucun motif saisi.' : req.clientReason}" />
                                    </p>
                                </div>
                                <c:if test="${not empty req.processedAt}">
                                    <div style="margin-top:1rem;padding-top:1rem;border-top:1px solid var(--client-border);">
                                        <h3 style="margin:0 0 .35rem;font-size:.95rem;">Décision enregistrée</h3>
                                        <p style="margin:0;color:var(--client-muted);">
                                            Traitée le <c:out value="${req.processedAt}" />
                                            <c:if test="${not empty req.processedByName}"> par <strong><c:out value="${req.processedByName}" /></strong></c:if>
                                            <c:if test="${req.adminOverride}"> · <span class="admin-badge admin-badge--BROUILLON">Dérogation explicite</span></c:if>
                                        </p>
                                        <c:if test="${not empty req.adminComment}">
                                            <p style="margin:.4rem 0 0;color:var(--color-midnight);"><c:out value="${req.adminComment}" /></p>
                                        </c:if>
                                    </div>
                                </c:if>
                            </section>

                            <section class="admin-panel" aria-labelledby="refund-tracking-title">
                                <div class="admin-panel-header">
                                    <div>
                                        <h2 id="refund-tracking-title">Suivi administratif du remboursement théorique</h2>
                                        <p class="admin-panel-subtitle">Montant théorique calculé sur le tarif figé lors de la réservation (sans transaction bancaire)</p>
                                    </div>
                                    <span class="admin-badge admin-badge--${req.refundStatusCode}"><c:out value="${req.refundStatusLabel}" /></span>
                                </div>

                                <dl class="admin-meta-grid" style="grid-template-columns: repeat(2, minmax(0, 1fr));">
                                    <div><dt>Montant initial figé</dt><dd><strong><c:out value="${req.initialAmount}" /></strong></dd></div>
                                    <div><dt>Taux théorique appliqué</dt><dd>${req.appliedRefundPercent} %</dd></div>
                                    <div><dt>Montant théoriquement remboursable</dt><dd style="color:var(--color-violet);font-weight:800;"><c:out value="${req.refundableAmount}" /></dd></div>
                                    <div><dt>Montant non remboursable</dt><dd><c:out value="${req.nonRefundableAmount}" /></dd></div>
                                </dl>

                                <c:if test="${req.refundStatusCode eq 'PROCESSED_MANUALLY'}">
                                    <div class="admin-alert admin-alert-success" style="margin-top:1rem;">
                                        <span>
                                            Traitement manuel déclaré le <c:out value="${req.refundUpdatedAt}" />
                                            <c:if test="${not empty req.refundUpdatedByName}"> par <strong><c:out value="${req.refundUpdatedByName}" /></strong></c:if>.
                                            Référence : <code class="admin-code"><c:out value="${req.refundReference}" /></code>
                                            <c:if test="${not empty req.refundNote}"> — <c:out value="${req.refundNote}" /></c:if>
                                        </span>
                                    </div>
                                </c:if>

                                <c:if test="${req.statusCode eq 'APPROVED' and req.refundStatusCode eq 'PENDING'}">
                                    <form method="post" action="${ctx}/admin/cancellations"
                                          data-confirm="Déclarer ce remboursement théorique comme traité manuellement hors plateforme ?"
                                          style="margin-top:1.15rem;padding-top:1rem;border-top:1px solid var(--client-border);display:grid;gap:.85rem;">
                                        <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}' />">
                                        <input type="hidden" name="action" value="markRefund">
                                        <input type="hidden" name="id" value="${req.id}">
                                        <div class="admin-field">
                                            <label for="refund-ref">Référence ou justification du traitement manuel *</label>
                                            <input id="refund-ref" class="admin-input" name="refundReference" maxlength="120" required
                                                   placeholder="Ex. VIR-MAN-2026-0412 ou Avoir guichet #88">
                                        </div>
                                        <div class="admin-field">
                                            <label for="refund-note">Note interne (optionnelle)</label>
                                            <input id="refund-note" class="admin-input" name="refundNote" maxlength="255"
                                                   placeholder="Précision sur le traitement administratif externe">
                                        </div>
                                        <div class="action-row">
                                            <button class="button button-primary" type="submit">Déclarer un traitement manuel</button>
                                        </div>
                                    </form>
                                </c:if>
                            </section>
                        </div>

                        <c:if test="${req.statusCode eq 'PENDING'}">
                            <section class="admin-panel" aria-labelledby="decision-panel-title">
                                <div class="admin-panel-header">
                                    <div>
                                        <h2 id="decision-panel-title">Décision administrative sur cette demande</h2>
                                        <p class="admin-panel-subtitle">Tant qu’aucune décision n’est prise, les places et billets restent actifs.</p>
                                    </div>
                                </div>

                                <c:if test="${usedTicketsCount gt 0}">
                                    <div class="admin-alert admin-alert-error" style="margin-bottom:1rem;" role="alert">
                                        <span>Attention : ${usedTicketsCount} billet(s) de cette réservation ont déjà été utilisés à l’entrée. L’acceptation sera refusée et la demande expirera pour préserver l’intégrité.</span>
                                    </div>
                                </c:if>

                                <div class="admin-grid-2">
                                    <form class="admin-rule-group" method="post" action="${ctx}/admin/cancellations"
                                          data-confirm="Confirmer l’acceptation de ANN-${req.id} et l’annulation définitive de EVT-${req.reservationId} ?">
                                        <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}' />">
                                        <input type="hidden" name="action" value="approve">
                                        <input type="hidden" name="id" value="${req.id}">
                                        <h3>Accepter l’annulation</h3>
                                        <div class="admin-field">
                                            <label for="approve-comment">Commentaire administratif (optionnel)</label>
                                            <textarea id="approve-comment" class="admin-textarea" name="adminComment" maxlength="500"
                                                      placeholder="Justification de l’acceptation…"></textarea>
                                        </div>
                                        <c:if test="${not ruleAllowedNow and usedTicketsCount eq 0}">
                                            <label class="admin-check" for="approve-override">
                                                <input id="approve-override" type="checkbox" name="allowRuleOverride" value="true">
                                                <span>
                                                    Dérogation explicite aux règles actuelles
                                                    <small><c:out value="${ruleReasonNow}" /></small>
                                                </span>
                                            </label>
                                        </c:if>
                                        <label class="admin-check" for="approve-confirm">
                                            <input id="approve-confirm" type="checkbox" name="confirmed" value="yes" required>
                                            <span>Je confirme l’annulation de la réservation EVT-${req.reservationId}, l’invalidation des billets valides et la libération des places.</span>
                                        </label>
                                        <div class="action-row">
                                            <button class="button button-primary" type="submit">Accepter et annuler la réservation</button>
                                        </div>
                                    </form>

                                    <form class="admin-rule-group" method="post" action="${ctx}/admin/cancellations"
                                          data-confirm="Confirmer le refus de la demande ANN-${req.id} ? La réservation restera confirmée.">
                                        <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}' />">
                                        <input type="hidden" name="action" value="reject">
                                        <input type="hidden" name="id" value="${req.id}">
                                        <h3>Refuser la demande</h3>
                                        <div class="admin-field">
                                            <label for="reject-comment">Motif du refus * (visible par le client)</label>
                                            <textarea id="reject-comment" class="admin-textarea" name="adminComment" maxlength="500" required
                                                      placeholder="Expliquez la raison du refus…"></textarea>
                                        </div>
                                        <label class="admin-check" for="reject-confirm">
                                            <input id="reject-confirm" type="checkbox" name="confirmed" value="yes" required>
                                            <span>Je confirme le refus de cette demande : la réservation et les billets restent valides.</span>
                                        </label>
                                        <div class="action-row">
                                            <button class="button admin-btn-danger" type="submit">Refuser la demande</button>
                                        </div>
                                    </form>
                                </div>
                            </section>
                        </c:if>

                        <section class="admin-panel" aria-labelledby="cancel-tickets-title">
                            <div class="admin-panel-header">
                                <div>
                                    <h2 id="cancel-tickets-title">Billets de la réservation EVT-${req.reservationId} (${fn:length(tickets)})</h2>
                                    <p class="admin-panel-subtitle">${usedTicketsCount} billet(s) déjà utilisé(s) à l’entrée</p>
                                </div>
                            </div>
                            <div class="admin-table-wrap">
                                <table class="admin-table">
                                    <thead>
                                        <tr>
                                            <th># Billet</th>
                                            <th>Code unique</th>
                                            <th>Statut</th>
                                            <th>Date d’utilisation</th>
                                        </tr>
                                    </thead>
                                    <tbody>
                                        <c:forEach var="t" items="${tickets}">
                                            <tr>
                                                <td>#${t.id}</td>
                                                <td><code class="admin-code"><c:out value="${t.code}" /></code></td>
                                                <td><span class="admin-badge admin-badge--${t.statusCode}"><c:out value="${t.statusLabel}" /></span></td>
                                                <td><c:out value="${empty t.usedAt ? 'Non utilisé' : t.usedAt}" /></td>
                                            </tr>
                                        </c:forEach>
                                    </tbody>
                                </table>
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
