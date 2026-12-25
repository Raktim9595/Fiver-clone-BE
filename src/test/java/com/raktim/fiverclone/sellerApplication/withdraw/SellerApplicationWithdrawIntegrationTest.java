package com.raktim.fiverclone.sellerApplication.withdraw;

import com.raktim.fiverclone.common.utils.JWTUtil;
import com.raktim.fiverclone.mocks.SellerApplicationTestData;
import com.raktim.fiverclone.mocks.UserTestDataFactory;
import com.raktim.fiverclone.role.repo.RoleRepo;
import com.raktim.fiverclone.sellerApplication.enums.SellerApplicationStatus;
import com.raktim.fiverclone.sellerApplication.enums.SellerOnboardingSteps;
import com.raktim.fiverclone.sellerApplication.model.SellerApplicationEntity;
import com.raktim.fiverclone.sellerApplication.model.SellerApplicationStatusHistoryEntity;
import com.raktim.fiverclone.sellerApplication.repo.SellerApplicationRepo;
import com.raktim.fiverclone.sellerApplication.repo.SellerApplicationStatusHistoryRepo;
import com.raktim.fiverclone.sellerApplication.service.sellerApplication.SellerApplicationService;
import com.raktim.fiverclone.user.UserRepo;
import com.raktim.fiverclone.user.model.UserEntity;
import com.raktim.fiverclone.user.model.UserPrincipal;
import com.raktim.fiverclone.user.model.UserRole;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Real requests through security, service and database. Deliberately NOT @Transactional, so that
 * what is asserted is what was really committed or rolled back. Data is removed by hand.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class SellerApplicationWithdrawIntegrationTest {
    private static final String REASON_JSON = "{\"reason\": \"I changed my mind\"}";

    @Autowired private MockMvc mockMvc;
    @Autowired private JWTUtil jwtUtil;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepo userRepo;
    @Autowired private RoleRepo roleRepo;
    @Autowired private SellerApplicationRepo applicationRepo;
    @Autowired private SellerApplicationService applicationService;
    @MockitoSpyBean private SellerApplicationStatusHistoryRepo historyRepo;

    private final List<UserEntity> users = new ArrayList<>();
    private final List<UUID> applicationIds = new ArrayList<>();

    private UserEntity applicant;
    private UserEntity admin;

    @BeforeEach
    void setup() {
        applicant = addUser("withdraw-applicant", UserRole.BUYER);
        admin = addUser("withdraw-admin", UserRole.ADMIN);
    }

    @AfterEach
    void cleanUp() {
        applicationIds.forEach(id -> {
            historyRepo.deleteAll(historyRepo.findByApplicationId(id));
            applicationRepo.deleteById(id);
        });
        users.forEach(user -> userRepo.deleteById(user.getId()));
    }

    @ParameterizedTest
    @EnumSource(value = SellerApplicationStatus.class,
            names = {"DRAFT", "SUBMITTED", "UNDER_REVIEW", "CHANGES_REQUIRED"})
    @DisplayName("The owner can withdraw an open application, and the history records who and why")
    void withdraw(SellerApplicationStatus from) throws Exception {
        UUID id = addApplication(from);

        withdraw(applicant, id, REASON_JSON)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(id.toString()))
                .andExpect(jsonPath("$.data.applicantId").value(applicant.getId().toString()))
                .andExpect(jsonPath("$.data.status").value("WITHDRAWN"))
                .andExpect(jsonPath("$.data.reason").value("I changed my mind"))
                .andExpect(jsonPath("$.data.user").doesNotExist())
                .andExpect(jsonPath("$..password").doesNotExist());

        assertEquals(SellerApplicationStatus.WITHDRAWN, statusOf(id));
        SellerApplicationEntity withdrawn = applicationRepo.findById(id).orElseThrow();
        assertEquals(SellerOnboardingSteps.ONBOARDING_COMPLETE, withdrawn.getCurrentStep());
        assertEquals(SellerOnboardingSteps.PERSONAL_PROFILE, withdrawn.getStepBeforeClose());
        SellerApplicationStatusHistoryEntity row = onlyHistoryRow(id);
        assertEquals(from, row.getPreviousStatus());
        assertEquals(SellerApplicationStatus.WITHDRAWN, row.getNewStatus());
        assertEquals(applicant.getId(), row.getChangedBy().getId());
        assertEquals("I changed my mind", row.getReason());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "{}"})
    @DisplayName("The reason is optional")
    void withdrawWithoutReason(String body) throws Exception {
        UUID id = addApplication(SellerApplicationStatus.DRAFT);

        withdraw(applicant, id, body.isEmpty() ? null : body).andExpect(status().isOk());

        assertNull(onlyHistoryRow(id).getReason());
    }

    @Test
    @DisplayName("A reason longer than 2000 characters returns 400")
    void reasonTooLong() throws Exception {
        UUID id = addApplication(SellerApplicationStatus.DRAFT);

        withdraw(applicant, id, "{\"reason\": \"" + "a".repeat(2001) + "\"}")
                .andExpect(status().isBadRequest());

        assertUntouched(id, SellerApplicationStatus.DRAFT);
    }

    @ParameterizedTest
    @EnumSource(value = SellerApplicationStatus.class, names = {"APPROVED", "REJECTED", "WITHDRAWN"})
    @DisplayName("A closed application cannot be withdrawn")
    void closedApplication(SellerApplicationStatus from) throws Exception {
        UUID id = addApplication(from);

        withdraw(applicant, id, null).andExpect(status().isConflict());

        assertUntouched(id, from);
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"BUYER", "ADMIN"})
    @DisplayName("Other users and admins get 403")
    void notTheOwner(UserRole role) throws Exception {
        UUID id = addApplication(SellerApplicationStatus.DRAFT);

        withdraw(addUser("withdraw-other", role), id, null).andExpect(status().isForbidden());

        assertUntouched(id, SellerApplicationStatus.DRAFT);
    }

    @Test
    @DisplayName("A request without a token gets 401")
    void noToken() throws Exception {
        UUID id = addApplication(SellerApplicationStatus.DRAFT);

        mockMvc.perform(patch("/api/seller-application/{id}/withdraw", id))
                .andExpect(status().isUnauthorized());

        assertUntouched(id, SellerApplicationStatus.DRAFT);
    }

    @Test
    @DisplayName("An unknown application returns 404")
    void unknownApplication() throws Exception {
        withdraw(applicant, UUID.randomUUID(), null).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("A withdrawn application cannot be edited or submitted")
    void withdrawnIsReadOnly() throws Exception {
        UUID id = addApplication(SellerApplicationStatus.DRAFT);
        withdraw(applicant, id, null).andExpect(status().isOk());

        perform(applicant, patch("/api/seller-application/{id}/submit", id))
                .andExpect(status().isForbidden());
        addTo(id, "seller-education", SellerApplicationTestData.validSellerEducationRequestDto().build());
        addTo(id, "seller-portfolio", SellerApplicationTestData.validSellerPortfolioRequestDto().build());
        addTo(id, "seller-certification",
                SellerApplicationTestData.validSellerCertificationRequestDto().build());

        assertEquals(SellerApplicationStatus.WITHDRAWN, statusOf(id));
    }

    @Test
    @DisplayName("After withdrawing, a new application can be started")
    void startAgain() throws Exception {
        UUID id = addApplication(SellerApplicationStatus.SUBMITTED);
        withdraw(applicant, id, null).andExpect(status().isOk());

        String body = perform(applicant, post("/api/seller-application"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        applicationIds.add(UUID.fromString(objectMapper.readTree(body).at("/data/id").asString()));
    }

    @Test
    @DisplayName("An earlier rejected application still blocks a new one")
    void rejectedStillBlocks() throws Exception {
        addApplication(SellerApplicationStatus.REJECTED);
        UUID id = addApplication(SellerApplicationStatus.DRAFT);
        withdraw(applicant, id, null).andExpect(status().isOk());

        perform(applicant, post("/api/seller-application")).andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("An admin action that overtakes a withdrawal wins, the withdrawal gets 409")
    void adminActionWins() throws Exception {
        UUID id = addApplication(SellerApplicationStatus.SUBMITTED);
        AtomicInteger adminStatus = overlapWith(() -> startReview(id));

        withdraw(applicant, id, null).andExpect(status().isConflict());

        assertEquals(200, adminStatus.get());
        assertEquals(SellerApplicationStatus.UNDER_REVIEW, statusOf(id));
        assertEquals(SellerApplicationStatus.UNDER_REVIEW, onlyHistoryRow(id).getNewStatus());
    }

    @Test
    @DisplayName("A withdrawal that overtakes an admin action wins, the admin gets 409")
    void withdrawalWins() throws Exception {
        UUID id = addApplication(SellerApplicationStatus.SUBMITTED);
        AtomicInteger withdrawStatus = overlapWith(() -> withdraw(applicant, id, null));

        startReview(id).andExpect(status().isConflict());

        assertEquals(200, withdrawStatus.get());
        assertEquals(SellerApplicationStatus.WITHDRAWN, statusOf(id));
        assertEquals(SellerApplicationStatus.WITHDRAWN, onlyHistoryRow(id).getNewStatus());
    }

    @Test
    @DisplayName("Given a failure after the history row is written, When withdrawn, Then nothing is saved")
    void withdrawalIsRolledBackAsAWhole() {
        UUID id = addApplication(SellerApplicationStatus.DRAFT);
        doAnswer(invocation -> {
            historyRepo.saveAndFlush(invocation.getArgument(0));
            throw new IllegalStateException("failure after the history row");
        }).when(historyRepo).save(any());

        // called without HTTP, whose request-wide session would hide a missing @Transactional
        assertThrows(RuntimeException.class,
                () -> applicationService.withdrawSellerApplication(id, applicant.getId(), null));

        assertUntouched(id, SellerApplicationStatus.DRAFT);
    }

    private interface Request {
        ResultActions send() throws Exception;
    }

    /**
     * Sends the other request, and lets it commit, while the next one is in the middle of its
     * transaction: after it has read the application and before it saves.
     */
    private AtomicInteger overlapWith(Request other) {
        AtomicBoolean first = new AtomicBoolean(true);
        AtomicInteger otherStatus = new AtomicInteger();
        doAnswer(invocation -> {
            if (first.getAndSet(false)) {
                CompletableFuture.runAsync(() -> {
                    try {
                        otherStatus.set(other.send().andReturn().getResponse().getStatus());
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                }).get(20, TimeUnit.SECONDS);
            }
            return historyRepo.saveAndFlush(invocation.getArgument(0));
        }).when(historyRepo).save(any());
        return otherStatus;
    }

    private ResultActions withdraw(UserEntity caller, UUID id, String body) throws Exception {
        MockHttpServletRequestBuilder request = patch("/api/seller-application/{id}/withdraw", id);
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return perform(caller, request);
    }

    private ResultActions startReview(UUID id) throws Exception {
        return perform(admin, patch("/api/admin/seller-applications/{id}/start-review", id));
    }

    private void addTo(UUID id, String path, Object dto) throws Exception {
        perform(applicant, post("/api/seller-application/{id}/" + path, id)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isForbidden());
    }

    private ResultActions perform(UserEntity caller, MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.header(
                "Authorization", "Bearer " + jwtUtil.generateToken(new UserPrincipal(caller))));
    }

    private UserEntity addUser(String name, UserRole role) {
        UserEntity user = userRepo.save(UserTestDataFactory.validUserEntity()
                .username(name)
                .email(name + "@example.com")
                .role(roleRepo.findByName(role).orElseThrow())
                .build());
        users.add(user);
        return user;
    }

    private UUID addApplication(SellerApplicationStatus status) {
        UUID id = applicationRepo.save(SellerApplicationEntity.builder()
                .user(applicant)
                .status(status)
                .build()).getId();
        applicationIds.add(id);
        return id;
    }

    private SellerApplicationStatus statusOf(UUID id) {
        return applicationRepo.findById(id).orElseThrow().getStatus();
    }

    private SellerApplicationStatusHistoryEntity onlyHistoryRow(UUID id) {
        List<SellerApplicationStatusHistoryEntity> history = historyRepo.findByApplicationId(id);
        assertEquals(1, history.size());
        return history.getFirst();
    }

    private void assertUntouched(UUID id, SellerApplicationStatus expected) {
        assertEquals(expected, statusOf(id));
        assertTrue(historyRepo.findByApplicationId(id).isEmpty());
    }
}
