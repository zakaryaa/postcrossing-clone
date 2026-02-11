package com.postcrossing.user.controller;

import com.postcrossing.user.dto.UserProfileRequest;
import com.postcrossing.user.dto.UserProfileResponse;
import com.postcrossing.user.service.UserProfileService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * REST controller for user profile operations
 */
@RestController
@RequestMapping("/users")
@RequiredArgsConstructor
@Slf4j
public class UserProfileController {

    private final UserProfileService userProfileService;

    /**
     * Create user profile
     * POST /users/profile
     */
    @PostMapping("/profile")
    public ResponseEntity<?> createProfile(
            @RequestHeader("X-User-Id") Long userId,
            @Valid @RequestBody UserProfileRequest request) {
        try {
            log.info("Create profile request received for user ID: {}", userId);
            UserProfileResponse response = userProfileService.createProfile(userId, request);
            return ResponseEntity.status(HttpStatus.CREATED).body(response);
        } catch (RuntimeException e) {
            log.error("Failed to create profile: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(new ErrorResponse(e.getMessage()));
        }
    }

    /**
     * Get user profile by user ID
     * GET /users/profile/{userId}
     */
    @GetMapping("/profile/{userId}")
    public ResponseEntity<?> getProfile(
            @PathVariable Long userId,
            @RequestHeader("X-User-Id") Long requestingUserId,
            @RequestHeader(value = "X-User-Roles", required = false) String roles) {
        try {
            log.info("Get profile request for user ID: {} by user ID: {}", userId, requestingUserId);

            // Authorization: Users can only access their own profile unless they are admin
            if (!userId.equals(requestingUserId) && !isAdmin(roles)) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN)
                        .body(new ErrorResponse("Access denied: You can only access your own profile"));
            }

            UserProfileResponse response = userProfileService.getProfileByUserId(userId);
            return ResponseEntity.ok(response);
        } catch (RuntimeException e) {
            log.error("Failed to get profile: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(new ErrorResponse(e.getMessage()));
        }
    }

    /**
     * Update user profile
     * PUT /users/profile/{userId}
     */
    @PutMapping("/profile/{userId}")
    public ResponseEntity<?> updateProfile(
            @PathVariable Long userId,
            @RequestHeader("X-User-Id") Long requestingUserId,
            @Valid @RequestBody UserProfileRequest request) {
        try {
            log.info("Update profile request for user ID: {} by user ID: {}", userId, requestingUserId);

            // Authorization: Users can only update their own profile
            if (!userId.equals(requestingUserId)) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN)
                        .body(new ErrorResponse("Access denied: You can only update your own profile"));
            }

            UserProfileResponse response = userProfileService.updateProfile(userId, request);
            return ResponseEntity.ok(response);
        } catch (RuntimeException e) {
            log.error("Failed to update profile: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(new ErrorResponse(e.getMessage()));
        }
    }

    /**
     * Delete user profile
     * DELETE /users/profile/{userId}
     */
    @DeleteMapping("/profile/{userId}")
    public ResponseEntity<?> deleteProfile(
            @PathVariable Long userId,
            @RequestHeader("X-User-Id") Long requestingUserId,
            @RequestHeader(value = "X-User-Roles", required = false) String roles) {
        try {
            log.info("Delete profile request for user ID: {} by user ID: {}", userId, requestingUserId);

            // Authorization: Users can delete their own profile, or admin can delete any profile
            if (!userId.equals(requestingUserId) && !isAdmin(roles)) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN)
                        .body(new ErrorResponse("Access denied: You can only delete your own profile"));
            }

            userProfileService.deleteProfile(userId);
            return ResponseEntity.ok(new SuccessResponse("Profile deleted successfully"));
        } catch (RuntimeException e) {
            log.error("Failed to delete profile: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(new ErrorResponse(e.getMessage()));
        }
    }

    /**
     * Get all user profiles (admin only)
     * GET /users
     */
    @GetMapping
    public ResponseEntity<?> getAllProfiles(
            @RequestHeader(value = "X-User-Roles", required = false) String roles) {
        try {
            log.info("Get all profiles request received");

            // Authorization: Only admins can get all profiles
            if (!isAdmin(roles)) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN)
                        .body(new ErrorResponse("Access denied: Admin role required"));
            }

            List<UserProfileResponse> profiles = userProfileService.getAllProfiles();
            return ResponseEntity.ok(profiles);
        } catch (Exception e) {
            log.error("Failed to get all profiles: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(new ErrorResponse("Failed to retrieve profiles"));
        }
    }

    /**
     * Health check endpoint
     * GET /users/health
     */
    @GetMapping("/health")
    public ResponseEntity<String> health() {
        return ResponseEntity.ok("User Service is running");
    }

    /**
     * Check if user has admin role
     */
    private boolean isAdmin(String roles) {
        return roles != null && roles.contains("ROLE_ADMIN");
    }

    /**
     * Simple error response class
     */
    private record ErrorResponse(String message) {
    }

    /**
     * Simple success response class
     */
    private record SuccessResponse(String message) {
    }
}
