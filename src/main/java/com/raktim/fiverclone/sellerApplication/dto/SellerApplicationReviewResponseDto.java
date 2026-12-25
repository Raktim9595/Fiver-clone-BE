package com.raktim.fiverclone.sellerApplication.dto;

import com.raktim.fiverclone.sellerApplication.enums.SellerApplicationStatus;

import java.time.Instant;
import java.util.UUID;

public record SellerApplicationReviewResponseDto(
        UUID id,
        UUID applicantId,
        SellerApplicationStatus status,
        Instant reviewStartedAt,
        Instant approvedAt,
        Instant rejectedAt,
        String reason
) {
}
