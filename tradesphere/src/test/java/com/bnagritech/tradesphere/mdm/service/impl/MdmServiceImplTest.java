package com.bnagritech.tradesphere.mdm.service.impl;

import com.bnagritech.tradesphere.auth.dto.CreateUserRequest;
import com.bnagritech.tradesphere.beat.dto.BeatsRequest;
import com.bnagritech.tradesphere.beat.repository.BeatRepository;
import com.bnagritech.tradesphere.beat.service.BeatService;
import com.bnagritech.tradesphere.distributor.repository.DistributorRepository;
import com.bnagritech.tradesphere.distributor.service.DistributorService;
import com.bnagritech.tradesphere.warehouse.repository.WarehouseRepository;
import com.bnagritech.tradesphere.warehouse.service.WarehouseService;
import com.bnagritech.tradesphere.outlet.model.Outlet;
import com.bnagritech.tradesphere.product.dto.CreateProductRequest;
import com.bnagritech.tradesphere.product.repository.ProductRepository;
import com.bnagritech.tradesphere.product.service.ProductService;
import com.bnagritech.tradesphere.territory.model.Territory;
import com.bnagritech.tradesphere.territory.repository.TerritoryRepository;
import com.bnagritech.tradesphere.auth.dto.TempPasswordResponse;
import com.bnagritech.tradesphere.auth.model.User;
import com.bnagritech.tradesphere.auth.repository.UserRepository;
import com.bnagritech.tradesphere.auth.service.UserService;
import com.bnagritech.tradesphere.common.enums.UserRole;
import com.bnagritech.tradesphere.common.enums.UserStatus;
import com.bnagritech.tradesphere.mdm.dto.MdmRowResult;
import com.bnagritech.tradesphere.mdm.dto.MdmUploadResponse;
import com.bnagritech.tradesphere.outlet.dto.CreateOutletRequest;
import com.bnagritech.tradesphere.outlet.dto.OutletResponse;
import com.bnagritech.tradesphere.outlet.repository.OutletRepository;
import com.bnagritech.tradesphere.outlet.service.OutletService;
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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MdmServiceImplTest {

    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private static final List<String> OUTLET_HEADERS = List.of(
            "outletCode", "externalCode", "name", "ownerName", "phoneNumber", "alternatePhoneNumber", "email", "gstNumber",
            "type", "grade", "address", "area", "city", "district", "state", "pinCode", "landmark",
            "latitude", "longitude", "accuracyMeters", "territoryId", "beatId", "ignoreDuplicateWarning");

    private static final List<String> USER_HEADERS = List.of(
            "userName", "fullName", "email", "phoneNumber", "role", "managerUserName");

    @Mock
    private OutletService outletService;
    @Mock
    private OutletRepository outletRepository;
    @Mock
    private UserService userService;
    @Mock
    private UserRepository userRepository;
    @Mock
    private ProductService productService;
    @Mock
    private ProductRepository productRepository;
    @Mock
    private BeatService beatService;
    @Mock
    private BeatRepository beatRepository;
    @Mock
    private TerritoryRepository territoryRepository;
    @Mock
    private DistributorService distributorService;
    @Mock
    private DistributorRepository distributorRepository;
    @Mock
    private WarehouseService warehouseService;
    @Mock
    private WarehouseRepository warehouseRepository;

    private Validator validator;
    private MdmServiceImpl service;
    private User admin;

    @BeforeEach
    void setUp() {
        validator = Validation.buildDefaultValidatorFactory().getValidator();
        service = new MdmServiceImpl(outletService, outletRepository, userService, userRepository,
                productService, productRepository, beatService, beatRepository, territoryRepository, validator,
                distributorService, distributorRepository, warehouseService, warehouseRepository);
        admin = User.builder().id("admin-1").userName("admin").role(UserRole.ADMIN)
                .status(UserStatus.ACTIVE).build();
    }

    // ---- access ----

    @Test
    void nonAdminCannotUpload() throws IOException {
        User rep = User.builder().id("rep-1").userName("rep").role(UserRole.SALES_REPRESENTATIVE)
                .status(UserStatus.ACTIVE).build();
        MockMultipartFile file = outletFile(validOutletRow("Sharma Store"));

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.upload("OUTLET", file, true, rep));

        assertEquals(HttpStatus.FORBIDDEN, e.getStatusCode());
        verifyNoInteractions(outletService, outletRepository, userService, userRepository);
    }

    // ---- outlets ----

    @Test
    void outletDryRunChecksRowsAndSavesNothing() throws IOException {
        MockMultipartFile file = outletFile(validOutletRow("Sharma Store"));

        MdmUploadResponse response = service.upload("OUTLET", file, true, admin);

        assertEquals(1, response.getPassed());
        assertEquals(0, response.getFailed());
        assertEquals(MdmRowResult.Status.VALID, response.getRows().get(0).getStatus());
        assertTrue(response.isDryRun());
        verifyNoInteractions(outletService);
    }

    @Test
    void outletImportCreatesThroughTheOutletService() throws IOException {
        MockMultipartFile file = outletFile(validOutletRow("Sharma Store"));
        when(outletService.createOutlet(any(CreateOutletRequest.class), eq(admin)))
                .thenReturn(OutletResponse.builder().outletCode("OUT-000001").build());

        MdmUploadResponse response = service.upload("OUTLET", file, false, admin);

        assertEquals(1, response.getPassed());
        assertEquals(MdmRowResult.Status.CREATED, response.getRows().get(0).getStatus());
        assertEquals("OUT-000001", response.getRows().get(0).getKey());
        verify(outletService).createOutlet(any(CreateOutletRequest.class), eq(admin));
    }

    @Test
    void invalidOutletRowIsRejectedAndNeverSent() throws IOException {
        Map<String, String> row = validOutletRow("");   // name is required
        MockMultipartFile file = outletFile(row);

        MdmUploadResponse response = service.upload("OUTLET", file, false, admin);

        assertEquals(0, response.getPassed());
        assertEquals(1, response.getFailed());
        assertEquals(MdmRowResult.Status.FAILED, response.getRows().get(0).getStatus());
        verifyNoInteractions(outletService);
    }

    @Test
    void badRowDoesNotStopTheRestOfTheFile() throws IOException {
        MockMultipartFile file = outletFile(
                validOutletRow(""),                    // bad
                validOutletRow("Sharma Store"));       // good
        when(outletService.createOutlet(any(CreateOutletRequest.class), eq(admin)))
                .thenReturn(OutletResponse.builder().outletCode("OUT-000002").build());

        MdmUploadResponse response = service.upload("OUTLET", file, false, admin);

        assertEquals(1, response.getPassed());
        assertEquals(1, response.getFailed());
        assertEquals(MdmRowResult.Status.FAILED, response.getRows().get(0).getStatus());
        assertEquals(MdmRowResult.Status.CREATED, response.getRows().get(1).getStatus());
    }

    @Test
    void outletRowWithUnknownTypeIsRejected() throws IOException {
        Map<String, String> row = validOutletRow("Sharma Store");
        row.put("type", "NOT_A_TYPE");

        MdmUploadResponse response = service.upload("OUTLET", outletFile(row), true, admin);

        assertEquals(1, response.getFailed());
        assertTrue(response.getRows().get(0).getMessage().contains("Unknown type"));
    }

    // ---- users ----

    @Test
    void userRowWithAdminRoleIsRejectedInBulk() throws IOException {
        Map<String, String> row = validUserRow("new.admin");
        row.put("role", "ADMIN");
        MockMultipartFile file = xlsx(USER_HEADERS, row);

        MdmUploadResponse response = service.upload("USER", file, true, admin);

        assertEquals(1, response.getFailed());
        assertTrue(response.getRows().get(0).getMessage().contains("ADMIN"));
    }

    @Test
    void userDryRunPassesAValidRowWithoutCreatingIt() throws IOException {
        User manager = User.builder().id("mgr-id").userName("area1").role(UserRole.AREA_MANAGER)
                .status(UserStatus.ACTIVE).build();
        when(userRepository.findByUserName("area1")).thenReturn(Optional.of(manager));

        MdmUploadResponse response = service.upload("USER", xlsx(USER_HEADERS, validUserRow("new.officer")),
                true, admin);

        assertEquals(1, response.getPassed());
        verifyNoInteractions(userService);
    }

    @Test
    void userImportCreatesThroughTheUserServiceAndReturnsPassword() throws IOException {
        User manager = User.builder().id("mgr-id").userName("area1").role(UserRole.AREA_MANAGER)
                .status(UserStatus.ACTIVE).build();
        when(userRepository.findByUserName("area1")).thenReturn(Optional.of(manager));
        when(userService.createUser(any(CreateUserRequest.class)))
                .thenReturn(TempPasswordResponse.builder().temporaryPassword("Temp#123").build());

        MdmUploadResponse response = service.upload("USER", xlsx(USER_HEADERS, validUserRow("new.officer")),
                false, admin);

        MdmRowResult row = response.getRows().get(0);
        assertEquals(MdmRowResult.Status.CREATED, row.getStatus());
        assertEquals("Temp#123", row.getTemporaryPassword());
        verify(userService).createUser(any(CreateUserRequest.class));
    }

    // ---- template ----

    @Test
    void templateHasDataAndInstructionsSheetsAndNoSampleRows() throws IOException {
        byte[] bytes = service.buildTemplate("OUTLET", admin);

        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            assertEquals("Data", workbook.getSheetAt(0).getSheetName());
            assertEquals("Instructions", workbook.getSheetAt(1).getSheetName());
            Sheet data = workbook.getSheetAt(0);
            // outletCode is the first column; externalCode is optional and comes later
            assertEquals("outletCode", data.getRow(0).getCell(0).getStringCellValue());
            assertEquals(0, data.getLastRowNum(), "the template must contain no data rows");
        }
    }

    @Test
    void templateIsOnlyForAdmins() {
        User rep = User.builder().id("rep-1").userName("rep").role(UserRole.SALES_REPRESENTATIVE)
                .status(UserStatus.ACTIVE).build();
        assertThrows(ResponseStatusException.class, () -> service.buildTemplate("USER", rep));
    }

    @Test
    void unknownEntityIsRejected() {
        assertThrows(ResponseStatusException.class, () -> service.buildTemplate("VEHICLE", admin));
    }

    // ---- products ----

    @Test
    void productDryRunChecksRowsAndSavesNothing() throws IOException {
        MdmUploadResponse response = service.upload("PRODUCT", xlsx(PRODUCT_HEADERS, validProductRow("FERT-URE-50")),
                true, admin);

        assertEquals(1, response.getPassed());
        assertEquals(MdmRowResult.Status.VALID, response.getRows().get(0).getStatus());
        verifyNoInteractions(productService);
    }

    @Test
    void productImportGoesThroughTheProductService() throws IOException {
        MdmUploadResponse response = service.upload("PRODUCT", xlsx(PRODUCT_HEADERS, validProductRow("fert-ure-50")),
                false, admin);

        MdmRowResult row = response.getRows().get(0);
        assertEquals(MdmRowResult.Status.CREATED, row.getStatus());
        assertEquals("FERT-URE-50", row.getKey());
        verify(productService).createProduct(any(CreateProductRequest.class), eq(admin));
    }

    @Test
    void productWithExistingSkuIsRejectedInDryRun() throws IOException {
        when(productRepository.existsBySkuCode("FERT-URE-50")).thenReturn(true);

        MdmUploadResponse response = service.upload("PRODUCT", xlsx(PRODUCT_HEADERS, validProductRow("FERT-URE-50")),
                true, admin);

        assertEquals(MdmRowResult.Status.INVALID, response.getRows().get(0).getStatus());
        assertTrue(response.getRows().get(0).getMessage().contains("already exists"));
    }

    @Test
    void productSellingPriceAboveMrpIsRejected() throws IOException {
        Map<String, String> row = validProductRow("FERT-URE-50");
        row.put("sellingPrice", "900");
        row.put("mrp", "500");

        MdmUploadResponse response = service.upload("PRODUCT", xlsx(PRODUCT_HEADERS, row), true, admin);

        assertEquals(MdmRowResult.Status.INVALID, response.getRows().get(0).getStatus());
        verifyNoInteractions(productService);
    }

    // ---- beats ----

    @Test
    void beatDryRunChecksReferencesAndSavesNothing() throws IOException {
        when(territoryRepository.findByTerritoryId("TER-01"))
                .thenReturn(Optional.of(Territory.builder().territoryId("TER-01").build()));
        when(outletRepository.findByOutletCode("OUT-000001"))
                .thenReturn(Optional.of(Outlet.builder().outletCode("OUT-000001").build()));

        MdmUploadResponse response = service.upload("BEAT", xlsx(BEAT_HEADERS, validBeatRow("BEAT-N1")), true, admin);

        assertEquals(MdmRowResult.Status.VALID, response.getRows().get(0).getStatus());
        // The dry run asks whether the outlets are free (read only), but never creates the beat
        verify(beatService).requireOutletsAvailableForBeat("BEAT-N1", List.of("OUT-000001"));
        verify(beatService, never()).createBeat(any());
    }

    @Test
    void beatImportGoesThroughTheBeatService() throws IOException {
        when(territoryRepository.findByTerritoryId("TER-01"))
                .thenReturn(Optional.of(Territory.builder().territoryId("TER-01").build()));
        when(outletRepository.findByOutletCode("OUT-000001"))
                .thenReturn(Optional.of(Outlet.builder().outletCode("OUT-000001").build()));

        MdmUploadResponse response = service.upload("BEAT", xlsx(BEAT_HEADERS, validBeatRow("BEAT-N1")), false, admin);

        assertEquals(MdmRowResult.Status.CREATED, response.getRows().get(0).getStatus());
        verify(beatService).createBeat(any(BeatsRequest.class));
    }

    @Test
    void beatWithUnknownOutletIsRejected() throws IOException {
        when(territoryRepository.findByTerritoryId("TER-01"))
                .thenReturn(Optional.of(Territory.builder().territoryId("TER-01").build()));

        MdmUploadResponse response = service.upload("BEAT", xlsx(BEAT_HEADERS, validBeatRow("BEAT-N1")), false, admin);

        assertEquals(MdmRowResult.Status.FAILED, response.getRows().get(0).getStatus());
        assertTrue(response.getRows().get(0).getMessage().contains("Outlet not found"));
        verifyNoInteractions(beatService);
    }

    @Test
    void beatWithUnknownTerritoryIsRejected() throws IOException {
        when(territoryRepository.findByTerritoryId("TER-99")).thenReturn(Optional.empty());
        Map<String, String> row = validBeatRow("BEAT-N1");
        row.put("territoryId", "TER-99");

        MdmUploadResponse response = service.upload("BEAT", xlsx(BEAT_HEADERS, row), true, admin);

        assertEquals(MdmRowResult.Status.INVALID, response.getRows().get(0).getStatus());
        assertTrue(response.getRows().get(0).getMessage().contains("Territory not found"));
    }

    @Test
    void beatWithUnknownDayIsRejected() throws IOException {
        Map<String, String> row = validBeatRow("BEAT-N1");
        row.put("beatDays", "FUNDAY");

        MdmUploadResponse response = service.upload("BEAT", xlsx(BEAT_HEADERS, row), true, admin);

        assertEquals(MdmRowResult.Status.INVALID, response.getRows().get(0).getStatus());
        assertTrue(response.getRows().get(0).getMessage().contains("Unknown beatDays"));
    }

    @Test
    void productAndBeatTemplatesHaveTheirColumns() throws IOException {
        try (XSSFWorkbook product = new XSSFWorkbook(new ByteArrayInputStream(service.buildTemplate("PRODUCT", admin)));
             XSSFWorkbook beat = new XSSFWorkbook(new ByteArrayInputStream(service.buildTemplate("BEAT", admin)))) {
            assertEquals("skuCode", product.getSheetAt(0).getRow(0).getCell(0).getStringCellValue());
            assertEquals("beatId", beat.getSheetAt(0).getRow(0).getCell(0).getStringCellValue());
            assertEquals(0, product.getSheetAt(0).getLastRowNum());
            assertEquals(0, beat.getSheetAt(0).getLastRowNum());
        }
    }

    // ---- test data ----

    private static final List<String> PRODUCT_HEADERS = List.of(
            "skuCode", "name", "description", "brand", "category", "unit", "packSize", "hsnCode", "imageUrl",
            "mrp", "sellingPrice");

    private static final List<String> BEAT_HEADERS = List.of(
            "beatId", "territoryId", "state", "city", "outletCodes", "beatDays", "frequency", "beatStatus");

    private Map<String, String> validProductRow(String sku) {
        Map<String, String> row = new HashMap<>();
        row.put("skuCode", sku);
        row.put("name", "Urea 50kg");
        row.put("category", "Fertilizer");
        row.put("unit", "BAG");
        row.put("mrp", "300");
        row.put("sellingPrice", "250.50");
        return row;
    }

    private Map<String, String> validBeatRow(String beatId) {
        Map<String, String> row = new HashMap<>();
        row.put("beatId", beatId);
        row.put("territoryId", "TER-01");
        row.put("outletCodes", "OUT-000001");
        row.put("beatDays", "MONDAY, WEDNESDAY");
        row.put("frequency", "WEEKLY");
        return row;
    }

    private Map<String, String> validOutletRow(String name) {
        Map<String, String> row = new HashMap<>();
        row.put("name", name);
        row.put("phoneNumber", "9876543210");
        row.put("type", "KIRANA_STORE");
        row.put("address", "12 MG Road");
        row.put("city", "Bengaluru");
        row.put("state", "Karnataka");
        row.put("pinCode", "560001");
        row.put("latitude", "12.9716");
        row.put("longitude", "77.5946");
        return row;
    }

    private Map<String, String> validUserRow(String userName) {
        Map<String, String> row = new HashMap<>();
        row.put("userName", userName);
        row.put("fullName", "New Officer");
        row.put("email", userName + "@example.com");
        row.put("phoneNumber", "9123456780");
        row.put("role", "SALES_OFFICER");
        row.put("managerUserName", "area1");
        return row;
    }

    private MockMultipartFile outletFile(Map<String, String>... rows) throws IOException {
        return xlsx(OUTLET_HEADERS, rows);
    }

    @SafeVarargs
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
                    if (value != null) {
                        row.createCell(c).setCellValue(value);
                    }
                }
            }
            workbook.write(out);
            assertNotNull(out);
            return new MockMultipartFile("file", "upload.xlsx", XLSX, out.toByteArray());
        }
    }
}
