package com.example.txdemo.actuator;

import com.arjuna.ats.arjuna.common.Uid;
import com.arjuna.ats.arjuna.common.arjPropertyManager;
import com.arjuna.ats.arjuna.coordinator.TxStats;
import com.arjuna.ats.arjuna.objectstore.RecoveryStore;
import com.arjuna.ats.arjuna.objectstore.StoreManager;
import com.arjuna.ats.arjuna.state.InputObjectState;
import com.arjuna.ats.internal.arjuna.common.UidHelper;
import jakarta.annotation.PostConstruct;
import org.springframework.boot.actuate.endpoint.annotation.Endpoint;
import org.springframework.boot.actuate.endpoint.annotation.ReadOperation;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Custom actuator endpoint exposed at GET /actuator/transactions.
 *
 * Returns two sections:
 *
 *  "stats"     – lifetime counters from Narayana's TxStats MBean:
 *                  inflight   – currently active (started, not yet committed/rolled back)
 *                  committed  – total committed since JVM start
 *                  aborted    – total rolled back since JVM start
 *                  heuristics – transactions with a heuristic outcome (mixed commit/rollback)
 *                  total      – all transactions ever begun
 *
 *  "prepared"  – UIDs currently sitting in the Narayana ObjectStore.
 *                A UID here means the transaction completed Phase 1 (prepare) but
 *                Phase 2 (commit/rollback) has not yet been confirmed.
 *                Under normal operation this list is empty.
 *                Non-empty entries indicate in-doubt transactions that the
 *                txmanager recovery daemon will attempt to resolve.
 */
@Component
@Endpoint(id = "transactions")
public class TransactionStatusEndpoint {

    @PostConstruct
    public void enableStats() {
        arjPropertyManager.getCoordinatorEnvironmentBean().setEnableStatistics(true);
    }

    @ReadOperation
    public Map<String, Object> transactions() {
        Map<String, Object> result = new LinkedHashMap<>();

        // ── Live counters from Narayana's TxStats singleton ──────────────
        TxStats stats = TxStats.getInstance();
        Map<String, Object> counters = new LinkedHashMap<>();
        counters.put("inflight",   stats.getNumberOfInflightTransactions());
        counters.put("committed",  stats.getNumberOfCommittedTransactions());
        counters.put("aborted",    stats.getNumberOfAbortedTransactions());
        counters.put("heuristics", stats.getNumberOfHeuristics());
        counters.put("total",      stats.getNumberOfTransactions());
        result.put("stats", counters);

        // ── ObjectStore – prepared / in-doubt entries ─────────────────────
        List<Map<String, String>> prepared = new ArrayList<>();
        try {
            RecoveryStore store = StoreManager.getRecoveryStore();
            InputObjectState types = new InputObjectState();

            if (store.allTypes(types)) {
                String typeName;
                while (!(typeName = types.unpackString()).isEmpty()) {
                    InputObjectState uids = new InputObjectState();
                    if (store.allObjUids(typeName, uids)) {
                        Uid uid = UidHelper.unpackFrom(uids);
                        while (!uid.equals(Uid.nullUid())) {
                            Map<String, String> entry = new LinkedHashMap<>();
                            entry.put("uid",  uid.toString());
                            entry.put("type", typeName);
                            prepared.add(entry);
                            uid = UidHelper.unpackFrom(uids);
                        }
                    }
                }
            }
        } catch (Exception e) {
            result.put("objectStoreError", e.getMessage());
        }
        result.put("prepared", prepared);

        return result;
    }
}
