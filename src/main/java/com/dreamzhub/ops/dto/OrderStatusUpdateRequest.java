package com.dreamzhub.ops.dto;

import com.dreamzhub.ops.model.OrderStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record OrderStatusUpdateRequest(
        @NotNull OrderStatus status,
        @Size(max = 80) String courier,
        @Size(max = 80) String trackingNumber) {
}
