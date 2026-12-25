package com.raktim.fiverclone.sellerApplication.service;

import com.raktim.fiverclone.common.utils.JWTUtil;
import com.raktim.fiverclone.mocks.UserTestDataFactory;
import com.raktim.fiverclone.sellerApplication.enums.SellerApplicationStatus;
import com.raktim.fiverclone.sellerApplication.model.SellerApplicationEntity;
import com.raktim.fiverclone.sellerApplication.model.SellerApplicationStatusHistoryEntity;
import com.raktim.fiverclone.sellerApplication.repo.SellerApplicationRepo;
import com.raktim.fiverclone.sellerApplication.repo.SellerApplicationStatusHistoryRepo;
import com.raktim.fiverclone.sellerApplication.service.sellerApplication.SellerApplicationService;
import com.raktim.fiverclone.user.UserRepo;
import com.raktim.fiverclone.user.model.UserEntity;
import com.raktim.fiverclone.user.model.UserPrincipal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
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
    @Autowired private SellerApplicationService applicationService;
    @MockitoSpyBean private SellerApplicationStatusHistoryRepo historyRepo;

    private UserEntity user;
    private SellerApplicationEntity application;

    @AfterEach
    void cleanUp() {
        if (application != null) {
            historyRepo.deleteAll(historyRepo.findByApplicationId(application.getId()));
            applicationRepo.deleteById(application.getId());
        }
        if (user != null) {
            userRepo.deleteById(user.getId());
        }
    }

    @ParameterizedTest
    @EnumSource(value = SellerApplicationStatus.class, names = {"DRAFT", "CHANGES_REQUIRED"})
    @DisplayName("Given an editable application, When submitted, Then SUBMITTED and its history row are saved")
    void submitIsSaved(SellerApplicationStatus startingStatus) throws Exception {
        createApplication(startingStatus);

        submit().andExpect(status().isOk());

        SellerApplicationEntity saved = applicationRepo.findById(application.getId()).orElseThrow();
        assertEquals(SellerApplicationStatus.SUBMITTED, saved.getStatus());
        assertNotNull(saved.getSubmittedAt());

        List<SellerApplicationStatusHistoryEntity> history =
                historyRepo.findByApplicationId(application.getId());
        assertEquals(1, history.size());
        assertEquals(startingStatus, history.getFirst().getPreviousStatus());
        assertEquals(SellerApplicationStatus.SUBMITTED, history.getFirst().getNewStatus());
        assertEquals(user.getId(), history.getFirst().getChangedBy().getId());
    }

    @Test
    @DisplayName("Given a failure after the history row is written, When submitted, Then nothing is saved")
    void submitIsRolledBackAsAWhole() {
        createApplication(SellerApplicationStatus.DRAFT);
        doAnswer(invocation -> {
            historyRepo.saveAndFlush(invocation.getArgument(0));
            throw new IllegalStateException("failure after the history row");
        }).when(historyRepo).save(any());

        // called without HTTP, whose request-wide session would hide a missing @Transactional
        assertThrows(RuntimeException.class,
                () -> applicationService.completeSellerApplication(application.getId(), user.getId()));

        SellerApplicationEntity saved = applicationRepo.findById(application.getId()).orElseThrow();
        assertEquals(SellerApplicationStatus.DRAFT, saved.getStatus());
        assertNull(saved.getSubmittedAt());
        assertTrue(historyRepo.findByApplicationId(application.getId()).isEmpty());
    }

    @Test
    @DisplayName("Given an application that cannot be submitted, When submitted, Then no history row is written")
    void failedSubmitWritesNoHistory() throws Exception {
        createApplication(SellerApplicationStatus.SUBMITTED);

        submit().andExpect(status().isForbidden());

        assertTrue(historyRepo.findByApplicationId(application.getId()).isEmpty());
    }

    private void createApplication(SellerApplicationStatus startingStatus) {
        user = userRepo.save(UserTestDataFactory.validUserEntity()
                .username("submit-test-user")
                .email("submit-test-user@example.com")
                .build());
        application = applicationRepo.save(SellerApplicationEntity.builder()
                .user(user)
                .status(startingStatus)
                .build());
    }

    private ResultActions submit() throws Exception {
        return mockMvc.perform(patch("/api/seller-application/{id}/submit", application.getId())
                .header("Authorization", "Bearer " + jwtUtil.generateToken(new UserPrincipal(user))));
    }
}
