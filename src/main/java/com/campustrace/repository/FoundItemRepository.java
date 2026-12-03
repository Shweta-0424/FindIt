package com.campustrace.repository;

import com.campustrace.model.FoundItem;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface FoundItemRepository extends MongoRepository<FoundItem, String> {
    List<FoundItem> findByFinderIdOrderByCreatedAtDesc(String finderId);
    long countByStatus(String status);
}
