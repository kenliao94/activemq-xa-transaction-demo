package com.example.txmanager;

import com.arjuna.ats.jta.recovery.XAResourceRecoveryHelper;
import org.postgresql.xa.PGXADataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.transaction.xa.XAResource;

/**
 * Provides the Narayana recovery module with an XAResource connected to
 * PostgreSQL so it can interrogate and resolve prepared-but-uncommitted
 * XA branches after a crash.
 */
public class PostgresXAResourceRecoveryHelper implements XAResourceRecoveryHelper {

    private static final Logger log = LoggerFactory.getLogger(PostgresXAResourceRecoveryHelper.class);

    @Override
    public boolean initialise(String p) {
        return true;
    }

    @Override
    public XAResource[] getXAResources() {
        try {
            PGXADataSource ds = new PGXADataSource();
            ds.setServerName(env("DB_SERVER", "db"));
            ds.setPortNumber(Integer.parseInt(env("DB_PORT", "5432")));
            ds.setDatabaseName(env("DB_NAME", "txdemo"));
            ds.setUser(env("DB_USER", "txuser"));
            ds.setPassword(env("DB_PASSWORD", "txpass"));
            return new XAResource[]{ds.getXAConnection().getXAResource()};
        } catch (Exception e) {
            log.warn("Could not obtain PostgreSQL XAResource for recovery: {}", e.getMessage());
            return new XAResource[0];
        }
    }

    private static String env(String key, String defaultValue) {
        return System.getenv().getOrDefault(key, defaultValue);
    }
}
