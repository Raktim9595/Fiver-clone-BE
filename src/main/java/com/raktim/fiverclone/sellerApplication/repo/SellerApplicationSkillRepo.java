package com.raktim.fiverclone.sellerApplication.repo;

import com.raktim.fiverclone.sellerApplication.model.SellerApplicationSkillEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface SellerApplicationSkillRepo extends JpaRepository<SellerApplicationSkillEntity, UUID> {
    boolean existsByApplicationIdAndSkillId(UUID applicationId, UUID skillId);
}
