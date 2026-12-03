package com.bnagritech.tradesphere.warehouse.service.impl;

import com.bnagritech.tradesphere.auth.model.User;
import com.bnagritech.tradesphere.distributor.model.Distributor;
import com.bnagritech.tradesphere.distributor.repository.DistributorRepository;
import com.bnagritech.tradesphere.warehouse.dto.WarehouseRequest;
import com.bnagritech.tradesphere.warehouse.dto.WarehouseResponse;
import com.bnagritech.tradesphere.warehouse.model.Warehouse;
import com.bnagritech.tradesphere.warehouse.repository.WarehouseRepository;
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
class WarehouseServiceImplTest {

    @Mock
    private WarehouseRepository warehouseRepository;

    @Mock
    private DistributorRepository distributorRepository;

    private WarehouseServiceImpl service;
    private User admin;

    @BeforeEach
    void setUp() {
        service = new WarehouseServiceImpl(warehouseRepository, distributorRepository);
        admin = User.builder().id("admin-1").userName("admin").build();
    }

    @Test
    void createStoresWarehouseWithItsDistributors() {
        when(distributorRepository.findByDistributorId("DST-001")).thenReturn(Optional.of(Distributor.builder().build()));
        when(warehouseRepository.save(any(Warehouse.class))).thenAnswer(inv -> inv.getArgument(0));

        WarehouseResponse response = service.createWarehouse(WarehouseRequest.builder()
                .warehouseId("wh-01")
                .warehouseName("  Central Store  ")
                .address("  Plot 7, Industrial Area ")
                .associatedDistributors(List.of("dst-001", "DST-001"))
                .build(), admin);

        assertEquals("WH-01", response.getWarehouseId());
        assertEquals("Central Store", response.getWarehouseName());
        assertEquals("Plot 7, Industrial Area", response.getAddress());
        assertEquals(List.of("DST-001"), response.getAssociatedDistributors());
    }

    @Test
    void unknownDistributorIsRejected() {
        when(distributorRepository.findByDistributorId("DST-404")).thenReturn(Optional.empty());

        ResponseStatusException e = assertThrows(ResponseStatusException.class, () ->
                service.createWarehouse(WarehouseRequest.builder().warehouseId("WH-02")
                        .warehouseName("North").associatedDistributors(List.of("DST-404")).build(), admin));

        assertEquals(HttpStatus.BAD_REQUEST, e.getStatusCode());
        verify(warehouseRepository, never()).save(any());
    }

    @Test
    void duplicateWarehouseIdIsRejected() {
        when(warehouseRepository.existsByWarehouseId("WH-01")).thenReturn(true);

        ResponseStatusException e = assertThrows(ResponseStatusException.class, () ->
                service.createWarehouse(WarehouseRequest.builder().warehouseId("WH-01")
                        .warehouseName("Central").build(), admin));

        assertEquals(HttpStatus.CONFLICT, e.getStatusCode());
        verify(warehouseRepository, never()).save(any());
    }

    @Test
    void duplicateWarehouseNameIgnoringCaseIsRejected() {
        when(warehouseRepository.existsByWarehouseNameIgnoreCase("central")).thenReturn(true);

        ResponseStatusException e = assertThrows(ResponseStatusException.class, () ->
                service.createWarehouse(WarehouseRequest.builder().warehouseId("WH-03")
                        .warehouseName("central").build(), admin));

        assertEquals(HttpStatus.CONFLICT, e.getStatusCode());
    }

    @Test
    void updateChangesNameAndDistributorsButNotTheId() {
        Warehouse existing = Warehouse.builder().id("doc-1").warehouseId("WH-01")
                .warehouseName("Central").associatedDistributors(List.of()).build();
        when(warehouseRepository.findByWarehouseId("WH-01")).thenReturn(Optional.of(existing));
        when(distributorRepository.findByDistributorId("DST-002")).thenReturn(Optional.of(Distributor.builder().build()));
        when(warehouseRepository.save(any(Warehouse.class))).thenAnswer(inv -> inv.getArgument(0));

        WarehouseResponse response = service.updateWarehouse("WH-01", WarehouseRequest.builder()
                .warehouseName("Central Store").associatedDistributors(List.of("DST-002")).build(), admin);

        assertEquals("Central Store", response.getWarehouseName());
        assertEquals(List.of("DST-002"), response.getAssociatedDistributors());
        assertEquals("WH-01", response.getWarehouseId());
    }

    @Test
    void changingTheWarehouseIdIsRejected() {
        Warehouse existing = Warehouse.builder().id("doc-1").warehouseId("WH-01")
                .warehouseName("Central").build();
        when(warehouseRepository.findByWarehouseId("WH-01")).thenReturn(Optional.of(existing));

        assertThrows(ResponseStatusException.class, () ->
                service.updateWarehouse("WH-01", WarehouseRequest.builder()
                        .warehouseId("WH-99").warehouseName("Central").build(), admin));
        verify(warehouseRepository, never()).save(any());
    }

    @Test
    void unknownWarehouseIsNotFound() {
        when(warehouseRepository.findByWarehouseId("NOPE")).thenReturn(Optional.empty());

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.getWarehouseById("nope"));

        assertEquals(HttpStatus.NOT_FOUND, e.getStatusCode());
    }
}
