package com.raktim.fiverclone.sellerApplication.model;

import com.raktim.fiverclone.common.entities.BaseEntity;
import com.raktim.fiverclone.common.exceptions.BusinessException;
import com.raktim.fiverclone.sellerApplication.enums.SellerApplicationStatus;
import com.raktim.fiverclone.sellerApplication.enums.SellerOnboardingSteps;
import com.raktim.fiverclone.user.model.UserEntity;
import com.raktim.fiverclone.user.model.UserRole;
import jakarta.persistence.*;
import lombok.*;
import org.springframework.http.HttpStatus;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@Entity
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
@Data
@EqualsAndHashCode(callSuper = true)
@Table(name = "seller_applications")
public class SellerApplicationEntity extends BaseEntity {
    // two changes to the same application at once: the one that saves second is refused
    @Version
    @Column(nullable = false)
    private Long version;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private UserEntity user;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private SellerApplicationStatus status = SellerApplicationStatus.DRAFT;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "current_step", nullable = false, length = 40)
    private SellerOnboardingSteps currentStep =
            SellerOnboardingSteps.PERSONAL_PROFILE;

    // where the applicant was when the application was closed, kept for reporting
    @Enumerated(EnumType.STRING)
    @Column(name = "step_before_close", length = 40)
    private SellerOnboardingSteps stepBeforeClose;

    @Builder.Default
    @Column(name = "completion_percentage")
    private Integer completionPercentage = 0;

    @Column(name = "submitted_at")
    private Instant submittedAt;

    @Column(name = "review_started_at")
    private Instant reviewStartedAt;

    @Column(name = "approved_at")
    private Instant approvedAt;

    @Column(name = "rejected_at")
    private Instant rejectedAt;

    @OneToOne(
            mappedBy = "application",
            cascade = CascadeType.ALL,
            orphanRemoval = true
    )
    private SellerPersonalProfileEntity personalProfile;

    @OneToOne(
            mappedBy = "application",
            cascade = CascadeType.ALL,
            orphanRemoval = true
    )
    private SellerProfessionalProfileEntity professionalProfile;

    @Builder.Default
    @OneToMany(
            mappedBy = "application",
            cascade = CascadeType.ALL,
            orphanRemoval = true
    )
    private Set<SellerApplicationSkillEntity> skills = new HashSet<>();

    public void withdraw() {
        if (status == SellerApplicationStatus.APPROVED
                || status == SellerApplicationStatus.REJECTED
                || status == SellerApplicationStatus.WITHDRAWN) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "INVALID_STATUS_TRANSITION",
                    "Application status cannot be changed from %s to %s."
                            .formatted(status, SellerApplicationStatus.WITHDRAWN)
            );
        }
        this.setStatus(SellerApplicationStatus.WITHDRAWN);
        completeOnboarding();
    }

    public void startReview(UserEntity admin) {
        changeStatusByAdmin(admin, SellerApplicationStatus.SUBMITTED, SellerApplicationStatus.UNDER_REVIEW);
        reviewStartedAt = Instant.now();
    }

    public void approve(UserEntity admin) {
        changeStatusByAdmin(admin, SellerApplicationStatus.UNDER_REVIEW, SellerApplicationStatus.APPROVED);
        approvedAt = Instant.now();
        completeOnboarding();
    }

    public void requestChanges(UserEntity admin) {
        changeStatusByAdmin(admin, SellerApplicationStatus.UNDER_REVIEW, SellerApplicationStatus.CHANGES_REQUIRED);
    }

    public void reject(UserEntity admin) {
        changeStatusByAdmin(admin, SellerApplicationStatus.UNDER_REVIEW, SellerApplicationStatus.REJECTED);
        rejectedAt = Instant.now();
        completeOnboarding();
    }

    // derived from what exists, so the order the profiles are created in does not matter
    public void trackProgress(boolean hasPersonalProfile, boolean hasProfessionalProfile) {
        completionPercentage = (hasPersonalProfile ? 50 : 0) + (hasProfessionalProfile ? 50 : 0);

        if (!hasPersonalProfile) {
            currentStep = SellerOnboardingSteps.PERSONAL_PROFILE;
        } else if (!hasProfessionalProfile) {
            currentStep = SellerOnboardingSteps.PROFESSIONAL_PROFILE;
        } else {
            currentStep = SellerOnboardingSteps.REVIEW;
        }
    }

    // the step only tracks how far the applicant got; it never decides what may be changed
    private void completeOnboarding() {
        stepBeforeClose = currentStep;
        currentStep = SellerOnboardingSteps.ONBOARDING_COMPLETE;
    }

    // checked here as well as on the controller, so no other caller can skip it
    private void changeStatusByAdmin(
            UserEntity admin,
            SellerApplicationStatus from,
            SellerApplicationStatus to
    ) {
        if (admin.getRole() == null || admin.getRole().getName() != UserRole.ADMIN) {
            throw new BusinessException(
                    HttpStatus.FORBIDDEN,
                    "NOT_AUTHORIZED_FOR_STATUS_CHANGE",
                    "You are not authorized to change the application to %s.".formatted(to)
            );
        }
        if (admin.getId().equals(user.getId())) {
            throw new BusinessException(
                    HttpStatus.FORBIDDEN,
                    "SELF_REVIEW_NOT_ALLOWED",
                    "You cannot review your own application. Another admin has to review it."
            );
        }
        if (status != from) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "INVALID_STATUS_TRANSITION",
                    "Application status cannot be changed from %s to %s.".formatted(status, to)
            );
        }
        status = to;
    }

    public void ensureEditable() {
        if (status != SellerApplicationStatus.DRAFT
                && status != SellerApplicationStatus.CHANGES_REQUIRED) {
            throw new BusinessException(
                    HttpStatus.FORBIDDEN,
                    "EDITING_NOT_ALLOWED",
                    "This seller application can only be edited while it is in DRAFT or CHANGES_REQUIRED status."
            );
        }
    }

    public void validateUser(UUID userId) {
        if (!userId.equals(user.getId())) {
            throw new BusinessException(
                    HttpStatus.UNAUTHORIZED,
                    "INVALID_USER_ID",
                    "The provided application belongs to different user so can't make any changes."
            );
        }
    }
}
