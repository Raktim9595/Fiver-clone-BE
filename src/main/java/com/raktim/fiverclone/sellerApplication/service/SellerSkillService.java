package com.raktim.fiverclone.sellerApplication.service;

import com.raktim.fiverclone.common.exceptions.BusinessException;
import com.raktim.fiverclone.common.utils.EntityReferenceResolver;
import com.raktim.fiverclone.seeds.skills.SkillEntity;
import com.raktim.fiverclone.sellerApplication.dto.SellerSkillRequestDto;
import com.raktim.fiverclone.sellerApplication.dto.SellerSkillResponseDto;
import com.raktim.fiverclone.sellerApplication.model.SellerApplicationEntity;
import com.raktim.fiverclone.sellerApplication.model.SellerApplicationSkillEntity;
import com.raktim.fiverclone.sellerApplication.repo.SellerApplicationSkillRepo;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SellerSkillService {
    private final SellerApplicationSkillRepo repo;
    private final EntityReferenceResolver entityReferenceResolver;
    private final SellerApplicationMapper mapper;

    private static final Logger log = LoggerFactory.getLogger(SellerSkillService.class);

    @Transactional
    public SellerSkillResponseDto create(UUID applicationId, SellerSkillRequestDto dto) {
        log.info("Adding skill {} to applicationId={}", dto, applicationId);

        //fetching the application
        SellerApplicationEntity application = entityReferenceResolver
                .getRequired(SellerApplicationEntity.class, applicationId);
        application.ensureEditable();

        // fetching the required skill passed by the dto
        SkillEntity skill = entityReferenceResolver.getRequired(SkillEntity.class, dto.skillId());
        // make sure combination of a skill and applicationId for becoming a seller application is unique
        ensureNotAlreadyAdded(applicationId, dto.skillId());

        SellerApplicationSkillEntity result = repo.save(
                mapper.toSellerApplicationSkillEntity(dto, application, skill)
        );
        log.info("Added skillId={} to applicationId={} with id={}",
                skill.getId(), applicationId, result.getId());

        return mapper.toSellerSkillResponseDto(result);
    }

    private void ensureNotAlreadyAdded(UUID applicationId, UUID skillId) {
        if (repo.existsByApplicationIdAndSkillId(applicationId, skillId)) {
            log.warn("skillId={} is already added to applicationId={}", skillId, applicationId);
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "SKILL_ALREADY_ADDED",
                    "This skill has already been added to the application."
            );
        }
    }
}
