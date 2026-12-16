package com.bnagritech.tradesphere.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** A user changes their own details. Only the fields that are sent (not null) are changed. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class UpdateProfileRequest {

    @Size(max = 100)
    private String fullName;

    @Email(message = "email is not valid")
    @Size(max = 150)
    private String email;

    private String phoneNumber;

    // Legacy: a plain URL, not checked against ImageKit. Prefer profileImageFileId.
    @Size(max = 500)
    private String profileImageUrl;

    // fileId of a picture uploaded with POST /api/media/upload?folder=PROFILE_PICTURE
    private String profileImageFileId;
}
