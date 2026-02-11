package com.postcrossing.user.service;

import com.postcrossing.user.dto.UserProfileRequest;
import com.postcrossing.user.dto.UserProfileResponse;
import com.postcrossing.user.model.UserProfile;
import com.postcrossing.user.repository.UserProfileRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Service for user profile operations
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class UserProfileService {

    private final UserProfileRepository userProfileRepository;

    /**
     * Create a new user profile
     */
    @Transactional
    public UserProfileResponse createProfile(Long userId, UserProfileRequest request) {
        log.info("Creating profile for user ID: {}", userId);

        // Check if profile already exists
        if (userProfileRepository.existsByUserId(userId)) {
            throw new RuntimeException("Profile already exists for user ID: " + userId);
        }

        UserProfile profile = UserProfile.builder()
                .userId(userId)
                .firstName(request.getFirstName())
                .lastName(request.getLastName())
                .country(request.getCountry())
                .city(request.getCity())
                .address(request.getAddress())
                .postalCode(request.getPostalCode())
                .bio(request.getBio())
                .profileImageUrl(request.getProfileImageUrl())
                .totalSent(0)
                .totalReceived(0)
                .build();

        UserProfile savedProfile = userProfileRepository.save(profile);
        log.info("Profile created successfully for user ID: {}", userId);

        return mapToResponse(savedProfile);
    }

    /**
     * Get user profile by user ID
     */
    @Transactional(readOnly = true)
    public UserProfileResponse getProfileByUserId(Long userId) {
        log.info("Fetching profile for user ID: {}", userId);

        UserProfile profile = userProfileRepository.findByUserId(userId)
                .orElseThrow(() -> new RuntimeException("Profile not found for user ID: " + userId));

        return mapToResponse(profile);
    }

    /**
     * Update user profile
     */
    @Transactional
    public UserProfileResponse updateProfile(Long userId, UserProfileRequest request) {
        log.info("Updating profile for user ID: {}", userId);

        UserProfile profile = userProfileRepository.findByUserId(userId)
                .orElseThrow(() -> new RuntimeException("Profile not found for user ID: " + userId));

        // Update fields
        profile.setFirstName(request.getFirstName());
        profile.setLastName(request.getLastName());
        profile.setCountry(request.getCountry());
        profile.setCity(request.getCity());
        profile.setAddress(request.getAddress());
        profile.setPostalCode(request.getPostalCode());
        profile.setBio(request.getBio());
        profile.setProfileImageUrl(request.getProfileImageUrl());

        UserProfile updatedProfile = userProfileRepository.save(profile);
        log.info("Profile updated successfully for user ID: {}", userId);

        return mapToResponse(updatedProfile);
    }

    /**
     * Delete user profile
     */
    @Transactional
    public void deleteProfile(Long userId) {
        log.info("Deleting profile for user ID: {}", userId);

        if (!userProfileRepository.existsByUserId(userId)) {
            throw new RuntimeException("Profile not found for user ID: " + userId);
        }

        userProfileRepository.deleteByUserId(userId);
        log.info("Profile deleted successfully for user ID: {}", userId);
    }

    /**
     * Get all user profiles (admin only)
     */
    @Transactional(readOnly = true)
    public List<UserProfileResponse> getAllProfiles() {
        log.info("Fetching all user profiles");

        return userProfileRepository.findAll().stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    /**
     * Map UserProfile entity to UserProfileResponse DTO
     */
    private UserProfileResponse mapToResponse(UserProfile profile) {
        return UserProfileResponse.builder()
                .id(profile.getId())
                .userId(profile.getUserId())
                .firstName(profile.getFirstName())
                .lastName(profile.getLastName())
                .country(profile.getCountry())
                .city(profile.getCity())
                .address(profile.getAddress())
                .postalCode(profile.getPostalCode())
                .bio(profile.getBio())
                .memberSince(profile.getMemberSince())
                .totalSent(profile.getTotalSent())
                .totalReceived(profile.getTotalReceived())
                .profileImageUrl(profile.getProfileImageUrl())
                .updatedAt(profile.getUpdatedAt())
                .build();
    }
}
