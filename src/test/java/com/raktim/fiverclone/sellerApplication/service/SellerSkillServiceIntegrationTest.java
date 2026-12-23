package com.raktim.fiverclone.sellerApplication.service;

import com.raktim.fiverclone.common.IntegrationTestConfig;
import com.raktim.fiverclone.mocks.SellerApplicationTestData;
import com.raktim.fiverclone.seeder.SellerApplicationTestDataSeeder;
import com.raktim.fiverclone.seeder.UserTestDataSeeder;
import com.raktim.fiverclone.seeds.experienceLevel.ExperienceLevel;
import com.raktim.fiverclone.seeds.skills.SkillEntity;
import com.raktim.fiverclone.seeds.skills.SkillsRepo;
import com.raktim.fiverclone.sellerApplication.dto.SellerSkillRequestDto;
import com.raktim.fiverclone.sellerApplication.dto.SellerSkillResponseDto;
import com.raktim.fiverclone.sellerApplication.enums.SellerApplicationStatus;
import com.raktim.fiverclone.sellerApplication.model.SellerApplicationEntity;
import com.raktim.fiverclone.utils.ExceptionTestUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
@Import(IntegrationTestConfig.class)
public class SellerSkillServiceIntegrationTest {
    @Autowired
    private SellerSkillService service;

    @Autowired
    private SellerApplicationTestDataSeeder sellerApplicationTestDataSeeder;

    @Autowired
    private UserTestDataSeeder userTestDataSeeder;

    @Autowired
    private SkillsRepo skillsRepo;

    private SellerApplicationEntity application;
    private SkillEntity newSkill;
    private SellerSkillRequestDto dto;

    @BeforeEach
    public void setup() {
        application = sellerApplicationTestDataSeeder
                .addSellerApplication(userTestDataSeeder.addUser());
        // the seeder already adds the first and the last skill
        newSkill = skillsRepo.findAll().get(1);
        dto = SellerApplicationTestData
                .validSellerSkillRequestDto()
                .skillId(newSkill.getId())
                .build();
    }

    @Test
    @DisplayName("Given a new skill, When create is called, Then it is saved and returned")
    public void shouldAddSkill() {
        SellerSkillResponseDto result = service.create(application.getId(), dto);

        assertThat(result.id()).isNotNull();
        assertThat(result.applicationId()).isEqualTo(application.getId());
        assertThat(result.skillId()).isEqualTo(newSkill.getId());
        assertThat(result.skill()).isEqualTo(newSkill.getSkill());
        assertThat(result.proficiencyLevel()).isEqualTo(ExperienceLevel.INTERMEDIATE);
        assertThat(result.yearsOfExperience()).isEqualTo(2);
    }

    @Test
    @DisplayName("Given a skill already on the application, When create is called, Then 409")
    public void shouldRejectDuplicateSkill() {
        service.create(application.getId(), dto);

        ExceptionTestUtil.assertBusinessException(
                HttpStatus.CONFLICT,
                "SKILL_ALREADY_ADDED",
                "This skill has already been added to the application.",
                () -> service.create(application.getId(), dto)
        );
    }

    @Test
    @DisplayName("Given an unknown skill id, When create is called, Then 404")
    public void shouldRejectUnknownSkill() {
        UUID unknown = UUID.randomUUID();

        ExceptionTestUtil.assertBusinessException(
                HttpStatus.NOT_FOUND,
                "ENTITY_NOT_FOUND",
                "SkillEntity not found with id " + unknown,
                () -> service.create(application.getId(),
                        SellerApplicationTestData.validSellerSkillRequestDto().skillId(unknown).build())
        );
    }

    @Test
    @DisplayName("Given a submitted application, When create is called, Then 403")
    public void shouldRejectWhenNotDraft() {
        application.setStatus(SellerApplicationStatus.SUBMITTED);

        ExceptionTestUtil.assertBusinessException(
                HttpStatus.FORBIDDEN,
                "EDITING_NOT_ALLOWED",
                "This seller application can only be edited while it is in DRAFT or CHANGES_REQUIRED status.",
                () -> service.create(application.getId(), dto)
        );
    }
}
