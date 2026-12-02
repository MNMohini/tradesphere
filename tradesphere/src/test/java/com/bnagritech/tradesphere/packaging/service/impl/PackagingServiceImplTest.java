package com.bnagritech.tradesphere.packaging.service.impl;

import com.bnagritech.tradesphere.auth.model.User;
import com.bnagritech.tradesphere.packaging.dto.PackagingRequest;
import com.bnagritech.tradesphere.packaging.dto.PackagingResponse;
import com.bnagritech.tradesphere.packaging.model.Packaging;
import com.bnagritech.tradesphere.packaging.repository.PackagingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PackagingServiceImplTest {

    @Mock
    private PackagingRepository packagingRepository;

    private PackagingServiceImpl service;
    private User admin;

    @BeforeEach
    void setUp() {
        service = new PackagingServiceImpl(packagingRepository);
        admin = User.builder().id("admin-1").userName("admin").build();
    }

    @Test
    void createTrimsTheName() {
        when(packagingRepository.save(any(Packaging.class))).thenAnswer(inv -> inv.getArgument(0));

        PackagingResponse response = service.createPackaging(
                PackagingRequest.builder().name("  Pouch 500 g ").build(), admin);

        assertEquals("Pouch 500 g", response.getName());
        assertEquals("admin", response.getCreatedBy());
    }

    @Test
    void duplicateNameIgnoringCaseIsRejected() {
        when(packagingRepository.existsByNameIgnoreCase("bottle")).thenReturn(true);

        ResponseStatusException e = assertThrows(ResponseStatusException.class, () ->
                service.createPackaging(PackagingRequest.builder().name("bottle").build(), admin));

        assertEquals(HttpStatus.CONFLICT, e.getStatusCode());
        verify(packagingRepository, never()).save(any());
    }

    @Test
    void updateChangesTheName() {
        Packaging existing = Packaging.builder().id("pk-1").name("Bag").build();
        when(packagingRepository.findById("pk-1")).thenReturn(Optional.of(existing));
        when(packagingRepository.save(any(Packaging.class))).thenAnswer(inv -> inv.getArgument(0));

        PackagingResponse response = service.updatePackaging("pk-1",
                PackagingRequest.builder().name("Sack").build(), admin);

        assertEquals("Sack", response.getName());
        assertEquals("pk-1", response.getId());
    }

    @Test
    void unknownIdIsNotFound() {
        when(packagingRepository.findById("missing")).thenReturn(Optional.empty());

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.getPackagingById("missing"));

        assertEquals(HttpStatus.NOT_FOUND, e.getStatusCode());
    }

    @Test
    void listIsSortedByName() {
        when(packagingRepository.findAll()).thenReturn(List.of(
                Packaging.builder().id("2").name("Tin").build(),
                Packaging.builder().id("1").name("Box").build()));

        List<PackagingResponse> items = service.getPackagings();

        assertEquals("Box", items.get(0).getName());
        assertEquals("Tin", items.get(1).getName());
    }
}
