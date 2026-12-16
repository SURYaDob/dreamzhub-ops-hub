package com.dreamzhub.ops.dto;

import com.dreamzhub.ops.model.TicketPriority;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record TicketCreateRequest(
        @NotNull Long customerId,
        Long orderId,
        @NotBlank @Size(max = 200) String subject,
        @NotBlank @Size(max = 2000) String description,
        TicketPriority priority) {
}
