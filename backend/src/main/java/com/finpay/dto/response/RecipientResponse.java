package com.finpay.dto.response;

/** What a sender may learn about a wallet before transferring to it: nothing more than this. */
public record RecipientResponse(String walletNumber, String ownerName) {
}
