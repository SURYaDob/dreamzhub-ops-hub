package com.dreamzhub.ops.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CustomerRequest(
        @NotBlank @Size(max = 120) String name,
        @NotBlank @Size(max = 20) String phone,
        @NotBlank @Email @Size(max = 180) String email,
        @NotBlank @Size(max = 100) String city,
        @Size(max = 500) String address) {
}
