package com.surnekev.ticketing.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record VenueRequest(
        @NotBlank(message = "Укажите название площадки")
        @Size(max = 255, message = "Название не длиннее 255 символов")
        String name,

        @Size(max = 255, message = "Город не длиннее 255 символов")
        String city,

        @Size(max = 500, message = "Адрес не длиннее 500 символов")
        String address,

        Double lat,
        Double lon,

        @Size(max = 5000, message = "Описание не длиннее 5000 символов")
        String description
) {
}
