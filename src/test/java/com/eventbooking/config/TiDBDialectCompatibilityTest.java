package com.eventbooking.config;

import com.eventbooking.model.Event;
import com.eventbooking.model.EventInvitation;
import com.eventbooking.model.Notification;
import com.eventbooking.model.NotificationStatus;
import com.eventbooking.model.PriorityAssignment;
import com.eventbooking.model.Reservation;
import com.eventbooking.model.ReservationStatus;
import com.eventbooking.model.Ticket;
import com.eventbooking.model.User;
import com.eventbooking.model.CancellationRequest;
import com.eventbooking.model.CancellationStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.LockModeType;
import jakarta.persistence.Persistence;
import org.hibernate.Timeouts;
import org.hibernate.dialect.DatabaseVersion;
import org.hibernate.dialect.Dialect;
import org.hibernate.dialect.MySQLDialect;
import org.hibernate.dialect.RowLockStrategy;
import org.hibernate.dialect.lock.spi.LockTimeoutType;
import org.hibernate.dialect.lock.spi.OuterJoinLockingType;
import org.hibernate.engine.jdbc.dialect.spi.DialectResolutionInfo;
import org.hibernate.resource.jdbc.spi.StatementInspector;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Tests de non-régression pour la compatibilité Hibernate 7.4.5.Final / TiDB Cloud Starter.
 * Vérifie la détection du dialecte, la préservation de MariaDB/MySQL/H2, et le SQL réel
 * généré pour l'ensemble des requêtes PESSIMISTIC_WRITE d'Evently.
 */
class TiDBDialectCompatibilityTest {

    private static final List<String> CAPTURED_SQL = new ArrayList<>();

    public static class CapturingInspector implements StatementInspector {
        @Override
        public String inspect(String sql) {
            CAPTURED_SQL.add(sql);
            return sql;
        }
    }

    public static class MySQLBaselineCapturingInspector implements StatementInspector {
        @Override
        public String inspect(String sql) {
            CAPTURED_SQL.add(sql);
            // Évite l'échec H2 tout en conservant intact le SQL généré par Hibernate dans CAPTURED_SQL
            return sql.replaceAll("(?i)\\s+for\\s+update\\s+of\\s+[a-z0-9_,\\s]+$", " for update");
        }
    }

    @Test
    void resolverSelectsTiDBDialectForTiDBCloudVersionsAndUrl() throws SQLException {
        EventlyDialectResolver resolver = new EventlyDialectResolver();

        Dialect v75 = resolver.resolveDialect(info("MySQL", "8.0.11-TiDB-v7.5.1", "jdbc:mysql://gateway01.eu-central-1.prod.aws.tidbcloud.com:4000/event_booking"));
        assertThat(v75).isInstanceOf(TiDBCompatibleMySQLDialect.class);

        Dialect v85 = resolver.resolveDialect(info("MySQL", "8.0.11-TiDB-v8.5.0-serverless", "jdbc:mysql://host:4000/event_booking"));
        assertThat(v85).isInstanceOf(TiDBCompatibleMySQLDialect.class);

        Dialect v57 = resolver.resolveDialect(info("MySQL", "5.7.25-TiDB-v6.5.0", "jdbc:mysql://host:4000/event_booking"));
        assertThat(v57).isInstanceOf(TiDBCompatibleMySQLDialect.class);

        Dialect byUrl = resolver.resolveDialect(info("MySQL", "8.0.11", "jdbc:mysql://gateway01.us-east-1.prod.aws.tidbcloud.com:4000/event_booking"));
        assertThat(byUrl).isInstanceOf(TiDBCompatibleMySQLDialect.class);
    }

