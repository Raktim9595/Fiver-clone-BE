package com.raktim.fiverclone.sellerApplication.dto;

import com.raktim.fiverclone.seeds.experienceLevel.ExperienceLevel;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.Builder;

import java.util.UUID;

@Builder
public record SellerSkillRequestDto(
        @NotNull(message = "skillId is required")
        UUID skillId,

        @NotNull(message = "proficiencyLevel is required")
        ExperienceLevel proficiencyLevel,

        @PositiveOrZero(message = "yearsOfExperience cannot be negative")
        Integer yearsOfExperience
) {
}
