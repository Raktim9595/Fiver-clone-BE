package com.raktim.fiverclone.sellerApplication.dto;

import jakarta.validation.constraints.Size;

public record WithdrawRequestDto(
        @Size(max = 2000, message = "reason cannot be longer than 2000 characters")
        String reason
) {
}
