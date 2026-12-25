package com.raktim.fiverclone.sellerApplication.service;

import com.raktim.fiverclone.common.IntegrationTestConfig;
import com.raktim.fiverclone.common.utils.JWTUtil;
import com.raktim.fiverclone.mocks.UserTestDataFactory;
import com.raktim.fiverclone.seeder.SellerApplicationTestDataSeeder;
import com.raktim.fiverclone.seeder.UserTestDataSeeder;
import com.raktim.fiverclone.sellerApplication.enums.SellerApplicationStatus;
import com.raktim.fiverclone.sellerApplication.model.SellerApplicationEntity;
import com.raktim.fiverclone.sellerApplication.repo.SellerApplicationRepo;
import com.raktim.fiverclone.sellerApplication.service.sellerApplication.SellerApplicationService;
import com.raktim.fiverclone.sellerApplication.service.sellerApplication.SellerApplicationServiceImpl;
import com.raktim.fiverclone.user.UserRepo;
import com.raktim.fiverclone.user.model.UserEntity;
import com.raktim.fiverclone.user.model.UserPrincipal;
import com.raktim.fiverclone.user.service.UserService;
import com.raktim.fiverclone.utils.ExceptionTestUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
@Import(IntegrationTestConfig.class)
@AutoConfigureMockMvc
public class SellerApplicationServiceIntegrationTest {
    @Autowired
    private SellerApplicationService sellerApplicationService;

    @Autowired
    private SellerApplicationTestDataSeeder sellerApplicationTestDataSeeder;

    @Autowired
    private UserTestDataSeeder userTestDataSeeder;

    @Autowired private MockMvc mockMvc;
    @Autowired private JWTUtil jwtUtil;
    @Autowired private UserRepo userRepo;
    @MockitoSpyBean private SellerApplicationRepo applicationRepo;

    private UserEntity user;
    private SellerApplicationEntity application;

    @BeforeEach
    public void setup() {
        user = userTestDataSeeder.addUser();
        application = sellerApplicationTestDataSeeder.addSellerApplication(user);
    }

    @Test
    @DisplayName("""
            SellerApplicationService Integration Test,
            When a valid dto is passed,
            Then it should create the seller and return the respective entity
            """)
    public void startSellerApplication_startSellerApplication_no_error() {
        UserEntity newUser = userTestDataSeeder.addUser(
                UserTestDataFactory.validUserEntity()
                        .username("AlanWalker")
                        .email("alan@gmail.com")
        );
        // Act
        SellerApplicationEntity result =
                sellerApplicationService.startSellerApplication(newUser.getId());

        // Assert
        assertNotNull(result);
        assertNotEquals(result.getId(), application.getId());
        assertEquals(newUser, result.getUser());
    }

    @ParameterizedTest
    @EnumSource(
            value = SellerApplicationStatus.class,
            names = "WITHDRAWN",
            mode = EnumSource.Mode.EXCLUDE
    )
    @DisplayName("Given an application that was not withdrawn, Then a new one cannot be started")
    public void startSellerApplication_error_of_application_already_exists(SellerApplicationStatus status) {
        application.setStatus(status);

        assertStartIsRejected();
    }

    @Test
    @DisplayName("Given the only application was withdrawn, Then a new one can be started")
    public void startSellerApplication_startSellerApplication_no_error_on_withdrawn_application_found() {
        application.setStatus(SellerApplicationStatus.WITHDRAWN);

        // Act
        SellerApplicationEntity result =
                sellerApplicationService.startSellerApplication(user.getId());

        // Assert
        assertNotNull(result);
        assertNotEquals(result.getId(), application.getId());
        assertEquals(user, result.getUser());
    }

    @Test
    @DisplayName("One withdrawn application does not cancel out an earlier rejected one")
    public void startSellerApplication_error_when_any_application_is_not_withdrawn() {
        // the user's first application was rejected
        SellerApplicationEntity rejectedApplication = application;
        rejectedApplication.setStatus(SellerApplicationStatus.REJECTED);

        // the user's second application was withdrawn
        sellerApplicationTestDataSeeder.addSellerApplication(
                user,
                SellerApplicationEntity.builder().status(SellerApplicationStatus.WITHDRAWN)
        );

        // the rejected one must still stop the user from starting a third
        assertStartIsRejected();
    }

    private void assertStartIsRejected() {
        ExceptionTestUtil.assertBusinessException(
                HttpStatus.FORBIDDEN,
                "APPLICATION_ALREADY_ACTIVE",
                "There already exists the active application for the user to become the seller",
                () -> sellerApplicationService.startSellerApplication(user.getId())
        );
    }

    @Test
    @DisplayName("""
            Given findByIdOrThrow, When called
            And repo returns the entity, then it should return the found entity.
            """)
    public void startSellerApplication_findByIdOrThrow_no_error() {
            SellerApplicationEntity result =
                    sellerApplicationService.findByIdOrThrow(application.getId());
            assertNotNull(result);
            assertSame(application, result);
    }

