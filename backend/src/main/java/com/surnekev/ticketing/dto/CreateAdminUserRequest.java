package com.surnekev.ticketing.dto;

import com.surnekev.ticketing.domain.AdminRole;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.Set;

public record CreateAdminUserRequest(
        @NotBlank
        @Size(min = 3, max = 64)
        @Pattern(regexp = "^[a-zA-Z0-9._-]+$", message = "логин: латиница, цифры, точка, _ или -")
        String username,
        @NotBlank @Size(min = 8, max = 72) String password,
        @NotEmpty Set<AdminRole> roles,
        Long organizerId
) {
}
