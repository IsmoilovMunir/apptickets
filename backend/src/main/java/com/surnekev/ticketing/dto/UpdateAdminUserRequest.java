package com.surnekev.ticketing.dto;

import com.surnekev.ticketing.domain.AdminRole;
import jakarta.validation.constraints.Size;

import java.util.Set;

public record UpdateAdminUserRequest(
        Set<AdminRole> roles,
        Boolean enabled,
        Long organizerId,
        @Size(max = 72) String password
) {
}
