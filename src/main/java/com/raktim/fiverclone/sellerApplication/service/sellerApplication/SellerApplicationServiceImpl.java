package com.raktim.fiverclone.sellerApplication.service.sellerApplication;

import com.raktim.fiverclone.common.exceptions.BusinessException;
import com.raktim.fiverclone.sellerApplication.dto.SellerApplicationResponseDto;
import com.raktim.fiverclone.sellerApplication.dto.SellerApplicationWithdrawResponseDto;
import com.raktim.fiverclone.sellerApplication.enums.SellerApplicationStatus;
import com.raktim.fiverclone.sellerApplication.model.SellerApplicationEntity;
import com.raktim.fiverclone.sellerApplication.model.SellerApplicationStatusHistoryEntity;
import com.raktim.fiverclone.sellerApplication.repo.SellerApplicationRepo;
import com.raktim.fiverclone.sellerApplication.repo.SellerApplicationStatusHistoryRepo;
import com.raktim.fiverclone.sellerApplication.service.SellerApplicationMapper;
import com.raktim.fiverclone.user.model.UserEntity;
import com.raktim.fiverclone.user.service.UserService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SellerApplicationServiceImpl implements SellerApplicationService {
    private final SellerApplicationRepo repo;
    private final UserService userService;
    private final SellerApplicationStatusHistoryRepo historyRepo;
    private final SellerApplicationMapper mapper;

    // still in progress: not yet approved, rejected or withdrawn
    private static final Set<SellerApplicationStatus> OPEN_STATUSES = Set.of(
            SellerApplicationStatus.DRAFT,
            SellerApplicationStatus.SUBMITTED,
            SellerApplicationStatus.UNDER_REVIEW,
            SellerApplicationStatus.CHANGES_REQUIRED
    );

    private final static Logger log = LoggerFactory.getLogger(SellerApplicationServiceImpl.class);

    @Override
    @Transactional
    public SellerApplicationEntity startSellerApplication(UUID userId) {
        log.info("User {} has submitted the request to become the seller", userId);

        // validate weather the user already has active become a seller application or not
        this.validateStartSellerApplication(userId);

        UserEntity user = userService.findUserByIdOrThrow(userId);
        SellerApplicationEntity newEntity = SellerApplicationEntity.builder()
                .user(user)
                .build();
        repo.save(newEntity);

        log.info("Successfully saved the request of user {} to become the seller", userId);

        return newEntity;
    }

    @Override
    public SellerApplicationEntity findByIdOrThrow(UUID id) {
        log.info("Fetching the application with id {} from the repository", id);
        return repo.findById(id).orElseThrow(
                        () ->    new BusinessException(
                                HttpStatus.NOT_FOUND,
                                "APPLICATION_NOT_FOUND",
                                "Application with id " + id + " was not found."
                        )
                );
    }

    @Override
    public SellerApplicationResponseDto findCurrentSellerApplication(UUID userId) {
        log.info("Fetching the current application of user {}", userId);
        return repo.findByUserIdAndStatusIn(userId, OPEN_STATUSES)
                .map(mapper::toSellerApplicationResponseDto)
                .orElseThrow(() -> new BusinessException(
                        HttpStatus.NOT_FOUND,
                        "APPLICATION_NOT_FOUND",
                        "There is no application in progress."
                ));
    }

    @Override
    @Transactional
    public SellerApplicationEntity completeSellerApplication(UUID id, UUID userId) {
        log.info("Complete the seller application with id {}", id);
        SellerApplicationEntity sellerApplication = findByIdOrThrow(id);

        sellerApplication.validateUser(userId);
        SellerApplicationStatus previousStatus = sellerApplication.getStatus();

        // check the editable status and then update the field
        sellerApplication.ensureEditable();
        sellerApplication.setStatus(SellerApplicationStatus.SUBMITTED);
        sellerApplication.setSubmittedAt(Instant.now());

        recordApplicantChange(sellerApplication, previousStatus, null);

        return sellerApplication;
    }

    @Override
    @Transactional
    public SellerApplicationWithdrawResponseDto withdrawSellerApplication(UUID id, UUID userId, String reason) {
        log.info("User {} is withdrawing applicationId={}", userId, id);
        SellerApplicationEntity sellerApplication = findByIdOrThrow(id);

        sellerApplication.validateUser(userId);
        SellerApplicationStatus previousStatus = sellerApplication.getStatus();
        sellerApplication.withdraw();

        recordApplicantChange(sellerApplication, previousStatus, reason);

        return mapper.toSellerApplicationWithdrawResponseDto(sellerApplication, reason);
    }

    // runs in the caller's transaction, so the status change and its history row are saved together
    private void recordApplicantChange(
            SellerApplicationEntity application,
            SellerApplicationStatus previousStatus,
            String reason
    ) {
        historyRepo.save(SellerApplicationStatusHistoryEntity.builder()
                .application(application)
                .previousStatus(previousStatus)
                .newStatus(application.getStatus())
                // validateUser has confirmed that the caller is the applicant
                .changedBy(application.getUser())
                .reason(reason)
                .build());

        log.info("User {} changed applicationId={} from {} to {}",
                application.getUser().getId(), application.getId(), previousStatus, application.getStatus());
    }

    private void validateStartSellerApplication(UUID userId) {
        // a new application is allowed only when every earlier one was withdrawn by the user
        if (repo.existsByUserIdAndStatusNot(userId, SellerApplicationStatus.WITHDRAWN)) {
            log.warn("User {} already has an application that is not withdrawn", userId);
            throw new BusinessException(
                    HttpStatus.FORBIDDEN,
                    "APPLICATION_ALREADY_ACTIVE",
                    "There already exists the active application for the user to become the seller"
            );
        }
    }
}
