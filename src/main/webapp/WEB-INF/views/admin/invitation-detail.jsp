<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<c:set var="ctx" value="${pageContext.request.contextPath}" />
<c:set var="pageTitle" value="Invitation INV-${invitation.id}" />
<!doctype html>
<html lang="fr">
<head>
    <%@ include file="/WEB-INF/views/fragments/admin-head.jspf" %>
</head>
<c:set var="adminSubpage" value="INV-${invitation.id}" />
<%@ include file="/WEB-INF/views/fragments/admin-layout-start.jspf" %>
        <header class="admin-page-heading">
            <div class="admin-page-heading-inner">
                <div>
                    <p class="admin-page-kicker">Invitation INV-${invitation.id}</p>
                    <h1><c:out value="${invitation.label}" /></h1>
                    <p><c:out value="${invitation.eventTitle}" /> · <c:out value="${invitation.eventDateTime}" /></p>
                </div>
                <div class="action-row">
                    <a class="button button-primary" href="${ctx}/admin/invitations/new?eventId=${invitation.eventId}"><svg class="admin-icon" aria-hidden="true"><use href="#admin-icon-plus" /></svg>Nouvelle pour cet événement</a>
                    <a class="button button-outline" href="${ctx}/admin/invitations">Toutes les invitations</a>
                </div>
            </div>
        </header>

                    <div class="admin-main">
                        <%@ include file="/WEB-INF/views/fragments/admin-alerts.jspf" %>

                        <section class="admin-panel" aria-labelledby="inv-share-title">
                            <div class="admin-panel-header">
                                <div>
                                    <h2 id="inv-share-title">Lien de partage sécurisé</h2>
                                    <p class="admin-panel-subtitle">Jeton cryptographique unique — copiez ce lien pour le partager manuellement à vos invités.</p>
                                </div>
                                <span class="admin-badge admin-badge--${invitation.statusCode}"><c:out value="${invitation.statusLabel}" /></span>
                            </div>

                            <div class="admin-copy-row">
                                <label class="visually-hidden" for="inv-share-url">URL du lien d’invitation</label>
                                <input id="inv-share-url" class="admin-input" type="text" readonly value="<c:out value='${invitation.inviteUrl}' />">
                                <button type="button" class="button button-primary" data-copy-invite data-copy-target="inv-share-url">Copier le lien</button>
                                <a class="button client-secondary" href="<c:out value='${invitation.inviteUrl}' />" target="_blank" rel="noopener noreferrer">Ouvrir la page ↗</a>
                            </div>
                        </section>

                        <section class="admin-panel" aria-labelledby="inv-detail-title">
                            <div class="admin-panel-header">
                                <h2 id="inv-detail-title">Informations de l’invitation</h2>
                            </div>

                            <dl class="admin-meta-grid">
                                <div><dt>Libellé</dt><dd><c:out value="${invitation.label}" /></dd></div>
                                <div>
                                    <dt>Événement</dt>
                                    <dd><a class="admin-cell-title" href="${ctx}/admin/events/${invitation.eventId}"><c:out value="${invitation.eventTitle}" /></a></dd>
                                </div>
                                <div><dt>Utilisations</dt><dd>${invitation.usedCount} / ${invitation.maxUses} (${invitation.remainingUses} restante(s))</dd></div>
                                <div><dt>Créée le</dt><dd><c:out value="${invitation.createdAt}" /> · <c:out value="${invitation.creatorName}" /></dd></div>
                                <div><dt>Expire le</dt><dd><c:out value="${invitation.expiresAt}" /></dd></div>
                                <div>
                                    <dt>Révocation</dt>
                                    <dd>
                                        <c:choose>
                                            <c:when test="${not empty invitation.revokedAt}">Révoquée le <c:out value="${invitation.revokedAt}" /></c:when>
                                            <c:otherwise>Non révoquée</c:otherwise>
                                        </c:choose>
                                    </dd>
                                </div>
                            </dl>

                            <div class="action-row" style="margin-top: 1.25rem; padding-top: 1rem; border-top: 1px solid var(--client-border);">
                                <c:if test="${invitation.revocable}">
                                    <form method="post" action="${ctx}/admin/invitations"
                                          data-confirm="Révoquer cette invitation ? Les réservations déjà confirmées resteront conservées.">
                                        <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}' />">
                                        <input type="hidden" name="action" value="revoke">
                                        <input type="hidden" name="id" value="${invitation.id}">
                                        <button class="button admin-btn-warning" type="submit">Révoquer l’invitation</button>
                                    </form>
                                </c:if>
                                <a class="button client-secondary" href="${ctx}/admin/events/${invitation.eventId}">Fiche événement</a>
                            </div>
                        </section>

                        <section class="admin-panel" aria-labelledby="inv-notify-title">
                            <div class="admin-panel-header">
                                <div>
                                    <h2 id="inv-notify-title">Envoyer ce lien d’invitation par e-mail</h2>
                                    <p class="admin-panel-subtitle">Envoi réel via Brevo · L’envoi ne consomme aucune utilisation de l’invitation.</p>
                                </div>
                                <a class="button client-secondary admin-btn-sm" href="${ctx}/admin/notifications">Historique des e-mails</a>
                            </div>

                            <c:choose>
                                <c:when test="${invitation.statusCode ne 'ACTIVE'}">
                                    <div class="admin-warn-box">
                                        Cette invitation est actuellement « <c:out value="${invitation.statusLabel}" /> » : aucun envoi de notification n’est autorisé.
                                    </div>
                                </c:when>
                                <c:when test="${not notifRules.notificationsEnabled or not notifRules.invitationNotifEnabled or not notifRules.emailNotificationsEnabled}">
                                    <div class="admin-warn-box">
                                        Les notifications d’invitation par e-mail sont désactivées pour cet événement.
                                        <a class="client-link" href="${ctx}/admin/rules?eventId=${invitation.eventId}">Configurer les règles</a>
                                    </div>
                                </c:when>
                                <c:otherwise>
                                    <div class="admin-rule-group" style="margin-bottom:1.1rem;">
                                        <h3>Aperçu e-mail (<c:out value="${previewEmailSubject}" />)</h3>
                                        <pre class="notif-pre"><c:out value="${previewEmailText}" /></pre>
                                    </div>

                                    <form method="post" action="${ctx}/admin/invitations">
                                        <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}' />">
                                        <input type="hidden" name="action" value="sendNotification">
                                        <input type="hidden" name="id" value="${invitation.id}">
                                        <input type="hidden" name="sendChannel" value="EMAIL">

                                        <div class="admin-form-grid">
                                            <div class="admin-field">
                                                <label for="inv-send-email">Adresse e-mail destinataire</label>
                                                <input id="inv-send-email" class="admin-input" type="email" name="recipientEmail" maxlength="150" placeholder="invite@exemple.ma" required>
                                            </div>
                                            <div class="admin-field admin-field--wide">
                                                <label for="inv-send-note">Message d’accompagnement (facultatif)</label>
                                                <input id="inv-send-note" class="admin-input" name="customNote" maxlength="250" placeholder="Nous avons le plaisir de vous convier à cet événement.">
                                            </div>
                                        </div>
                                        <label class="admin-check" for="inv-send-confirm" style="margin-top:.85rem;">
                                            <input id="inv-send-confirm" type="checkbox" name="confirmed" value="yes" required>
                                            <span>Je confirme l’envoi de ce lien d’invitation par e-mail (sans consommer d’utilisation).</span>
                                        </label>
                                        <div class="action-row" style="margin-top:1rem;">
                                            <button class="button button-primary" type="submit">Envoyer l’invitation</button>
                                        </div>
                                    </form>
                                </c:otherwise>
                            </c:choose>
                        </section>

                        <section class="admin-panel" aria-labelledby="inv-res-title">
                            <div class="admin-panel-header">
                                <div>
                                    <h2 id="inv-res-title">Réservations générées (${fn:length(reservations)})</h2>
                                    <p class="admin-panel-subtitle">Historique conservé même après expiration ou révocation.</p>
                                </div>
                            </div>

                            <c:choose>
                                <c:when test="${empty reservations}">
                                    <div class="admin-empty">
                                        <h3>Aucune réservation pour le moment</h3>
                                        <p>Les réservations confirmées via ce lien apparaîtront ici.</p>
                                    </div>
                                </c:when>
                                <c:otherwise>
                                    <div class="admin-table-wrap">
                                        <table class="admin-table">
                                            <thead>
                                                <tr>
                                                    <th>Référence</th>
                                                    <th>Client</th>
                                                    <th>Date</th>
                                                    <th>Billets</th>
                                                    <th>Statut</th>
                                                    <th>Action</th>
                                                </tr>
                                            </thead>
                                            <tbody>
                                                <c:forEach var="res" items="${reservations}">
                                                    <tr>
                                                        <td><a class="admin-cell-title" href="${ctx}/admin/reservations/${res.id}">EVT-${res.id}</a></td>
                                                        <td>
                                                            <strong><c:out value="${res.clientName}" /></strong>
                                                            <span class="admin-cell-sub"><c:out value="${res.clientEmail}" /></span>
                                                        </td>
                                                        <td><c:out value="${res.bookedAt}" /></td>
                                                        <td>${res.quantity}</td>
                                                        <td><span class="admin-badge admin-badge--${res.statusCode}"><c:out value="${res.statusLabel}" /></span></td>
                                                        <td><a class="button client-secondary admin-btn-sm" href="${ctx}/admin/reservations/${res.id}">Voir</a></td>
                                                    </tr>
                                                </c:forEach>
                                            </tbody>
                                        </table>
                                    </div>
                                </c:otherwise>
                            </c:choose>
                        </section>
                    </div>
<%@ include file="/WEB-INF/views/fragments/admin-layout-end.jspf" %>
</html>
