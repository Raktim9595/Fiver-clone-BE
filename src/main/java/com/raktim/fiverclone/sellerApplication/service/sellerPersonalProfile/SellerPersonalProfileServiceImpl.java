package com.raktim.fiverclone.sellerApplication.service.sellerPersonalProfile;

import com.raktim.fiverclone.common.utils.EntityReferenceResolver;
import com.raktim.fiverclone.language.model.LanguageEntity;
import com.raktim.fiverclone.sellerApplication.dto.SellerPersonalProfileRequestDto;
import com.raktim.fiverclone.sellerApplication.dto.SellerPersonalProfileResponseDto;
import com.raktim.fiverclone.sellerApplication.model.SellerApplicationEntity;
import com.raktim.fiverclone.sellerApplication.model.SellerPersonalProfileEntity;
import com.raktim.fiverclone.sellerApplication.repo.SellerPersonalProfileRepo;
import com.raktim.fiverclone.sellerApplication.repo.SellerProfessionalProfileRepo;
import com.raktim.fiverclone.sellerApplication.service.SellerApplicationMapper;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class SellerPersonalProfileServiceImpl implements SellerPersonalProfileService {
    private final SellerPersonalProfileRepo repo;
    private final SellerProfessionalProfileRepo professionalProfileRepo;
    private final EntityReferenceResolver entityReferenceResolver;
    private final SellerApplicationMapper mapper;

    private static final Logger log =  LoggerFactory.getLogger(SellerPersonalProfileServiceImpl.class);

    @Override
    @Transactional
    public SellerPersonalProfileResponseDto create(UUID applicationId, SellerPersonalProfileRequestDto dto) {
        log.info("Creating SellerPersonalProfile for {} and applicationId {}", dto, applicationId);

        SellerApplicationEntity application = entityReferenceResolver.getRequired(
                SellerApplicationEntity.class,
                applicationId
        );

        application.ensureEditable();
        application.trackProgress(true, professionalProfileRepo.existsByApplicationId(applicationId));

        SellerPersonalProfileEntity sellerPersonalProfileEntity = mapper.toSellerPersonalProfileEntity(
                dto,
                application,
                this.getLanguages(dto.languages())
        );

        SellerPersonalProfileEntity sellerPersonalProfileEntitySaved = repo.save(sellerPersonalProfileEntity);
        log.info("Successfully saved the personal info for seller {}", applicationId);

        return mapper.toSellerPersonalProfileResponseDto(sellerPersonalProfileEntitySaved);
    }

    @Override
    @Transactional
    public SellerPersonalProfileResponseDto update
            (UUID applicationId,UUID id, SellerPersonalProfileRequestDto dto) {
        log.info("Updating the seller personal profile for applicationId {}", applicationId);
        SellerApplicationEntity foundApplication =
                entityReferenceResolver.getRequired(SellerApplicationEntity.class, applicationId);
        SellerPersonalProfileEntity foundPersonalProfileEntity =
                entityReferenceResolver.getRequired(SellerPersonalProfileEntity.class, id);

        // validation before the entity can be updated or not
        foundApplication.ensureEditable();
        foundPersonalProfileEntity.ensureBelongsTo(applicationId);
        // validation steps ended here

        mapper.updateSellerPersonalProfileFromDto(
                dto,
                this.getLanguages(dto.languages()),
                foundPersonalProfileEntity
        );

        log.info("Successfully updated the seller personal profile for applicationId {}", applicationId);

        return  mapper.toSellerPersonalProfileResponseDto(foundPersonalProfileEntity);
    }

    private Set<LanguageEntity> getLanguages(Set<UUID> languageIds) {
        return languageIds
                .stream()
                .map(id -> entityReferenceResolver.getRequired(LanguageEntity.class, id))
                .collect(Collectors.toSet());
    }
}
