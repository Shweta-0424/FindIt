package com.campustrace.repository;

import com.campustrace.model.User;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

public interface UserRepository extends MongoRepository<User, String> {
    Optional<User> findByEmail(String email);
    Optional<User> findByStudentId(String studentId);
    long countByRole(String role);
}
