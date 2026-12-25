<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" isErrorPage="true" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="ctx" value="${pageContext.request.contextPath}" />
<c:set var="pageTitle" value="Erreur technique" />
<!doctype html>
<html lang="fr">
<head>
    <%@ include file="/WEB-INF/views/fragments/head.jspf" %>
    <link rel="stylesheet" href="${ctx}/css/client.css">
</head>
<body class="site-page">
    <%@ include file="/WEB-INF/views/fragments/header.jspf" %>
    <main id="main-content">
        <header class="client-hero">
            <div class="site-container client-hero-content">
                <div>
                    <p class="site-kicker">Erreur 500 · Incident temporaire</p>
                    <h1>Une erreur interne est survenue.</h1>
                    <p>Le traitement demandé n’a pas pu aboutir pour le moment. Aucune information technique sensible n’est affichée.</p>
                </div>
            </div>
        </header>

        <div class="client-surface">
            <div class="site-container client-content">
                <section class="client-empty" aria-labelledby="server-error-title">
                    <h2 id="server-error-title" style="margin: 0 0 .5rem; font-size: 1.45rem; letter-spacing: -.03em;">
                        Veuillez réessayer dans quelques instants.
                    </h2>
                    <p>Si le problème persiste, revenez à l’accueil ou contactez l’administrateur de la plateforme.</p>
                    <div class="action-row" style="margin-top: 1.25rem;">
                        <a class="button button-primary" href="${ctx}/">Retour à l’accueil</a>
                        <a class="button client-secondary" href="${ctx}/events#catalogue">Catalogue des événements</a>
                    </div>
                </section>
            </div>
        </div>
    </main>
    <%@ include file="/WEB-INF/views/fragments/footer.jspf" %>
</body>
</html>
