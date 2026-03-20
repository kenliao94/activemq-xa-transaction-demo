package com.example.txdemo.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jms.annotation.EnableJms;
import org.springframework.jms.config.DefaultJmsListenerContainerFactory;
import org.springframework.jms.core.JmsTemplate;
import org.springframework.transaction.PlatformTransactionManager;

import jakarta.jms.ConnectionFactory;

/**
 * JMS configuration.
 *
 * How XA works here
 * -----------------
 * Spring Boot's {@code ActiveMQAutoConfiguration} detects that a Narayana JTA
 * transaction manager is active.  It creates an {@code ActiveMQXAConnectionFactory}
 * and wraps it using the {@code XAConnectionFactoryWrapper} bean that the
 * narayana-spring-boot-starter registers ({@code GenericXAConnectionFactoryWrapper}).
 * The resulting {@link ConnectionFactory} bean enlists every JMS session in
 * the active XA transaction automatically.
 *
 * We therefore only need to configure the {@link JmsTemplate} and listener
 * factory, injecting that already-XA-wrapped {@link ConnectionFactory}.
 */
@Configuration
@EnableJms
public class JmsConfig {

    public static final String ORDER_QUEUE = "order.queue";

    /**
     * JmsTemplate for sending within a JTA transaction.
     * {@code sessionTransacted=true} tells the JMS layer to use a transacted
     * session, which is required for XA enlistment to take effect.
     */
    @Bean
    public JmsTemplate jmsTemplate(ConnectionFactory connectionFactory) {
        JmsTemplate tpl = new JmsTemplate(connectionFactory);
        tpl.setSessionTransacted(true);
        return tpl;
    }

    /**
     * Listener container factory wired to the JTA transaction manager so
     * that message receipt and database writes participate in the same 2PC.
     */
    @Bean
    public DefaultJmsListenerContainerFactory jmsListenerContainerFactory(
            ConnectionFactory connectionFactory,
            PlatformTransactionManager transactionManager) {

        DefaultJmsListenerContainerFactory factory = new DefaultJmsListenerContainerFactory();
        factory.setConnectionFactory(connectionFactory);
        factory.setTransactionManager(transactionManager);
        factory.setSessionTransacted(true);
        factory.setConcurrency("1-3");
        return factory;
    }
}