    @Test
    @DisplayName("""
            Given method findByIdOrThrow,
            And application is not found,
            Then it should return the APPLICATION_NOT_FOUND exception with proper message
            """)
    public void startSellerApplication_findByIdOrThrow_error() {
        UUID applicationId = UUID.randomUUID();

        ExceptionTestUtil.assertBusinessException(
                HttpStatus.NOT_FOUND,
                "APPLICATION_NOT_FOUND",
                "Application with id " + applicationId + " was not found.",
                () -> sellerApplicationService.findByIdOrThrow(applicationId)
        );
    }

    @Test
    @DisplayName("""
            Given method completeSellerApplication, When called,
            And there is no error,
            Then it should successfully change the status of the application
            """)
    public void submitSellerApplication_withNoError() {
        SellerApplicationEntity result = sellerApplicationService.completeSellerApplication(
                application.getId(),
                user.getId()
        );

        assertNotNull(result);
        assertEquals(SellerApplicationStatus.SUBMITTED, result.getStatus());
        assertNotNull(result.getSubmittedAt());
    }

    @Test
    @DisplayName("""
            Given method completeSellerApplication, When called,
            And different userId is passed instead of application userId, i.e different people owns the application,
            Then it should throw error and return proper message
            """)
    public void submitSellerApplication_with_error() {
        UUID userId = UUID.randomUUID();
        ExceptionTestUtil.assertBusinessException(
              HttpStatus.UNAUTHORIZED,
              "INVALID_USER_ID",
              "The provided application belongs to different user so can't make any changes.",
              () -> sellerApplicationService.completeSellerApplication(application.getId(), userId)
        );
    }

    // ---------- one open application per user (enforced by the database) ----------

    @ParameterizedTest
    @EnumSource(value = SellerApplicationStatus.class, names = "WITHDRAWN", mode = EnumSource.Mode.EXCLUDE)
    @DisplayName("The database refuses a second application while one is not withdrawn")
    public void secondOpenApplicationIsRefused(SellerApplicationStatus existing) {
        application.setStatus(existing);

        assertThrows(DataIntegrityViolationException.class, () -> flushNewApplication());
    }

    @Test
    @DisplayName("Any number of withdrawn applications may sit beside one open application")
    public void withdrawnApplicationsDoNotCount() {
        application.setStatus(SellerApplicationStatus.WITHDRAWN);
        applicationRepo.saveAndFlush(SellerApplicationEntity.builder()
                .user(user)
                .status(SellerApplicationStatus.WITHDRAWN)
                .build());

        assertDoesNotThrow(() -> flushNewApplication());
    }

    @Test
    // committed for real: inside a test transaction the second insert is never sent to the database
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("Two create requests that both pass the service check: the second gets 409")
    public void simultaneousCreateGets409() throws Exception {
        try {
            // what the slower request saw before the faster one committed
            doReturn(false).when(applicationRepo).existsByUserIdAndStatusNot(any(), any());

            perform(user, post("/api/seller-application"))
                    .andExpect(status().isConflict());
        } finally {
            applicationRepo.deleteById(application.getId());
            userRepo.deleteById(user.getId());
        }
    }

    // ---------- GET /api/seller-application/current ----------

    @ParameterizedTest
    @EnumSource(value = SellerApplicationStatus.class,
            names = {"DRAFT", "SUBMITTED", "UNDER_REVIEW", "CHANGES_REQUIRED"})
    @DisplayName("Returns the caller's open application as a DTO")
    public void currentReturnsOpenApplication(SellerApplicationStatus openStatus) throws Exception {
        application.setStatus(openStatus);

        perform(user, get("/api/seller-application/current"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(application.getId().toString()))
                .andExpect(jsonPath("$.data.status").value(openStatus.name()))
                .andExpect(jsonPath("$.data.currentStep").value("PERSONAL_PROFILE"))
                .andExpect(jsonPath("$.data.completionPercentage").value(0))
                .andExpect(jsonPath("$.data.user").doesNotExist())
                .andExpect(jsonPath("$..password").doesNotExist());
    }

    @ParameterizedTest
    @EnumSource(value = SellerApplicationStatus.class, names = {"APPROVED", "REJECTED", "WITHDRAWN"})
    @DisplayName("A closed application is not the current one")
    public void currentIgnoresClosedApplication(SellerApplicationStatus closedStatus) throws Exception {
        application.setStatus(closedStatus);

        perform(user, get("/api/seller-application/current"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("APPLICATION_NOT_FOUND"));
    }

    @Test
    @DisplayName("Another user's application is never returned")
    public void currentNeverReturnsAnotherUsersApplication() throws Exception {
        UserEntity other = userTestDataSeeder.addUser(
                UserTestDataFactory.validUserEntity()
                        .username("current-other")
                        .email("current-other@example.com")
        );

        perform(other, get("/api/seller-application/current"))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Fetching the current application without a token gets 401")
    public void currentWithoutTokenIsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/seller-application/current"))
                .andExpect(status().isUnauthorized());
    }

    private void flushNewApplication() {
        applicationRepo.saveAndFlush(SellerApplicationEntity.builder()
                .user(user)
                .build());
    }

    private ResultActions perform(UserEntity caller, MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.header(
                "Authorization", "Bearer " + jwtUtil.generateToken(new UserPrincipal(caller))));
    }
}
