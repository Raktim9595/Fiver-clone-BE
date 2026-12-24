package com.raktim.fiverclone.sellerApplication.controller;

import com.raktim.fiverclone.sellerApplication.dto.ReviewReasonRequestDto;
import com.raktim.fiverclone.sellerApplication.dto.SellerApplicationReviewResponseDto;
import com.raktim.fiverclone.sellerApplication.service.SellerApplicationReviewService;
import com.raktim.fiverclone.user.model.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/admin/seller-applications")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "SellerApplicationReview", description = "Admin review of seller applications")
public class SellerApplicationReviewController {
    private final SellerApplicationReviewService service;

    @PatchMapping("/{id}/start-review")
    @Operation(summary = "Start reviewing a submitted application")
    public ResponseEntity<SellerApplicationReviewResponseDto> startReview(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal admin
    ) {
        return ResponseEntity.ok(service.startReview(id, admin.getId()));
    }

    @PatchMapping("/{id}/approve")
    @Operation(summary = "Approve an application and create the seller profile")
    public ResponseEntity<SellerApplicationReviewResponseDto> approve(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal admin
    ) {
        return ResponseEntity.ok(service.approve(id, admin.getId()));
    }

    @PatchMapping("/{id}/request-changes")
    @Operation(summary = "Ask the applicant to change the application")
    public ResponseEntity<SellerApplicationReviewResponseDto> requestChanges(
            @PathVariable UUID id,
            @Valid @RequestBody ReviewReasonRequestDto dto,
            @AuthenticationPrincipal UserPrincipal admin
    ) {
        return ResponseEntity.ok(service.requestChanges(id, admin.getId(), dto.reason()));
    }

    @PatchMapping("/{id}/reject")
    @Operation(summary = "Reject an application")
    public ResponseEntity<SellerApplicationReviewResponseDto> reject(
            @PathVariable UUID id,
            @Valid @RequestBody ReviewReasonRequestDto dto,
            @AuthenticationPrincipal UserPrincipal admin
    ) {
        return ResponseEntity.ok(service.reject(id, admin.getId(), dto.reason()));
    }
}
