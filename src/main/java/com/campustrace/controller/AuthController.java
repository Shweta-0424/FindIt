package com.campustrace.controller;

import com.campustrace.exception.ApiException;
import com.campustrace.model.User;
import com.campustrace.repository.UserRepository;
import com.campustrace.security.JwtService;
import com.campustrace.security.UserPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private static final Pattern EMAIL_PATTERN = Pattern.compile("\\S+@\\S+\\.\\S+");

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthController(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    @PostMapping("/register")
    public ResponseEntity<Map<String, Object>> register(@RequestBody Map<String, String> body) {
        String name = trimOrNull(body.get("name"));
        String email = trimOrNull(body.get("email"));
        String studentId = trimOrNull(body.get("studentId"));
        String password = body.get("password");

        if (isBlank(name) || isBlank(email) || isBlank(studentId) || isBlank(password)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Please fill in all fields");
        }

        email = email.toLowerCase();
        if (!EMAIL_PATTERN.matcher(email).matches()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Please enter a valid email");
        }
        if (password.length() < 6) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Password must be at least 6 characters");
        }

        if (userRepository.findByEmail(email).isPresent()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Email already registered");
        }
        if (userRepository.findByStudentId(studentId).isPresent()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Student ID already registered");
        }

        User user = new User();
        user.setName(name);
        user.setEmail(email);
        user.setStudentId(studentId);
        user.setPassword(passwordEncoder.encode(password));
        user.setRole("student");

        User saved = userRepository.save(user);
        return ResponseEntity.status(HttpStatus.CREATED).body(authResponse(saved));
    }

    @PostMapping("/login")
    public ResponseEntity<Map<String, Object>> login(@RequestBody Map<String, String> body) {
        String email = trimOrNull(body.get("email"));
        String password = body.get("password");

        if (isBlank(email) || isBlank(password)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Please provide email and password");
        }

        User user = userRepository.findByEmail(email.toLowerCase()).orElse(null);
        if (user == null || !passwordEncoder.matches(password, user.getPassword())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid email or password");
        }

        return ResponseEntity.ok(authResponse(user));
    }

    @GetMapping("/me")
    public ResponseEntity<User> getProfile(@AuthenticationPrincipal UserPrincipal principal) {
        User user = userRepository.findById(principal.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found"));
        return ResponseEntity.ok(user);
    }

    @PutMapping("/me")
    public ResponseEntity<Map<String, Object>> updateProfile(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestBody Map<String, String> body
    ) {
        User user = userRepository.findById(principal.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found"));

        String name = trimOrNull(body.get("name"));
        String studentId = trimOrNull(body.get("studentId"));
        String password = body.get("password");

        if (!isBlank(name)) {
            user.setName(name);
        }
        if (!isBlank(studentId)) {
            user.setStudentId(studentId);
        }
        if (!isBlank(password)) {
            if (password.length() < 6) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Password must be at least 6 characters");
            }
            user.setPassword(passwordEncoder.encode(password));
        }

        User updated = userRepository.save(user);
        return ResponseEntity.ok(authResponse(updated));
    }

    private Map<String, Object> authResponse(User user) {
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("_id", user.getId());
        res.put("name", user.getName());
        res.put("email", user.getEmail());
        res.put("studentId", user.getStudentId());
        res.put("role", user.getRole());
        res.put("token", jwtService.generateToken(user.getId()));
        return res;
    }

    private String trimOrNull(String s) {
        return s != null ? s.trim() : null;
    }

    private boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}