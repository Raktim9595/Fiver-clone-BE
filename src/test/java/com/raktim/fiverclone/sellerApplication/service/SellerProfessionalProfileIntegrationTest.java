package com.raktim.fiverclone.sellerApplication.service;

import com.raktim.fiverclone.common.IntegrationTestConfig;
import com.raktim.fiverclone.mocks.SellerApplicationTestData;
import com.raktim.fiverclone.seeder.SellerApplicationTestDataSeeder;
import com.raktim.fiverclone.seeder.UserTestDataSeeder;
import com.raktim.fiverclone.sellerApplication.dto.SellerProfessionalProfileRequestDto;
import com.raktim.fiverclone.sellerApplication.dto.SellerProfessionalProfileResponseDto;
import com.raktim.fiverclone.language.model.LanguageEntity;
import com.raktim.fiverclone.sellerApplication.enums.SellerOnboardingSteps;
import com.raktim.fiverclone.sellerApplication.service.sellerPersonalProfile.SellerPersonalProfileService;
import java.util.List;
import java.util.Set;
import com.raktim.fiverclone.sellerApplication.model.SellerApplicationEntity;
import com.raktim.fiverclone.user.model.UserEntity;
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
import static org.junit.jupiter.api.Assertions.assertSame;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
@Import(IntegrationTestConfig.class)
public class SellerProfessionalProfileIntegrationTest {
    @Autowired
    private SellerApplicationTestDataSeeder sellerApplicationTestDataSeeder;

    @Autowired
    private UserTestDataSeeder userTestDataSeeder;

    @Autowired
    private SellerProfessionalProfileService service;

    @Autowired
    private SellerPersonalProfileService personalProfileService;

    private UserEntity user;
    private SellerProfessionalProfileRequestDto dto;
    private SellerApplicationEntity application;

    @BeforeEach
    public void setUp() {
        user = userTestDataSeeder.addUser();
        application = sellerApplicationTestDataSeeder.addSellerApplication(
                user,
                SellerApplicationEntity.builder()
                        .currentStep(SellerOnboardingSteps.PROFESSIONAL_PROFILE)
        );
        dto = SellerApplicationTestData.validSellerProfessionalProfileRequestDto().build();
    }

    @Test
    @DisplayName("""
            Given method createProfessionalProfile, When called,
            And there is no error,
            Then it should successfully create the professional profile of seller and update the application state
            """)
    public void shouldCreateSellerProfessionalProfile() {
        createPersonalProfile();

        SellerProfessionalProfileResponseDto result = service.createProfessionalProfile(
                application.getId(),
                dto
        );

        SellerApplicationEntity updatedApplication = sellerApplicationTestDataSeeder
                .getApplication(application.getId());

        assertThat(result).isNotNull();
        assertThat(result).isInstanceOf(SellerProfessionalProfileResponseDto.class);
        assertSame(result.professionalLevel(), dto.professionalLevel());
        assertSame(100, updatedApplication.getCompletionPercentage());
        assertSame(SellerOnboardingSteps.REVIEW, updatedApplication.getCurrentStep());
        assertSame(result.applicationId(), updatedApplication.getId());
    }

    @Test
    @DisplayName("The step and percentage follow which profiles exist, in whichever order they are created")
    public void progressFollowsTheProfilesThatExist() {
        service.createProfessionalProfile(application.getId(), dto);

        // the personal profile is still missing
        assertSame(SellerOnboardingSteps.PERSONAL_PROFILE, application.getCurrentStep());
        assertSame(50, application.getCompletionPercentage());

        createPersonalProfile();

        assertSame(SellerOnboardingSteps.REVIEW, application.getCurrentStep());
        assertSame(100, application.getCompletionPercentage());
    }

    private void createPersonalProfile() {
        List<LanguageEntity> languages = userTestDataSeeder.findAllLanguages();
        personalProfileService.create(
                application.getId(),
                SellerApplicationTestData.validSellerPersonalProfileRequestDto()
                        .languages(Set.of(languages.getFirst().getId()))
                        .build()
        );
    }

    @Test
    @DisplayName("The onboarding step does not stop the professional profile from being created")
    public void shouldCreateProfessionalProfileAtAnyStep() {
        SellerApplicationEntity newApplication = sellerApplicationTestDataSeeder.addSellerApplication(user);

        SellerProfessionalProfileResponseDto result =
                service.createProfessionalProfile(newApplication.getId(), dto);

        assertThat(result.applicationId()).isEqualTo(newApplication.getId());
    }

    @Test
    @DisplayName("""
            Given update method, When called,
            And there is no error,
            Then it successfully update the professional profile
            """)
    public void shouldUpdateSellerProfessionalProfile() {
        SellerProfessionalProfileResponseDto createResult =
                service.createProfessionalProfile(application.getId(), dto);


        SellerProfessionalProfileRequestDto updatedDto = SellerApplicationTestData
                .validSellerProfessionalProfileRequestDto()
                .yearsOfExperience(10)
                .occupationId(UUID.fromString("f42b5925-404f-4156-84ef-e45b7d528f40"))
                .build();

        SellerProfessionalProfileResponseDto updateResult = service.update(
                createResult.id(), application.getId(), updatedDto
        );

        assertThat(updateResult).isNotNull();
        assertThat(updateResult).isInstanceOf(SellerProfessionalProfileResponseDto.class);
        assertThat(updateResult.yearsOfExperience()).isEqualTo(10);
        assertThat(updateResult.occupation()).isEqualTo("Event Planner");
    }

    @Test
    @DisplayName("""
            Given update method, When called,
            And there is an error since the profile belongs to different application,
            Then it should throw proper error message with error code
            """)
    public void shouldThrowForbiddenExceptionWhenUpdateProfessionalProfile() {
        SellerApplicationEntity newApplication = sellerApplicationTestDataSeeder.addSellerApplication(user);
        SellerProfessionalProfileResponseDto createResult = service
                .createProfessionalProfile(application.getId(), dto);

        SellerProfessionalProfileRequestDto updatedDto = SellerApplicationTestData
                .validSellerProfessionalProfileRequestDto()
                .yearsOfExperience(10)
                .occupationId(UUID.fromString("f42b5925-404f-4156-84ef-e45b7d528f40"))
                .build();

        ExceptionTestUtil.assertBusinessException(
                HttpStatus.FORBIDDEN,
                "SELLER_PROFESSIONAL_PROFILE_NOT_FOUND",
                "Seller professional profile mismatched found for this application.",
                () -> service.update(createResult.id(), newApplication.getId() , updatedDto)
        );
    }
}
