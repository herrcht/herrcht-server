package io.github.herrcht.moderation.web;

import io.github.herrcht.iam.AuthenticatedUser;
import io.github.herrcht.moderation.domain.ReportStatus;
import io.github.herrcht.moderation.domain.SanctionStatus;
import io.github.herrcht.moderation.service.ModerationService;
import io.github.herrcht.moderation.web.dto.*;
import io.github.herrcht.shared.security.AuthenticatedActor;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/moderation")
@RequiredArgsConstructor
public class ModerationController {

    private final ModerationService moderationService;

    // =========================================================================
    // ENDPOINTS DO JOGADOR
    // =========================================================================

    @PostMapping("/reports")
    public ResponseEntity<ModerationResponse.ReportDto> submitReport(
            @AuthenticationPrincipal AuthenticatedActor user,
            @Valid @RequestBody SubmitReportRequest request
    ) {
        var created = moderationService.submitReport(
                user.getId(),
                request.targetNickname(),
                request.category(),
                request.sourceType(),
                request.referenceId(),
                request.description()
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(ModerationResponse.ReportDto.from(created));
    }

    @GetMapping("/sanctions/me")
    public ResponseEntity<Page<ModerationResponse.PlayerSanctionDto>> listMySanctions(
            @AuthenticationPrincipal AuthenticatedActor user,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        Page<ModerationResponse.PlayerSanctionDto> page = moderationService
                .listPlayerOwnSanctions(user.getId(), pageable)
                .map(ModerationResponse.PlayerSanctionDto::from);
        return ResponseEntity.ok(page);
    }

    // =========================================================================
    // ENDPOINTS DA EQUIPE DE MODERAÇÃO (STAFF)
    // =========================================================================

    @GetMapping("/staff/reports")
    @PreAuthorize("hasAuthority('MODERATION_REPORT_MANAGE')")
    public ResponseEntity<Page<ModerationResponse.ReportDto>> listReports(
            @RequestParam(name = "status", required = false) ReportStatus status,
            @RequestParam(name = "targetUserId", required = false) UUID targetUserId,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        Page<ModerationResponse.ReportDto> page = moderationService
                .listReports(status, targetUserId, pageable)
                .map(ModerationResponse.ReportDto::from);
        return ResponseEntity.ok(page);
    }

    @PatchMapping("/staff/reports/{reportId}")
    @PreAuthorize("hasAuthority('MODERATION_REPORT_MANAGE')")
    public ResponseEntity<ModerationResponse.ReportDto> reviewReport(
            @AuthenticationPrincipal AuthenticatedActor moderator,
            @PathVariable UUID reportId,
            @Valid @RequestBody ReviewReportRequest request
    ) {
        var updated = moderationService.reviewReport(
                moderator.getId(),
                reportId,
                request.status(),
                request.resolutionNote(),
                request.resultingSanctionId()
        );
        return ResponseEntity.ok(ModerationResponse.ReportDto.from(updated));
    }

    @GetMapping("/staff/sanctions")
    @PreAuthorize("hasAuthority('MODERATION_SANCTION_ISSUE')")
    public ResponseEntity<Page<ModerationResponse.SanctionDto>> listSanctions(
            @RequestParam(name = "status", required = false) SanctionStatus status,
            @RequestParam(name = "targetUserId", required = false) UUID targetUserId,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        Page<ModerationResponse.SanctionDto> page = moderationService
                .listSanctions(status, targetUserId, pageable)
                .map(ModerationResponse.SanctionDto::from);
        return ResponseEntity.ok(page);
    }

    @PostMapping("/staff/sanctions")
    @PreAuthorize("hasAuthority('MODERATION_SANCTION_ISSUE')")
    public ResponseEntity<ModerationResponse.SanctionDto> issueSanction(
            @AuthenticationPrincipal AuthenticatedActor moderator,
            @Valid @RequestBody IssueSanctionRequest request
    ) {
        var issued = moderationService.issueSanction(
                moderator.getId(),
                request.targetNickname(),
                request.type(),
                request.durationMinutes(),
                request.reason(),
                request.internalNote(),
                request.reportId()
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(ModerationResponse.SanctionDto.from(issued));
    }

    @PostMapping("/staff/sanctions/{sanctionId}/revoke")
    @PreAuthorize("hasAuthority('MODERATION_SANCTION_ISSUE')")
    public ResponseEntity<ModerationResponse.SanctionDto> revokeSanction(
            @AuthenticationPrincipal AuthenticatedActor moderator,
            @PathVariable UUID sanctionId,
            @Valid @RequestBody RevokeSanctionRequest request
    ) {
        var revoked = moderationService.revokeSanction(
                moderator.getId(),
                sanctionId,
                request.reason()
        );
        return ResponseEntity.ok(ModerationResponse.SanctionDto.from(revoked));
    }
}