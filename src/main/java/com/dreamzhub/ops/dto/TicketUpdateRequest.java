package com.dreamzhub.ops.dto;

import com.dreamzhub.ops.model.TicketPriority;
import com.dreamzhub.ops.model.TicketStatus;

public record TicketUpdateRequest(
        TicketStatus status,
        TicketPriority priority,
        Long assignedToId) {
}
