package com.bnagritech.tradesphere.auth.service.impl;

import com.bnagritech.tradesphere.auth.dto.UpdateProfileRequest;
import com.bnagritech.tradesphere.auth.model.User;
import com.bnagritech.tradesphere.auth.repository.UserRepository;
import com.bnagritech.tradesphere.auth.service.UserService;
import com.bnagritech.tradesphere.common.enums.UserRole;
import com.bnagritech.tradesphere.imagekit.dto.MediaFolder;
import com.bnagritech.tradesphere.imagekit.dto.MediaRef;
import com.bnagritech.tradesphere.imagekit.service.ImageKitService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceImplTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private UserService userService;

    @Mock
    private ImageKitService imageKitService;

    @InjectMocks
    private AuthServiceImpl authService;

    @Test
    void newProfilePictureIsLinkedToTheUserAndTheOldOneIsRemovedAfterSave() {
        User user = userWithPicture(MediaRef.builder().fileId("old-file").url("https://ik.test/old.jpg").build());
        MediaRef uploaded = MediaRef.builder().fileId("new-file").url("https://ik.test/new.jpg").build();
        when(userRepository.findById("u-1")).thenReturn(Optional.of(user));
        when(imageKitService.verifyUploadedFile("new-file", MediaFolder.PROFILE_PICTURE, "u-1")).thenReturn(uploaded);
        when(userRepository.save(user)).thenReturn(user);

        authService.updateMyProfile(UpdateProfileRequest.builder().profileImageFileId("new-file").build(), user);

        assertEquals("new-file", user.getProfileImage().getFileId());
        assertEquals("https://ik.test/new.jpg", user.getProfileImageUrl());
        verify(imageKitService).delete("old-file");
    }

    @Test
    void rejectedPictureLeavesTheUserUnchanged() {
        User user = userWithPicture(MediaRef.builder().fileId("old-file").url("https://ik.test/old.jpg").build());
        when(userRepository.findById("u-1")).thenReturn(Optional.of(user));
        when(imageKitService.verifyUploadedFile(anyString(), any(), anyString()))
                .thenThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST, "File is not in the PROFILE_PICTURE folder"));

        assertThrows(ResponseStatusException.class, () ->
                authService.updateMyProfile(UpdateProfileRequest.builder().profileImageFileId("bad-file").build(), user));

        assertEquals("old-file", user.getProfileImage().getFileId());
        assertEquals("https://ik.test/old.jpg", user.getProfileImageUrl());
        verify(userRepository, never()).save(any());
        verify(imageKitService, never()).delete(anyString());
    }

    @Test
    void sendingTheSamePictureAgainDoesNotDeleteIt() {
        User user = userWithPicture(MediaRef.builder().fileId("same-file").url("https://ik.test/same.jpg").build());
        MediaRef uploaded = MediaRef.builder().fileId("same-file").url("https://ik.test/same.jpg").build();
        when(userRepository.findById("u-1")).thenReturn(Optional.of(user));
        when(imageKitService.verifyUploadedFile("same-file", MediaFolder.PROFILE_PICTURE, "u-1")).thenReturn(uploaded);
        when(userRepository.save(user)).thenReturn(user);

        authService.updateMyProfile(UpdateProfileRequest.builder().profileImageFileId("same-file").build(), user);

        verify(imageKitService, never()).delete(anyString());
    }

    @Test
    void failedDeleteOfTheOldPictureDoesNotFailTheUpdate() {
        User user = userWithPicture(MediaRef.builder().fileId("old-file").url("https://ik.test/old.jpg").build());
        MediaRef uploaded = MediaRef.builder().fileId("new-file").url("https://ik.test/new.jpg").build();
        when(userRepository.findById("u-1")).thenReturn(Optional.of(user));
        when(imageKitService.verifyUploadedFile("new-file", MediaFolder.PROFILE_PICTURE, "u-1")).thenReturn(uploaded);
        when(userRepository.save(user)).thenReturn(user);
        doThrow(new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Could not delete the image"))
                .when(imageKitService).delete("old-file");

        authService.updateMyProfile(UpdateProfileRequest.builder().profileImageFileId("new-file").build(), user);

        assertEquals("new-file", user.getProfileImage().getFileId());
        verify(userRepository).save(user);
    }

    private static User userWithPicture(MediaRef picture) {
        return User.builder()
                .id("u-1")
                .userName("rep1")
                .fullName("Sales Rep")
                .role(UserRole.SALES_REPRESENTATIVE)
                .profileImage(picture)
                .profileImageUrl(picture.getUrl())
                .build();
    }
}
