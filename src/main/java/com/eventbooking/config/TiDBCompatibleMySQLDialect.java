package com.eventbooking.config;

import jakarta.persistence.Timeout;
import org.hibernate.Timeouts;
import org.hibernate.dialect.DatabaseVersion;
import org.hibernate.dialect.MySQLDialect;
import org.hibernate.dialect.RowLockStrategy;
import org.hibernate.dialect.lock.internal.MySQLLockingSupport;
import org.hibernate.dialect.lock.spi.ConnectionLockTimeoutStrategy;
import org.hibernate.dialect.lock.spi.LockTimeoutType;
import org.hibernate.dialect.lock.spi.LockingSupport;
import org.hibernate.dialect.lock.spi.OuterJoinLockingType;
import org.hibernate.engine.jdbc.dialect.spi.DialectResolutionInfo;

/**
 * Dialecte Hibernate 7.4.x compatible avec TiDB Cloud Starter.
 *
 * <p>Hibernate 7.x active par défaut {@code FOR UPDATE OF <alias>} dans {@link MySQLDialect}
 * via {@link #supportsAliasLocks()} et {@link RowLockStrategy#TABLE}. Sur TiDB Cloud, cette syntaxe
 * échoue avec {@code Table '...e1_0' doesn't exist}.</p>
 *
 * <p>Ce dialecte conserve strictement tous les verrouillages pessimistes ({@code FOR UPDATE})
 * sans jamais les supprimer, tout en désactivant la clause {@code OF <alias>} et en désactivant
 * {@code SKIP LOCKED} (non pris en charge de manière fiable par TiDB pour sauter les lignes verrouillées).</p>
 */
public class TiDBCompatibleMySQLDialect extends MySQLDialect {

    private static final LockingSupport DEFAULT_LOCKING_SUPPORT =
            new TiDBLockingSupport(MySQLLockingSupport.MYSQL_LOCKING_SUPPORT);

    private final LockingSupport lockingSupport;

    public TiDBCompatibleMySQLDialect() {
        super();
        this.lockingSupport = new TiDBLockingSupport(new MySQLLockingSupport(getMySQLVersion()));
    }

    public TiDBCompatibleMySQLDialect(DatabaseVersion version) {
        super(version);
        this.lockingSupport = new TiDBLockingSupport(new MySQLLockingSupport(getMySQLVersion()));
    }

    public TiDBCompatibleMySQLDialect(DialectResolutionInfo info) {
        super(info);
        this.lockingSupport = new TiDBLockingSupport(new MySQLLockingSupport(getMySQLVersion()));
    }

    @Override
    protected boolean supportsAliasLocks() {
        return false;
    }

    @Override
    public LockingSupport getLockingSupport() {
        return lockingSupport != null ? lockingSupport : DEFAULT_LOCKING_SUPPORT;
    }

    private static final class TiDBLockingSupport implements LockingSupport, LockingSupport.Metadata {

        private final LockingSupport delegate;
        private final LockingSupport.Metadata delegateMetadata;

        private TiDBLockingSupport(LockingSupport delegate) {
            this.delegate = delegate;
            this.delegateMetadata = delegate.getMetadata();
        }

        @Override
        public Metadata getMetadata() {
            return this;
        }

        @Override
        public LockTimeoutType getLockTimeoutType(Timeout timeout) {
            if (timeout != null && timeout.milliseconds() == Timeouts.SKIP_LOCKED.milliseconds()) {
                return LockTimeoutType.NONE;
            }
            return delegateMetadata.getLockTimeoutType(timeout);
        }

        @Override
        public boolean supportsWait() {
            return delegateMetadata.supportsWait();
        }

        @Override
        public boolean supportsNoWait() {
            return delegateMetadata.supportsNoWait();
        }

        @Override
        public boolean supportsSkipLocked() {
            return false;
        }

        @Override
        public RowLockStrategy getReadRowLockStrategy() {
            return RowLockStrategy.NONE;
        }

        @Override
        public RowLockStrategy getWriteRowLockStrategy() {
            return RowLockStrategy.NONE;
        }

        @Override
        public OuterJoinLockingType getOuterJoinLockingType() {
            return OuterJoinLockingType.FULL;
        }

        @Override
        public ConnectionLockTimeoutStrategy getConnectionLockTimeoutStrategy() {
            return delegate.getConnectionLockTimeoutStrategy();
        }
    }
}
