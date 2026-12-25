package com.eventbooking.config;

import org.hibernate.dialect.Dialect;
import org.hibernate.engine.jdbc.dialect.spi.DialectResolutionInfo;
import org.hibernate.engine.jdbc.dialect.spi.DialectResolver;

import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import java.util.Locale;
import java.util.logging.Logger;

/**
 * Résolveur de dialecte Hibernate sélectionnant {@link TiDBCompatibleMySQLDialect}
 * uniquement lorsque la base cible est TiDB Cloud (ou si le mode compatibilité TiDB est forcé).
 *
 * <p>MariaDB local, MySQL 8+ standard et H2 (tests) conservent intégralement
 * le dialecte standard résolu par Hibernate.</p>
 */
public class EventlyDialectResolver implements DialectResolver {

    private static final Logger LOGGER = Logger.getLogger(EventlyDialectResolver.class.getName());
    private static final String COMPAT_PROP = "evently.tidb.compat";
    private static final String COMPAT_ENV = "EVENTLY_TIDB_COMPAT";

    @Override
    public Dialect resolveDialect(DialectResolutionInfo info) {
        if (info == null) {
            return null;
        }

        String dbName = normalize(info.getDatabaseName());
        String dbVersion = normalize(info.getDatabaseVersion());
        String jdbcUrl = normalize(extractJdbcUrl(info));

        // Ne jamais interférer avec H2, PostgreSQL, etc.
        if (!dbName.contains("mysql")) {
            return null;
        }

        boolean forcedCompat = isCompatForced();
        boolean isMariaDb = dbVersion.contains("mariadb");
        if (isMariaDb && !forcedCompat) {
            return null;
        }

        boolean isTiDb = dbVersion.contains("tidb") || jdbcUrl.contains("tidb");
        if (!isTiDb && !forcedCompat) {
            return null;
        }

        LOGGER.info(() -> "EventlyDialectResolver: using TiDBCompatibleMySQLDialect "
                + "(FOR UPDATE without alias OF clause) for database=" + info.getDatabaseName()
                + ", version=" + info.getDatabaseVersion()
                + (forcedCompat && !isTiDb ? " [forced]" : ""));
        return new TiDBCompatibleMySQLDialect(info);
    }

    private static boolean isCompatForced() {
        String prop = System.getProperty(COMPAT_PROP);
        if (prop != null && !prop.isBlank()) {
            return Boolean.parseBoolean(prop.trim());
        }
        String env = System.getenv(COMPAT_ENV);
        return env != null && Boolean.parseBoolean(env.trim());
    }

    private static String extractJdbcUrl(DialectResolutionInfo info) {
        try {
            DatabaseMetaData metadata = info.getDatabaseMetadata();
            return metadata != null ? metadata.getURL() : null;
        } catch (SQLException | RuntimeException ignored) {
            return null;
        }
    }

    private static String normalize(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT);
    }
}
