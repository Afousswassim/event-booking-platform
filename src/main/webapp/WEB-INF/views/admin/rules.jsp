<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<c:set var="ctx" value="${pageContext.request.contextPath}" />
<c:set var="pageTitle" value="Règles de gestion" />
<!doctype html>
<html lang="fr">
<head>
    <%@ include file="/WEB-INF/views/fragments/admin-head.jspf" %>
</head>
<%@ include file="/WEB-INF/views/fragments/admin-layout-start.jspf" %>
        <header class="admin-page-heading">
            <div class="admin-page-heading-inner">
                <div>
                    <h1>Règles de gestion</h1>
                    <p>Définissez les paramètres globaux de réservation et d’annulation, ou personnalisez des exceptions par événement sans redémarrage.</p>
                </div>
                <a class="button button-outline" href="${ctx}/admin/events">Voir les événements</a>
            </div>
        </header>

                    <div class="admin-main">
                        <%@ include file="/WEB-INF/views/fragments/admin-alerts.jspf" %>

                        <section class="admin-panel" aria-labelledby="global-rules-title">
                            <div class="admin-panel-header">
                                <div>
                                    <h2 id="global-rules-title">Règles globales par défaut</h2>
                                    <p class="admin-panel-subtitle">Appliquées automatiquement à tous les événements ne disposant pas d’une configuration spécifique.</p>
                                </div>
                                <span class="admin-badge admin-badge--UTILISE">Par défaut</span>
                            </div>

                            <form method="post" action="${ctx}/admin/rules">
                                <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}' />">
                                <input type="hidden" name="action" value="saveGlobal">
                                <c:if test="${not empty selectedEventId}">
                                    <input type="hidden" name="selectedEventId" value="${selectedEventId}">
                                </c:if>

                                <c:set var="ruleScope" value="global" />
                                <c:set var="ruleScopeLabel" value="globales" />
                                <%@ include file="/WEB-INF/views/fragments/admin-rule-nav.jspf" %>
                                <div class="admin-rule-sections">
                                    <div class="admin-rule-group" id="global-online">
                                        <h3>Réservations en ligne</h3>
                                        <label class="admin-check" for="global-res-enabled">
                                            <input id="global-res-enabled" type="checkbox" name="reservationsEnabled" value="true"
                                                   ${globalRules.reservationsEnabled ? 'checked' : ''}>
                                            <span>
                                                Autoriser les nouvelles réservations
                                                <small>Si décoché, les clients ne peuvent plus effectuer de nouvelles réservations (les réservations existantes sont conservées).</small>
                                            </span>
                                        </label>
                                        <div class="admin-field">
                                            <label for="global-max-tickets">Nombre maximal de billets par réservation</label>
                                            <input id="global-max-tickets" class="admin-input" type="number" name="maxTicketsPerReservation"
                                                   min="1" max="100" required value="${globalRules.maxTicketsPerReservation}">
                                            <p class="admin-field-hint">Compris entre 1 et 100 billets par commande client.</p>
                                        </div>
                                        <div class="admin-field">
                                            <label for="global-res-cutoff">Délai limite avant le début (en heures)</label>
                                            <input id="global-res-cutoff" class="admin-input" type="number" name="reservationCutoffHours"
                                                   min="0" max="8760" required value="${globalRules.reservationCutoffHours}">
                                            <p class="admin-field-hint">0 = réservations ouvertes jusqu’à l’heure de début de l’événement.</p>
                                        </div>
                                    </div>

                                    <div class="admin-rule-group" id="global-counter">
                                        <h3>Distribution au guichet</h3>
                                        <label class="admin-check" for="global-counter-enabled">
                                            <input id="global-counter-enabled" type="checkbox" name="counterDistributionEnabled" value="true"
                                                   ${globalRules.counterDistributionEnabled ? 'checked' : ''}>
                                            <span>
                                                Autoriser la distribution au guichet
                                                <small>L’ouverture générale des réservations et le délai limite s’appliquent également au guichet. Ce paramètre active ou désactive spécifiquement le canal guichet.</small>
                                            </span>
                                        </label>
                                        <div class="admin-field" style="max-width: 24rem;">
                                            <label for="global-counter-max">Nombre maximal de billets par opération au guichet</label>
                                            <input id="global-counter-max" class="admin-input" type="number" name="counterMaxTicketsPerOperation"
                                                   min="1" max="100" required value="${globalRules.counterMaxTicketsPerOperation}">
                                            <p class="admin-field-hint">Plafond propre aux distributions effectuées par un agent (1 à 100 billets).</p>
                                        </div>
                                    </div>

                                    <div class="admin-rule-group" id="global-invites">
                                        <h3>Invitations</h3>
                                        <label class="admin-check" for="global-inv-enabled">
                                            <input id="global-inv-enabled" type="checkbox" name="invitationsEnabled" value="true"
                                                   ${globalRules.invitationsEnabled ? 'checked' : ''}>
                                            <span>
                                                Autoriser les réservations par lien d’invitation
                                                <small>Respecte l’ouverture générale des réservations, le plafond de billets par commande et le délai limite avant l’événement. La désactivation bloque immédiatement toute nouvelle utilisation ; la modification des plafonds ne modifie pas rétroactivement les invitations déjà émises.</small>
                                            </span>
                                        </label>
                                        <div class="admin-grid-2">
                                            <div class="admin-field">
                                                <label for="global-inv-validity">Durée maximale de validité (en heures)</label>
                                                <input id="global-inv-validity" class="admin-input" type="number" name="invitationValidityHours"
                                                       min="1" max="8760" required value="${globalRules.invitationValidityHours}">
                                                <p class="admin-field-hint">Durée autorisée lors de la création d’un lien (1 à 8760 heures).</p>
                                            </div>
                                            <div class="admin-field">
                                                <label for="global-inv-max-uses">Nombre maximal d’utilisations par invitation</label>
                                                <input id="global-inv-max-uses" class="admin-input" type="number" name="invitationMaxUses"
                                                       min="1" max="10000" required value="${globalRules.invitationMaxUses}">
                                                <p class="admin-field-hint">Plafond configurable à la création d’une invitation (1 à 10000 utilisations).</p>
                                            </div>
                                        </div>
                                    </div>

                                    <div class="admin-rule-group" id="global-priority">
                                        <h3>Priorités et quotas</h3>
                                        <label class="admin-check" for="global-priority-enabled">
                                            <input id="global-priority-enabled" type="checkbox" name="priorityBookingEnabled" value="true"
                                                   ${globalRules.priorityBookingEnabled ? 'checked' : ''}>
                                            <span>
                                                Activer les quotas prioritaires (VIP et Prioritaire)
                                                <small>Les pourcentages globaux sont convertis par arrondi entier inférieur pour chaque événement héritant des règles globales. Une priorité ne contourne jamais la fermeture des réservations, les délais ou les plafonds de billets.</small>
                                            </span>
                                        </label>
                                        <c:if test="${globalCutoffConflict}">
                                            <div class="admin-warn-box" role="status">
                                                Attention : le délai limite général de réservation (${globalRules.reservationCutoffHours} h) est supérieur ou égal au délai de libération des quotas (${globalRules.priorityWindowHours} h). Aucune place libérée ne pourra être réservée après la libération.
                                            </div>
                                        </c:if>
                                        <div class="admin-grid-2" style="grid-template-columns: repeat(3, minmax(0, 1fr));">
                                            <div class="admin-field">
                                                <label for="global-priority-vip">Quota VIP global (%)</label>
                                                <input id="global-priority-vip" class="admin-input" type="number" name="priorityVipQuota"
                                                       min="0" max="100" required value="${globalRules.priorityVipQuota}">
                                                <p class="admin-field-hint">0 à 100 % réservés au niveau VIP.</p>
                                            </div>
                                            <div class="admin-field">
                                                <label for="global-priority-pri">Quota Prioritaire global (%)</label>
                                                <input id="global-priority-pri" class="admin-input" type="number" name="priorityQuota"
                                                       min="0" max="100" required value="${globalRules.priorityQuota}">
                                                <p class="admin-field-hint">VIP % + Prioritaire % &le; 100 %.</p>
                                            </div>
                                            <div class="admin-field">
                                                <label for="global-priority-window">Libération automatique (h avant début)</label>
                                                <input id="global-priority-window" class="admin-input" type="number" name="priorityWindowHours"
                                                       min="0" max="8760" required value="${globalRules.priorityWindowHours}">
                                                <p class="admin-field-hint">Ex. 24 libère les places protégées 24h avant.</p>
                                            </div>
                                        </div>
                                    </div>

                                    <div class="admin-rule-group" id="global-cancel">
                                        <h3>Annulations et remboursement théorique</h3>
                                        <input type="hidden" name="invitationCancellationsEnabledPresent" value="1">
                                        <label class="admin-check" for="global-cancel-enabled">
                                            <input id="global-cancel-enabled" type="checkbox" name="cancellationsEnabled" value="true"
                                                   ${globalRules.cancellationsEnabled ? 'checked' : ''}>
                                            <span>
                                                Autoriser les annulations par les clients
                                                <small>Si décoché, les clients ne peuvent plus annuler ou soumettre de demande depuis leur espace.</small>
                                            </span>
                                        </label>
                                        <div class="admin-field">
                                            <label for="global-cancel-mode">Mode de traitement</label>
                                            <select id="global-cancel-mode" class="admin-select" name="cancellationMode">
                                                <option value="AUTOMATIC" ${globalRules.cancellationMode.name() eq 'AUTOMATIC' ? 'selected' : ''}>Automatique (annulation immédiate)</option>
                                                <option value="ADMIN_APPROVAL" ${globalRules.cancellationMode.name() eq 'ADMIN_APPROVAL' ? 'selected' : ''}>Validation administrative requise</option>
                                            </select>
                                        </div>
                                        <div class="admin-field">
                                            <label for="global-cancel-cutoff">Délai limite d’annulation avant le début (en heures)</label>
                                            <input id="global-cancel-cutoff" class="admin-input" type="number" name="cancellationCutoffHours"
                                                   min="0" max="8760" required value="${globalRules.cancellationCutoffHours}">
                                            <p class="admin-field-hint">Exemple : 24 autorise la demande jusqu’à 24 h avant le début. 0 = jusqu’au début.</p>
                                        </div>
                                        <label class="admin-check" for="global-cancel-reason-req">
                                            <input id="global-cancel-reason-req" type="checkbox" name="cancellationReasonRequired" value="true"
                                                   ${globalRules.cancellationReasonRequired ? 'checked' : ''}>
                                            <span>Exiger un motif client obligatoire</span>
                                        </label>
                                        <label class="admin-check" for="global-inv-cancel-enabled">
                                            <input id="global-inv-cancel-enabled" type="checkbox" name="invitationCancellationsEnabled" value="true"
                                                   ${globalRules.invitationCancellationsEnabled ? 'checked' : ''}>
                                            <span>Autoriser les demandes sur réservations par invitation</span>
                                        </label>
                                        <div class="admin-grid-2">
                                            <div class="admin-field">
                                                <label for="global-refund-policy">Politique de remboursement théorique</label>
                                                <select id="global-refund-policy" class="admin-select" name="refundPolicy">
                                                    <option value="NONE" ${globalRules.refundPolicy.name() eq 'NONE' ? 'selected' : ''}>Aucun remboursement (0 %)</option>
                                                    <option value="PARTIAL" ${globalRules.refundPolicy.name() eq 'PARTIAL' ? 'selected' : ''}>Partiel (% configurable)</option>
                                                    <option value="FULL" ${globalRules.refundPolicy.name() eq 'FULL' ? 'selected' : ''}>Intégral (100 %)</option>
                                                </select>
                                            </div>
                                            <div class="admin-field">
                                                <label for="global-refund-rate">Taux partiel (%)</label>
                                                <input id="global-refund-rate" class="admin-input" type="number" name="refundRatePercent"
                                                       min="0" max="100" value="${globalRules.refundRatePercent}">
                                                <p class="admin-field-hint">Suivi administratif uniquement (sans passerelle de paiement).</p>
                                            </div>
                                        </div>
                                    </div>

                                    <div class="admin-rule-group" id="global-notifications">
                                        <h3>Notifications</h3>
                                        <input type="hidden" name="notificationsSectionPresent" value="1">
                                        <p class="admin-panel-subtitle">Contrôle l’activation métier des canaux et des types de messages. Le mode technique (DEMO / REAL) se règle dans <a class="client-link" href="${ctx}/admin/notifications/settings">Notifications → Paramètres</a>.</p>
                                        <label class="admin-check" for="global-notif-enabled">
                                            <input id="global-notif-enabled" type="checkbox" name="notificationsEnabled" value="true"
                                                   ${globalRules.notificationsEnabled ? 'checked' : ''}>
                                            <span>Activer le module de notifications globales</span>
                                        </label>
                                        <div class="admin-grid-2">
                                            <label class="admin-check" for="global-email-enabled">
                                                <input id="global-email-enabled" type="checkbox" name="emailNotificationsEnabled" value="true"
                                                       ${globalRules.emailNotificationsEnabled ? 'checked' : ''}>
                                                <span>Activer les e-mails</span>
                                            </label>
                                            <c:choose>
                                                <c:when test="${smsChannelEnabled}">
                                            <label class="admin-check" for="global-sms-enabled">
                                                <input id="global-sms-enabled" type="checkbox" name="smsNotificationsEnabled" value="true"
                                                       ${globalRules.smsNotificationsEnabled ? 'checked' : ''}>
                                                <span>Activer les SMS</span>
                                            </label>
                                                </c:when>
                                                <c:otherwise>
                                                    <c:if test="${globalRules.smsNotificationsEnabled}"><input type="hidden" name="smsNotificationsEnabled" value="true"></c:if>
                                                    <p class="admin-field-hint">Envoi SMS désactivé par la configuration serveur.</p>
                                                </c:otherwise>
                                            </c:choose>
                                            <label class="admin-check" for="global-booking-notif">
                                                <input id="global-booking-notif" type="checkbox" name="bookingConfirmationNotifEnabled" value="true"
                                                       ${globalRules.bookingConfirmationNotifEnabled ? 'checked' : ''}>
                                                <span>Confirmations en ligne &amp; invitation</span>
                                            </label>
                                            <label class="admin-check" for="global-counter-notif">
                                                <input id="global-counter-notif" type="checkbox" name="counterNotifEnabled" value="true"
                                                       ${globalRules.counterNotifEnabled ? 'checked' : ''}>
                                                <span>Confirmations au guichet</span>
                                            </label>
                                            <label class="admin-check" for="global-inv-notif">
                                                <input id="global-inv-notif" type="checkbox" name="invitationNotifEnabled" value="true"
                                                       ${globalRules.invitationNotifEnabled ? 'checked' : ''}>
                                                <span>Envois de liens d’invitation</span>
                                            </label>
                                            <label class="admin-check" for="global-cancel-notif">
                                                <input id="global-cancel-notif" type="checkbox" name="cancellationNotifEnabled" value="true"
                                                       ${globalRules.cancellationNotifEnabled ? 'checked' : ''}>
                                                <span>Annulations &amp; suivi remboursements</span>
                                            </label>
                                            <label class="admin-check" for="global-evchg-notif">
                                                <input id="global-evchg-notif" type="checkbox" name="eventChangeNotifEnabled" value="true"
                                                       ${globalRules.eventChangeNotifEnabled ? 'checked' : ''}>
                                                <span>Modifications importantes d’événement</span>
                                            </label>
                                            <label class="admin-check" for="global-prio-notif">
                                                <input id="global-prio-notif" type="checkbox" name="priorityNotifEnabled" value="true"
                                                       ${globalRules.priorityNotifEnabled ? 'checked' : ''}>
                                                <span>Attribution de priorité (désactivée par défaut)</span>
                                            </label>
                                        </div>
                                        <div class="admin-grid-2">
                                            <label class="admin-check" for="global-rem-enabled">
                                                <input id="global-rem-enabled" type="checkbox" name="remindersEnabled" value="true"
                                                       ${globalRules.remindersEnabled ? 'checked' : ''}>
                                                <span>Activer les rappels automatiques (facultatifs)</span>
                                            </label>
                                            <div class="admin-field">
                                                <label for="global-rem-hours">Délai du rappel avant l’événement (h)</label>
                                                <input id="global-rem-hours" class="admin-input" type="number" name="reminderHoursBefore"
                                                       min="0" max="8760" required value="${globalRules.reminderHoursBefore}">
                                            </div>
                                        </div>
                                    </div>
                                </div>

                                <div class="action-row" style="margin-top: 1.15rem;">
                                    <button class="button button-primary" type="submit">Enregistrer les règles globales</button>
                                </div>
                            </form>
                        </section>

                        <section class="admin-panel" aria-labelledby="event-rules-title">
                            <div class="admin-panel-header">
                                <div>
                                    <h2 id="event-rules-title">Configuration spécifique par événement</h2>
                                    <p class="admin-panel-subtitle">Sélectionnez un événement pour définir des exceptions prioritaires ou rétablir l’héritage global.</p>
                                </div>
                            </div>

                            <form class="admin-toolbar" method="get" action="${ctx}/admin/rules">
                                <div class="admin-field admin-field--wide">
                                    <label for="rule-event-select">Événement à configurer</label>
                                    <select id="rule-event-select" class="admin-select" name="eventId">
                                        <option value="">Sélectionnez un événement…</option>
                                        <c:forEach var="ev" items="${eventSummaries}">
                                            <option value="${ev.id}" ${selectedEventId eq ev.id ? 'selected' : ''}>
                                                <c:out value="${ev.title}" /> — ${ev.customized ? '[Personnalisée]' : '[Globale]'}
                                            </option>
                                        </c:forEach>
                                    </select>
                                </div>
                                <div class="admin-toolbar-actions">
                                    <button class="button button-primary" type="submit">Charger l’événement</button>
                                </div>
                            </form>

                            <c:if test="${not empty selectedEvent}">
                                <div style="margin-top: 1.25rem; padding-top: 1.25rem; border-top: 1px solid var(--client-border);">
                                    <div class="admin-panel-header">
                                        <div>
                                            <h3><c:out value="${selectedEvent.titre}" /></h3>
                                            <p class="admin-panel-subtitle">
                                                <c:out value="${selectedEvent.category.nom}" /> · <c:out value="${selectedEventDate}" /> ·
                                                <span class="admin-badge admin-badge--${selectedEvent.statut}"><c:out value="${selectedEventStatusLabel}" /></span>
                                            </p>
                                        </div>
                                        <span class="admin-badge ${selectedRules.customized ? 'admin-badge--UTILISE' : 'admin-badge--BROUILLON'}">
                                            ${selectedRules.customized ? 'Configuration personnalisée' : 'Héritée des règles globales'}
                                        </span>
                                    </div>

                                    <form method="post" action="${ctx}/admin/rules">
                                        <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}' />">
                                        <input type="hidden" name="action" value="saveEvent">
                                        <input type="hidden" name="eventId" value="${selectedEvent.id}">

                                        <c:set var="ruleScope" value="event" />
                                        <c:set var="ruleScopeLabel" value="de l’événement" />
                                        <%@ include file="/WEB-INF/views/fragments/admin-rule-nav.jspf" %>
                                        <div class="admin-rule-sections">
                                            <div class="admin-rule-group" id="event-online">
                                                <h3>Réservations en ligne</h3>
                                                <label class="admin-check" for="ev-res-enabled">
                                                    <input id="ev-res-enabled" type="checkbox" name="reservationsEnabled" value="true"
                                                           ${selectedRules.reservationsEnabled ? 'checked' : ''}>
                                                    <span>
                                                        Autoriser les nouvelles réservations
                                                        <small>Surcharge l’autorisation globale uniquement pour cet événement.</small>
                                                    </span>
                                                </label>
                                                <div class="admin-field">
                                                    <label for="ev-max-tickets">Nombre maximal de billets par réservation</label>
                                                    <input id="ev-max-tickets" class="admin-input" type="number" name="maxTicketsPerReservation"
                                                           min="1" max="100" required value="${selectedRules.maxTicketsPerReservation}">
                                                </div>
                                                <div class="admin-field">
                                                    <label for="ev-res-cutoff">Délai limite avant le début (en heures)</label>
                                                    <input id="ev-res-cutoff" class="admin-input" type="number" name="reservationCutoffHours"
                                                           min="0" max="8760" required value="${selectedRules.reservationCutoffHours}">
                                                </div>
                                            </div>

                                            <div class="admin-rule-group" id="event-counter">
                                                <h3>Distribution au guichet</h3>
                                                <label class="admin-check" for="ev-counter-enabled">
                                                    <input id="ev-counter-enabled" type="checkbox" name="counterDistributionEnabled" value="true"
                                                           ${selectedRules.counterDistributionEnabled ? 'checked' : ''}>
                                                    <span>
                                                        Autoriser la distribution au guichet pour cet événement
                                                        <small>Respecte également l’ouverture générale et le délai limite de réservation.</small>
                                                    </span>
                                                </label>
                                                <div class="admin-field" style="max-width: 24rem;">
                                                    <label for="ev-counter-max">Nombre maximal de billets par opération au guichet</label>
                                                    <input id="ev-counter-max" class="admin-input" type="number" name="counterMaxTicketsPerOperation"
                                                           min="1" max="100" required value="${selectedRules.counterMaxTicketsPerOperation}">
                                                </div>
                                            </div>

                                            <div class="admin-rule-group" id="event-invites">
                                                <h3>Invitations</h3>
                                                <label class="admin-check" for="ev-inv-enabled">
                                                    <input id="ev-inv-enabled" type="checkbox" name="invitationsEnabled" value="true"
                                                           ${selectedRules.invitationsEnabled ? 'checked' : ''}>
                                                    <span>
                                                        Autoriser les liens d’invitation pour cet événement
                                                        <small>Surcharge les règles globales pour la création et l’utilisation de liens d’invitation sur cet événement.</small>
                                                    </span>
                                                </label>
                                                <div class="admin-grid-2">
                                                    <div class="admin-field">
                                                        <label for="ev-inv-validity">Durée maximale de validité (en heures)</label>
                                                        <input id="ev-inv-validity" class="admin-input" type="number" name="invitationValidityHours"
                                                               min="1" max="8760" required value="${selectedRules.invitationValidityHours}">
                                                    </div>
                                                    <div class="admin-field">
                                                        <label for="ev-inv-max-uses">Nombre maximal d’utilisations par invitation</label>
                                                        <input id="ev-inv-max-uses" class="admin-input" type="number" name="invitationMaxUses"
                                                               min="1" max="10000" required value="${selectedRules.invitationMaxUses}">
                                                    </div>
                                                </div>
                                            </div>

                                            <div class="admin-rule-group" id="event-priority">
                                                <h3>Priorités et quotas</h3>
                                                <label class="admin-check" for="ev-priority-enabled">
                                                    <input id="ev-priority-enabled" type="checkbox" name="priorityBookingEnabled" value="true"
                                                           ${selectedRules.priorityBookingEnabled ? 'checked' : ''}>
                                                    <span>
                                                        Activer la protection des quotas prioritaires pour cet événement
                                                        <small>Pour une surcharge spécifique, indiquez un nombre exact de places (VIP + Prioritaire &le; ${selectedEvent.capacite} places). Si la priorité vient des règles globales (% appliqués), enregistrez cette section pour fixer les places exactes de cet événement.</small>
                                                    </span>
                                                </label>
                                                <c:if test="${selectedCutoffConflict}">
                                                    <div class="admin-warn-box" role="status">
                                                        Attention : le délai limite général (${selectedRules.reservationCutoffHours} h) empêchera toute réservation après la libération (${selectedRules.priorityWindowHours} h).
                                                    </div>
                                                </c:if>
                                                <div class="admin-grid-2" style="grid-template-columns: repeat(3, minmax(0, 1fr));">
                                                    <div class="admin-field">
                                                        <label for="ev-priority-vip">Quota VIP (places exactes)</label>
                                                        <input id="ev-priority-vip" class="admin-input" type="number" name="priorityVipQuota"
                                                               min="0" max="${selectedEvent.capacite}" required
                                                               value="<fmt:formatNumber value='${selectedRules.customized ? selectedRules.priorityVipQuota : ((selectedEvent.capacite * selectedRules.priorityVipQuota) - ((selectedEvent.capacite * selectedRules.priorityVipQuota) % 100)) / 100}' maxFractionDigits='0' groupingUsed='false' />">
                                                    </div>
                                                    <div class="admin-field">
                                                        <label for="ev-priority-pri">Quota Prioritaire (places exactes)</label>
                                                        <input id="ev-priority-pri" class="admin-input" type="number" name="priorityQuota"
                                                               min="0" max="${selectedEvent.capacite}" required
                                                               value="<fmt:formatNumber value='${selectedRules.customized ? selectedRules.priorityQuota : ((selectedEvent.capacite * selectedRules.priorityQuota) - ((selectedEvent.capacite * selectedRules.priorityQuota) % 100)) / 100}' maxFractionDigits='0' groupingUsed='false' />">
                                                    </div>
                                                    <div class="admin-field">
                                                        <label for="ev-priority-window">Libération automatique (h avant début)</label>
                                                        <input id="ev-priority-window" class="admin-input" type="number" name="priorityWindowHours"
                                                               min="0" max="8760" required value="${selectedRules.priorityWindowHours}">
                                                    </div>
                                                </div>
                                            </div>

                                            <div class="admin-rule-group" id="event-cancel">
                                                <h3>Annulations et remboursement théorique</h3>
                                                <input type="hidden" name="invitationCancellationsEnabledPresent" value="1">
                                                <label class="admin-check" for="ev-cancel-enabled">
                                                    <input id="ev-cancel-enabled" type="checkbox" name="cancellationsEnabled" value="true"
                                                           ${selectedRules.cancellationsEnabled ? 'checked' : ''}>
                                                    <span>
                                                        Autoriser les annulations client
                                                        <small>Détermine si les clients peuvent annuler ou soumettre une demande pour cet événement.</small>
                                                    </span>
                                                </label>
                                                <div class="admin-field">
                                                    <label for="ev-cancel-mode">Mode de traitement</label>
                                                    <select id="ev-cancel-mode" class="admin-select" name="cancellationMode">
                                                        <option value="AUTOMATIC" ${selectedRules.cancellationMode.name() eq 'AUTOMATIC' ? 'selected' : ''}>Automatique (annulation immédiate)</option>
                                                        <option value="ADMIN_APPROVAL" ${selectedRules.cancellationMode.name() eq 'ADMIN_APPROVAL' ? 'selected' : ''}>Validation administrative requise</option>
                                                    </select>
                                                </div>
                                                <div class="admin-field">
                                                    <label for="ev-cancel-cutoff">Délai limite d’annulation avant le début (en heures)</label>
                                                    <input id="ev-cancel-cutoff" class="admin-input" type="number" name="cancellationCutoffHours"
                                                           min="0" max="8760" required value="${selectedRules.cancellationCutoffHours}">
                                                </div>
                                                <label class="admin-check" for="ev-cancel-reason-req">
                                                    <input id="ev-cancel-reason-req" type="checkbox" name="cancellationReasonRequired" value="true"
                                                           ${selectedRules.cancellationReasonRequired ? 'checked' : ''}>
                                                    <span>Exiger un motif client obligatoire</span>
                                                </label>
                                                <label class="admin-check" for="ev-inv-cancel-enabled">
                                                    <input id="ev-inv-cancel-enabled" type="checkbox" name="invitationCancellationsEnabled" value="true"
                                                           ${selectedRules.invitationCancellationsEnabled ? 'checked' : ''}>
                                                    <span>Autoriser les demandes sur invitations</span>
                                                </label>
                                                <div class="admin-grid-2">
                                                    <div class="admin-field">
                                                        <label for="ev-refund-policy">Remboursement théorique</label>
                                                        <select id="ev-refund-policy" class="admin-select" name="refundPolicy">
                                                            <option value="NONE" ${selectedRules.refundPolicy.name() eq 'NONE' ? 'selected' : ''}>Aucun (0 %)</option>
                                                            <option value="PARTIAL" ${selectedRules.refundPolicy.name() eq 'PARTIAL' ? 'selected' : ''}>Partiel (%)</option>
                                                            <option value="FULL" ${selectedRules.refundPolicy.name() eq 'FULL' ? 'selected' : ''}>Intégral (100 %)</option>
                                                        </select>
                                                    </div>
                                                    <div class="admin-field">
                                                        <label for="ev-refund-rate">Taux partiel (%)</label>
                                                        <input id="ev-refund-rate" class="admin-input" type="number" name="refundRatePercent"
                                                               min="0" max="100" value="${selectedRules.refundRatePercent}">
                                                    </div>
                                                </div>
                                            </div>

                                            <div class="admin-rule-group" id="event-notifications">
                                                <h3>Notifications</h3>
                                                <input type="hidden" name="notificationsSectionPresent" value="1">
                                                <label class="admin-check" for="ev-notif-enabled">
                                                    <input id="ev-notif-enabled" type="checkbox" name="notificationsEnabled" value="true"
                                                           ${selectedRules.notificationsEnabled ? 'checked' : ''}>
                                                    <span>Activer les notifications pour cet événement</span>
                                                </label>
                                                <div class="admin-grid-2">
                                                    <label class="admin-check" for="ev-email-enabled">
                                                        <input id="ev-email-enabled" type="checkbox" name="emailNotificationsEnabled" value="true"
                                                               ${selectedRules.emailNotificationsEnabled ? 'checked' : ''}>
                                                        <span>E-mails activés</span>
                                                    </label>
                                                    <c:choose>
                                                        <c:when test="${smsChannelEnabled}">
                                                    <label class="admin-check" for="ev-sms-enabled">
                                                        <input id="ev-sms-enabled" type="checkbox" name="smsNotificationsEnabled" value="true"
                                                               ${selectedRules.smsNotificationsEnabled ? 'checked' : ''}>
                                                        <span>SMS activés</span>
                                                    </label>
                                                        </c:when>
                                                        <c:otherwise>
                                                            <c:if test="${selectedRules.smsNotificationsEnabled}"><input type="hidden" name="smsNotificationsEnabled" value="true"></c:if>
                                                            <p class="admin-field-hint">Envoi SMS désactivé par la configuration serveur.</p>
                                                        </c:otherwise>
                                                    </c:choose>
                                                    <label class="admin-check" for="ev-booking-notif">
                                                        <input id="ev-booking-notif" type="checkbox" name="bookingConfirmationNotifEnabled" value="true"
                                                               ${selectedRules.bookingConfirmationNotifEnabled ? 'checked' : ''}>
                                                        <span>Confirmations réservation</span>
                                                    </label>
                                                    <label class="admin-check" for="ev-counter-notif">
                                                        <input id="ev-counter-notif" type="checkbox" name="counterNotifEnabled" value="true"
                                                               ${selectedRules.counterNotifEnabled ? 'checked' : ''}>
                                                        <span>Distributions guichet</span>
                                                    </label>
                                                    <label class="admin-check" for="ev-inv-notif">
                                                        <input id="ev-inv-notif" type="checkbox" name="invitationNotifEnabled" value="true"
                                                               ${selectedRules.invitationNotifEnabled ? 'checked' : ''}>
                                                        <span>Invitations</span>
                                                    </label>
                                                    <label class="admin-check" for="ev-cancel-notif">
                                                        <input id="ev-cancel-notif" type="checkbox" name="cancellationNotifEnabled" value="true"
                                                               ${selectedRules.cancellationNotifEnabled ? 'checked' : ''}>
                                                        <span>Annulations</span>
                                                    </label>
                                                    <label class="admin-check" for="ev-evchg-notif">
                                                        <input id="ev-evchg-notif" type="checkbox" name="eventChangeNotifEnabled" value="true"
                                                               ${selectedRules.eventChangeNotifEnabled ? 'checked' : ''}>
                                                        <span>Modifs importantes</span>
                                                    </label>
                                                    <label class="admin-check" for="ev-prio-notif">
                                                        <input id="ev-prio-notif" type="checkbox" name="priorityNotifEnabled" value="true"
                                                               ${selectedRules.priorityNotifEnabled ? 'checked' : ''}>
                                                        <span>Priorités</span>
                                                    </label>
                                                </div>
                                                <div class="admin-grid-2">
                                                    <label class="admin-check" for="ev-rem-enabled">
                                                        <input id="ev-rem-enabled" type="checkbox" name="remindersEnabled" value="true"
                                                               ${selectedRules.remindersEnabled ? 'checked' : ''}>
                                                        <span>Rappels automatiques</span>
                                                    </label>
                                                    <div class="admin-field">
                                                        <label for="ev-rem-hours">Délai rappel (h avant début)</label>
                                                        <input id="ev-rem-hours" class="admin-input" type="number" name="reminderHoursBefore"
                                                               min="0" max="8760" required value="${selectedRules.reminderHoursBefore}">
                                                    </div>
                                                </div>
                                            </div>
                                        </div>

                                        <div class="action-row" style="margin-top: 1.15rem;">
                                            <button class="button button-primary" type="submit">Enregistrer pour cet événement</button>
                                        </div>
                                    </form>

                                    <c:if test="${selectedRules.customized}">
                                        <form method="post" action="${ctx}/admin/rules" style="margin-top: .75rem;"
                                              data-confirm="Rétablir les règles globales par défaut pour cet événement ?">
                                            <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}' />">
                                            <input type="hidden" name="action" value="resetEvent">
                                            <input type="hidden" name="eventId" value="${selectedEvent.id}">
                                            <button class="button admin-btn-warning" type="submit">Rétablir les règles globales</button>
                                        </form>
                                    </c:if>
                                </div>
                            </c:if>
                        </section>

                        <section class="admin-panel" aria-labelledby="rules-overview-title">
                            <div class="admin-panel-header">
                                <div>
                                    <h2 id="rules-overview-title">Règles effectives par événement (${fn:length(eventSummaries)})</h2>
                                    <p class="admin-panel-subtitle">Vue d’ensemble des règles appliquées en temps réel sur chaque événement</p>
                                </div>
                            </div>

                            <c:choose>
                                <c:when test="${empty eventSummaries}">
                                    <div class="admin-empty">
                                        <h3>Aucun événement enregistré</h3>
                                        <p>Créez un événement pour lui associer des règles spécifiques.</p>
                                    </div>
                                </c:when>
                                <c:otherwise>
                                    <div class="admin-table-wrap">
                                        <table class="admin-table">
                                            <thead>
                                                <tr>
                                                    <th>Événement</th>
                                                    <th>Origine</th>
                                                    <th>Réservations</th>
                                                    <th>Max en ligne</th>
                                                    <th>Guichet</th>
                                                    <th>Invitations</th>
                                                    <th>Priorités</th>
                                                    <th>Délai résa</th>
                                                    <th>Annulations</th>
                                                    <th>Notifications</th>
                                                    <th>Action</th>
                                                </tr>
                                            </thead>
                                            <tbody>
                                                <c:forEach var="ev" items="${eventSummaries}">
                                                    <tr>
                                                        <td>
                                                            <a class="admin-cell-title" href="${ctx}/admin/events/${ev.id}"><c:out value="${ev.title}" /></a>
                                                            <span class="admin-cell-sub"><c:out value="${ev.categoryName}" /> · <c:out value="${ev.date}" /></span>
                                                        </td>
                                                        <td>
                                                            <span class="admin-badge ${ev.customized ? 'admin-badge--UTILISE' : 'admin-badge--BROUILLON'}">
                                                                ${ev.customized ? 'Personnalisée' : 'Globale'}
                                                            </span>
                                                        </td>
                                                        <td>
                                                            <span class="admin-badge ${ev.reservationsEnabled ? 'admin-badge--CONFIRMEE' : 'admin-badge--ANNULEE'}">
                                                                ${ev.reservationsEnabled ? 'Autorisées' : 'Fermées'}
                                                            </span>
                                                        </td>
                                                        <td><strong>${ev.maxTicketsPerReservation}</strong></td>
                                                        <td>
                                                            <span class="admin-badge ${ev.counterDistributionEnabled ? 'admin-badge--CONFIRMEE' : 'admin-badge--ANNULEE'}">
                                                                ${ev.counterDistributionEnabled ? 'Actif' : 'Inactif'}
                                                            </span>
                                                            <span class="admin-cell-sub">max ${ev.counterMaxTicketsPerOperation}</span>
                                                        </td>
                                                        <td>
                                                            <span class="admin-badge ${ev.invitationsEnabled ? 'admin-badge--CONFIRMEE' : 'admin-badge--ANNULEE'}">
                                                                ${ev.invitationsEnabled ? 'Actives' : 'Inactives'}
                                                            </span>
                                                            <span class="admin-cell-sub">max ${ev.invitationMaxUses} · ${ev.invitationValidityHours} h</span>
                                                        </td>
                                                        <td>
                                                            <span class="admin-badge ${ev.priorityBookingEnabled ? 'admin-badge--VIP' : 'admin-badge--STANDARD'}">
                                                                ${ev.priorityBookingEnabled ? 'Actives' : 'Désactivées'}
                                                            </span>
                                                            <span class="admin-cell-sub">${ev.effectiveVipSeats} VIP · ${ev.effectivePrioritySeats} Prio · -${ev.priorityWindowHours}h</span>
                                                        </td>
                                                        <td>${ev.reservationCutoffHours} h</td>
                                                        <td>
                                                            <span class="admin-badge ${ev.cancellationsEnabled ? 'admin-badge--CONFIRMEE' : 'admin-badge--ANNULEE'}">
                                                                ${ev.cancellationsEnabled ? 'Autorisées' : 'Interdites'}
                                                            </span>
                                                            <span class="admin-cell-sub">
                                                                ${ev.cancellationModeCode eq 'ADMIN_APPROVAL' ? 'Validation admin' : 'Automatique'}
                                                                <c:if test="${ev.cancellationsEnabled and ev.cancellationCutoffHours gt 0}"> · ${ev.cancellationCutoffHours}h</c:if>
                                                                · <c:out value="${ev.refundPolicyLabel}" />
                                                                <c:if test="${ev.refundPolicyCode eq 'PARTIAL'}"> (${ev.refundRatePercent}%)</c:if>
                                                            </span>
                                                        </td>
                                                        <td>
                                                            <span class="admin-badge ${ev.notificationsEnabled and (ev.emailNotificationsEnabled or ev.smsNotificationsEnabled) ? 'admin-badge--CONFIRMEE' : 'admin-badge--BROUILLON'}">
                                                                ${ev.notificationsEnabled ? (ev.emailNotificationsEnabled and ev.smsNotificationsEnabled ? 'Email + SMS' : (ev.emailNotificationsEnabled ? 'Email seul' : (ev.smsNotificationsEnabled ? 'SMS seul' : 'Canaux off'))) : 'Coupées'}
                                                            </span>
                                                            <span class="admin-cell-sub">
                                                                ${ev.remindersEnabled ? 'Rappel ' : 'Sans rappel'}<c:if test="${ev.remindersEnabled}">-${ev.reminderHoursBefore}h</c:if>
                                                            </span>
                                                        </td>
                                                        <td>
                                                            <a class="button client-secondary admin-btn-sm" href="${ctx}/admin/rules?eventId=${ev.id}">Configurer</a>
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
<%@ include file="/WEB-INF/views/fragments/admin-layout-end.jspf" %>
</html>
