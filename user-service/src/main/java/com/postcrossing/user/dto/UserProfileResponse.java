package com.postcrossing.user.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * DTO for user profile response
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserProfileResponse {

    private Long id;
    private Long userId;
    private String firstName;
    private String lastName;
    private String country;
    private String city;
    private String address;
    private String postalCode;
    private String bio;
    private LocalDateTime memberSince;
    private Integer totalSent;
    private Integer totalReceived;
    private String profileImageUrl;
    private LocalDateTime updatedAt;
}
