package com.example.txdemo.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "orders")
public class Order {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 64)
    private String reference;

    @Column(nullable = false)
    private String item;

    @Column(nullable = false)
    private int quantity;

    @Column(nullable = false, length = 32)
    private String status = "PENDING";

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    public Order() {}

    public Order(String reference, String item, int quantity) {
        this.reference = reference;
        this.item      = item;
        this.quantity  = quantity;
    }

    // ── Getters ────────────────────────────────────────────────────────────

    public Long          getId()        { return id; }
    public String        getReference() { return reference; }
    public String        getItem()      { return item; }
    public int           getQuantity()  { return quantity; }
    public String        getStatus()    { return status; }
    public LocalDateTime getCreatedAt() { return createdAt; }

    // ── Setters ────────────────────────────────────────────────────────────

    public void setStatus(String status) { this.status = status; }
}