    @Test
    void resolverPreservesMariaDbMySqlAndH2Defaults() throws SQLException {
        EventlyDialectResolver resolver = new EventlyDialectResolver();

        assertThat(resolver.resolveDialect(info("MariaDB", "11.4.2-MariaDB", "jdbc:mariadb://localhost:3306/event_booking"))).isNull();
        assertThat(resolver.resolveDialect(info("MySQL", "10.11.8-MariaDB", "jdbc:mysql://localhost:3306/event_booking"))).isNull();
        assertThat(resolver.resolveDialect(info("MySQL", "8.0.36", "jdbc:mysql://localhost:3306/event_booking"))).isNull();
        assertThat(resolver.resolveDialect(info("H2", "2.4.240", "jdbc:h2:mem:test"))).isNull();
    }

    @Test
    void resolverHonorsForcedCompatSystemProperty() throws SQLException {
        EventlyDialectResolver resolver = new EventlyDialectResolver();
        String previous = System.getProperty("evently.tidb.compat");
        try {
            System.setProperty("evently.tidb.compat", "true");
            Dialect resolved = resolver.resolveDialect(info("MySQL", "8.0.11", "jdbc:mysql://custom-proxy:4000/event_booking"));
            assertThat(resolved).isInstanceOf(TiDBCompatibleMySQLDialect.class);
        } finally {
            if (previous == null) {
                System.clearProperty("evently.tidb.compat");
            } else {
                System.setProperty("evently.tidb.compat", previous);
            }
        }
    }

    @Test
    void dialectDisablesAliasLocksAndSkipLockedWhileKeepingForUpdate() {
        DatabaseVersion version8 = DatabaseVersion.make(8, 0, 11);
        TiDBCompatibleMySQLDialect dialect = new TiDBCompatibleMySQLDialect(version8);

        assertThat(dialect.getForUpdateString()).isEqualTo(" for update");
        assertThat(dialect.getForUpdateString("e1_0")).isEqualTo(" for update");
        assertThat(dialect.getWriteLockString("e1_0", Timeouts.WAIT_FOREVER)).isEqualTo(" for update");
        assertThat(dialect.getWriteLockString("n1_0", Timeouts.WAIT_FOREVER)).isEqualTo(" for update");
        assertThat(dialect.getWriteLockString("t1_0,r1_0", Timeouts.WAIT_FOREVER)).isEqualTo(" for update");
        assertThat(dialect.getForUpdateSkipLockedString("n1_0")).isEqualTo(" for update");
        assertThat(dialect.getForUpdateNowaitString("e1_0")).isEqualTo(" for update nowait");
        assertThat(dialect.getReadLockString("e1_0", Timeouts.WAIT_FOREVER)).isEqualTo(" for share");

        var meta = dialect.getLockingSupport().getMetadata();
        assertThat(meta.supportsForUpdate()).isTrue();
        assertThat(meta.supportsSkipLocked()).isFalse();
        assertThat(meta.getLockTimeoutType(Timeouts.SKIP_LOCKED)).isEqualTo(LockTimeoutType.NONE);
        assertThat(meta.getWriteRowLockStrategy()).isEqualTo(RowLockStrategy.NONE);
        assertThat(meta.getReadRowLockStrategy()).isEqualTo(RowLockStrategy.NONE);
        assertThat(meta.getOuterJoinLockingType()).isEqualTo(OuterJoinLockingType.FULL);
    }

