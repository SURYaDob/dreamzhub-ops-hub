package com.dreamzhub.ops.dto;

import com.dreamzhub.ops.model.Customer;

import java.time.LocalDateTime;

public record CustomerResponse(
        Long id,
        String name,
        String phone,
        String email,
        String city,
        String address,
        LocalDateTime createdAt) {

    public static CustomerResponse from(Customer customer) {
        return new CustomerResponse(
                customer.getId(),
                customer.getName(),
                customer.getPhone(),
                customer.getEmail(),
                customer.getCity(),
                customer.getAddress(),
                customer.getCreatedAt());
    }
}
