package com.raktim.fiverclone.sellerApplication.service.sellerApplication;

import com.raktim.fiverclone.sellerApplication.dto.SellerApplicationResponseDto;
import com.raktim.fiverclone.sellerApplication.dto.SellerApplicationWithdrawResponseDto;
import com.raktim.fiverclone.sellerApplication.model.SellerApplicationEntity;

import java.util.UUID;

public interface SellerApplicationService {
    SellerApplicationEntity startSellerApplication(UUID userId);
    SellerApplicationEntity findByIdOrThrow(UUID id);
    SellerApplicationEntity completeSellerApplication(UUID id, UUID userId);
    SellerApplicationWithdrawResponseDto withdrawSellerApplication(UUID id, UUID userId, String reason);
    SellerApplicationResponseDto findCurrentSellerApplication(UUID userId);
}
