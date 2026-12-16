package com.dreamzhub.ops.repository;

import com.dreamzhub.ops.model.ReturnRequest;
import com.dreamzhub.ops.model.ReturnStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface ReturnRequestRepository extends JpaRepository<ReturnRequest, Long> {
    boolean existsByOrderIdAndStatusIn(Long orderId, Collection<ReturnStatus> statuses);

    List<ReturnRequest> findAllByOrderByCreatedAtDesc();
}