    @Test
    void stockMySqlDialectEmitsForUpdateOfAliasWhereasTiDBDialectDoesNot(@TempDir Path tempDir) {
        String dbUrl = "jdbc:h2:file:" + tempDir.resolve("tidb_sql_check").toString().replace('\\', '/')
                + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE;AUTO_SERVER=FALSE";

        // 1. Créer le schéma H2 une seule fois avec H2Dialect
        try (EntityManagerFactory schemaEmf = Persistence.createEntityManagerFactory("eventBookingTestPU", Map.of(
                "jakarta.persistence.jdbc.url", dbUrl,
                "jakarta.persistence.schema-generation.database.action", "drop-and-create",
                "hibernate.dialect", "org.hibernate.dialect.H2Dialect"
        ))) {
            assertThat(schemaEmf.isOpen()).isTrue();
        }

        // 2. Prouver la régression avec MySQLDialect standard (génère "for update of e1_0" / "n1_0")
        CAPTURED_SQL.clear();
        try (EntityManagerFactory mysqlEmf = Persistence.createEntityManagerFactory("eventBookingTestPU",
                sqlCheckOverrides(dbUrl, MySQLDialect.class.getName(), MySQLBaselineCapturingInspector.class.getName()))) {
            EntityManager em = mysqlEmf.createEntityManager();
            try {
                em.getTransaction().begin();
                em.find(Event.class, 1L, LockModeType.PESSIMISTIC_WRITE);
                em.createQuery("SELECT n FROM Notification n WHERE n.status = :s AND (n.processingStartedAt IS NULL OR n.processingStartedAt <= :t)", Notification.class)
                        .setParameter("s", NotificationStatus.PROCESSING)
                        .setParameter("t", LocalDateTime.now())
                        .setLockMode(LockModeType.PESSIMISTIC_WRITE)
                        .getResultList();
                em.getTransaction().rollback();
            } finally {
                em.close();
            }
        }
        assertThat(CAPTURED_SQL)
                .anySatisfy(sql -> assertThat(lower(sql)).contains("from events").contains("for update of e1_0"))
                .anySatisfy(sql -> assertThat(lower(sql)).contains("from notifications").contains("for update of n1_0"));

        // 3. Vérifier toutes les requêtes PESSIMISTIC_WRITE d'Evently avec TiDBCompatibleMySQLDialect
        CAPTURED_SQL.clear();
        try (EntityManagerFactory tidbEmf = Persistence.createEntityManagerFactory("eventBookingTestPU",
                sqlCheckOverrides(dbUrl, TiDBCompatibleMySQLDialect.class.getName(), CapturingInspector.class.getName()))) {
            EntityManager em = tidbEmf.createEntityManager();
            try {
                em.getTransaction().begin();
                LocalDateTime now = LocalDateTime.now();

                em.find(Event.class, 1L, LockModeType.PESSIMISTIC_WRITE);
                em.find(Notification.class, 1L, LockModeType.PESSIMISTIC_WRITE);
                em.createQuery(
                        "SELECT n FROM Notification n WHERE "
                                + "(n.status = :pending OR (n.status = :failed AND n.nextRetryAt <= :now AND n.attempts < n.maxAttempts)) "
                                + "ORDER BY n.createdAt ASC, n.id ASC",
                        Notification.class)
                        .setParameter("pending", NotificationStatus.PENDING)
                        .setParameter("failed", NotificationStatus.FAILED)
                        .setParameter("now", now)
                        .setMaxResults(10)
                        .setLockMode(LockModeType.PESSIMISTIC_WRITE)
                        .getResultList();
                em.createQuery(
                        "SELECT n FROM Notification n WHERE n.status = :processing "
                                + "AND (n.processingStartedAt IS NULL OR n.processingStartedAt <= :staleBefore)",
                        Notification.class)
                        .setParameter("processing", NotificationStatus.PROCESSING)
                        .setParameter("staleBefore", now.minusMinutes(3))
                        .setLockMode(LockModeType.PESSIMISTIC_WRITE)
                        .getResultList();
                em.find(EventInvitation.class, 1L, LockModeType.PESSIMISTIC_WRITE);
                em.createQuery("SELECT i FROM EventInvitation i WHERE i.token = :token", EventInvitation.class)
                        .setParameter("token", "tok")
                        .setLockMode(LockModeType.PESSIMISTIC_WRITE)
                        .getResultList();
                em.find(PriorityAssignment.class, 1L, LockModeType.PESSIMISTIC_WRITE);
                em.find(CancellationRequest.class, 1L, LockModeType.PESSIMISTIC_WRITE);
                em.createQuery("SELECT c FROM CancellationRequest c WHERE c.reservation.id = :resId AND c.status = :status", CancellationRequest.class)
                        .setParameter("resId", 1L)
                        .setParameter("status", CancellationStatus.PENDING)
                        .setLockMode(LockModeType.PESSIMISTIC_WRITE)
                        .getResultList();
                em.createQuery("SELECT c FROM CancellationRequest c WHERE c.event.id = :eventId AND c.status = :status ORDER BY c.id ASC", CancellationRequest.class)
                        .setParameter("eventId", 1L)
                        .setParameter("status", CancellationStatus.PENDING)
                        .setLockMode(LockModeType.PESSIMISTIC_WRITE)
                        .getResultList();
                em.find(Reservation.class, 1L, LockModeType.PESSIMISTIC_WRITE);
                em.createQuery("SELECT r FROM Reservation r WHERE r.event.id = :eventId AND r.statut = :status ORDER BY r.id ASC", Reservation.class)
                        .setParameter("eventId", 1L)
                        .setParameter("status", ReservationStatus.CONFIRMEE)
                        .setLockMode(LockModeType.PESSIMISTIC_WRITE)
                        .getResultList();
                em.createQuery("SELECT r FROM Reservation r WHERE r.id = :id AND r.user.id = :userId", Reservation.class)
                        .setParameter("id", 1L)
                        .setParameter("userId", 1L)
                        .setLockMode(LockModeType.PESSIMISTIC_WRITE)
                        .getResultList();
                em.find(Ticket.class, 1L, LockModeType.PESSIMISTIC_WRITE);
                em.createQuery("SELECT t FROM Ticket t JOIN FETCH t.reservation WHERE t.codeUnique = :codeUnique", Ticket.class)
                        .setParameter("codeUnique", "TKT-1")
                        .setLockMode(LockModeType.PESSIMISTIC_WRITE)
                        .getResultList();
                em.createQuery("SELECT t FROM Ticket t WHERE t.reservation.id = :reservationId ORDER BY t.id ASC", Ticket.class)
                        .setParameter("reservationId", 1L)
                        .setLockMode(LockModeType.PESSIMISTIC_WRITE)
                        .getResultList();
                em.find(User.class, 1L, LockModeType.PESSIMISTIC_WRITE);

                em.getTransaction().rollback();
            } finally {
                em.close();
            }
        }

        assertThat(CAPTURED_SQL).hasSize(17);
        for (String sql : CAPTURED_SQL) {
            String normalized = lower(sql);
            assertThat(normalized)
                    .as("La requête doit conserver FOR UPDATE : %s", sql)
                    .contains("for update");
            assertThat(normalized)
                    .as("La requête ne doit plus contenir OF <alias> : %s", sql)
                    .doesNotContain("for update of")
                    .doesNotContain("for share of")
                    .doesNotContain("skip locked");
        }
    }

