package com.example.txmanager;

import com.arjuna.ats.jta.recovery.XAResourceRecoveryHelper;
import org.apache.activemq.ActiveMQXAConnectionFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.transaction.xa.XAResource;
import jakarta.jms.XAConnection;

/**
 * Provides the Narayana recovery module with an XAResource connected to the
 * ActiveMQ broker so it can interrogate and resolve prepared-but-uncommitted
 * XA branches after a crash.
 */
public class ActiveMQXAResourceRecoveryHelper implements XAResourceRecoveryHelper {

    private static final Logger log = LoggerFactory.getLogger(ActiveMQXAResourceRecoveryHelper.class);

    @Override
    public boolean initialise(String p) {
        return true;
    }

    @Override
    public XAResource[] getXAResources() {
        try {
            String brokerUrl = env("BROKER_URL", "tcp://broker:61616");
            String user      = env("BROKER_USER", "admin");
            String password  = env("BROKER_PASSWORD", "admin");

            ActiveMQXAConnectionFactory factory =
                    new ActiveMQXAConnectionFactory(user, password, brokerUrl);

            XAConnection connection = factory.createXAConnection();
            connection.start();
            return new XAResource[]{connection.createXASession().getXAResource()};
        } catch (Exception e) {
            log.warn("Could not obtain ActiveMQ XAResource for recovery: {}", e.getMessage());
            return new XAResource[0];
        }
    }

    private static String env(String key, String defaultValue) {
        return System.getenv().getOrDefault(key, defaultValue);
    }
}
