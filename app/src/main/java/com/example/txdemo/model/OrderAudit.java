package com.example.txdemo.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "order_audit")
public class OrderAudit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_ref", nullable = false, length = 64)
    private String orderRef;

    @Column(nullable = false)
    private String event;

    @Column(name = "recorded_at", nullable = false)
    private LocalDateTime recordedAt = LocalDateTime.now();

    public OrderAudit() {}

    public OrderAudit(String orderRef, String event) {
        this.orderRef = orderRef;
        this.event    = event;
    }

    public Long          getId()         { return id; }
    public String        getOrderRef()   { return orderRef; }
    public String        getEvent()      { return event; }
    public LocalDateTime getRecordedAt() { return recordedAt; }
}
