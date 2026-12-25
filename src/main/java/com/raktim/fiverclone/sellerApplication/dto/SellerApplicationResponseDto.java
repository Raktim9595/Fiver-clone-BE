package com.raktim.fiverclone.sellerApplication.dto;

import com.raktim.fiverclone.sellerApplication.enums.SellerApplicationStatus;
import com.raktim.fiverclone.sellerApplication.enums.SellerOnboardingSteps;

import java.time.Instant;
import java.util.UUID;

public record SellerApplicationResponseDto(
        UUID id,
        SellerApplicationStatus status,
        SellerOnboardingSteps currentStep,
        Integer completionPercentage,
        Instant submittedAt,
        Instant reviewStartedAt,
        Instant createdAt
) {
}
