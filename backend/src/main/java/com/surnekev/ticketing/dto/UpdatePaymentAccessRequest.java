package com.surnekev.ticketing.dto;

public record UpdatePaymentAccessRequest(
        Boolean payoutCardEnabled,
        Boolean tipsLinkEnabled
) {
}
