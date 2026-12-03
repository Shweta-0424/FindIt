package com.campustrace.controller;

import com.campustrace.exception.ApiException;
import com.campustrace.model.FoundItem;
import com.campustrace.model.ImageData;
import com.campustrace.repository.FoundItemRepository;
import com.campustrace.security.UserPrincipal;
import com.campustrace.service.CloudinaryService;
import com.campustrace.service.DateParser;
import com.campustrace.service.ItemConstants;
import com.campustrace.service.PopulateService;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.TextCriteria;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

@RestController
@RequestMapping("/api/found")
public class FoundController {

    private final FoundItemRepository foundItemRepository;
    private final MongoTemplate mongoTemplate;
    private final CloudinaryService cloudinaryService;
    private final PopulateService populateService;

    public FoundController(
            FoundItemRepository foundItemRepository,
            MongoTemplate mongoTemplate,
            CloudinaryService cloudinaryService,
            PopulateService populateService
    ) {
        this.foundItemRepository = foundItemRepository;
        this.mongoTemplate = mongoTemplate;
        this.cloudinaryService = cloudinaryService;
        this.populateService = populateService;
    }

    @GetMapping("/my")
    public ResponseEntity<List<FoundItem>> getMyFoundItems(@AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(foundItemRepository.findByFinderIdOrderByCreatedAtDesc(principal.getId()));
    }

    @GetMapping
    public ResponseEntity<Map<String, Object>> getFoundItems(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String location,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "12") int limit
    ) {
        Query query = new Query();
        if (search != null && !search.isBlank()) {
            query.addCriteria(TextCriteria.forDefaultLanguage().matching(search.trim()));
        }
        if (category != null && !category.isBlank()) {
            query.addCriteria(Criteria.where("category").is(category.trim()));
        }
        if (status != null && !status.isBlank()) {
            query.addCriteria(Criteria.where("status").is(status.trim()));
        }
        if (location != null && !location.isBlank()) {
            query.addCriteria(Criteria.where("foundLocation").regex(Pattern.quote(location.trim()), "i"));
        }

        int safePage = Math.max(page, 1);
        int safeLimit = Math.max(limit, 1);
        long total = mongoTemplate.count(query, FoundItem.class);

        query.with(Sort.by(Sort.Direction.DESC, "createdAt"))
                .skip((long) (safePage - 1) * safeLimit)
                .limit(safeLimit);

        List<FoundItem> items = mongoTemplate.find(query, FoundItem.class);
        int pages = (int) Math.ceil((double) total / safeLimit);

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("items", populateService.populateFoundItems(items, false));
        res.put("total", total);
        res.put("page", safePage);
        res.put("pages", pages);
        return ResponseEntity.ok(res);
    }

    @GetMapping("/{id}")
    public ResponseEntity<Map<String, Object>> getFoundItemById(@PathVariable String id) {
        FoundItem item = foundItemRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Found item not found"));
        return ResponseEntity.ok(populateService.populateFoundItem(item));
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<FoundItem> createFoundItemMultipart(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) String itemName,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String description,
            @RequestParam(required = false) String foundLocation,
            @RequestParam(required = false) String dateFound,
            @RequestParam(value = "image", required = false) MultipartFile image
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(doCreate(principal.getId(), itemName, category, description, foundLocation, dateFound, image));
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<FoundItem> createFoundItemJson(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestBody Map<String, String> body
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(doCreate(
                principal.getId(),
                body.get("itemName"),
                body.get("category"),
                body.get("description"),
                body.get("foundLocation"),
                body.get("dateFound"),
                null
        ));
    }

    @PutMapping(value = "/{id}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<FoundItem> updateFoundItemMultipart(
            @PathVariable String id,
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) String itemName,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String description,
            @RequestParam(required = false) String foundLocation,
            @RequestParam(required = false) String dateFound,
            @RequestParam(required = false) String status,
            @RequestParam(value = "image", required = false) MultipartFile image
    ) {
        return ResponseEntity.ok(
                doUpdate(id, principal, itemName, category, description, foundLocation, dateFound, status, image));
    }

    @PutMapping(value = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<FoundItem> updateFoundItemJson(
            @PathVariable String id,
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestBody Map<String, String> body
    ) {
        return ResponseEntity.ok(doUpdate(
                id,
                principal,
                body.get("itemName"),
                body.get("category"),
                body.get("description"),
                body.get("foundLocation"),
                body.get("dateFound"),
                body.get("status"),
                null
        ));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Map<String, String>> deleteFoundItem(
            @PathVariable String id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        FoundItem item = foundItemRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Found item not found"));

        if (!item.getFinderId().equals(principal.getId()) && !"admin".equals(principal.getRole())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Not authorized to delete this item");
        }

        if (item.getImage() != null && !item.getImage().getPublicId().isBlank()) {
            cloudinaryService.deleteImage(item.getImage().getPublicId());
        }

        foundItemRepository.delete(item);
        return ResponseEntity.ok(Map.of("message", "Found item removed successfully"));
    }

    private FoundItem doCreate(
            String finderId,
            String itemName,
            String category,
            String description,
            String foundLocation,
            String dateFound,
            MultipartFile image
    ) {
        if (isBlank(itemName) || isBlank(category) || isBlank(description) || isBlank(foundLocation) || isBlank(dateFound)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Please fill in all required fields");
        }
        if (!ItemConstants.CATEGORIES.contains(category.trim())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid category");
        }

        ImageData imageData = cloudinaryService.uploadImage(image);

        FoundItem item = new FoundItem();
        item.setItemName(itemName.trim());
        item.setCategory(category.trim());
        item.setDescription(description.trim());
        item.setImage(imageData);
        item.setFoundLocation(foundLocation.trim());
        item.setDateFound(DateParser.parseDate(dateFound, "dateFound"));
        item.setStatus("available");
        item.setFinderId(finderId);

        return foundItemRepository.save(item);
    }

    private FoundItem doUpdate(
            String id,
            UserPrincipal principal,
            String itemName,
            String category,
            String description,
            String foundLocation,
            String dateFound,
            String status,
            MultipartFile image
    ) {
        FoundItem item = foundItemRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Found item not found"));

        if (!item.getFinderId().equals(principal.getId()) && !"admin".equals(principal.getRole())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Not authorized to update this item");
        }

        if (image != null && !image.isEmpty()) {
            if (item.getImage() != null && !item.getImage().getPublicId().isBlank()) {
                cloudinaryService.deleteImage(item.getImage().getPublicId());
            }
            item.setImage(cloudinaryService.uploadImage(image));
        }

        if (!isBlank(itemName)) item.setItemName(itemName.trim());
        if (!isBlank(category)) {
            if (!ItemConstants.CATEGORIES.contains(category.trim())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid category");
            }
            item.setCategory(category.trim());
        }
        if (!isBlank(description)) item.setDescription(description.trim());
        if (!isBlank(foundLocation)) item.setFoundLocation(foundLocation.trim());
        if (!isBlank(dateFound)) item.setDateFound(DateParser.parseDate(dateFound, "dateFound"));
        if (!isBlank(status)) {
            if (!ItemConstants.FOUND_STATUSES.contains(status.trim())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid status");
            }
            item.setStatus(status.trim());
        }

        return foundItemRepository.save(item);
    }

    private boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
