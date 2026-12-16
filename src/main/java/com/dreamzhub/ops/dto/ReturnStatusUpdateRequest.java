package com.dreamzhub.ops.dto;

import com.dreamzhub.ops.model.ReturnStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ReturnStatusUpdateRequest(
        @NotNull ReturnStatus status,
        @Size(max = 500) String note) {
}
