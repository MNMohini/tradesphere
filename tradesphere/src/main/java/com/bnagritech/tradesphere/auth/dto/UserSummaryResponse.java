package com.bnagritech.tradesphere.auth.dto;

import com.bnagritech.tradesphere.common.enums.UserRole;
import com.bnagritech.tradesphere.common.enums.UserStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/** One row in a user list. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class UserSummaryResponse {

    private String id;
    private String userName;
    private String fullName;
    private String phoneNumber;
    private String profileImageUrl;
    private UserRole role;
    private String email;
    private String managerId;
    // Display name of the manager (null if the manager no longer exists)
    private String managerName;
    private UserStatus status;
    private Instant lastLoginAt;
}
