package com.raktim.fiverclone.sellerApplication.dto;

import com.raktim.fiverclone.seeds.experienceLevel.ExperienceLevel;
import com.raktim.fiverclone.seeds.skills.Skill;

import java.util.UUID;

public record SellerSkillResponseDto(
        UUID id,
        UUID applicationId,
        UUID skillId,
        Skill skill,
        ExperienceLevel proficiencyLevel,
        Integer yearsOfExperience
) {
}
