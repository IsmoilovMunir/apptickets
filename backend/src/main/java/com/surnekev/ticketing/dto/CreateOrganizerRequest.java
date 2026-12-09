package com.surnekev.ticketing.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateOrganizerRequest(
        @NotBlank @Size(max = 255) String name,
        @NotBlank
        @Size(min = 3, max = 64)
        @Pattern(regexp = "^[a-zA-Z0-9._-]+$", message = "логин: латиница, цифры, точка, _ или -")
        String username,
        @NotBlank @Size(min = 8, max = 72) String password,
        @Size(max = 255) String contactName,
        @Size(max = 64) String phone,
        @Size(max = 255) String email
) {
}
