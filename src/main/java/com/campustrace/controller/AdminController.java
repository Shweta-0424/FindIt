package com.campustrace.controller;

import com.campustrace.exception.ApiException;
import com.campustrace.model.Claim;
import com.campustrace.model.FoundItem;
import com.campustrace.model.LostItem;
import com.campustrace.model.User;
import com.campustrace.repository.ClaimRepository;
import com.campustrace.repository.FoundItemRepository;
import com.campustrace.repository.LostItemRepository;
import com.campustrace.repository.UserRepository;
import com.campustrace.service.PopulateService;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final UserRepository userRepository;
    private final LostItemRepository lostItemRepository;
    private final FoundItemRepository foundItemRepository;
    private final ClaimRepository claimRepository;
    private final MongoTemplate mongoTemplate;
    private final PopulateService populateService;

    public AdminController(
            UserRepository userRepository,
            LostItemRepository lostItemRepository,
            FoundItemRepository foundItemRepository,
            ClaimRepository claimRepository,
            MongoTemplate mongoTemplate,
            PopulateService populateService
    ) {
        this.userRepository = userRepository;
        this.lostItemRepository = lostItemRepository;
        this.foundItemRepository = foundItemRepository;
        this.claimRepository = claimRepository;
        this.mongoTemplate = mongoTemplate;
        this.populateService = populateService;
    }

    @GetMapping("/stats")
    public ResponseEntity<Map<String, Object>> getDashboardStats() {
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("users", Map.of("total", userRepository.countByRole("student")));
        res.put("lostItems", Map.of(
                "total", lostItemRepository.count(),
                "active", lostItemRepository.countByStatus("active"),
                "returned", lostItemRepository.countByStatus("returned")
        ));
        res.put("foundItems", Map.of(
                "total", foundItemRepository.count(),
                "available", foundItemRepository.countByStatus("available"),
                "returned", foundItemRepository.countByStatus("returned")
        ));
        res.put("claims", Map.of(
                "pending", claimRepository.countByStatus("pending"),
                "approved", claimRepository.countByStatus("approved"),
                "rejected", claimRepository.countByStatus("rejected")
        ));
        return ResponseEntity.ok(res);
    }

    @GetMapping("/users")
    public ResponseEntity<Map<String, Object>> getAllUsers(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int limit,
            @RequestParam(required = false) String search
    ) {
        Query query = new Query();
        if (search != null && !search.isBlank()) {
            String escaped = Pattern.quote(search.trim());
            query.addCriteria(new Criteria().orOperator(
                    Criteria.where("name").regex(escaped, "i"),
                    Criteria.where("email").regex(escaped, "i"),
                    Criteria.where("studentId").regex(escaped, "i")
            ));
        }

        int safePage = Math.max(page, 1);
        int safeLimit = Math.max(limit, 1);
        long total = mongoTemplate.count(query, User.class);

        query.with(Sort.by(Sort.Direction.DESC, "createdAt"))
                .skip((long) (safePage - 1) * safeLimit)
                .limit(safeLimit);

        List<User> users = mongoTemplate.find(query, User.class);
        int pages = (int) Math.ceil((double) total / safeLimit);

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("users", users);
        res.put("total", total);
        res.put("page", safePage);
        res.put("pages", pages);
        return ResponseEntity.ok(res);
    }

    @PutMapping("/users/{id}/role")
    public ResponseEntity<User> updateUserRole(
            @PathVariable String id,
            @RequestBody Map<String, String> body
    ) {
        String role = body.get("role");
        if (!"student".equals(role) && !"admin".equals(role)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid role");
        }

        User user = userRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found"));

        user.setRole(role);
        return ResponseEntity.ok(userRepository.save(user));
    }

    @DeleteMapping("/users/{id}")
    public ResponseEntity<Map<String, String>> deleteUser(@PathVariable String id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found"));

        if ("admin".equals(user.getRole())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Cannot delete admin users");
        }

        userRepository.delete(user);
        return ResponseEntity.ok(Map.of("message", "User deleted successfully"));
    }

    @GetMapping("/activity")
    public ResponseEntity<Map<String, Object>> getRecentActivity() {
        Query latestFive = new Query()
                .with(Sort.by(Sort.Direction.DESC, "createdAt"))
                .limit(5);

        List<LostItem> recentLost = mongoTemplate.find(latestFive, LostItem.class);
        List<FoundItem> recentFound = mongoTemplate.find(latestFive, FoundItem.class);
        List<Claim> recentClaims = mongoTemplate.find(latestFive, Claim.class);

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("recentLost", populateService.populateLostItems(recentLost, true));
        res.put("recentFound", populateService.populateFoundItems(recentFound, true));
        res.put("recentClaims", populateService.populateClaims(recentClaims, true, true, true));
        return ResponseEntity.ok(res);
    }
}