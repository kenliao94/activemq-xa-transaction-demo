package com.example.txdemo.repository;

import com.example.txdemo.model.OrderAudit;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface OrderAuditRepository extends JpaRepository<OrderAudit, Long> {
    List<OrderAudit> findByOrderRef(String orderRef);
}
