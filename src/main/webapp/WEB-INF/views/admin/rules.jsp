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
                    <p>Configurez les paramètres globaux par défaut ou personnalisez des exceptions par événement.</p>
                </div>
                <a class="button button-outline" href="${ctx}/admin/events">Voir les événements</a>
            </div>
        </header>

        <div class="admin-main" data-rules-workspace data-initial-scope="${activeScope}">
            <%@ include file="/WEB-INF/views/fragments/admin-alerts.jspf" %>

            <div class="admin-scope-tabs" role="tablist" aria-label="Espaces des règles de gestion">
                <button type="button" role="tab" id="scope-tab-global" data-scope-tab="global"
                        aria-controls="scope-panel-global" aria-selected="${activeScope eq 'global'}">
                    Règles globales par défaut
                    <span class="admin-scope-count">${globalRulesCount}</span>
                </button>
                <button type="button" role="tab" id="scope-tab-event" data-scope-tab="event"
                        aria-controls="scope-panel-event" aria-selected="${activeScope eq 'event'}">
                    Règles par événement
                    <span class="admin-scope-count">${customRulesCount} perso.</span>
                </button>
            </div>

            <!-- ========================================================== -->
            <!-- ESPACE 1 : Règles globales par défaut (6 onglets réels)    -->
            <!-- ========================================================== -->
            <section id="scope-panel-global" class="admin-panel" role="tabpanel" aria-labelledby="scope-tab-global"
                     ${activeScope eq 'global' ? '' : 'hidden'}>
                <div class="admin-panel-header">
                    <div>
                        <h2 id="global-rules-title">Règles globales par défaut</h2>
                        <p class="admin-panel-subtitle">Appliquées à tous les événements sans configuration spécifique.</p>
                    </div>
                    <span class="admin-badge admin-badge--UTILISE">Par défaut</span>
                </div>

                <form method="post" action="${ctx}/admin/rules" data-rule-form="global">
                    <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}' />">
                    <input type="hidden" name="action" value="saveGlobal">
                    <input type="hidden" name="activeTab" value="<c:out value='${activeTab}' />">
                    <c:if test="${not empty selectedEventId}">
                        <input type="hidden" name="selectedEventId" value="${selectedEventId}">
                    </c:if>

                    <c:set var="ruleScope" value="global" />
                    <c:set var="ruleScopeLabel" value="globales" />
                    <%@ include file="/WEB-INF/views/fragments/admin-rule-nav.jspf" %>

                    <div class="admin-rule-panels">
                        <!-- 1. Réservations en ligne -->
                        <div class="admin-rule-tabpanel" role="tabpanel" id="global-online"
                             aria-labelledby="global-tab-online" data-rule-panel="online" ${activeTab eq 'online' ? '' : 'hidden'}>
                            <label class="admin-check admin-rule-master-toggle" for="global-res-enabled">
                                <input id="global-res-enabled" type="checkbox" name="reservationsEnabled" value="true"
                                       ${globalRules.reservationsEnabled ? 'checked' : ''}>
                                <span>
                                    Autoriser les nouvelles réservations
                                    <small>Les réservations déjà confirmées restent toujours conservées.</small>
                                </span>
                            </label>
                            <div class="admin-form-grid">
                                <div class="admin-field">
                                    <label for="global-max-tickets">Billets maximum par réservation</label>
                                    <input id="global-max-tickets" class="admin-input" type="number" name="maxTicketsPerReservation"
                                           min="1" max="100" required value="${globalRules.maxTicketsPerReservation}">
                                    <p class="admin-field-hint">De 1 à 100 billets par commande client.</p>
                                </div>
                                <div class="admin-field">
                                    <label for="global-res-cutoff">Délai limite avant début (heures)</label>
                                    <input id="global-res-cutoff" class="admin-input" type="number" name="reservationCutoffHours"
                                           min="0" max="8760" required value="${globalRules.reservationCutoffHours}">
                                    <p class="admin-field-hint">0 = ouvert jusqu’au début de l’événement.</p>
                                </div>
                            </div>
                        </div>

                        <!-- 2. Distribution au guichet -->
                        <div class="admin-rule-tabpanel" role="tabpanel" id="global-counter"
                             aria-labelledby="global-tab-counter" data-rule-panel="counter" ${activeTab eq 'counter' ? '' : 'hidden'}>
                            <label class="admin-check admin-rule-master-toggle" for="global-counter-enabled">
                                <input id="global-counter-enabled" type="checkbox" name="counterDistributionEnabled" value="true"
                                       ${globalRules.counterDistributionEnabled ? 'checked' : ''}>
                                <span>
                                    Autoriser la distribution au guichet
                                    <small>Active ou désactive la remise de billets par les agents.</small>
                                </span>
                            </label>
                            <div class="admin-form-grid">
                                <div class="admin-field">
                                    <label for="global-counter-max">Billets maximum par opération</label>
                                    <input id="global-counter-max" class="admin-input" type="number" name="counterMaxTicketsPerOperation"
                                           min="1" max="100" required value="${globalRules.counterMaxTicketsPerOperation}">
                                    <p class="admin-field-hint">De 1 à 100 billets par distribution agent.</p>
                                </div>
                            </div>
                        </div>

                        <!-- 3. Invitations -->
                        <div class="admin-rule-tabpanel" role="tabpanel" id="global-invites"
                             aria-labelledby="global-tab-invites" data-rule-panel="invites" ${activeTab eq 'invites' ? '' : 'hidden'}>
                            <label class="admin-check admin-rule-master-toggle" for="global-inv-enabled">
                                <input id="global-inv-enabled" type="checkbox" name="invitationsEnabled" value="true"
                                       ${globalRules.invitationsEnabled ? 'checked' : ''}>
                                <span>
                                    Activer les réservations par invitation
                                    <small>Activées automatiquement sur chaque nouvel événement créé.</small>
                                </span>
                            </label>
                            <div class="admin-form-grid">
                                <div class="admin-field">
                                    <label for="global-inv-validity">Validité maximale d’un lien (heures)</label>
                                    <input id="global-inv-validity" class="admin-input" type="number" name="invitationValidityHours"
                                           min="1" max="8760" required value="${globalRules.invitationValidityHours}">
                                    <p class="admin-field-hint">Plafond à la création d’un lien (1 à 8760 h).</p>
                                </div>
                                <div class="admin-field">
                                    <label for="global-inv-max-uses">Utilisations maximum par lien</label>
                                    <input id="global-inv-max-uses" class="admin-input" type="number" name="invitationMaxUses"
                                           min="1" max="10000" required value="${globalRules.invitationMaxUses}">
                                    <p class="admin-field-hint">De 1 à 10 000 utilisations par invitation.</p>
                                </div>
                            </div>
                        </div>

                        <!-- 4. Priorités et quotas -->
                        <div class="admin-rule-tabpanel" role="tabpanel" id="global-priority"
                             aria-labelledby="global-tab-priority" data-rule-panel="priority" ${activeTab eq 'priority' ? '' : 'hidden'}>
                            <label class="admin-check admin-rule-master-toggle" for="global-priority-enabled">
                                <input id="global-priority-enabled" type="checkbox" name="priorityBookingEnabled" value="true"
                                       ${globalRules.priorityBookingEnabled ? 'checked' : ''}>
                                <span>
                                    Activer les quotas VIP et Prioritaire
                                    <small>Les pourcentages globaux sont convertis en places selon la capacité de chaque événement.</small>
                                </span>
                            </label>
                            <c:if test="${globalCutoffConflict}">
                                <div class="admin-warn-box" role="status">
                                    Le délai limite (${globalRules.reservationCutoffHours} h) empêche les réservations après la libération des quotas (${globalRules.priorityWindowHours} h).
                                </div>
                            </c:if>
                            <div class="admin-form-grid admin-form-grid--3">
                                <div class="admin-field">
                                    <label for="global-priority-vip">Quota VIP (%)</label>
                                    <input id="global-priority-vip" class="admin-input" type="number" name="priorityVipQuota"
                                           min="0" max="100" required value="${globalRules.priorityVipQuota}">
                                    <p class="admin-field-hint">0 à 100 % réservés VIP.</p>
                                </div>
                                <div class="admin-field">
                                    <label for="global-priority-pri">Quota Prioritaire (%)</label>
                                    <input id="global-priority-pri" class="admin-input" type="number" name="priorityQuota"
                                           min="0" max="100" required value="${globalRules.priorityQuota}">
                                    <p class="admin-field-hint">VIP + Prioritaire &le; 100 %.</p>
                                </div>
                                <div class="admin-field">
                                    <label for="global-priority-window">Libération auto. (h avant début)</label>
                                    <input id="global-priority-window" class="admin-input" type="number" name="priorityWindowHours"
                                           min="0" max="8760" required value="${globalRules.priorityWindowHours}">
                                    <p class="admin-field-hint">Ex. 24 = libéré 24 h avant.</p>
                                </div>
                            </div>
                        </div>

                        <!-- 5. Annulations et remboursements -->
                        <div class="admin-rule-tabpanel" role="tabpanel" id="global-cancel"
                             aria-labelledby="global-tab-cancel" data-rule-panel="cancel" ${activeTab eq 'cancel' ? '' : 'hidden'}>
                            <input type="hidden" name="invitationCancellationsEnabledPresent" value="1">
                            <label class="admin-check admin-rule-master-toggle" for="global-cancel-enabled">
                                <input id="global-cancel-enabled" type="checkbox" name="cancellationsEnabled" value="true"
                                       ${globalRules.cancellationsEnabled ? 'checked' : ''}>
                                <span>
                                    Autoriser les annulations clients
                                    <small>Permet aux clients d’annuler ou de soumettre une demande.</small>
                                </span>
                            </label>
                            <div class="admin-form-grid">
                                <div class="admin-field">
                                    <label for="global-cancel-mode">Mode de traitement</label>
                                    <select id="global-cancel-mode" class="admin-select" name="cancellationMode">
                                        <option value="AUTOMATIC" ${globalRules.cancellationMode.name() eq 'AUTOMATIC' ? 'selected' : ''}>Automatique (immédiate)</option>
                                        <option value="ADMIN_APPROVAL" ${globalRules.cancellationMode.name() eq 'ADMIN_APPROVAL' ? 'selected' : ''}>Validation administrative</option>
                                    </select>
                                </div>
                                <div class="admin-field">
                                    <label for="global-cancel-cutoff">Délai limite avant début (heures)</label>
                                    <input id="global-cancel-cutoff" class="admin-input" type="number" name="cancellationCutoffHours"
                                           min="0" max="8760" required value="${globalRules.cancellationCutoffHours}">
                                    <p class="admin-field-hint">0 = jusqu’au début de l’événement.</p>
                                </div>
                                <div class="admin-field">
                                    <label for="global-refund-policy">Politique de remboursement</label>
                                    <select id="global-refund-policy" class="admin-select" name="refundPolicy">
                                        <option value="NONE" ${globalRules.refundPolicy.name() eq 'NONE' ? 'selected' : ''}>Aucun remboursement (0 %)</option>
                                        <option value="PARTIAL" ${globalRules.refundPolicy.name() eq 'PARTIAL' ? 'selected' : ''}>Partiel (%)</option>
                                        <option value="FULL" ${globalRules.refundPolicy.name() eq 'FULL' ? 'selected' : ''}>Intégral (100 %)</option>
                                    </select>
                                </div>
                                <div class="admin-field">
                                    <label for="global-refund-rate">Taux partiel (%)</label>
                                    <input id="global-refund-rate" class="admin-input" type="number" name="refundRatePercent"
                                           min="0" max="100" value="${globalRules.refundRatePercent}">
                                    <p class="admin-field-hint">Suivi administratif (1 à 99 % si partiel).</p>
                                </div>
                                <label class="admin-check" for="global-cancel-reason-req">
                                    <input id="global-cancel-reason-req" type="checkbox" name="cancellationReasonRequired" value="true"
                                           ${globalRules.cancellationReasonRequired ? 'checked' : ''}>
                                    <span>Motif client obligatoire</span>
                                </label>
                                <label class="admin-check" for="global-inv-cancel-enabled">
                                    <input id="global-inv-cancel-enabled" type="checkbox" name="invitationCancellationsEnabled" value="true"
                                           ${globalRules.invitationCancellationsEnabled ? 'checked' : ''}>
                                    <span>Autoriser sur les réservations par invitation</span>
                                </label>
                            </div>
                        </div>

                        <!-- 6. Notifications e-mail -->
                        <div class="admin-rule-tabpanel" role="tabpanel" id="global-notifications"
                             aria-labelledby="global-tab-notifications" data-rule-panel="notifications" ${activeTab eq 'notifications' ? '' : 'hidden'}>
                            <input type="hidden" name="notificationsSectionPresent" value="1">
                            <div class="admin-rule-toggle-row">
                                <label class="admin-check" for="global-notif-enabled">
                                    <input id="global-notif-enabled" type="checkbox" name="notificationsEnabled" value="true"
                                           ${globalRules.notificationsEnabled ? 'checked' : ''}>
                                    <span>Activer les notifications</span>
                                </label>
                                <label class="admin-check" for="global-email-enabled">
                                    <input id="global-email-enabled" type="checkbox" name="emailNotificationsEnabled" value="true"
                                           ${globalRules.emailNotificationsEnabled ? 'checked' : ''}>
                                    <span>Envoi par e-mail actif</span>
                                </label>
                            </div>
                            <p class="admin-field-hint" style="margin:.25rem 0 .85rem;">
                                Le statut du service d’envoi se consulte dans <a class="client-link" href="${ctx}/admin/notifications/settings">Configuration e-mail</a>.
                            </p>
                            <div class="admin-form-grid">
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
                                    <span>Annulations &amp; remboursements</span>
                                </label>
                                <label class="admin-check" for="global-evchg-notif">
                                    <input id="global-evchg-notif" type="checkbox" name="eventChangeNotifEnabled" value="true"
                                           ${globalRules.eventChangeNotifEnabled ? 'checked' : ''}>
                                    <span>Modifications importantes</span>
                                </label>
                                <label class="admin-check" for="global-prio-notif">
                                    <input id="global-prio-notif" type="checkbox" name="priorityNotifEnabled" value="true"
                                           ${globalRules.priorityNotifEnabled ? 'checked' : ''}>
                                    <span>Attribution de priorité</span>
                                </label>
                                <label class="admin-check" for="global-rem-enabled">
                                    <input id="global-rem-enabled" type="checkbox" name="remindersEnabled" value="true"
                                           ${globalRules.remindersEnabled ? 'checked' : ''}>
                                    <span>Rappels automatiques</span>
                                </label>
                                <div class="admin-field">
                                    <label for="global-rem-hours">Délai du rappel (h avant début)</label>
                                    <input id="global-rem-hours" class="admin-input" type="number" name="reminderHoursBefore"
                                           min="0" max="8760" required value="${globalRules.reminderHoursBefore}">
                                </div>
                            </div>
                        </div>
                    </div>

                    <div class="admin-rule-actions">
                        <span class="admin-field-hint">Les paramètres de tous les onglets sont enregistrés en une seule fois.</span>
                        <button class="button button-primary" type="submit">Enregistrer les règles globales</button>
                    </div>
                </form>
            </section>

            <!-- ========================================================== -->
            <!-- ESPACE 2 : Règles personnalisées par événement             -->
            <!-- ========================================================== -->
            <div id="scope-panel-event" role="tabpanel" aria-labelledby="scope-tab-event"
                 ${activeScope eq 'event' ? '' : 'hidden'}>

                <c:if test="${not empty selectedEvent}">
                    <section class="admin-panel" aria-labelledby="event-rules-title">
                        <div class="admin-panel-header">
                            <div>
                                <p class="admin-page-kicker" style="margin:0 0 .2rem;">
                                    <c:out value="${selectedEvent.category.nom}" /> · <c:out value="${selectedEventDate}" />
                                </p>
                                <h2 id="event-rules-title"><c:out value="${selectedEvent.titre}" /></h2>
                            </div>
                            <div class="action-row">
                                <span class="admin-badge ${selectedRules.customized ? 'admin-badge--UTILISE' : 'admin-badge--BROUILLON'}">
                                    ${selectedRules.customized ? 'Personnalisées' : 'Héritées du global'}
                                </span>
                                <a class="button client-secondary admin-btn-sm" href="${ctx}/admin/events/${selectedEvent.id}">Fiche événement</a>
                            </div>
                        </div>

                        <form method="post" action="${ctx}/admin/rules" data-rule-form="event">
                            <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}' />">
                            <input type="hidden" name="action" value="saveEvent">
                            <input type="hidden" name="eventId" value="${selectedEvent.id}">
                            <input type="hidden" name="activeTab" value="<c:out value='${activeTab}' />">

                            <c:set var="ruleScope" value="event" />
                            <c:set var="ruleScopeLabel" value="de l’événement" />
                            <%@ include file="/WEB-INF/views/fragments/admin-rule-nav.jspf" %>

                            <div class="admin-rule-panels">
                                <!-- 1. Réservations en ligne -->
                                <div class="admin-rule-tabpanel" role="tabpanel" id="event-online"
                                     aria-labelledby="event-tab-online" data-rule-panel="online" ${activeTab eq 'online' ? '' : 'hidden'}>
                                    <label class="admin-check admin-rule-master-toggle" for="ev-res-enabled">
                                        <input id="ev-res-enabled" type="checkbox" name="reservationsEnabled" value="true"
                                               ${selectedRules.reservationsEnabled ? 'checked' : ''}>
                                        <span>Autoriser les nouvelles réservations</span>
                                    </label>
                                    <div class="admin-form-grid">
                                        <div class="admin-field">
                                            <label for="ev-max-tickets">Billets maximum par réservation</label>
                                            <input id="ev-max-tickets" class="admin-input" type="number" name="maxTicketsPerReservation"
                                                   min="1" max="100" required value="${selectedRules.maxTicketsPerReservation}">
                                        </div>
                                        <div class="admin-field">
                                            <label for="ev-res-cutoff">Délai limite avant début (heures)</label>
                                            <input id="ev-res-cutoff" class="admin-input" type="number" name="reservationCutoffHours"
                                                   min="0" max="8760" required value="${selectedRules.reservationCutoffHours}">
                                        </div>
                                    </div>
                                </div>

                                <!-- 2. Distribution au guichet -->
                                <div class="admin-rule-tabpanel" role="tabpanel" id="event-counter"
                                     aria-labelledby="event-tab-counter" data-rule-panel="counter" ${activeTab eq 'counter' ? '' : 'hidden'}>
                                    <label class="admin-check admin-rule-master-toggle" for="ev-counter-enabled">
                                        <input id="ev-counter-enabled" type="checkbox" name="counterDistributionEnabled" value="true"
                                               ${selectedRules.counterDistributionEnabled ? 'checked' : ''}>
                                        <span>Autoriser la distribution au guichet</span>
                                    </label>
                                    <div class="admin-form-grid">
                                        <div class="admin-field">
                                            <label for="ev-counter-max">Billets maximum par opération</label>
                                            <input id="ev-counter-max" class="admin-input" type="number" name="counterMaxTicketsPerOperation"
                                                   min="1" max="100" required value="${selectedRules.counterMaxTicketsPerOperation}">
                                        </div>
                                    </div>
                                </div>

                                <!-- 3. Invitations -->
                                <div class="admin-rule-tabpanel" role="tabpanel" id="event-invites"
                                     aria-labelledby="event-tab-invites" data-rule-panel="invites" ${activeTab eq 'invites' ? '' : 'hidden'}>
                                    <label class="admin-check admin-rule-master-toggle" for="ev-inv-enabled">
                                        <input id="ev-inv-enabled" type="checkbox" name="invitationsEnabled" value="true"
                                               ${selectedRules.invitationsEnabled ? 'checked' : ''}>
                                        <span>
                                            Autoriser les invitations pour cet événement
                                            <small>Décochez pour désactiver volontairement les invitations sur cet événement.</small>
                                        </span>
                                    </label>
                                    <div class="admin-form-grid">
                                        <div class="admin-field">
                                            <label for="ev-inv-validity">Validité maximale d’un lien (heures)</label>
                                            <input id="ev-inv-validity" class="admin-input" type="number" name="invitationValidityHours"
                                                   min="1" max="8760" required value="${selectedRules.invitationValidityHours}">
                                        </div>
                                        <div class="admin-field">
                                            <label for="ev-inv-max-uses">Utilisations maximum par lien</label>
                                            <input id="ev-inv-max-uses" class="admin-input" type="number" name="invitationMaxUses"
                                                   min="1" max="10000" required value="${selectedRules.invitationMaxUses}">
                                        </div>
                                    </div>
                                </div>

                                <!-- 4. Priorités et quotas -->
                                <div class="admin-rule-tabpanel" role="tabpanel" id="event-priority"
                                     aria-labelledby="event-tab-priority" data-rule-panel="priority" ${activeTab eq 'priority' ? '' : 'hidden'}>
                                    <label class="admin-check admin-rule-master-toggle" for="ev-priority-enabled">
                                        <input id="ev-priority-enabled" type="checkbox" name="priorityBookingEnabled" value="true"
                                               ${selectedRules.priorityBookingEnabled ? 'checked' : ''}>
                                        <span>
                                            Activer les quotas VIP et Prioritaire
                                            <small>Places exactes sur ${selectedEvent.capacite} places au total (VIP + Prioritaire &le; ${selectedEvent.capacite}).</small>
                                        </span>
                                    </label>
                                    <c:if test="${selectedCutoffConflict}">
                                        <div class="admin-warn-box" role="status">
                                            Le délai limite (${selectedRules.reservationCutoffHours} h) empêche les réservations après la libération (${selectedRules.priorityWindowHours} h).
                                        </div>
                                    </c:if>
                                    <div class="admin-form-grid admin-form-grid--3">
                                        <div class="admin-field">
                                            <label for="ev-priority-vip">Quota VIP (places)</label>
                                            <input id="ev-priority-vip" class="admin-input" type="number" name="priorityVipQuota"
                                                   min="0" max="${selectedEvent.capacite}" required
                                                   value="<fmt:formatNumber value='${selectedRules.customized ? selectedRules.priorityVipQuota : ((selectedEvent.capacite * selectedRules.priorityVipQuota) - ((selectedEvent.capacite * selectedRules.priorityVipQuota) % 100)) / 100}' maxFractionDigits='0' groupingUsed='false' />">
                                        </div>
                                        <div class="admin-field">
                                            <label for="ev-priority-pri">Quota Prioritaire (places)</label>
                                            <input id="ev-priority-pri" class="admin-input" type="number" name="priorityQuota"
                                                   min="0" max="${selectedEvent.capacite}" required
                                                   value="<fmt:formatNumber value='${selectedRules.customized ? selectedRules.priorityQuota : ((selectedEvent.capacite * selectedRules.priorityQuota) - ((selectedEvent.capacite * selectedRules.priorityQuota) % 100)) / 100}' maxFractionDigits='0' groupingUsed='false' />">
                                        </div>
                                        <div class="admin-field">
                                            <label for="ev-priority-window">Libération auto. (h avant début)</label>
                                            <input id="ev-priority-window" class="admin-input" type="number" name="priorityWindowHours"
                                                   min="0" max="8760" required value="${selectedRules.priorityWindowHours}">
                                        </div>
                                    </div>
                                </div>

                                <!-- 5. Annulations et remboursements -->
                                <div class="admin-rule-tabpanel" role="tabpanel" id="event-cancel"
                                     aria-labelledby="event-tab-cancel" data-rule-panel="cancel" ${activeTab eq 'cancel' ? '' : 'hidden'}>
                                    <input type="hidden" name="invitationCancellationsEnabledPresent" value="1">
                                    <label class="admin-check admin-rule-master-toggle" for="ev-cancel-enabled">
                                        <input id="ev-cancel-enabled" type="checkbox" name="cancellationsEnabled" value="true"
                                               ${selectedRules.cancellationsEnabled ? 'checked' : ''}>
                                        <span>Autoriser les annulations clients</span>
                                    </label>
                                    <div class="admin-form-grid">
                                        <div class="admin-field">
                                            <label for="ev-cancel-mode">Mode de traitement</label>
                                            <select id="ev-cancel-mode" class="admin-select" name="cancellationMode">
                                                <option value="AUTOMATIC" ${selectedRules.cancellationMode.name() eq 'AUTOMATIC' ? 'selected' : ''}>Automatique (immédiate)</option>
                                                <option value="ADMIN_APPROVAL" ${selectedRules.cancellationMode.name() eq 'ADMIN_APPROVAL' ? 'selected' : ''}>Validation administrative</option>
                                            </select>
                                        </div>
                                        <div class="admin-field">
                                            <label for="ev-cancel-cutoff">Délai limite avant début (heures)</label>
                                            <input id="ev-cancel-cutoff" class="admin-input" type="number" name="cancellationCutoffHours"
                                                   min="0" max="8760" required value="${selectedRules.cancellationCutoffHours}">
                                        </div>
                                        <div class="admin-field">
                                            <label for="ev-refund-policy">Politique de remboursement</label>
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
                                        <label class="admin-check" for="ev-cancel-reason-req">
                                            <input id="ev-cancel-reason-req" type="checkbox" name="cancellationReasonRequired" value="true"
                                                   ${selectedRules.cancellationReasonRequired ? 'checked' : ''}>
                                            <span>Motif client obligatoire</span>
                                        </label>
                                        <label class="admin-check" for="ev-inv-cancel-enabled">
                                            <input id="ev-inv-cancel-enabled" type="checkbox" name="invitationCancellationsEnabled" value="true"
                                                   ${selectedRules.invitationCancellationsEnabled ? 'checked' : ''}>
                                            <span>Autoriser sur les invitations</span>
                                        </label>
                                    </div>
                                </div>

                                <!-- 6. Notifications e-mail -->
                                <div class="admin-rule-tabpanel" role="tabpanel" id="event-notifications"
                                     aria-labelledby="event-tab-notifications" data-rule-panel="notifications" ${activeTab eq 'notifications' ? '' : 'hidden'}>
                                    <input type="hidden" name="notificationsSectionPresent" value="1">
                                    <div class="admin-rule-toggle-row">
                                        <label class="admin-check" for="ev-notif-enabled">
                                            <input id="ev-notif-enabled" type="checkbox" name="notificationsEnabled" value="true"
                                                   ${selectedRules.notificationsEnabled ? 'checked' : ''}>
                                            <span>Activer les notifications</span>
                                        </label>
                                        <label class="admin-check" for="ev-email-enabled">
                                            <input id="ev-email-enabled" type="checkbox" name="emailNotificationsEnabled" value="true"
                                                   ${selectedRules.emailNotificationsEnabled ? 'checked' : ''}>
                                            <span>Envoi par e-mail actif</span>
                                        </label>
                                    </div>
                                    <div class="admin-form-grid">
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

                            <div class="admin-rule-actions">
                                <span class="admin-field-hint">Les paramètres de tous les onglets sont enregistrés en une seule fois.</span>
                                <div class="action-row">
                                    <button class="button button-primary" type="submit">Enregistrer pour cet événement</button>
                                </div>
                            </div>
                        </form>

                        <c:if test="${selectedRules.customized}">
                            <form method="post" action="${ctx}/admin/rules" style="margin-top:.75rem;"
                                  data-confirm="Rétablir les règles globales par défaut pour cet événement ?">
                                <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}' />">
                                <input type="hidden" name="action" value="resetEvent">
                                <input type="hidden" name="eventId" value="${selectedEvent.id}">
                                <button class="button admin-btn-warning admin-btn-sm" type="submit">Rétablir les règles globales</button>
                            </form>
                        </c:if>
                    </section>
                </c:if>

                <!-- Tableau compact (4 colonnes) avec recherche, filtre et pagination -->
                <section class="admin-panel" aria-labelledby="rules-overview-title">
                    <div class="admin-panel-header">
                        <div>
                            <h2 id="rules-overview-title">Événements (${totalFilteredEvents})</h2>
                            <p class="admin-panel-subtitle">Sélectionnez un événement pour consulter ou personnaliser ses règles.</p>
                        </div>
                    </div>

                    <form class="admin-toolbar" method="get" action="${ctx}/admin/rules">
                        <input type="hidden" name="scope" value="event">
                        <div class="admin-field admin-field--wide">
                            <label for="rules-search">Rechercher</label>
                            <input id="rules-search" class="admin-input" type="search" name="q"
                                   placeholder="Titre ou catégorie d’événement…" value="<c:out value='${ruleQuery}' />">
                        </div>
                        <div class="admin-field">
                            <label for="rules-origin">Origine des règles</label>
                            <select id="rules-origin" class="admin-select" name="origin">
                                <option value="all" ${selectedOrigin eq 'all' ? 'selected' : ''}>Toutes (${fn:length(eventSummaries)})</option>
                                <option value="global" ${selectedOrigin eq 'global' ? 'selected' : ''}>Globales (${globalRulesCount})</option>
                                <option value="custom" ${selectedOrigin eq 'custom' ? 'selected' : ''}>Personnalisées (${customRulesCount})</option>
                            </select>
                        </div>
                        <div class="admin-toolbar-actions">
                            <button class="button button-primary" type="submit">Filtrer</button>
                            <a class="button client-secondary" href="${ctx}/admin/rules?scope=event">Réinitialiser</a>
                        </div>
                    </form>

                    <c:choose>
                        <c:when test="${empty pagedSummaries}">
                            <div class="admin-empty" style="margin-top:1rem;">
                                <h3>Aucun événement correspondant</h3>
                                <p>Modifiez votre recherche ou créez un nouvel événement.</p>
                            </div>
                        </c:when>
                        <c:otherwise>
                            <div class="admin-table-wrap" style="margin-top:1rem;">
                                <table class="admin-table admin-table--compact">
                                    <thead>
                                        <tr>
                                            <th>Événement</th>
                                            <th>Origine</th>
                                            <th>Fonctionnalités actives</th>
                                            <th class="admin-col-action">Action</th>
                                        </tr>
                                    </thead>
                                    <tbody>
                                        <c:forEach var="ev" items="${pagedSummaries}">
                                            <tr class="${selectedEventId eq ev.id ? 'admin-row--selected' : ''}">
                                                <td>
                                                    <a class="admin-cell-title" href="${ctx}/admin/rules?scope=event&amp;eventId=${ev.id}"><c:out value="${ev.title}" /></a>
                                                    <span class="admin-cell-sub"><c:out value="${ev.categoryName}" /> · <c:out value="${ev.date}" /></span>
                                                </td>
                                                <td>
                                                    <span class="admin-badge ${ev.customized ? 'admin-badge--UTILISE' : 'admin-badge--BROUILLON'}">
                                                        ${ev.customized ? 'Personnalisée' : 'Globale'}
                                                    </span>
                                                </td>
                                                <td>
                                                    <div class="admin-rule-summary-chips">
                                                        <c:if test="${ev.reservationsEnabled}"><span class="admin-chip">En ligne</span></c:if>
                                                        <c:if test="${ev.counterDistributionEnabled}"><span class="admin-chip">Guichet</span></c:if>
                                                        <c:if test="${ev.invitationsEnabled}"><span class="admin-chip">Invitations</span></c:if>
                                                        <c:if test="${ev.priorityBookingEnabled}"><span class="admin-chip admin-chip--accent">Priorités</span></c:if>
                                                        <c:if test="${ev.cancellationsEnabled}"><span class="admin-chip">Annulations</span></c:if>
                                                        <c:if test="${ev.notificationsEnabled and ev.emailNotificationsEnabled}"><span class="admin-chip">E-mail</span></c:if>
                                                        <c:if test="${not ev.reservationsEnabled and not ev.counterDistributionEnabled and not ev.invitationsEnabled and not ev.priorityBookingEnabled and not ev.cancellationsEnabled and (not ev.notificationsEnabled or not ev.emailNotificationsEnabled)}">
                                                            <span class="admin-cell-sub">Aucune active</span>
                                                        </c:if>
                                                    </div>
                                                </td>
                                                <td class="admin-col-action">
                                                    <a class="button client-secondary admin-btn-sm"
                                                       href="${ctx}/admin/rules?scope=event&amp;eventId=${ev.id}">Configurer</a>
                                                </td>
                                            </tr>
                                        </c:forEach>
                                    </tbody>
                                </table>
                            </div>

                            <c:if test="${totalPages gt 1}">
                                <nav class="admin-pagination" aria-label="Pagination des événements">
                                    <c:if test="${currentPage gt 1}">
                                        <a href="${ctx}/admin/rules?scope=event&amp;origin=${selectedOrigin}&amp;q=${fn:escapeXml(ruleQuery)}&amp;page=${currentPage - 1}">Précédent</a>
                                    </c:if>
                                    <c:forEach var="p" begin="1" end="${totalPages}">
                                        <c:choose>
                                            <c:when test="${p eq currentPage}">
                                                <span aria-current="page">${p}</span>
                                            </c:when>
                                            <c:otherwise>
                                                <a href="${ctx}/admin/rules?scope=event&amp;origin=${selectedOrigin}&amp;q=${fn:escapeXml(ruleQuery)}&amp;page=${p}">${p}</a>
                                            </c:otherwise>
                                        </c:choose>
                                    </c:forEach>
                                    <c:if test="${currentPage lt totalPages}">
                                        <a href="${ctx}/admin/rules?scope=event&amp;origin=${selectedOrigin}&amp;q=${fn:escapeXml(ruleQuery)}&amp;page=${currentPage + 1}">Suivant</a>
                                    </c:if>
                                </nav>
                            </c:if>
                        </c:otherwise>
                    </c:choose>
                </section>
            </div>
        </div>
<%@ include file="/WEB-INF/views/fragments/admin-layout-end.jspf" %>
</html>
