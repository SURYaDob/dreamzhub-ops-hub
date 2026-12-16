package com.dreamzhub.ops.repository;

import com.dreamzhub.ops.model.Order;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface OrderRepository extends JpaRepository<Order, Long> {
    Optional<Order> findByOrderNumberIgnoreCase(String orderNumber);

    boolean existsByOrderNumberIgnoreCase(String orderNumber);

    List<Order> findAllByOrderByCreatedAtDesc();
}
