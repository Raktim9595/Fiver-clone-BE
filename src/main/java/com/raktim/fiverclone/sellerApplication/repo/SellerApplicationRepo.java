package com.raktim.fiverclone.sellerApplication.repo;

import com.raktim.fiverclone.sellerApplication.enums.SellerApplicationStatus;
import com.raktim.fiverclone.sellerApplication.model.SellerApplicationEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface SellerApplicationRepo extends JpaRepository<SellerApplicationEntity, UUID> {
    boolean existsByUserIdAndStatusNot(UUID userId, SellerApplicationStatus status);
    Optional<SellerApplicationEntity> findByUserIdAndStatusIn(
            UUID userId, Collection<SellerApplicationStatus> statuses);
}