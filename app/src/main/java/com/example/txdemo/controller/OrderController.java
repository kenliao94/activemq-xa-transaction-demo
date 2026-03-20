package com.example.txdemo.controller;

import com.example.txdemo.model.Order;
import com.example.txdemo.model.OrderAudit;
import com.example.txdemo.service.OrderService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * REST API for the XA transaction demo.
 *
 * Endpoints
 * ---------
 * POST  /orders              – place an order (XA: DB + JMS, happy path)
 * POST  /orders?fail=true    – place an order but simulate a mid-TX crash
 *                              to show that both the DB insert AND the JMS
 *                              send are rolled back atomically.
 * GET   /orders              – list all orders persisted in PostgreSQL
 * GET   /orders/audit        – list audit records written by the JMS consumer
 */
@RestController
@RequestMapping("/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping
    public ResponseEntity<?> placeOrder(
            @RequestParam(defaultValue = "Widget") String item,
            @RequestParam(defaultValue = "1")      int    quantity,
            @RequestParam(defaultValue = "false")  boolean fail) {
        try {
            Order created = orderService.placeOrder(item, quantity, fail);
            return ResponseEntity.status(HttpStatus.CREATED).body(created);
        } catch (RuntimeException ex) {
            // Transaction was rolled back – neither DB row nor JMS message persisted
            return ResponseEntity
                    .status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of(
                            "error",   ex.getMessage(),
                            "outcome", "XA transaction rolled back – no DB row, no JMS message"
                    ));
        }
    }

    @GetMapping
    public List<Order> listOrders() {
        return orderService.listOrders();
    }

    @GetMapping("/audit")
    public List<OrderAudit> listAudit() {
        return orderService.listAudit();
    }
}
