package com.raktim.fiverclone.sellerApplication.service;

import com.raktim.fiverclone.common.exceptions.BusinessException;
import com.raktim.fiverclone.common.utils.EntityReferenceResolver;
import com.raktim.fiverclone.role.repo.RoleRepo;
import com.raktim.fiverclone.sellerApplication.dto.SellerApplicationReviewResponseDto;
import com.raktim.fiverclone.sellerApplication.enums.SellerApplicationStatus;
import com.raktim.fiverclone.sellerApplication.model.*;
import com.raktim.fiverclone.sellerApplication.repo.SellerApplicationStatusHistoryRepo;
import com.raktim.fiverclone.sellerApplication.repo.SellerProfileRepo;
import com.raktim.fiverclone.user.model.UserEntity;
import com.raktim.fiverclone.user.model.UserRole;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;
import java.util.function.BiConsumer;

/**
 * The admin side of a seller application. Every method is one transaction: the status change,
 * its history row and, on approval, the seller profile and role are saved together or not at all.
 */
@Service
@RequiredArgsConstructor
public class SellerApplicationReviewService {
    private final SellerApplicationStatusHistoryRepo historyRepo;
    private final SellerProfileRepo sellerProfileRepo;
    private final RoleRepo roleRepo;
    private final SellerApplicationMapper mapper;
    private final EntityReferenceResolver entityReferenceResolver;

    private static final Logger log = LoggerFactory.getLogger(SellerApplicationReviewService.class);

    @Transactional
    public SellerApplicationReviewResponseDto startReview(UUID applicationId, UUID adminId) {
        return changeStatus(applicationId, adminId, SellerApplicationEntity::startReview, null);
    }

    @Transactional
    public SellerApplicationReviewResponseDto approve(UUID applicationId, UUID adminId) {
        return changeStatus(applicationId, adminId, (application, admin) -> {
            application.approve(admin);
            createSellerProfile(application);
            makeSeller(application.getUser());
        }, null);
    }

    @Transactional
    public SellerApplicationReviewResponseDto requestChanges(UUID applicationId, UUID adminId, String reason) {
        return changeStatus(applicationId, adminId, SellerApplicationEntity::requestChanges, reason);
    }

    @Transactional
    public SellerApplicationReviewResponseDto reject(UUID applicationId, UUID adminId, String reason) {
        return changeStatus(applicationId, adminId, SellerApplicationEntity::reject, reason);
    }

    private SellerApplicationReviewResponseDto changeStatus(
            UUID applicationId,
            UUID adminId,
            BiConsumer<SellerApplicationEntity, UserEntity> change,
            String reason
    ) {
        log.info("Admin {} is changing the status of applicationId={}", adminId, applicationId);

        SellerApplicationEntity application =
                entityReferenceResolver.getRequired(SellerApplicationEntity.class, applicationId);
        UserEntity admin = entityReferenceResolver.getRequired(UserEntity.class, adminId);
        SellerApplicationStatus previousStatus = application.getStatus();

        change.accept(application, admin);

        historyRepo.save(SellerApplicationStatusHistoryEntity.builder()
                .application(application)
                .previousStatus(previousStatus)
                .newStatus(application.getStatus())
                .changedBy(admin)
                .reason(reason)
                .build());

        log.info("Admin {} changed applicationId={} from {} to {}",
                adminId, applicationId, previousStatus, application.getStatus());

        return mapper.toSellerApplicationReviewResponseDto(application, reason);
    }

    private void createSellerProfile(SellerApplicationEntity application) {
        SellerPersonalProfileEntity personal = application.getPersonalProfile();
        SellerProfessionalProfileEntity professional = application.getProfessionalProfile();

        if (personal == null || professional == null) {
            log.warn("applicationId={} cannot be approved, a profile is missing", application.getId());
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "APPLICATION_INCOMPLETE",
                    "The application needs a personal and a professional profile before it can be approved."
            );
        }

        sellerProfileRepo.save(SellerProfileEntity.builder()
                .user(application.getUser())
                .approvedApplication(application)
                .displayName(personal.getDisplayName())
                .professionalHeadline(personal.getProfessionalHeadline())
                .description(personal.getDescription())
                .professionalLevel(professional.getProfessionalLevel())
                .occupation(professional.getOccupation())
                .build());
        log.info("Created the seller profile for applicationId={}", application.getId());
    }

    private void makeSeller(UserEntity applicant) {
        // an admin who also sells must not lose admin access
        if (applicant.getRole().getName() == UserRole.ADMIN) {
            log.info("User {} is an ADMIN, the role is left unchanged", applicant.getId());
            return;
        }
        applicant.setRole(roleRepo.findByName(UserRole.SELLER).orElseThrow(
                () -> new BusinessException(
                        HttpStatus.INTERNAL_SERVER_ERROR,
                        "ROLE_NOT_FOUND",
                        "The SELLER role does not exist."
                )
        ));
        log.info("User {} is now a SELLER", applicant.getId());
    }
}
