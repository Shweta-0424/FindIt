package com.campustrace.service;

import com.campustrace.model.Claim;
import com.campustrace.model.FoundItem;
import com.campustrace.model.LostItem;
import com.campustrace.model.User;
import com.campustrace.repository.FoundItemRepository;
import com.campustrace.repository.LostItemRepository;
import com.campustrace.repository.UserRepository;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class PopulateService {

    private final UserRepository userRepository;
    private final LostItemRepository lostItemRepository;
    private final FoundItemRepository foundItemRepository;

    public PopulateService(
            UserRepository userRepository,
            LostItemRepository lostItemRepository,
            FoundItemRepository foundItemRepository
    ) {
        this.userRepository = userRepository;
        this.lostItemRepository = lostItemRepository;
        this.foundItemRepository = foundItemRepository;
    }

    public Map<String, Object> userSummaryFull(User user) {
        if (user == null) return null;
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("_id", user.getId());
        map.put("name", user.getName());
        map.put("email", user.getEmail());
        map.put("studentId", user.getStudentId());
        return map;
    }

    public Map<String, Object> userSummaryName(User user) {
        if (user == null) return null;
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("_id", user.getId());
        map.put("name", user.getName());
        return map;
    }

    public List<Map<String, Object>> populateLostItems(List<LostItem> items, boolean nameOnly) {
        Set<String> userIds = items.stream()
                .map(LostItem::getOwnerId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<String, User> userMap = fetchUsers(userIds);
        return items.stream()
                .map(item -> toLostItemResponse(item, userMap.get(item.getOwnerId()), nameOnly))
                .toList();
    }

    public Map<String, Object> populateLostItem(LostItem item) {
        User owner = item.getOwnerId() != null ? userRepository.findById(item.getOwnerId()).orElse(null) : null;
        return toLostItemResponse(item, owner, false);
    }

    private Map<String, Object> toLostItemResponse(LostItem item, User owner, boolean nameOnly) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("_id", item.getId());
        map.put("itemName", item.getItemName());
        map.put("category", item.getCategory());
        map.put("description", item.getDescription());
        map.put("image", item.getImage());
        map.put("location", item.getLocation());
        map.put("dateLost", item.getDateLost());
        map.put("status", item.getStatus());
        map.put("ownerId", nameOnly ? userSummaryName(owner) : userSummaryFull(owner));
        map.put("createdAt", item.getCreatedAt());
        map.put("updatedAt", item.getUpdatedAt());
        return map;
    }

    public List<Map<String, Object>> populateFoundItems(List<FoundItem> items, boolean nameOnly) {
        Set<String> userIds = items.stream()
                .map(FoundItem::getFinderId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<String, User> userMap = fetchUsers(userIds);
        return items.stream()
                .map(item -> toFoundItemResponse(item, userMap.get(item.getFinderId()), nameOnly))
                .toList();
    }

    public Map<String, Object> populateFoundItem(FoundItem item) {
        User finder = item.getFinderId() != null ? userRepository.findById(item.getFinderId()).orElse(null) : null;
        return toFoundItemResponse(item, finder, false);
    }

    private Map<String, Object> toFoundItemResponse(FoundItem item, User finder, boolean nameOnly) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("_id", item.getId());
        map.put("itemName", item.getItemName());
        map.put("category", item.getCategory());
        map.put("description", item.getDescription());
        map.put("image", item.getImage());
        map.put("foundLocation", item.getFoundLocation());
        map.put("dateFound", item.getDateFound());
        map.put("status", item.getStatus());
        map.put("finderId", nameOnly ? userSummaryName(finder) : userSummaryFull(finder));
        map.put("createdAt", item.getCreatedAt());
        map.put("updatedAt", item.getUpdatedAt());
        return map;
    }

    public List<Map<String, Object>> populateClaims(
            List<Claim> claims,
            boolean populateUser,
            boolean userNameOnly,
            boolean itemNameOnly
    ) {
        Map<String, User> userMap = populateUser
                ? fetchUsers(claims.stream().map(Claim::getUserId).filter(Objects::nonNull).collect(Collectors.toSet()))
                : Map.of();

        Set<String> lostIds = claims.stream()
                .filter(c -> "LostItem".equals(c.getItemType()) && c.getItemId() != null)
                .map(Claim::getItemId)
                .collect(Collectors.toSet());
        Set<String> foundIds = claims.stream()
                .filter(c -> "FoundItem".equals(c.getItemType()) && c.getItemId() != null)
                .map(Claim::getItemId)
                .collect(Collectors.toSet());

        Map<String, LostItem> lostMap = lostIds.isEmpty() ? Map.of()
                : lostItemRepository.findAllById(lostIds).stream()
                        .collect(Collectors.toMap(LostItem::getId, Function.identity()));
        Map<String, FoundItem> foundMap = foundIds.isEmpty() ? Map.of()
                : foundItemRepository.findAllById(foundIds).stream()
                        .collect(Collectors.toMap(FoundItem::getId, Function.identity()));

        List<Map<String, Object>> result = new ArrayList<>();
        for (Claim claim : claims) {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("_id", claim.getId());
            map.put("itemType", claim.getItemType());
            map.put("claimReason", claim.getClaimReason());
            map.put("proofDetails", claim.getProofDetails());
            map.put("studentIdProvided", claim.getStudentIdProvided());
            map.put("status", claim.getStatus());
            map.put("adminResponse", claim.getAdminResponse());
            map.put("reviewedBy", claim.getReviewedBy());
            map.put("reviewedAt", claim.getReviewedAt());
            map.put("createdAt", claim.getCreatedAt());
            map.put("updatedAt", claim.getUpdatedAt());

            if (populateUser) {
                User u = userMap.get(claim.getUserId());
                map.put("userId", userNameOnly ? userSummaryName(u) : userSummaryFull(u));
            } else {
                map.put("userId", claim.getUserId());
            }

            map.put("itemId", buildItemSummary(claim, lostMap, foundMap, itemNameOnly));
            result.add(map);
        }
        return result;
    }

    private Map<String, Object> buildItemSummary(
            Claim claim,
            Map<String, LostItem> lostMap,
            Map<String, FoundItem> foundMap,
            boolean nameOnly
    ) {
        if ("LostItem".equals(claim.getItemType())) {
            LostItem item = lostMap.get(claim.getItemId());
            if (item == null) return null;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("_id", item.getId());
            m.put("itemName", item.getItemName());
            if (!nameOnly) {
                m.put("category", item.getCategory());
                m.put("image", item.getImage());
                m.put("status", item.getStatus());
            }
            return m;
        } else if ("FoundItem".equals(claim.getItemType())) {
            FoundItem item = foundMap.get(claim.getItemId());
            if (item == null) return null;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("_id", item.getId());
            m.put("itemName", item.getItemName());
            if (!nameOnly) {
                m.put("category", item.getCategory());
                m.put("image", item.getImage());
                m.put("status", item.getStatus());
            }
            return m;
        }
        return null;
    }

    private Map<String, User> fetchUsers(Set<String> ids) {
        if (ids.isEmpty()) return Map.of();
        return userRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
    }
}