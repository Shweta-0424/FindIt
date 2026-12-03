package com.campustrace.repository;

import com.campustrace.model.Claim;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ClaimRepository extends MongoRepository<Claim, String> {
    List<Claim> findByUserIdOrderByCreatedAtDesc(String userId);
    Optional<Claim> findFirstByItemIdAndUserIdAndStatusIn(String itemId, String userId, Collection<String> statuses);
    long countByStatus(String status);
}
