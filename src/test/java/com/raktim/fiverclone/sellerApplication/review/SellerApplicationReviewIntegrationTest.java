package com.raktim.fiverclone.sellerApplication.review;

import com.raktim.fiverclone.common.utils.JWTUtil;
import com.raktim.fiverclone.mocks.UserTestDataFactory;
import com.raktim.fiverclone.role.model.RoleEntity;
import com.raktim.fiverclone.role.repo.RoleRepo;
import com.raktim.fiverclone.sellerApplication.enums.SellerAccountStatus;
import com.raktim.fiverclone.sellerApplication.enums.SellerApplicationStatus;
import com.raktim.fiverclone.sellerApplication.model.*;
import com.raktim.fiverclone.sellerApplication.repo.*;
import com.raktim.fiverclone.seeds.experienceLevel.ExperienceLevel;
import com.raktim.fiverclone.user.UserRepo;
import com.raktim.fiverclone.user.model.UserEntity;
import com.raktim.fiverclone.user.model.UserPrincipal;
import com.raktim.fiverclone.user.model.UserRole;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Real requests through security, service and database. Deliberately NOT @Transactional, so that
 * what is asserted is what was really committed or rolled back. Data is removed by hand.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class SellerApplicationReviewIntegrationTest {
    private static final String BASE = "/api/admin/seller-applications/";
    private static final String REASON_JSON = "{\"reason\": \"Please add a portfolio\"}";

    @Autowired private MockMvc mockMvc;
    @Autowired private JWTUtil jwtUtil;
    @Autowired private UserRepo userRepo;
    @Autowired private RoleRepo roleRepo;
    @Autowired private OccupationRepo occupationRepo;
    @Autowired private SellerApplicationRepo applicationRepo;
    @Autowired private SellerPersonalProfileRepo personalProfileRepo;
    @Autowired private SellerProfessionalProfileRepo professionalProfileRepo;
    @Autowired private SellerProfileRepo sellerProfileRepo;
    @MockitoSpyBean private SellerApplicationStatusHistoryRepo historyRepo;

    private final List<UserEntity> users = new ArrayList<>();
    private final List<SellerApplicationEntity> applications = new ArrayList<>();

    private UserEntity admin;
    private UserEntity applicant;

    @BeforeEach
    void setup() {
        admin = addUser("review-admin", UserRole.ADMIN);
        applicant = addUser("review-applicant", UserRole.BUYER);
    }

    @AfterEach
    void cleanUp() {
        for (SellerApplicationEntity application : applications) {
            historyRepo.deleteAll(historyRepo.findByApplicationId(application.getId()));
        }
        users.forEach(user -> sellerProfileRepo.findByUserId(user.getId())
                .ifPresent(sellerProfileRepo::delete));
        applications.forEach(application -> applicationRepo.deleteById(application.getId()));
        users.forEach(user -> userRepo.deleteById(user.getId()));
    }

    // ---------- the four moves ----------

    @Test
    @DisplayName("start-review moves SUBMITTED to UNDER_REVIEW and records the admin")
    void startReview() throws Exception {
        SellerApplicationEntity application = addApplication(applicant, SellerApplicationStatus.SUBMITTED);

        perform(admin, application, "start-review", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("UNDER_REVIEW"))
                .andExpect(jsonPath("$.data.applicantId").value(applicant.getId().toString()))
                .andExpect(jsonPath("$.data.reviewStartedAt").isNotEmpty())
                .andExpect(jsonPath("$.data.password").doesNotExist())
                .andExpect(jsonPath("$.data.user").doesNotExist());

        assertNotNull(reload(application).getReviewStartedAt());
        assertHistory(application, SellerApplicationStatus.SUBMITTED, SellerApplicationStatus.UNDER_REVIEW, null);
    }

    @Test
    @DisplayName("approve creates an ACTIVE seller profile and makes the applicant a SELLER")
    void approve() throws Exception {
        SellerApplicationEntity application = addApplication(applicant, SellerApplicationStatus.UNDER_REVIEW);

        perform(admin, application, "approve", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"))
                .andExpect(jsonPath("$.data.approvedAt").isNotEmpty());

        assertEquals(SellerApplicationStatus.APPROVED, reload(application).getStatus());
        SellerProfileEntity profile = sellerProfileRepo.findByUserId(applicant.getId()).orElseThrow();
        assertEquals(SellerAccountStatus.ACTIVE, profile.getAccountStatus());
        assertEquals("Review Seller", profile.getDisplayName());
        assertEquals("Java developer", profile.getProfessionalHeadline());
        assertEquals(ExperienceLevel.PRO, profile.getProfessionalLevel());
        assertEquals(role(UserRole.SELLER).getId(), roleIdOf(applicant));
        assertHistory(application, SellerApplicationStatus.UNDER_REVIEW, SellerApplicationStatus.APPROVED, null);
    }

    @Test
    @DisplayName("request-changes moves to CHANGES_REQUIRED and keeps the reason")
    void requestChanges() throws Exception {
        SellerApplicationEntity application = addApplication(applicant, SellerApplicationStatus.UNDER_REVIEW);

        perform(admin, application, "request-changes", REASON_JSON)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CHANGES_REQUIRED"))
                .andExpect(jsonPath("$.data.reason").value("Please add a portfolio"));

        assertHistory(application, SellerApplicationStatus.UNDER_REVIEW,
                SellerApplicationStatus.CHANGES_REQUIRED, "Please add a portfolio");
    }

    @Test
    @DisplayName("reject moves to REJECTED and sets rejectedAt")
    void reject() throws Exception {
        SellerApplicationEntity application = addApplication(applicant, SellerApplicationStatus.UNDER_REVIEW);

        perform(admin, application, "reject", REASON_JSON)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REJECTED"));

        assertNotNull(reload(application).getRejectedAt());
        assertHistory(application, SellerApplicationStatus.UNDER_REVIEW,
                SellerApplicationStatus.REJECTED, "Please add a portfolio");
    }

    // ---------- guards ----------

    @ParameterizedTest
    @ValueSource(strings = {"start-review", "approve", "request-changes", "reject"})
    @DisplayName("No token gets 401, a non-admin gets 403")
    void onlyAdmins(String action) throws Exception {
        SellerApplicationEntity application = addApplication(applicant, SellerApplicationStatus.UNDER_REVIEW);

        mockMvc.perform(patch(BASE + application.getId() + "/" + action)
                        .contentType(MediaType.APPLICATION_JSON).content(REASON_JSON))
                .andExpect(status().isUnauthorized());
        perform(applicant, application, action, REASON_JSON).andExpect(status().isForbidden());

        assertEquals(SellerApplicationStatus.UNDER_REVIEW, reload(application).getStatus());
    }

    @ParameterizedTest
    @ValueSource(strings = {"start-review", "approve", "request-changes", "reject"})
    @DisplayName("An unknown application gets 404")
    void unknownApplication(String action) throws Exception {
        mockMvc.perform(as(admin, patch(BASE + UUID.randomUUID() + "/" + action))
                        .contentType(MediaType.APPLICATION_JSON).content(REASON_JSON))
                .andExpect(status().isNotFound());
    }

    @ParameterizedTest
    @ValueSource(strings = {"request-changes", "reject"})
    @DisplayName("A missing or blank reason gets 400")
    void reasonRequired(String action) throws Exception {
        SellerApplicationEntity application = addApplication(applicant, SellerApplicationStatus.UNDER_REVIEW);

        for (String body : new String[]{null, "{}", "{\"reason\": \"  \"}"}) {
            perform(admin, application, action, body).andExpect(status().isBadRequest());
        }

        assertEquals(SellerApplicationStatus.UNDER_REVIEW, reload(application).getStatus());
        assertTrue(historyRepo.findByApplicationId(application.getId()).isEmpty());
    }

    @Test
    @DisplayName("An admin cannot review their own application")
    void ownApplication() throws Exception {
        SellerApplicationEntity application = addApplication(admin, SellerApplicationStatus.SUBMITTED);

        perform(admin, application, "start-review", null)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("SELF_REVIEW_NOT_ALLOWED"));

        assertEquals(SellerApplicationStatus.SUBMITTED, reload(application).getStatus());
    }

    // ---------- approval is all or nothing ----------

    @Test
    @DisplayName("If the history row cannot be written, nothing of the approval is kept")
    void approvalRollsBack() throws Exception {
        SellerApplicationEntity application = addApplication(applicant, SellerApplicationStatus.UNDER_REVIEW);
        doThrow(new DataIntegrityViolationException("boom")).when(historyRepo).save(any());

        perform(admin, application, "approve", null).andExpect(status().isConflict());

        assertEquals(SellerApplicationStatus.UNDER_REVIEW, reload(application).getStatus());
        assertTrue(sellerProfileRepo.findByUserId(applicant.getId()).isEmpty());
        assertEquals(role(UserRole.BUYER).getId(), roleIdOf(applicant));
    }

    @Test
    @DisplayName("An application without both profiles cannot be approved")
    void incompleteApplication() throws Exception {
        SellerApplicationEntity application = save(applicant, SellerApplicationStatus.UNDER_REVIEW);

        perform(admin, application, "approve", null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("APPLICATION_INCOMPLETE"));

        assertEquals(SellerApplicationStatus.UNDER_REVIEW, reload(application).getStatus());
    }

    @Test
    @DisplayName("Approving an admin's application keeps them an ADMIN")
    void approvedAdminStaysAdmin() throws Exception {
        UserEntity otherAdmin = addUser("review-admin-two", UserRole.ADMIN);
        SellerApplicationEntity application = addApplication(otherAdmin, SellerApplicationStatus.UNDER_REVIEW);

        perform(admin, application, "approve", null).andExpect(status().isOk());

        assertEquals(role(UserRole.ADMIN).getId(), roleIdOf(otherAdmin));
    }

    // ---------- helpers ----------

    private RoleEntity role(UserRole name) {
        return roleRepo.findByName(name).orElseThrow();
    }

    private UserEntity addUser(String username, UserRole role) {
        UserEntity user = userRepo.save(UserTestDataFactory.validUserEntity()
                .username(username)
                .email(username + "@example.com")
                .role(role(role))
                .build());
        users.add(user);
        return user;
    }

    private SellerApplicationEntity save(UserEntity owner, SellerApplicationStatus status) {
        SellerApplicationEntity application = applicationRepo.save(
                SellerApplicationEntity.builder().user(owner).status(status).build());
        applications.add(application);
        return application;
    }

    private SellerApplicationEntity addApplication(UserEntity owner, SellerApplicationStatus status) {
        SellerApplicationEntity application = save(owner, status);
        personalProfileRepo.save(SellerPersonalProfileEntity.builder()
                .application(application)
                .displayName("Review Seller")
                .professionalHeadline("Java developer")
                .description("I build APIs")
                .country("Nepal")
                .phoneNumber("0406055500")
                .build());
        professionalProfileRepo.save(SellerProfessionalProfileEntity.builder()
                .application(application)
                .occupation(occupationRepo.findAll().getFirst())
                .yearsOfExperience(5)
                .professionalLevel(ExperienceLevel.PRO)
                .build());
        return application;
    }

    private SellerApplicationEntity reload(SellerApplicationEntity application) {
        return applicationRepo.findById(application.getId()).orElseThrow();
    }

    private UUID roleIdOf(UserEntity user) {
        return userRepo.findById(user.getId()).orElseThrow().getRole().getId();
    }

    private void assertHistory(SellerApplicationEntity application, SellerApplicationStatus previous,
                               SellerApplicationStatus next, String reason) {
        List<SellerApplicationStatusHistoryEntity> rows =
                historyRepo.findByApplicationId(application.getId());
        assertEquals(1, rows.size());
        assertEquals(previous, rows.getFirst().getPreviousStatus());
        assertEquals(next, rows.getFirst().getNewStatus());
        assertEquals(admin.getId(), rows.getFirst().getChangedBy().getId());
        assertEquals(reason, rows.getFirst().getReason());
    }

    private MockHttpServletRequestBuilder as(UserEntity user, MockHttpServletRequestBuilder request) {
        return request.header("Authorization", "Bearer " + jwtUtil.generateToken(new UserPrincipal(user)));
    }

    private ResultActions perform(UserEntity caller, SellerApplicationEntity application,
                                  String action, String body) throws Exception {
        MockHttpServletRequestBuilder request = patch(BASE + application.getId() + "/" + action);
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return mockMvc.perform(as(caller, request));
    }
}
