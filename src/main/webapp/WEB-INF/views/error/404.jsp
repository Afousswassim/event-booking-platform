<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="ctx" value="${pageContext.request.contextPath}" />
<c:set var="pageTitle" value="Page introuvable" />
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
                    <p class="site-kicker">Erreur 404 · Ressource introuvable</p>
                    <h1>Page introuvable.</h1>
                    <p>L’adresse demandée n’existe pas, a été déplacée ou l’élément n’est plus accessible.</p>
                </div>
            </div>
        </header>

        <div class="client-surface">
            <div class="site-container client-content">
                <section class="client-empty" aria-labelledby="notfound-title">
                    <h2 id="notfound-title" style="margin: 0 0 .5rem; font-size: 1.45rem; letter-spacing: -.03em;">
                        Nous ne trouvons pas cette ressource.
                    </h2>
                    <p>Vérifiez l’URL saisie ou explorez les événements publiés sur la plateforme Evently.</p>
                    <div class="action-row" style="margin-top: 1.25rem;">
                        <a class="button button-primary" href="${ctx}/events#catalogue">Explorer les événements</a>
                        <a class="button client-secondary" href="${ctx}/">Retour à l’accueil</a>
                    </div>
                </section>
            </div>
        </div>
    </main>
    <%@ include file="/WEB-INF/views/fragments/footer.jspf" %>
</body>
</html>
