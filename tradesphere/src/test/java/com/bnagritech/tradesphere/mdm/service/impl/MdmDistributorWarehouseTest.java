package com.bnagritech.tradesphere.mdm.service.impl;

import com.bnagritech.tradesphere.auth.model.User;
import com.bnagritech.tradesphere.beat.repository.BeatRepository;
import com.bnagritech.tradesphere.beat.service.BeatService;
import com.bnagritech.tradesphere.auth.repository.UserRepository;
import com.bnagritech.tradesphere.auth.service.UserService;
import com.bnagritech.tradesphere.common.enums.OutletStatus;
import com.bnagritech.tradesphere.common.enums.UserRole;
import com.bnagritech.tradesphere.common.enums.UserStatus;
import com.bnagritech.tradesphere.distributor.dto.DistributorRequest;
import com.bnagritech.tradesphere.distributor.model.Distributor;
import com.bnagritech.tradesphere.distributor.repository.DistributorRepository;
import com.bnagritech.tradesphere.distributor.service.DistributorService;
import com.bnagritech.tradesphere.mdm.dto.MdmRowResult;
import com.bnagritech.tradesphere.mdm.dto.MdmUploadResponse;
import com.bnagritech.tradesphere.outlet.model.Outlet;
import com.bnagritech.tradesphere.outlet.repository.OutletRepository;
import com.bnagritech.tradesphere.outlet.service.OutletService;
import com.bnagritech.tradesphere.product.repository.ProductRepository;
import com.bnagritech.tradesphere.product.service.ProductService;
import com.bnagritech.tradesphere.territory.repository.TerritoryRepository;
import com.bnagritech.tradesphere.warehouse.dto.WarehouseRequest;
import com.bnagritech.tradesphere.warehouse.repository.WarehouseRepository;
import com.bnagritech.tradesphere.warehouse.service.WarehouseService;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MdmDistributorWarehouseTest {

    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private static final List<String> DISTRIBUTOR_HEADERS = List.of(
            "distributorId", "distributorName", "address", "associatedOutlets");
    private static final List<String> WAREHOUSE_HEADERS = List.of(
            "warehouseId", "warehouseName", "address", "associatedDistributors");

    @Mock private OutletService outletService;
    @Mock private OutletRepository outletRepository;
    @Mock private UserService userService;
    @Mock private UserRepository userRepository;
    @Mock private ProductService productService;
    @Mock private ProductRepository productRepository;
    @Mock private BeatService beatService;
    @Mock private BeatRepository beatRepository;
    @Mock private TerritoryRepository territoryRepository;
    @Mock private DistributorService distributorService;
    @Mock private DistributorRepository distributorRepository;
    @Mock private WarehouseService warehouseService;
    @Mock private WarehouseRepository warehouseRepository;

    private MdmServiceImpl service;
    private User admin;

    @BeforeEach
    void setUp() {
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        service = new MdmServiceImpl(outletService, outletRepository, userService, userRepository,
                productService, productRepository, beatService, beatRepository, territoryRepository, validator,
                distributorService, distributorRepository, warehouseService, warehouseRepository);
        admin = User.builder().id("admin-1").userName("admin").role(UserRole.ADMIN)
                .status(UserStatus.ACTIVE).build();
    }

    // ---- distributors ----

    @Test
    void distributorDryRunChecksRowsAndSavesNothing() throws IOException {
        when(outletRepository.findByOutletCode("OUT-000001")).thenReturn(Optional.of(activeOutlet()));

        MdmUploadResponse response = service.upload("DISTRIBUTOR",
                xlsx(DISTRIBUTOR_HEADERS, distributorRow("dst-001", "Shree Traders", "OUT-000001")), true, admin);

        assertEquals("DISTRIBUTOR", response.getEntity());
        assertEquals(MdmRowResult.Status.VALID, response.getRows().get(0).getStatus());
        assertEquals("DST-001", response.getRows().get(0).getKey());
        // The one-distributor-per-outlet rule is checked through the service, but nothing is saved
        verify(distributorService).requireOutletsAvailable("DST-001", List.of("OUT-000001"));
        verify(distributorService, never()).createDistributor(any(DistributorRequest.class), any(User.class));
    }

    @Test
    void outletGivenToTwoDistributorsInOneFileIsRejectedInDryRun() throws IOException {
        when(outletRepository.findByOutletCode("OUT-000001")).thenReturn(Optional.of(activeOutlet()));

        MdmUploadResponse response = service.upload("DISTRIBUTOR",
                xlsx(DISTRIBUTOR_HEADERS,
                        distributorRow("DST-001", "Shree Traders", "OUT-000001"),
                        distributorRow("DST-002", "Gupta Agencies", "OUT-000001")), true, admin);

        assertEquals(MdmRowResult.Status.VALID, response.getRows().get(0).getStatus());
        assertEquals(MdmRowResult.Status.INVALID, response.getRows().get(1).getStatus());
        assertTrue(response.getRows().get(1).getMessage().contains("already given to distributor DST-001"));
        verify(distributorService, never()).createDistributor(any(DistributorRequest.class), any(User.class));
    }

    @Test
    void distributorImportGoesThroughTheDistributorService() throws IOException {
        MdmUploadResponse response = service.upload("DISTRIBUTOR",
                xlsx(DISTRIBUTOR_HEADERS, distributorRow("DST-001", "Shree Traders", "OUT-000001")), false, admin);

        assertEquals(MdmRowResult.Status.CREATED, response.getRows().get(0).getStatus());
        verify(distributorService).createDistributor(any(DistributorRequest.class), eq(admin));
    }

    @Test
    void distributorWithUnknownOutletIsRejectedInDryRun() throws IOException {
        when(outletRepository.findByOutletCode("OUT-999999")).thenReturn(Optional.empty());

        MdmUploadResponse response = service.upload("DISTRIBUTOR",
                xlsx(DISTRIBUTOR_HEADERS, distributorRow("DST-002", "Gupta Agencies", "OUT-999999")), true, admin);

        assertEquals(MdmRowResult.Status.INVALID, response.getRows().get(0).getStatus());
        assertTrue(response.getRows().get(0).getMessage().contains("Outlet not found: OUT-999999"));
        verifyNoInteractions(distributorService);
    }

    @Test
    void distributorWithExistingIdIsRejectedInDryRun() throws IOException {
        when(distributorRepository.existsByDistributorId("DST-001")).thenReturn(true);

        MdmUploadResponse response = service.upload("DISTRIBUTOR",
                xlsx(DISTRIBUTOR_HEADERS, distributorRow("DST-001", "Shree Traders", "")), true, admin);

        assertEquals(MdmRowResult.Status.INVALID, response.getRows().get(0).getStatus());
        assertTrue(response.getRows().get(0).getMessage().contains("Distributor ID already exists"));
    }

    @Test
    void distributorWithoutIdIsRejected() throws IOException {
        MdmUploadResponse response = service.upload("DISTRIBUTOR",
                xlsx(DISTRIBUTOR_HEADERS, distributorRow("", "Shree Traders", "")), true, admin);

        assertEquals(MdmRowResult.Status.INVALID, response.getRows().get(0).getStatus());
        verifyNoInteractions(distributorService);
    }

    @Test
    void distributorUploadIsAdminOnly() throws IOException {
        User rep = User.builder().id("rep-1").userName("rep").role(UserRole.SALES_REPRESENTATIVE)
                .status(UserStatus.ACTIVE).build();
        MockMultipartFile file = xlsx(DISTRIBUTOR_HEADERS, distributorRow("DST-001", "Shree Traders", ""));

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.upload("DISTRIBUTOR", file, true, rep));

        assertEquals(HttpStatus.FORBIDDEN, e.getStatusCode());
        verifyNoInteractions(distributorService, distributorRepository);
    }

    // ---- warehouses ----

    @Test
    void warehouseDryRunChecksDistributorsAndSavesNothing() throws IOException {
        when(distributorRepository.findByDistributorId("DST-001"))
                .thenReturn(Optional.of(Distributor.builder().distributorId("DST-001").build()));

        MdmUploadResponse response = service.upload("WAREHOUSE",
                xlsx(WAREHOUSE_HEADERS, warehouseRow("wh-01", "Central Store", "dst-001")), true, admin);

        assertEquals(MdmRowResult.Status.VALID, response.getRows().get(0).getStatus());
        assertEquals("WH-01", response.getRows().get(0).getKey());
        verifyNoInteractions(warehouseService);
    }

    @Test
    void warehouseImportGoesThroughTheWarehouseService() throws IOException {
        MdmUploadResponse response = service.upload("WAREHOUSE",
                xlsx(WAREHOUSE_HEADERS, warehouseRow("WH-01", "Central Store", "DST-001")), false, admin);

        assertEquals(MdmRowResult.Status.CREATED, response.getRows().get(0).getStatus());
        verify(warehouseService).createWarehouse(any(WarehouseRequest.class), eq(admin));
    }

    @Test
    void warehouseWithUnknownDistributorIsRejectedInDryRun() throws IOException {
        when(distributorRepository.findByDistributorId("DST-404")).thenReturn(Optional.empty());

        MdmUploadResponse response = service.upload("WAREHOUSE",
                xlsx(WAREHOUSE_HEADERS, warehouseRow("WH-02", "North Store", "DST-404")), true, admin);

        assertEquals(MdmRowResult.Status.INVALID, response.getRows().get(0).getStatus());
        assertTrue(response.getRows().get(0).getMessage().contains("Distributor not found: DST-404"));
        verifyNoInteractions(warehouseService);
    }

    @Test
    void warehouseUploadIsAdminOnly() throws IOException {
        User rep = User.builder().id("rep-1").userName("rep").role(UserRole.SALES_REPRESENTATIVE)
                .status(UserStatus.ACTIVE).build();
        MockMultipartFile file = xlsx(WAREHOUSE_HEADERS, warehouseRow("WH-01", "Central Store", ""));

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.upload("WAREHOUSE", file, false, rep));

        assertEquals(HttpStatus.FORBIDDEN, e.getStatusCode());
        verifyNoInteractions(warehouseService, warehouseRepository);
    }

    // ---- templates ----

    @Test
    void distributorAndWarehouseTemplatesHaveTheRightColumns() throws IOException {
        assertTemplateColumns("DISTRIBUTOR", DISTRIBUTOR_HEADERS);
        assertTemplateColumns("WAREHOUSE", WAREHOUSE_HEADERS);
    }

    private void assertTemplateColumns(String entity, List<String> expected) throws IOException {
        byte[] bytes = service.buildTemplate(entity, admin);
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            Sheet data = workbook.getSheet("Data");
            Row header = data.getRow(0);
            for (int c = 0; c < expected.size(); c++) {
                assertEquals(expected.get(c), header.getCell(c).getStringCellValue());
            }
            assertEquals(expected.size(), header.getLastCellNum());
            assertTrue(data.getLastRowNum() == 0, "template must have no sample rows");
        }
    }

    // ---- helpers ----

    private Outlet activeOutlet() {
        return Outlet.builder().id("outlet-doc-1").outletCode("OUT-000001").name("Sharma Store")
                .status(OutletStatus.ACTIVE).build();
    }

    private Map<String, String> distributorRow(String id, String name, String outlets) {
        Map<String, String> row = new HashMap<>();
        row.put("distributorId", id);
        row.put("distributorName", name);
        row.put("address", "12 Market Road");
        row.put("associatedOutlets", outlets);
        return row;
    }

    private Map<String, String> warehouseRow(String id, String name, String distributors) {
        Map<String, String> row = new HashMap<>();
        row.put("warehouseId", id);
        row.put("warehouseName", name);
        row.put("address", "Plot 7");
        row.put("associatedDistributors", distributors);
        return row;
    }

    private MockMultipartFile xlsx(List<String> headers, Map<String, String>... rows) throws IOException {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Data");
            Row header = sheet.createRow(0);
            for (int c = 0; c < headers.size(); c++) {
                header.createCell(c).setCellValue(headers.get(c));
            }
            int r = 1;
            for (Map<String, String> values : rows) {
                Row row = sheet.createRow(r++);
                for (int c = 0; c < headers.size(); c++) {
                    String value = values.get(headers.get(c));
                    if (value != null && !value.isEmpty()) {
                        row.createCell(c).setCellValue(value);
                    }
                }
            }
            workbook.write(out);
            return new MockMultipartFile("file", "upload.xlsx", XLSX, out.toByteArray());
        }
    }
}
