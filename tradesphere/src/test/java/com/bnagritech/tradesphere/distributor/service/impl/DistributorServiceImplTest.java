package com.bnagritech.tradesphere.distributor.service.impl;

import com.bnagritech.tradesphere.auth.model.User;
import com.bnagritech.tradesphere.distributor.dto.DistributorRequest;
import com.bnagritech.tradesphere.distributor.dto.DistributorResponse;
import com.bnagritech.tradesphere.distributor.model.Distributor;
import com.bnagritech.tradesphere.distributor.repository.DistributorRepository;
import com.bnagritech.tradesphere.outlet.model.Outlet;
import com.bnagritech.tradesphere.outlet.repository.OutletRepository;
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
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DistributorServiceImplTest {

    @Mock
    private DistributorRepository distributorRepository;

    @Mock
    private OutletRepository outletRepository;

    private DistributorServiceImpl service;
    private User admin;

    @BeforeEach
    void setUp() {
        service = new DistributorServiceImpl(distributorRepository, outletRepository);
        admin = User.builder().id("admin-1").userName("admin").build();
    }

    @Test
    void createStoresDistributorWithItsOutlets() {
        when(outletRepository.findByOutletCode("OUT-000001")).thenReturn(Optional.of(Outlet.builder().build()));
        when(outletRepository.findByOutletCode("OUT-000002")).thenReturn(Optional.of(Outlet.builder().build()));
        when(distributorRepository.save(any(Distributor.class))).thenAnswer(inv -> inv.getArgument(0));

        DistributorResponse response = service.createDistributor(DistributorRequest.builder()
                .distributorId("dst-001")
                .distributorName("  Shree Traders  ")
                .address("  12 Market Road  ")
                .associatedOutlets(List.of("OUT-000001", "OUT-000002", "OUT-000001"))
                .build(), admin);

        assertEquals("DST-001", response.getDistributorId());
        assertEquals("Shree Traders", response.getDistributorName());
        assertEquals("12 Market Road", response.getAddress());
        assertEquals(List.of("OUT-000001", "OUT-000002"), response.getAssociatedOutlets());
    }

    @Test
    void createWithoutOutletsStoresAnEmptyList() {
        when(distributorRepository.save(any(Distributor.class))).thenAnswer(inv -> inv.getArgument(0));

        DistributorResponse response = service.createDistributor(DistributorRequest.builder()
                .distributorId("DST-002").distributorName("Gupta Agencies").build(), admin);

        assertEquals(List.of(), response.getAssociatedOutlets());
    }

    @Test
    void unknownOutletIsRejected() {
        when(outletRepository.findByOutletCode("OUT-999999")).thenReturn(Optional.empty());

        ResponseStatusException e = assertThrows(ResponseStatusException.class, () ->
                service.createDistributor(DistributorRequest.builder().distributorId("DST-003")
                        .distributorName("Ghost").associatedOutlets(List.of("OUT-999999")).build(), admin));

        assertEquals(HttpStatus.BAD_REQUEST, e.getStatusCode());
        verify(distributorRepository, never()).save(any());
    }

    @Test
    void duplicateDistributorIdIsRejected() {
        when(distributorRepository.existsByDistributorId("DST-001")).thenReturn(true);

        ResponseStatusException e = assertThrows(ResponseStatusException.class, () ->
                service.createDistributor(DistributorRequest.builder().distributorId("DST-001")
                        .distributorName("Shree").build(), admin));

        assertEquals(HttpStatus.CONFLICT, e.getStatusCode());
        verify(distributorRepository, never()).save(any());
    }

    @Test
    void duplicateDistributorNameIgnoringCaseIsRejected() {
        when(distributorRepository.existsByDistributorNameIgnoreCase("shree")).thenReturn(true);

        ResponseStatusException e = assertThrows(ResponseStatusException.class, () ->
                service.createDistributor(DistributorRequest.builder().distributorId("DST-004")
                        .distributorName("shree").build(), admin));

        assertEquals(HttpStatus.CONFLICT, e.getStatusCode());
    }

    @Test
    void updateChangesNameAddressAndOutletsButNotTheId() {
        Distributor existing = Distributor.builder().id("doc-1").distributorId("DST-001")
                .distributorName("Shree").address("Old address").associatedOutlets(List.of("OUT-000001")).build();
        when(distributorRepository.findByDistributorId("DST-001")).thenReturn(Optional.of(existing));
        when(outletRepository.findByOutletCode("OUT-000005")).thenReturn(Optional.of(Outlet.builder().build()));
        when(distributorRepository.save(any(Distributor.class))).thenAnswer(inv -> inv.getArgument(0));

        DistributorResponse response = service.updateDistributor("DST-001", DistributorRequest.builder()
                .distributorName("Shree Traders").address("New address")
                .associatedOutlets(List.of("OUT-000005")).build(), admin);

        assertEquals("Shree Traders", response.getDistributorName());
        assertEquals("New address", response.getAddress());
        assertEquals(List.of("OUT-000005"), response.getAssociatedOutlets());
        assertEquals("DST-001", response.getDistributorId());
    }

    @Test
    void updateWithoutAddressOrOutletsKeepsThemAsTheyWere() {
        Distributor existing = Distributor.builder().id("doc-1").distributorId("DST-001")
                .distributorName("Shree").address("Keep me").associatedOutlets(List.of("OUT-000001")).build();
        when(distributorRepository.findByDistributorId("DST-001")).thenReturn(Optional.of(existing));
        when(distributorRepository.save(any(Distributor.class))).thenAnswer(inv -> inv.getArgument(0));

        DistributorResponse response = service.updateDistributor("DST-001",
                DistributorRequest.builder().distributorName("Shree").build(), admin);

        assertEquals("Keep me", response.getAddress());
        assertEquals(List.of("OUT-000001"), response.getAssociatedOutlets());
    }

    @Test
    void changingTheDistributorIdIsRejected() {
        Distributor existing = Distributor.builder().id("doc-1").distributorId("DST-001")
                .distributorName("Shree").build();
        when(distributorRepository.findByDistributorId("DST-001")).thenReturn(Optional.of(existing));

        assertThrows(ResponseStatusException.class, () ->
                service.updateDistributor("DST-001", DistributorRequest.builder()
                        .distributorId("DST-999").distributorName("Shree").build(), admin));
        verify(distributorRepository, never()).save(any());
    }

    @Test
    void unknownDistributorIsNotFound() {
        when(distributorRepository.findByDistributorId("NOPE")).thenReturn(Optional.empty());

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.getDistributorById("nope"));

        assertEquals(HttpStatus.NOT_FOUND, e.getStatusCode());
    }

    @Test
    void createRejectsAnOutletAlreadyServedByAnotherDistributor() {
        when(outletRepository.findByOutletCode("OUT-000001")).thenReturn(Optional.of(Outlet.builder().build()));
        when(distributorRepository.findByAssociatedOutletsIn(List.of("OUT-000001"))).thenReturn(List.of(
                Distributor.builder().id("doc-2").distributorId("DST-002")
                        .associatedOutlets(List.of("OUT-000001")).build()));

        ResponseStatusException e = assertThrows(ResponseStatusException.class, () ->
                service.createDistributor(DistributorRequest.builder().distributorId("DST-001")
                        .distributorName("Shree").associatedOutlets(List.of("OUT-000001")).build(), admin));

        assertEquals(HttpStatus.CONFLICT, e.getStatusCode());
        assertTrue(e.getReason().contains("OUT-000001 (with distributor DST-002)"));
        verify(distributorRepository, never()).save(any());
    }

    @Test
    void updateKeepingItsOwnOutletsDoesNotRunTheOwnershipCheck() {
        Distributor existing = Distributor.builder().id("doc-1").distributorId("DST-001")
                .distributorName("Shree").associatedOutlets(List.of("OUT-000001")).build();
        when(distributorRepository.findByDistributorId("DST-001")).thenReturn(Optional.of(existing));
        when(outletRepository.findByOutletCode("OUT-000001")).thenReturn(Optional.of(Outlet.builder().build()));
        when(distributorRepository.save(any(Distributor.class))).thenAnswer(inv -> inv.getArgument(0));

        DistributorResponse response = service.updateDistributor("DST-001", DistributorRequest.builder()
                .distributorName("Shree Traders").associatedOutlets(List.of("OUT-000001")).build(), admin);

        assertEquals(List.of("OUT-000001"), response.getAssociatedOutlets());
        verify(distributorRepository, never()).findByAssociatedOutletsIn(any());
    }

    @Test
    void updateRejectsAddingAnOutletServedByAnotherDistributor() {
        Distributor existing = Distributor.builder().id("doc-1").distributorId("DST-001")
                .distributorName("Shree").associatedOutlets(List.of("OUT-000001")).build();
        when(distributorRepository.findByDistributorId("DST-001")).thenReturn(Optional.of(existing));
        when(outletRepository.findByOutletCode("OUT-000001")).thenReturn(Optional.of(Outlet.builder().build()));
        when(outletRepository.findByOutletCode("OUT-000005")).thenReturn(Optional.of(Outlet.builder().build()));
        when(distributorRepository.findByAssociatedOutletsIn(List.of("OUT-000005"))).thenReturn(List.of(
                Distributor.builder().id("doc-2").distributorId("DST-002")
                        .associatedOutlets(List.of("OUT-000005")).build()));

        ResponseStatusException e = assertThrows(ResponseStatusException.class, () ->
                service.updateDistributor("DST-001", DistributorRequest.builder().distributorName("Shree")
                        .associatedOutlets(List.of("OUT-000001", "OUT-000005")).build(), admin));

        assertEquals(HttpStatus.CONFLICT, e.getStatusCode());
        verify(distributorRepository, never()).save(any());
    }
}