    private static Map<String, Object> sqlCheckOverrides(String dbUrl, String dialectClass, String inspectorClass) {
        Map<String, Object> props = new HashMap<>();
        props.put("jakarta.persistence.jdbc.url", dbUrl);
        props.put("jakarta.persistence.schema-generation.database.action", "none");
        props.put("hibernate.dialect", dialectClass);
        props.put("hibernate.session_factory.statement_inspector", inspectorClass);
        props.put("hibernate.show_sql", "false");
        return props;
    }

    private static DialectResolutionInfo info(String name, String version, String jdbcUrl) throws SQLException {
        DialectResolutionInfo info = mock(DialectResolutionInfo.class);
        DatabaseMetaData meta = mock(DatabaseMetaData.class);
        java.sql.Connection conn = mock(java.sql.Connection.class);
        java.sql.Statement stmt = mock(java.sql.Statement.class);
        java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
        when(meta.getURL()).thenReturn(jdbcUrl);
        when(meta.getConnection()).thenReturn(conn);
        when(conn.createStatement()).thenReturn(stmt);
        when(stmt.executeQuery(org.mockito.ArgumentMatchers.anyString())).thenReturn(rs);
        when(rs.next()).thenReturn(false);
        when(info.getDatabaseName()).thenReturn(name);
        when(info.getDatabaseVersion()).thenReturn(version);
        when(info.getDatabaseMetadata()).thenReturn(meta);
        when(info.getConfigurationValues()).thenReturn(Map.of());
        return info;
    }

    private static String lower(String s) {
        return s.toLowerCase(Locale.ROOT);
    }
}
