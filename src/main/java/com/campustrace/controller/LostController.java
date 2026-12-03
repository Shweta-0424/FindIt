package com.campustrace.controller;

import com.campustrace.exception.ApiException;
import com.campustrace.model.ImageData;
import com.campustrace.model.LostItem;
import com.campustrace.repository.LostItemRepository;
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
@RequestMapping("/api/lost")
public class LostController {

    private final LostItemRepository lostItemRepository;
    private final MongoTemplate mongoTemplate;
    private final CloudinaryService cloudinaryService;
    private final PopulateService populateService;

    public LostController(
            LostItemRepository lostItemRepository,
            MongoTemplate mongoTemplate,
            CloudinaryService cloudinaryService,
            PopulateService populateService
    ) {
        this.lostItemRepository = lostItemRepository;
        this.mongoTemplate = mongoTemplate;
        this.cloudinaryService = cloudinaryService;
        this.populateService = populateService;
    }

    @GetMapping("/my")
    public ResponseEntity<List<LostItem>> getMyLostItems(@AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(lostItemRepository.findByOwnerIdOrderByCreatedAtDesc(principal.getId()));
    }

    @GetMapping
    public ResponseEntity<Map<String, Object>> getLostItems(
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
            query.addCriteria(Criteria.where("location").regex(Pattern.quote(location.trim()), "i"));
        }

        int safePage = Math.max(page, 1);
        int safeLimit = Math.max(limit, 1);
        long total = mongoTemplate.count(query, LostItem.class);

        query.with(Sort.by(Sort.Direction.DESC, "createdAt"))
                .skip((long) (safePage - 1) * safeLimit)
                .limit(safeLimit);

        List<LostItem> items = mongoTemplate.find(query, LostItem.class);
        int pages = (int) Math.ceil((double) total / safeLimit);

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("items", populateService.populateLostItems(items, false));
        res.put("total", total);
        res.put("page", safePage);
        res.put("pages", pages);
        return ResponseEntity.ok(res);
    }

    @GetMapping("/{id}")
    public ResponseEntity<Map<String, Object>> getLostItemById(@PathVariable String id) {
        LostItem item = lostItemRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Lost item not found"));
        return ResponseEntity.ok(populateService.populateLostItem(item));
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<LostItem> createLostItemMultipart(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) String itemName,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String description,
            @RequestParam(required = false) String location,
            @RequestParam(required = false) String dateLost,
            @RequestParam(value = "image", required = false) MultipartFile image
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(doCreate(principal.getId(), itemName, category, description, location, dateLost, image));
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<LostItem> createLostItemJson(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestBody Map<String, String> body
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(doCreate(
                principal.getId(),
                body.get("itemName"),
                body.get("category"),
                body.get("description"),
                body.get("location"),
                body.get("dateLost"),
                null
        ));
    }

    @PutMapping(value = "/{id}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<LostItem> updateLostItemMultipart(
            @PathVariable String id,
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) String itemName,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String description,
            @RequestParam(required = false) String location,
            @RequestParam(required = false) String dateLost,
            @RequestParam(required = false) String status,
            @RequestParam(value = "image", required = false) MultipartFile image
    ) {
        return ResponseEntity.ok(
                doUpdate(id, principal, itemName, category, description, location, dateLost, status, image));
    }

    @PutMapping(value = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<LostItem> updateLostItemJson(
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
                body.get("location"),
                body.get("dateLost"),
                body.get("status"),
                null
        ));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Map<String, String>> deleteLostItem(
            @PathVariable String id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        LostItem item = lostItemRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Lost item not found"));

        if (!item.getOwnerId().equals(principal.getId()) && !"admin".equals(principal.getRole())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Not authorized to delete this item");
        }

        if (item.getImage() != null && !item.getImage().getPublicId().isBlank()) {
            cloudinaryService.deleteImage(item.getImage().getPublicId());
        }

        lostItemRepository.delete(item);
        return ResponseEntity.ok(Map.of("message", "Lost item removed successfully"));
    }

    private LostItem doCreate(
            String ownerId,
            String itemName,
            String category,
            String description,
            String location,
            String dateLost,
            MultipartFile image
    ) {
        if (isBlank(itemName) || isBlank(category) || isBlank(description) || isBlank(location) || isBlank(dateLost)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Please fill in all required fields");
        }
        if (!ItemConstants.CATEGORIES.contains(category.trim())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid category");
        }

        ImageData imageData = cloudinaryService.uploadImage(image);

        LostItem item = new LostItem();
        item.setItemName(itemName.trim());
        item.setCategory(category.trim());
        item.setDescription(description.trim());
        item.setImage(imageData);
        item.setLocation(location.trim());
        item.setDateLost(DateParser.parseDate(dateLost, "dateLost"));
        item.setStatus("active");
        item.setOwnerId(ownerId);

        return lostItemRepository.save(item);
    }

    private LostItem doUpdate(
            String id,
            UserPrincipal principal,
            String itemName,
            String category,
            String description,
            String location,
            String dateLost,
            String status,
            MultipartFile image
    ) {
        LostItem item = lostItemRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Lost item not found"));

        if (!item.getOwnerId().equals(principal.getId()) && !"admin".equals(principal.getRole())) {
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
        if (!isBlank(location)) item.setLocation(location.trim());
        if (!isBlank(dateLost)) item.setDateLost(DateParser.parseDate(dateLost, "dateLost"));
        if (!isBlank(status)) {
            if (!ItemConstants.LOST_STATUSES.contains(status.trim())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid status");
            }
            item.setStatus(status.trim());
        }

        return lostItemRepository.save(item);
    }

    private boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
