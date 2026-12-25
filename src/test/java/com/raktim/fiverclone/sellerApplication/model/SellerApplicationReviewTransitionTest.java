package com.raktim.fiverclone.sellerApplication.model;

import com.raktim.fiverclone.role.model.RoleEntity;
import com.raktim.fiverclone.sellerApplication.enums.SellerApplicationStatus;
import com.raktim.fiverclone.user.model.UserEntity;
import com.raktim.fiverclone.user.model.UserRole;
import com.raktim.fiverclone.utils.ExceptionTestUtil;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.http.HttpStatus;

import java.util.Arrays;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.stream.Stream;

import com.raktim.fiverclone.sellerApplication.enums.SellerOnboardingSteps;

import static com.raktim.fiverclone.sellerApplication.enums.SellerApplicationStatus.*;
import static org.junit.jupiter.api.Assertions.*;

class SellerApplicationReviewTransitionTest {

    enum Action {
        START_REVIEW(SUBMITTED, UNDER_REVIEW, SellerApplicationEntity::startReview),
        APPROVE(UNDER_REVIEW, APPROVED, SellerApplicationEntity::approve),
        REQUEST_CHANGES(UNDER_REVIEW, CHANGES_REQUIRED, SellerApplicationEntity::requestChanges),
        REJECT(UNDER_REVIEW, REJECTED, SellerApplicationEntity::reject);

        final SellerApplicationStatus from;
        final SellerApplicationStatus to;
        final BiConsumer<SellerApplicationEntity, UserEntity> apply;

        Action(SellerApplicationStatus from, SellerApplicationStatus to,
               BiConsumer<SellerApplicationEntity, UserEntity> apply) {
            this.from = from;
            this.to = to;
            this.apply = apply;
        }
    }

    private static UserEntity user(UserRole role) {
        UserEntity user = UserEntity.builder().role(new RoleEntity(UUID.randomUUID(), role)).build();
        user.setId(UUID.randomUUID());
        return user;
    }

    private static SellerApplicationEntity application(UserEntity applicant, SellerApplicationStatus status) {
        return SellerApplicationEntity.builder().user(applicant).status(status)
                .currentStep(SellerOnboardingSteps.REVIEW).build();
    }

    static Stream<Arguments> forbiddenMoves() {
        return Arrays.stream(Action.values()).flatMap(action ->
                Arrays.stream(SellerApplicationStatus.values())
                        .filter(status -> status != action.from)
                        .map(status -> Arguments.of(action, status)));
    }

    @ParameterizedTest
    @EnumSource(Action.class)
    @DisplayName("An admin can make each allowed move")
    void allowedMove(Action action) {
        SellerApplicationEntity application = application(user(UserRole.BUYER), action.from);

        action.apply.accept(application, user(UserRole.ADMIN));

        assertEquals(action.to, application.getStatus());
        assertEquals(action == Action.START_REVIEW, application.getReviewStartedAt() != null);
        assertEquals(action == Action.APPROVE, application.getApprovedAt() != null);
        assertEquals(action == Action.REJECT, application.getRejectedAt() != null);
        // only a final decision ends the onboarding
        boolean closed = action == Action.APPROVE || action == Action.REJECT;
        assertEquals(closed ? SellerOnboardingSteps.ONBOARDING_COMPLETE : SellerOnboardingSteps.REVIEW,
                application.getCurrentStep());
        assertEquals(closed ? SellerOnboardingSteps.REVIEW : null, application.getStepBeforeClose());
    }

    @ParameterizedTest
    @MethodSource("forbiddenMoves")
    @DisplayName("Every other move is refused")
    void forbiddenMove(Action action, SellerApplicationStatus current) {
        SellerApplicationEntity application = application(user(UserRole.BUYER), current);
        UserEntity admin = user(UserRole.ADMIN);

        ExceptionTestUtil.assertBusinessException(
                HttpStatus.CONFLICT,
                "INVALID_STATUS_TRANSITION",
                "Application status cannot be changed from %s to %s.".formatted(current, action.to),
                () -> action.apply.accept(application, admin)
        );
        assertEquals(current, application.getStatus());
    }

    @ParameterizedTest
    @EnumSource(Action.class)
    @DisplayName("Someone who is not an admin cannot make the move")
    void notAdmin(Action action) {
        for (UserRole role : new UserRole[]{UserRole.BUYER, UserRole.SELLER}) {
            SellerApplicationEntity application = application(user(UserRole.BUYER), action.from);
            UserEntity caller = user(role);

            ExceptionTestUtil.assertBusinessException(
                    HttpStatus.FORBIDDEN,
                    "NOT_AUTHORIZED_FOR_STATUS_CHANGE",
                    "You are not authorized to change the application to %s.".formatted(action.to),
                    () -> action.apply.accept(application, caller)
            );
            assertEquals(action.from, application.getStatus());
        }
    }

    @ParameterizedTest
    @EnumSource(Action.class)
    @DisplayName("An admin cannot review their own application")
    void ownApplication(Action action) {
        UserEntity admin = user(UserRole.ADMIN);
        SellerApplicationEntity application = application(admin, action.from);

        ExceptionTestUtil.assertBusinessException(
                HttpStatus.FORBIDDEN,
                "SELF_REVIEW_NOT_ALLOWED",
                "You cannot review your own application. Another admin has to review it.",
                () -> action.apply.accept(application, admin)
        );
        assertEquals(action.from, application.getStatus());
    }
}
