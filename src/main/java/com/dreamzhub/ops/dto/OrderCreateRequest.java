package com.dreamzhub.ops.dto;

import com.dreamzhub.ops.model.PaymentMethod;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record OrderCreateRequest(
        @NotNull Long customerId,
        @NotNull PaymentMethod paymentMethod,
        @NotEmpty @Valid List<Item> items,
        @Size(max = 500) String notes) {

    public record Item(
            @NotNull Long productId,
            @NotNull @Min(1) Integer quantity) {
    }
}
