package com.raktim.fiverclone.sellerApplication.dto;

import com.raktim.fiverclone.sellerApplication.enums.SellerApplicationStatus;

import java.util.UUID;

public record SellerApplicationWithdrawResponseDto(
        UUID id,
        UUID applicantId,
        SellerApplicationStatus status,
        String reason
) {
}
