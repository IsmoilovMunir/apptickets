package com.surnekev.ticketing.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record HallSchemeRequest(
        @NotBlank(message = "Укажите название схемы")
        @Size(max = 255, message = "Название не длиннее 255 символов")
        String name,

        @Size(max = 255, message = "Название площадки не длиннее 255 символов")
        String venue,

        @Size(max = 255, message = "Название города не длиннее 255 символов")
        String city,

        @Size(max = 5000, message = "Описание не длиннее 5000 символов")
        String description,

        Long venueId
) {
}
