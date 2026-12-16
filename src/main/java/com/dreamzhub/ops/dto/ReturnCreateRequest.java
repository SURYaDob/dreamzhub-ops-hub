package com.dreamzhub.ops.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ReturnCreateRequest(
        @NotNull Long orderId,
        @NotBlank @Size(max = 500) String reason) {
}
