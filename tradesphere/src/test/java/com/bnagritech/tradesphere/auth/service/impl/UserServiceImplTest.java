package com.bnagritech.tradesphere.auth.service.impl;

import com.bnagritech.tradesphere.auth.model.User;
import com.bnagritech.tradesphere.auth.repository.LoginHistoryRepository;
import com.bnagritech.tradesphere.auth.repository.RefreshTokenRepository;
import com.bnagritech.tradesphere.auth.repository.UserRepository;
import com.bnagritech.tradesphere.auth.service.EmailService;
import com.bnagritech.tradesphere.common.enums.UserRole;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceImplTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private RefreshTokenRepository refreshTokenRepository;
    @Mock
    private LoginHistoryRepository loginHistoryRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private EmailService emailService;

    @InjectMocks
    private UserServiceImpl userService;

    @Test
    void profileResolvesManagerStoredAsUsername() {
        User manager = User.builder()
                .id("manager-id")
                .userName("akhand")
                .fullName("Akhand Upadhyay")
                .role(UserRole.AREA_MANAGER)
                .build();
        User employee = User.builder()
                .id("employee-id")
                .userName("sales-rep")
                .managerUsername("akhand")
                .build();
        when(userRepository.findById("akhand")).thenReturn(Optional.empty());
        when(userRepository.findByUserName("akhand")).thenReturn(Optional.of(manager));

        var response = userService.toResponse(employee);

        assertEquals("Akhand Upadhyay", response.getManagerName());
        assertEquals(UserRole.AREA_MANAGER, response.getManagerRole());
    }

    @Test
    void profileResolvesManagerStoredAsMongoId() {
        User manager = User.builder()
                .id("6b0542add0d21dcd427ea8a0")
                .userName("akhand")
                .fullName("Akhand Upadhyay")
                .role(UserRole.AREA_MANAGER)
                .build();
        User employee = User.builder()
                .id("employee-id")
                .userName("sales-rep")
                .managerUsername(manager.getId())
                .build();
        when(userRepository.findById(manager.getId())).thenReturn(Optional.of(manager));

        var response = userService.toResponse(employee);

        assertEquals("Akhand Upadhyay", response.getManagerName());
        assertEquals(UserRole.AREA_MANAGER, response.getManagerRole());
    }

    @Test
    void teamListShowsManagerNameForEachMemberAndNoNameWhenManagerIsGone() {
        User manager = User.builder()
                .id("manager-id")
                .userName("akhand")
                .fullName("Akhand Upadhyay")
                .role(UserRole.AREA_MANAGER)
                .build();
        // path holds the ancestor ids; the last one is the direct manager's id (set the same way on create/assign)
        User managedById = User.builder().id("rep-1").userName("rep-one").managerUsername("manager-id")
                .path(List.of("manager-id")).build();
        User managedByUserName = User.builder().id("rep-2").userName("rep-two").managerUsername("akhand")
                .path(List.of("manager-id")).build();
        User managerGone = User.builder().id("rep-3").userName("rep-three").managerUsername("deleted-id")
                .path(List.of("deleted-id")).build();
        User actor = User.builder().id("actor-id").userName("actor").role(UserRole.AREA_MANAGER).build();
        when(userRepository.findByManagerUsername("actor")).thenReturn(List.of(managedById, managedByUserName, managerGone));
        when(userRepository.findAllById(any())).thenReturn(List.of(manager));
        when(userRepository.findByUserNameIn(any())).thenReturn(List.of(manager));

        var team = userService.getMyTeam(actor);

        assertEquals("manager-id", team.get(0).getManagerId());
        assertEquals("Akhand Upadhyay", team.get(0).getManagerName());
        assertEquals("Akhand Upadhyay", team.get(1).getManagerName());
        assertNull(team.get(2).getManagerName());
    }
}
