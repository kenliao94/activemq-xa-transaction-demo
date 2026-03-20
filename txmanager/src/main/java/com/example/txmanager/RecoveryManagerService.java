package com.example.txmanager;

import com.arjuna.ats.arjuna.common.arjPropertyManager;
import com.arjuna.ats.arjuna.recovery.RecoveryManager;
import com.arjuna.ats.internal.jta.recovery.arjunacore.XARecoveryModule;
import com.arjuna.ats.jta.common.jtaPropertyManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.CountDownLatch;

/**
 * Standalone Narayana Recovery Manager.
 *
 * Role in the cluster
 * -------------------
 * The application container handles the happy-path 2PC commit.  If the app
 * crashes between the "prepare" and "commit" phases, incomplete XA branches
 * remain open on the database and the message broker.  This service
 * periodically scans the shared ObjectStore (Docker volume "txlogs") and
 * drives those branches to completion, preventing resource leaks.
 *
 * Both this container and the app container mount the same Docker volume at
 * /var/lib/narayana/ObjectStore so they share transaction state.
 *
 * Recovery cycle
 * --------------
 * Every 120 seconds (configurable via RECOVERY_PERIOD_SECONDS) the
 * XARecoveryModule replays XA transactions that are in the PREPARED state
 * but lack a corresponding commit/rollback record.
 */
public class RecoveryManagerService {

    private static final Logger log = LoggerFactory.getLogger(RecoveryManagerService.class);

    public static void main(String[] args) throws Exception {

        // ── Object store location ──────────────────────────────────────────
        String objectStoreDir = System.getenv().getOrDefault(
                "NARAYANA_OBJECT_STORE_DIR", "/var/lib/narayana/ObjectStore");

        int recoveryPeriodSeconds = Integer.parseInt(
                System.getenv().getOrDefault("RECOVERY_PERIOD_SECONDS", "120"));

        int recoveryBackoffPeriodSeconds = Integer.parseInt(
                System.getenv().getOrDefault("RECOVERY_BACKOFF_PERIOD_SECONDS", "10"));

        log.info("Narayana Recovery Manager starting");
        log.info("  objectStoreDir       = {}", objectStoreDir);
        log.info("  recoveryPeriod       = {}s", recoveryPeriodSeconds);
        log.info("  recoveryBackoffPeriod= {}s", recoveryBackoffPeriodSeconds);

        // ── Configure Narayana ────────────────────────────────────────────
        arjPropertyManager.getObjectStoreEnvironmentBean()
                .setObjectStoreDir(objectStoreDir);

        arjPropertyManager.getCoreEnvironmentBean()
                .setNodeIdentifier("txmanager-recovery");

        // Recovery scan intervals
        com.arjuna.ats.arjuna.common.RecoveryEnvironmentBean recEnv =
                com.arjuna.ats.arjuna.common.recoveryPropertyManager
                        .getRecoveryEnvironmentBean();
        recEnv.setRecoveryBackoffPeriod(recoveryBackoffPeriodSeconds);
        recEnv.setPeriodicRecoveryPeriod(recoveryPeriodSeconds);

        // Register the XA recovery module so it can complete prepared branches
        recEnv.setRecoveryModuleClassNames(java.util.List.of(
                XARecoveryModule.class.getName()
        ));

        // ── Register XA resource helpers ─────────────────────────────────
        // These allow the recovery module to re-create XA connections to
        // PostgreSQL and ActiveMQ in order to drive prepared-but-unresolved
        // branches to completion.
        XARecoveryModule xaRecovery = XARecoveryModule.getRegisteredXARecoveryModule();
        if (xaRecovery != null) {
            xaRecovery.addXAResourceRecoveryHelper(
                    new PostgresXAResourceRecoveryHelper());
            xaRecovery.addXAResourceRecoveryHelper(
                    new ActiveMQXAResourceRecoveryHelper());
        }

        // ── Start the recovery manager ────────────────────────────────────
        RecoveryManager manager = RecoveryManager.manager(
                RecoveryManager.INDIRECT_MANAGEMENT);
        manager.startRecoveryManagerThread();

        log.info("Narayana Recovery Manager running (press Ctrl-C to stop)");

        // Block until the JVM receives a shutdown signal
        CountDownLatch latch = new CountDownLatch(1);
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            log.info("Shutdown signal received – stopping recovery manager");
            manager.terminate();
            latch.countDown();
        }));
        latch.await();
    }
}
