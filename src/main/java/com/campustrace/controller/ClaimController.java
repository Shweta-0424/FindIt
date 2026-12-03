package com.campustrace.controller;

import com.campustrace.exception.ApiException;
import com.campustrace.model.Claim;
import com.campustrace.repository.ClaimRepository;
import com.campustrace.repository.FoundItemRepository;
import com.campustrace.repository.LostItemRepository;
import com.campustrace.security.UserPrincipal;
import com.campustrace.service.PopulateService;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/claims")
public class ClaimController {

    private final ClaimRepository claimRepository;
    private final LostItemRepository lostItemRepository;
    private final FoundItemRepository foundItemRepository;
    private final MongoTemplate mongoTemplate;
    private final PopulateService populateService;

    public ClaimController(
            ClaimRepository claimRepository,
            LostItemRepository lostItemRepository,
            FoundItemRepository foundItemRepository,
            MongoTemplate mongoTemplate,
            PopulateService populateService
    ) {
        this.claimRepository = claimRepository;
        this.lostItemRepository = lostItemRepository;
        this.foundItemRepository = foundItemRepository;
        this.mongoTemplate = mongoTemplate;
        this.populateService = populateService;
    }

    @PostMapping
    public ResponseEntity<Claim> submitClaim(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestBody Map<String, String> body
    ) {
        String itemId = body.get("itemId");
        String itemType = body.get("itemType");
        String claimReason = body.get("claimReason");
        String proofDetails = body.get("proofDetails");
        String studentIdProvided = body.get("studentIdProvided");

        if (isBlank(itemId) || isBlank(itemType) || isBlank(claimReason)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Item ID, item type, and claim reason are required");
        }
        if (!"LostItem".equals(itemType) && !"FoundItem".equals(itemType)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid item type");
        }

        boolean exists = "LostItem".equals(itemType)
                ? lostItemRepository.existsById(itemId)
                : foundItemRepository.existsById(itemId);
        if (!exists) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Item not found");
        }

        if (claimRepository
                .findFirstByItemIdAndUserIdAndStatusIn(itemId, principal.getId(), List.of("pending", "approved"))
                .isPresent()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "You already have an active claim for this item");
        }

        Claim claim = new Claim();
        claim.setItemId(itemId);
        claim.setItemType(itemType);
        claim.setUserId(principal.getId());
        claim.setClaimReason(claimReason.trim());
        claim.setProofDetails(proofDetails != null ? proofDetails.trim() : "");
        claim.setStudentIdProvided(studentIdProvided != null ? studentIdProvided.trim() : "");

        return ResponseEntity.status(HttpStatus.CREATED).body(claimRepository.save(claim));
    }

    @GetMapping("/my")
    public ResponseEntity<List<Map<String, Object>>> getMyClaims(@AuthenticationPrincipal UserPrincipal principal) {
        List<Claim> claims = claimRepository.findByUserIdOrderByCreatedAtDesc(principal.getId());
        return ResponseEntity.ok(populateService.populateClaims(claims, false, false, false));
    }

    @GetMapping
    public ResponseEntity<Map<String, Object>> getAllClaims(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int limit
    ) {
        Query query = new Query();
        if (!isBlank(status)) {
            query.addCriteria(Criteria.where("status").is(status.trim()));
        }

        int safePage = Math.max(page, 1);
        int safeLimit = Math.max(limit, 1);
        long total = mongoTemplate.count(query, Claim.class);

        query.with(Sort.by(Sort.Direction.DESC, "createdAt"))
                .skip((long) (safePage - 1) * safeLimit)
                .limit(safeLimit);

        List<Claim> claims = mongoTemplate.find(query, Claim.class);
        int pages = (int) Math.ceil((double) total / safeLimit);

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("claims", populateService.populateClaims(claims, true, false, false));
        res.put("total", total);
        res.put("page", safePage);
        res.put("pages", pages);
        return ResponseEntity.ok(res);
    }

    @PutMapping("/{id}/review")
    public ResponseEntity<Claim> reviewClaim(
            @PathVariable String id,
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestBody Map<String, String> body
    ) {
        String status = body.get("status");
        String adminResponse = body.get("adminResponse");

        if (!"approved".equals(status) && !"rejected".equals(status)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Status must be approved or rejected");
        }

        Claim claim = claimRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Claim not found"));

        claim.setStatus(status);
        claim.setAdminResponse(adminResponse != null ? adminResponse.trim() : "");
        claim.setReviewedBy(principal.getId());
        claim.setReviewedAt(Instant.now());

        if ("approved".equals(status)) {
            updateTargetItemStatus(
                    claim.getItemId(),
                    claim.getItemType(),
                    "LostItem".equals(claim.getItemType()) ? "matched" : "claimed"
            );
        }

        return ResponseEntity.ok(claimRepository.save(claim));
    }

    @PutMapping("/{id}/return")
    public ResponseEntity<Map<String, String>> markReturned(@PathVariable String id) {
        Claim claim = claimRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Claim not found"));

        if (!"approved".equals(claim.getStatus())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Only approved claims can be marked as returned");
        }

        updateTargetItemStatus(claim.getItemId(), claim.getItemType(), "returned");
        return ResponseEntity.ok(Map.of("message", "Item marked as returned successfully"));
    }

    private void updateTargetItemStatus(String itemId, String itemType, String newStatus) {
        if ("LostItem".equals(itemType)) {
            lostItemRepository.findById(itemId).ifPresent(item -> {
                item.setStatus(newStatus);
                lostItemRepository.save(item);
            });
        } else {
            foundItemRepository.findById(itemId).ifPresent(item -> {
                item.setStatus(newStatus);
                foundItemRepository.save(item);
            });
        }
    }

    private boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}