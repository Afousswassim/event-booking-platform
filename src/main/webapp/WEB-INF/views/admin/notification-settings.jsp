<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="ctx" value="${pageContext.request.contextPath}" />
<c:set var="pageTitle" value="Paramètres techniques des notifications" />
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
                    <p class="site-kicker">Configuration technique · Mode actif : <c:out value="${activeModeLabel}" /></p>
                    <h1>Paramètres techniques E-mail &amp; SMS.</h1>
                    <p>Basculez entre le mode démonstration locale (DEMO) et l’envoi réel (REAL), sans stocker de secrets en base.</p>
                </div>
                <div class="action-row">
                    <a class="button client-secondary" href="${ctx}/admin/notifications">Historique</a>
                    <a class="button button-primary" href="${ctx}/admin/notifications/demo">Boîte démo</a>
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
                            <span aria-current="page">Paramètres</span>
                        </nav>

                        <%@ include file="/WEB-INF/views/fragments/admin-alerts.jspf" %>

                        <section class="admin-panel">
                            <h2>Mode de fonctionnement et reprises</h2>
                            <form method="post" action="${ctx}/admin/notifications">
                                <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}' />">
                                <input type="hidden" name="action" value="updateSettings">

                                <div class="admin-form-grid">
                                    <div class="admin-field">
                                        <label for="notif-mode">Mode technique d’acheminement</label>
                                        <select id="notif-mode" class="admin-select" name="mode">
                                            <c:forEach var="m" items="${modes}">
                                                <option value="${m.name()}" ${settings.mode eq m ? 'selected' : ''}><c:out value="${m.label}" /></option>
                                            </c:forEach>
                                        </select>
                                        <p class="admin-field-hint">En mode REAL, aucun repli silencieux vers DEMO n’a lieu en cas d’échec.</p>
                                    </div>
                                    <div class="admin-field">
                                        <label for="notif-retries">Nombre maximal de tentatives</label>
                                        <input id="notif-retries" class="admin-input" type="number" name="maxRetryAttempts"
                                               min="1" max="10" required value="${settings.maxRetryAttempts}">
                                        <p class="admin-field-hint">Paliers : immédiat, +1 min, +5 min, +15 min.</p>
                                    </div>
                                    <div class="admin-field admin-field--wide">
                                        <label for="notif-base-url">URL de base fiable pour les liens des e-mails / SMS</label>
                                        <input id="notif-base-url" class="admin-input" type="url" name="baseUrl"
                                               maxlength="255" value="<c:out value='${settings.baseUrl}' />" required>
                                    </div>
                                </div>

                                <div class="action-row" style="margin-top:1rem;">
                                    <button class="button button-primary" type="submit">Enregistrer la configuration</button>
                                </div>
                            </form>

                            <form method="post" action="${ctx}/admin/notifications" style="margin-top:.85rem;">
                                <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}' />">
                                <input type="hidden" name="action" value="runCycle">
                                <input type="hidden" name="returnTo" value="settings">
                                <button class="button client-secondary" type="submit">Exécuter maintenant un cycle (rappels + file Outbox)</button>
                            </form>
                        </section>

                        <section class="admin-panel">
                            <h2>État des variables d’environnement serveur (aucun secret affiché)</h2>
                            <div class="admin-grid-2">
                                <div class="admin-rule-group">
                                    <h3>Fournisseur SMTP (Jakarta Mail)</h3>
                                    <dl class="admin-meta-grid">
                                        <div><dt>État</dt><dd><span class="admin-badge ${providerSummary.smtpConfigured ? 'admin-badge--SENT' : 'admin-badge--FAILED'}">${providerSummary.smtpConfigured ? 'Configuré' : 'Non configuré'}</span></dd></div>
                                        <div><dt>Serveur SMTP</dt><dd><c:out value="${providerSummary.smtpTarget}" /></dd></div>
                                        <div><dt>Expéditeur</dt><dd><c:out value="${providerSummary.smtpFrom}" /></dd></div>
                                        <div><dt>TLS</dt><dd>${providerSummary.smtpTlsEnabled ? 'Activé' : 'Désactivé'}</dd></div>
                                    </dl>
                                    <p class="admin-field-hint">Variables attendues : <code>SMTP_HOST</code>, <code>SMTP_PORT</code>, <code>SMTP_USERNAME</code>, <code>SMTP_PASSWORD</code>, <code>SMTP_FROM</code>, <code>SMTP_TLS_ENABLED</code>.</p>
                                </div>
                                <div class="admin-rule-group">
                                    <h3>Fournisseur SMS (Twilio HTTPS)</h3>
                                    <dl class="admin-meta-grid">
                                        <div><dt>État</dt><dd><span class="admin-badge ${providerSummary.smsConfigured ? 'admin-badge--SENT' : 'admin-badge--FAILED'}">${providerSummary.smsConfigured ? 'Configuré' : 'Non configuré'}</span></dd></div>
                                        <div><dt>Account SID</dt><dd><c:out value="${providerSummary.maskedSmsSid}" /></dd></div>
                                        <div><dt>Expéditeur</dt><dd><c:out value="${providerSummary.smsFrom}" /></dd></div>
                                    </dl>
                                    <p class="admin-field-hint">Variables attendues : <code>SMS_ACCOUNT_SID</code>, <code>SMS_AUTH_TOKEN</code>, <code>SMS_FROM</code> (voir <code>NOTIFICATIONS.md</code>).</p>
                                </div>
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
