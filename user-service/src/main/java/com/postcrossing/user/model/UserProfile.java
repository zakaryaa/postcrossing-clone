package com.postcrossing.user.model;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * UserProfile entity representing a user's postcrossing profile
 */
@Entity
@Table(name = "user_profiles", indexes = {
    @Index(name = "idx_user_id", columnList = "user_id", unique = true)
})
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserProfile {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @Column(name = "user_id", nullable = false, unique = true)
    private Long userId;

    @NotBlank
    @Size(max = 100)
    @Column(name = "first_name", nullable = false)
    private String firstName;

    @NotBlank
    @Size(max = 100)
    @Column(name = "last_name", nullable = false)
    private String lastName;

    @NotBlank
    @Size(max = 100)
    @Column(nullable = false)
    private String country;

    @Size(max = 100)
    @Column
    private String city;

    @Size(max = 255)
    @Column
    private String address;

    @Size(max = 20)
    @Column(name = "postal_code")
    private String postalCode;

    @Size(max = 500)
    @Column(columnDefinition = "TEXT")
    private String bio;

    @Column(name = "member_since", nullable = false, updatable = false)
    private LocalDateTime memberSince;

    @Column(name = "total_sent", nullable = false)
    @Builder.Default
    private Integer totalSent = 0;

    @Column(name = "total_received", nullable = false)
    @Builder.Default
    private Integer totalReceived = 0;

    @Size(max = 255)
    @Column(name = "profile_image_url")
    private String profileImageUrl;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        memberSince = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
