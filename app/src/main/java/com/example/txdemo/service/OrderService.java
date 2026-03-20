package com.example.txdemo.service;

import static com.example.txdemo.config.JmsConfig.ORDER_QUEUE;
import com.example.txdemo.config.JmsConfig;
import com.example.txdemo.model.Order;
import com.example.txdemo.model.OrderAudit;
import com.example.txdemo.repository.OrderAuditRepository;
import com.example.txdemo.repository.OrderRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jms.annotation.JmsListener;
import org.springframework.jms.core.JmsTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Core business service demonstrating XA (distributed) transactions.
 *
 * ┌─ placeOrder() ─────────────────────────────────────────────────────────┐
 * │  XA Transaction (2-Phase Commit)                                       │
 * │                                                                         │
 * │  Resource 1: PostgreSQL  → INSERT INTO orders                          │
 * │  Resource 2: ActiveMQ    → send to order.queue                         │
 * │                                                                         │
 * │  Both operations are committed atomically.  If either resource fails   │
 * │  during the prepare phase, both are rolled back.                        │
 * └────────────────────────────────────────────────────────────────────────┘
 *
 * ┌─ processOrderMessage() ─────────────────────────────────────────────────┐
 * │  XA Transaction (2-Phase Commit)                                        │
 * │                                                                          │
 * │  Resource 1: ActiveMQ    → consume from order.queue                    │
 * │  Resource 2: PostgreSQL  → INSERT INTO order_audit                      │
 * │                                                                          │
 * │  If the DB insert fails the JMS message is un-acknowledged and          │
 * │  redelivered (up to the broker's retry limit, then sent to DLQ).        │
 * └─────────────────────────────────────────────────────────────────────────┘
 */
@Service
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);

    private final OrderRepository      orderRepo;
    private final OrderAuditRepository auditRepo;
    private final JmsTemplate          jmsTemplate;

    public OrderService(OrderRepository orderRepo,
                        OrderAuditRepository auditRepo,
                        JmsTemplate jmsTemplate) {
        this.orderRepo   = orderRepo;
        this.auditRepo   = auditRepo;
        this.jmsTemplate = jmsTemplate;
    }

    // ── Place order – XA write (DB + JMS) ────────────────────────────────

    /**
     * Creates an order in PostgreSQL AND publishes a message to ActiveMQ
     * inside a single XA transaction.  Both operations succeed or both
     * are rolled back.
     *
     * @param simulateFailure when {@code true} an exception is thrown after
     *                        the DB insert but before the JMS send, proving
     *                        that the DB insert is rolled back.
     */
    @Transactional
    public Order placeOrder(String item, int quantity, boolean simulateFailure) {
        String ref = UUID.randomUUID().toString().substring(0, 8).toUpperCase();

        log.info("[XA-TX] Inserting order ref={} into PostgreSQL", ref);
        Order order = orderRepo.save(new Order(ref, item, quantity));

        if (simulateFailure) {
            log.warn("[XA-TX] Simulating failure – transaction will be rolled back");
            throw new RuntimeException("Simulated failure: DB insert will be rolled back");
        }

        log.info("[XA-TX] Sending order ref={} to ActiveMQ queue '{}'", ref, JmsConfig.ORDER_QUEUE);
        jmsTemplate.convertAndSend(JmsConfig.ORDER_QUEUE, ref + "|" + item + "|" + quantity);

        log.info("[XA-TX] Committing XA transaction for ref={}", ref);
        return order;
    }

    // ── JMS consumer – XA read (JMS + DB) ────────────────────────────────

    /**
     * Consumes a message from the order queue and writes an audit record to
     * PostgreSQL inside a single XA transaction.  If the DB write fails, the
     * JMS receive is rolled back and the broker redelivers the message.
     */
    @JmsListener(destination = JmsConfig.ORDER_QUEUE,
                 containerFactory = "jmsListenerContainerFactory")
    @Transactional
    public void processOrderMessage(String payload) {
        log.info("[XA-TX] Received from ActiveMQ: {}", payload);
        String[] parts = payload.split("\\|", 3);
        String ref = parts[0];

        log.info("[XA-TX] Writing audit record for ref={} to PostgreSQL", ref);
        auditRepo.save(new OrderAudit(ref, "RECEIVED: " + payload));

        log.info("[XA-TX] Committing XA transaction (JMS ack + DB insert) for ref={}", ref);
    }

    // ── Queries ──────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<Order> listOrders() {
        return orderRepo.findAll();
    }

    @Transactional(readOnly = true)
    public List<OrderAudit> listAudit() {
        return auditRepo.findAll();
    }
}
