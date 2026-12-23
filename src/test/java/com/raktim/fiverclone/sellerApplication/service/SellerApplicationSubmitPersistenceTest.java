package com.raktim.fiverclone.sellerApplication.service;

import com.raktim.fiverclone.common.utils.JWTUtil;
import com.raktim.fiverclone.mocks.UserTestDataFactory;
import com.raktim.fiverclone.sellerApplication.enums.SellerApplicationStatus;
import com.raktim.fiverclone.sellerApplication.model.SellerApplicationEntity;
import com.raktim.fiverclone.sellerApplication.repo.SellerApplicationRepo;
import com.raktim.fiverclone.user.UserRepo;
import com.raktim.fiverclone.user.model.UserEntity;
import com.raktim.fiverclone.user.model.UserPrincipal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Deliberately NOT @Transactional: a transaction opened by the test would be shared with the service
 * and hide a submit that never reaches the database. The data is therefore removed by hand.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class SellerApplicationSubmitPersistenceTest {
    @Autowired private MockMvc mockMvc;
    @Autowired private JWTUtil jwtUtil;
    @Autowired private UserRepo userRepo;
    @Autowired private SellerApplicationRepo applicationRepo;

    private UserEntity user;
    private SellerApplicationEntity application;

    @AfterEach
    void cleanUp() {
        if (application != null) {
            applicationRepo.deleteById(application.getId());
        }
        if (user != null) {
            userRepo.deleteById(user.getId());
        }
    }

    @ParameterizedTest
    @EnumSource(value = SellerApplicationStatus.class, names = {"DRAFT", "CHANGES_REQUIRED"})
    @DisplayName("Given an editable application, When submitted, Then SUBMITTED is saved in the database")
    void submitIsSaved(SellerApplicationStatus startingStatus) throws Exception {
        user = userRepo.save(UserTestDataFactory.validUserEntity()
                .username("submit-test-user")
                .email("submit-test-user@example.com")
                .build());
        application = applicationRepo.save(SellerApplicationEntity.builder()
                .user(user)
                .status(startingStatus)
                .build());
        String token = jwtUtil.generateToken(new UserPrincipal(user));

        mockMvc.perform(patch("/api/seller-application/{id}/submit", application.getId())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        SellerApplicationEntity saved = applicationRepo.findById(application.getId()).orElseThrow();
        assertEquals(SellerApplicationStatus.SUBMITTED, saved.getStatus());
        assertNotNull(saved.getSubmittedAt());
    }
}
