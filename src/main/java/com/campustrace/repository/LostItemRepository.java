package com.campustrace.repository;

import com.campustrace.model.LostItem;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface LostItemRepository extends MongoRepository<LostItem, String> {
    List<LostItem> findByOwnerIdOrderByCreatedAtDesc(String ownerId);
    long countByStatus(String status);
}
