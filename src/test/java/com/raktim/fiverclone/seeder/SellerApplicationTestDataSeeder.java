package com.raktim.fiverclone.seeder;

import com.raktim.fiverclone.seeds.experienceLevel.ExperienceLevel;
import com.raktim.fiverclone.seeds.skills.SkillEntity;
import com.raktim.fiverclone.seeds.skills.SkillsRepo;
import com.raktim.fiverclone.sellerApplication.enums.SellerApplicationStatus;
import com.raktim.fiverclone.sellerApplication.model.SellerApplicationEntity;
import com.raktim.fiverclone.sellerApplication.model.SellerApplicationSkillEntity;
import com.raktim.fiverclone.sellerApplication.model.SellerApplicationStatusHistoryEntity;
import com.raktim.fiverclone.sellerApplication.model.SellerPersonalProfileEntity;
import com.raktim.fiverclone.sellerApplication.repo.SellerApplicationRepo;
import com.raktim.fiverclone.sellerApplication.repo.SellerApplicationStatusHistoryRepo;
import com.raktim.fiverclone.sellerApplication.repo.SellerPersonalProfileRepo;
import com.raktim.fiverclone.user.model.UserEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.test.context.TestComponent;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@TestComponent
@RequiredArgsConstructor
public class SellerApplicationTestDataSeeder {
    private final SellerApplicationRepo sellerApplicationRepo;
    private final SellerApplicationStatusHistoryRepo sellerApplicationStatusHistoryRepo;
    private final SkillsRepo skillsRepo;
    private final SellerPersonalProfileRepo sellerPersonalProfileRepo;

    public SellerApplicationEntity addSellerApplication(UserEntity user) {
        SellerApplicationEntity entity =
                SellerApplicationEntity
                        .builder()
                        .user(user)
                        .submittedAt(Instant.now())
                        .build();
        addSkills(entity);

        return  sellerApplicationRepo.save(entity);
    }

    public SellerApplicationEntity addSellerApplication(
            UserEntity user,
            SellerApplicationEntity.SellerApplicationEntityBuilder entityBuilder
    ) {
        SellerApplicationEntity entity =
                entityBuilder
                        .user(user)
                        .submittedAt(Instant.now())
                        .build();
        addSkills(entity);

        return  sellerApplicationRepo.save(entity);
    }

    private void addSkills(SellerApplicationEntity application) {
        List<SkillEntity> skills = skillsRepo.findAll();
        for (SkillEntity skill : List.of(skills.getFirst(), skills.getLast())) {
            application.getSkills().add(
                    SellerApplicationSkillEntity.builder()
                            .application(application)
                            .skill(skill)
                            .proficiencyLevel(ExperienceLevel.INTERMEDIATE)
                            .build()
            );
        }
    }

    public SellerApplicationStatusHistoryEntity addSellerApplicationStatusHistory
            (
                    UserEntity user,
                    SellerApplicationEntity application
            ) {
        SellerApplicationStatusHistoryEntity entity =
                SellerApplicationStatusHistoryEntity
                        .builder()
                        .previousStatus(SellerApplicationStatus.DRAFT)
                        .newStatus(SellerApplicationStatus.APPROVED)
                        .changedBy(user)
                        .application(application)
                        .reason("Everything looks fine so approved")
                        .build();

        return sellerApplicationStatusHistoryRepo.save(entity);
    }

    public SellerApplicationEntity getApplication(UUID id) {
        return sellerApplicationRepo.findById(id).orElse(null);
    }
    public SellerPersonalProfileEntity getPersonalProfile(UUID id) {
        return sellerPersonalProfileRepo.findById(id).orElse(null);
    }
}

