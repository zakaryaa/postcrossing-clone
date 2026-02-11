package com.postcrossing.user.repository;

import com.postcrossing.user.model.UserProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Repository interface for UserProfile entity
 */
@Repository
public interface UserProfileRepository extends JpaRepository<UserProfile, Long> {

    /**
     * Find user profile by user ID
     * @param userId the user ID from auth service
     * @return Optional containing the profile if found
     */
    Optional<UserProfile> findByUserId(Long userId);

    /**
     * Check if profile exists for user ID
     * @param userId the user ID
     * @return true if profile exists
     */
    boolean existsByUserId(Long userId);

    /**
     * Delete profile by user ID
     * @param userId the user ID
     */
    void deleteByUserId(Long userId);
}
