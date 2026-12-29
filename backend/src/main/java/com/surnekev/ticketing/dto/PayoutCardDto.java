package com.surnekev.ticketing.dto;

public record PayoutCardDto(
        String holder,
        String bank,
        String number,
        String maskedNumber,
        boolean configured,
        boolean cardEnabled,
        boolean tipsLinkEnabled,
        String tipsLink
) {
}
