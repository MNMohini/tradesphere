package com.bnagritech.tradesphere.mdm.service.impl;

import com.bnagritech.tradesphere.auth.dto.CreateUserRequest;
import com.bnagritech.tradesphere.auth.dto.TempPasswordResponse;
import com.bnagritech.tradesphere.auth.model.User;
import com.bnagritech.tradesphere.auth.repository.UserRepository;
import com.bnagritech.tradesphere.auth.service.UserService;
import com.bnagritech.tradesphere.beat.dto.BeatsRequest;
import com.bnagritech.tradesphere.beat.repository.BeatRepository;
import com.bnagritech.tradesphere.beat.service.BeatService;
import com.bnagritech.tradesphere.distributor.dto.DistributorRequest;
import com.bnagritech.tradesphere.distributor.repository.DistributorRepository;
import com.bnagritech.tradesphere.distributor.service.DistributorService;
import com.bnagritech.tradesphere.warehouse.dto.WarehouseRequest;
import com.bnagritech.tradesphere.warehouse.repository.WarehouseRepository;
import com.bnagritech.tradesphere.warehouse.service.WarehouseService;
import com.bnagritech.tradesphere.common.enums.BeatDay;
import com.bnagritech.tradesphere.common.enums.BeatFrequency;
import com.bnagritech.tradesphere.common.enums.BeatStatus;
import com.bnagritech.tradesphere.common.enums.OutletGrade;
import com.bnagritech.tradesphere.common.enums.OutletType;
import com.bnagritech.tradesphere.common.enums.ProductUnit;
import com.bnagritech.tradesphere.common.enums.UserRole;
import com.bnagritech.tradesphere.common.enums.UserStatus;
import com.bnagritech.tradesphere.product.dto.CreateProductRequest;
import com.bnagritech.tradesphere.product.repository.ProductRepository;
import com.bnagritech.tradesphere.product.service.ProductService;
import com.bnagritech.tradesphere.territory.repository.TerritoryRepository;
import com.bnagritech.tradesphere.mdm.dto.MdmEntity;
import com.bnagritech.tradesphere.mdm.dto.MdmRowResult;
import com.bnagritech.tradesphere.mdm.dto.MdmUploadResponse;
import com.bnagritech.tradesphere.mdm.service.MdmService;
import com.bnagritech.tradesphere.outlet.dto.CreateOutletRequest;
import com.bnagritech.tradesphere.outlet.dto.OutletAddressDto;
import com.bnagritech.tradesphere.outlet.dto.OutletLocationDto;
import com.bnagritech.tradesphere.outlet.dto.OutletResponse;
import com.bnagritech.tradesphere.outlet.repository.OutletRepository;
import com.bnagritech.tradesphere.outlet.service.OutletService;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class MdmServiceImpl implements MdmService {

    private static final int MAX_ROWS = 500;

    // ---- Outlet columns (names match CreateOutletRequest) ----
    private static final List<String> OUTLET_HEADERS = List.of(
            "outletCode", "externalCode", "name", "ownerName", "phoneNumber", "alternatePhoneNumber", "email", "gstNumber",
            "type", "grade", "address", "area", "city", "district", "state", "pinCode", "landmark",
            "latitude", "longitude", "accuracyMeters", "territoryId", "beatId", "ignoreDuplicateWarning");

    private static final List<String> OUTLET_REQUIRED_HEADERS = List.of(
            "name", "phoneNumber", "type", "address", "city", "state", "pinCode", "latitude", "longitude");

    private static final List<String[]> OUTLET_GUIDE = List.of(
            new String[]{"outletCode", "Optional", "Outlet code as-is from your sheet. Must be unique. If blank, auto-generated as OUT-000001."},
            new String[]{"externalCode", "Optional", "Code from your ERP or distributor. Must be unique."},
            new String[]{"name", "Required", "Outlet name, up to 500 characters."},
            new String[]{"ownerName", "Optional", "Up to 500 characters."},
            new String[]{"phoneNumber", "Required", "Phone number."},
            new String[]{"alternatePhoneNumber", "Optional", "Alternate phone number."},
            new String[]{"email", "Optional", "Valid email address."},
            new String[]{"gstNumber", "Optional", "GSTIN."},
            new String[]{"type", "Required", "One of: " + allowed(OutletType.class)},
            new String[]{"grade", "Optional", "One of: " + allowed(OutletGrade.class)},
            new String[]{"address", "Required", "Full address, up to 500 characters."},
            new String[]{"area", "Optional", "Area or locality."},
            new String[]{"city", "Required", "City."},
            new String[]{"district", "Optional", "District."},
            new String[]{"state", "Required", "State."},
            new String[]{"pinCode", "Required", "6 digit PIN code."},
            new String[]{"landmark", "Optional", "Landmark, up to 200 characters."},
            new String[]{"latitude", "Required", "Between -90 and 90."},
            new String[]{"longitude", "Required", "Between -180 and 180."},
            new String[]{"accuracyMeters", "Optional", "GPS accuracy in meters."},
            new String[]{"territoryId", "Optional", "Territory id from the system."},
            new String[]{"beatId", "Optional", "Beat id from the system."},
            new String[]{"ignoreDuplicateWarning", "Optional", "yes or no. Answer yes only when a shop with the same name "
                    + "nearby is a different shop; otherwise the row is rejected as a possible duplicate."});

    // ---- User columns (names match the existing user import) ----
    private static final List<String> USER_HEADERS = List.of(
            "userName", "fullName", "email", "phoneNumber", "role", "managerUserName");

    private static final List<String> USER_REQUIRED_HEADERS = List.of(
            "userName", "fullName", "phoneNumber", "role", "managerUserName");

    private static final List<String[]> USER_GUIDE = List.of(
            new String[]{"userName", "Required", "3 to 30 letters, digits, . _ or -. Must be unique."},
            new String[]{"fullName", "Required", "Up to 100 characters."},
            new String[]{"email", "Optional", "Valid email address, unique across users."},
            new String[]{"phoneNumber", "Required", "10 digit mobile number, unique across users."},
            new String[]{"role", "Required", "One of: " + allowedUserRoles() + "."},
            new String[]{"managerUserName", "Required", "userName of an active manager who can have this role "
                    + "as a direct report."});

    // ---- Product columns (names match CreateProductRequest) ----
    private static final List<String> PRODUCT_HEADERS = List.of(
            "skuCode", "name", "description", "brand", "category", "unit", "packSize", "hsnCode", "imageUrl",
            "mrp", "sellingPrice");

    private static final List<String> PRODUCT_REQUIRED_HEADERS = List.of(
            "skuCode", "name", "category", "unit", "mrp", "sellingPrice");

    private static final List<String[]> PRODUCT_GUIDE = List.of(
            new String[]{"skuCode", "Required", "2 to 40 characters: letters, digits, _ . / -. Must be unique. "
                    + "Stored in capitals and cannot be changed later."},
            new String[]{"name", "Required", "Product name, up to 150 characters."},
            new String[]{"description", "Optional", "Up to 1000 characters."},
            new String[]{"brand", "Optional", "Up to 100 characters."},
            new String[]{"category", "Required", "Category, up to 100 characters."},
            new String[]{"unit", "Required", "One of: " + allowed(ProductUnit.class)},
            new String[]{"packSize", "Optional", "Pack size as text, for example 500 ml or 50 kg."},
            new String[]{"hsnCode", "Optional", "4 to 8 digits."},
            new String[]{"imageUrl", "Optional", "Link to the product image."},
            new String[]{"mrp", "Required", "Maximum retail price, tax included. Greater than zero."},
            new String[]{"sellingPrice", "Required", "Price to the outlet before tax. Greater than zero and "
                    + "not above the MRP."});

    // ---- Beat columns (names match BeatsRequest) ----
    private static final List<String> BEAT_HEADERS = List.of(
            "beatId", "territoryId", "state", "city", "outletCodes", "beatDays", "frequency", "beatStatus");

    private static final List<String> BEAT_REQUIRED_HEADERS = List.of("beatId", "territoryId", "beatDays");

    private static final List<String[]> BEAT_GUIDE = List.of(
            new String[]{"beatId", "Required", "Beat code, unique across all beats."},
            new String[]{"territoryId", "Required", "Territory id that already exists in the system."},
            new String[]{"state", "Optional", "State."},
            new String[]{"city", "Optional", "City."},
            new String[]{"outletCodes", "Optional", "Outlet codes separated by commas, for example "
                    + "OUT-000001,OUT-000002. Every outlet must already exist."},
            new String[]{"beatDays", "Required", "Visit days separated by commas. One or more of: "
                    + allowed(BeatDay.class)},
            new String[]{"frequency", "Optional", "One of: " + allowed(BeatFrequency.class)},
            new String[]{"beatStatus", "Optional", "One of: " + allowed(BeatStatus.class)
                    + ". Defaults to ACTIVE."});

    // ---- Distributor columns (names match DistributorRequest) ----
    private static final List<String> DISTRIBUTOR_HEADERS = List.of(
            "distributorId", "distributorName", "address", "associatedOutlets");

    private static final List<String> DISTRIBUTOR_REQUIRED_HEADERS = List.of("distributorId", "distributorName");

    private static final List<String[]> DISTRIBUTOR_GUIDE = List.of(
            new String[]{"distributorId", "Required", "2 to 30 characters: letters, digits, _ or -. Must be unique. "
                    + "Stored in capitals and cannot be changed later."},
            new String[]{"distributorName", "Required", "Distributor name, up to 100 characters. Must be unique."},
            new String[]{"address", "Optional", "Address, up to 300 characters."},
            new String[]{"associatedOutlets", "Optional", "Outlet codes separated by commas, for example "
                    + "OUT-000001,OUT-000002. Every outlet must already exist."});

    // ---- Warehouse columns (names match WarehouseRequest) ----
    private static final List<String> WAREHOUSE_HEADERS = List.of(
            "warehouseId", "warehouseName", "address", "associatedDistributors");

    private static final List<String> WAREHOUSE_REQUIRED_HEADERS = List.of("warehouseId", "warehouseName");

    private static final List<String[]> WAREHOUSE_GUIDE = List.of(
            new String[]{"warehouseId", "Required", "2 to 30 characters: letters, digits, _ or -. Must be unique. "
                    + "Stored in capitals and cannot be changed later."},
            new String[]{"warehouseName", "Required", "Warehouse name, up to 100 characters. Must be unique."},
            new String[]{"address", "Optional", "Address, up to 300 characters."},
            new String[]{"associatedDistributors", "Optional", "Distributor IDs separated by commas, for example "
                    + "DST-001,DST-002. Every distributor must already exist."});

    private final OutletService outletService;
    private final OutletRepository outletRepository;
    private final UserService userService;
    private final UserRepository userRepository;
    private final ProductService productService;
    private final ProductRepository productRepository;
    private final BeatService beatService;
    private final BeatRepository beatRepository;
    private final TerritoryRepository territoryRepository;
    private final Validator validator;
    private final DistributorService distributorService;
    private final DistributorRepository distributorRepository;
    private final WarehouseService warehouseService;
    private final WarehouseRepository warehouseRepository;

    // =====================================================================
    // Template
    // =====================================================================

    @Override
    public byte[] buildTemplate(String entity, User actor) {
        MdmEntity type = MdmEntity.parse(entity);
        requireAdmin(actor);

        List<String> headers = headersOf(type);
        List<String[]> guide = guideOf(type);

        try (Workbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            // Text format for every column, so phone numbers and PIN codes keep all their digits
            CellStyle textStyle = workbook.createCellStyle();
            textStyle.setDataFormat(workbook.getCreationHelper().createDataFormat().getFormat("@"));
            CellStyle headerStyle = workbook.createCellStyle();
            Font bold = workbook.createFont();
            bold.setBold(true);
            headerStyle.setFont(bold);

            // The data sheet has only the header row, so an unedited template imports nothing
            Sheet data = workbook.createSheet("Data");
            Row headerRow = data.createRow(0);
            for (int c = 0; c < headers.size(); c++) {
                data.setDefaultColumnStyle(c, textStyle);
                data.setColumnWidth(c, 22 * 256);
                Cell cell = headerRow.createCell(c);
                cell.setCellValue(headers.get(c));
                cell.setCellStyle(headerStyle);
            }

            Sheet guideSheet = workbook.createSheet("Instructions");
            Row guideHeader = guideSheet.createRow(0);
            guideHeader.createCell(0).setCellValue("Column");
            guideHeader.createCell(1).setCellValue("Required");
            guideHeader.createCell(2).setCellValue("Details");
            guideHeader.getCell(0).setCellStyle(headerStyle);
            guideHeader.getCell(1).setCellStyle(headerStyle);
            guideHeader.getCell(2).setCellStyle(headerStyle);
            int rowNum = 1;
            for (String[] line : guide) {
                Row row = guideSheet.createRow(rowNum++);
                row.createCell(0).setCellValue(line[0]);
                row.createCell(1).setCellValue(line[1]);
                row.createCell(2).setCellValue(line[2]);
            }
            guideSheet.setColumnWidth(0, 24 * 256);
            guideSheet.setColumnWidth(1, 12 * 256);
            guideSheet.setColumnWidth(2, 100 * 256);

            workbook.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "The template could not be built");
        }
    }

    // =====================================================================
    // Upload
    // =====================================================================

    @Override
    public MdmUploadResponse upload(String entity, MultipartFile file, boolean dryRun, User actor) {
        MdmEntity type = MdmEntity.parse(entity);
        requireAdmin(actor);
        if (file == null || file.isEmpty()) {
            throw badRequest("Upload an .xlsx or .csv file");
        }
        String fileName = file.getOriginalFilename();
        if (fileName == null) {
            throw badRequest("File name is missing");
        }
        String fileNameLower = fileName.toLowerCase(Locale.ROOT);
        if (!fileNameLower.endsWith(".xlsx") && !fileNameLower.endsWith(".csv")) {
            throw badRequest("Only .xlsx and .csv files are supported");
        }

        Table table = fileNameLower.endsWith(".csv")
                ? readCsvTable(file, requiredHeadersOf(type))
                : readTable(file, requiredHeadersOf(type));
        List<MdmRowResult> rows = switch (type) {
            case OUTLET -> processOutlets(table, dryRun, actor);
            case USER -> processUsers(table, dryRun, actor);
            case PRODUCT -> processProducts(table, dryRun, actor);
            case BEAT -> processBeats(table, dryRun, actor);
            case DISTRIBUTOR -> processDistributors(table, dryRun, actor);
            case WAREHOUSE -> processWarehouses(table, dryRun, actor);
        };

        int passed = (int) rows.stream()
                .filter(r -> r.getStatus() == MdmRowResult.Status.VALID
                        || r.getStatus() == MdmRowResult.Status.CREATED).count();
        int failed = rows.size() - passed;

        log.info("MDM {} upload by {}: dryRun={}, total={}, passed={}, failed={}",
                type, actor.getUsername(), dryRun, rows.size(), passed, failed);

        List<String> notes = new ArrayList<>();
        if (type == MdmEntity.OUTLET && dryRun) {
            notes.add("Duplicate-nearby checks and outlet approval rules run when the rows are imported, "
                    + "so a row can still fail at import time.");
        }
        if (dryRun) {
            notes.add("Dry run: nothing was saved. Send dryRun=false to import the valid rows.");
        }

        return MdmUploadResponse.builder()
                .entity(type.name())
                .dryRun(dryRun)
                .total(rows.size())
                .passed(passed)
                .failed(failed)
                .notes(notes)
                .rows(rows)
                .build();
    }

    // ---- Outlets -------------------------------------------------------

    private List<MdmRowResult> processOutlets(Table table, boolean dryRun, User actor) {
        List<MdmRowResult> results = new ArrayList<>();
        Set<String> externalCodesInFile = new HashSet<>();

        for (Row row : table.rows()) {
            int excelRow = row.getRowNum() + 1;
            String externalCode = text(table, row, "externalCode");
            try {
                CreateOutletRequest request = toOutletRequest(table, row);
                requireValid(request);

                if (externalCode != null) {
                    if (!externalCodesInFile.add(externalCode)) {
                        throw badRequest("externalCode " + externalCode + " appears more than once in the file");
                    }
                    if (dryRun && outletRepository.existsByExternalCode(externalCode)) {
                        throw badRequest("externalCode is already used by another outlet");
                    }
                }

                if (dryRun) {
                    results.add(result(excelRow, externalCode, MdmRowResult.Status.VALID, "Ready to import"));
                } else {
                    // Same service call as the outlet API, so the same rules apply
                    OutletResponse created = outletService.createOutlet(request, actor);
                    results.add(result(excelRow, created.getOutletCode(), MdmRowResult.Status.CREATED,
                            "Outlet created"));
                }
            } catch (ResponseStatusException e) {
                results.add(result(excelRow, externalCode, failureStatus(dryRun), e.getReason()));
            } catch (RuntimeException e) {
                log.error("Unexpected error while importing outlet row {}", excelRow, e);
                results.add(result(excelRow, externalCode, failureStatus(dryRun), "Unexpected error. Please retry."));
            }
        }
        return results;
    }

    private CreateOutletRequest toOutletRequest(Table table, Row row) {
        OutletAddressDto address = OutletAddressDto.builder()
                .address(text(table, row, "address"))
                .area(text(table, row, "area"))
                .city(text(table, row, "city"))
                .state(text(table, row, "state"))
                .pinCode(text(table, row, "pinCode"))
                .landmark(text(table, row, "landmark"))
                .build();

        OutletLocationDto location = OutletLocationDto.builder()
                .latitude(parseDouble(table, row, "latitude"))
                .longitude(parseDouble(table, row, "longitude"))
                .accuracyMeters(parseDouble(table, row, "accuracyMeters"))
                .build();

        return CreateOutletRequest.builder()
                .outletCode(text(table, row, "outletCode"))
                .externalCode(text(table, row, "externalCode"))
                .name(text(table, row, "name"))
                .ownerName(text(table, row, "ownerName"))
                .phoneNumber(text(table, row, "phoneNumber"))
                .alternatePhoneNumber(text(table, row, "alternatePhoneNumber"))
                .email(text(table, row, "email"))
                .gstNumber(text(table, row, "gstNumber"))
                .type(parseEnum(table, row, "type", OutletType.class))
                .grade(parseEnum(table, row, "grade", OutletGrade.class))
                .address(address)
                .location(location)
                .territoryId(text(table, row, "territoryId"))
                .beatId(text(table, row, "beatId"))
                .ignoreDuplicateWarning(parseBoolean(table, row, "ignoreDuplicateWarning"))
                .build();
    }

    // ---- Users ---------------------------------------------------------

    private List<MdmRowResult> processUsers(Table table, boolean dryRun, User actor) {
        List<MdmRowResult> results = new ArrayList<>();
        Set<String> userNamesInFile = new HashSet<>();
        Set<String> phonesInFile = new HashSet<>();
        Set<String> emailsInFile = new HashSet<>();

        for (Row row : table.rows()) {
            int excelRow = row.getRowNum() + 1;
            String userName = text(table, row, "userName");
            try {
                UserRole role = parseEnum(table, row, "role", UserRole.class);
                // Admins are never created from a bulk file; they must be created in the app by an existing admin
                if (role == UserRole.ADMIN) {
                    throw badRequest("ADMIN users cannot be created through bulk upload");
                }
                String managerUserName = text(table, row, "managerUserName");
                if (managerUserName == null) {
                    throw badRequest("managerUserName is required for " + role);
                }
                User manager = null;
                if (managerUserName != null) {
                    manager = userRepository.findByUserName(lower(managerUserName))
                            .orElseThrow(() -> badRequest("Manager not found: " + managerUserName));
                    if (manager.getStatus() != UserStatus.ACTIVE) {
                        throw badRequest("The manager is not active: " + managerUserName);
                    }
                    if (role != null && !manager.getRole().allowedChildren().contains(role)) {
                        throw badRequest(role + " cannot report to " + manager.getRole());
                    }
                }

                String phone = text(table, row, "phoneNumber");
                String email = text(table, row, "email");
                String territoryIdsText = text(table, row, "territoryIds");
                List<String> tIds = territoryIdsText == null ? List.of()
                        : Arrays.stream(territoryIdsText.split(","))
                                .map(String::trim).filter(s -> !s.isEmpty()).toList();
                CreateUserRequest request = CreateUserRequest.builder()
                        .userName(userName)
                        .fullName(text(table, row, "fullName"))
                        .email(email)
                        .phoneNumber(phone)
                        .role(role)
                        .managerId(manager != null ? manager.getId() : null)
                        .territoryIds(tIds)
                        .build();
                requireValid(request);

                String login = lower(userName);
                if (!userNamesInFile.add(login)) {
                    throw badRequest("userName " + userName + " appears more than once in the file");
                }
                if (!phonesInFile.add(phone)) {
                    throw badRequest("phoneNumber " + phone + " appears more than once in the file");
                }
                if (email != null && !emailsInFile.add(lower(email))) {
                    throw badRequest("email " + email + " appears more than once in the file");
                }
                if (dryRun) {
                    if (userRepository.findByUserName(login).isPresent()) {
                        throw badRequest("userName is already used: " + userName);
                    }
                    if (userRepository.findByPhoneNumber(phone).isPresent()) {
                        throw badRequest("phoneNumber is already used: " + phone);
                    }
                    if (email != null && userRepository.findByEmail(lower(email)).isPresent()) {
                        throw badRequest("email is already used: " + email);
                    }
                    results.add(result(excelRow, login, MdmRowResult.Status.VALID, "Ready to create"));
                } else {
                    TempPasswordResponse created = userService.createUser(request);
                    results.add(MdmRowResult.builder()
                            .row(excelRow)
                            .key(login)
                            .status(MdmRowResult.Status.CREATED)
                            .message("User created")
                            .temporaryPassword(created.getTemporaryPassword())
                            .build());
                }
            } catch (ResponseStatusException e) {
                results.add(result(excelRow, lowerOrNull(userName), failureStatus(dryRun), e.getReason()));
            } catch (RuntimeException e) {
                log.error("Unexpected error while importing user row {}", excelRow, e);
                results.add(result(excelRow, lowerOrNull(userName), failureStatus(dryRun),
                        "Unexpected error. Please retry."));
            }
        }
        return results;
    }

    // =====================================================================
    // Products and beats
    // =====================================================================

    /** Columns for each entity, so the template, the required-column check and the reader agree. */
    private static List<String> headersOf(MdmEntity type) {
        return switch (type) {
            case OUTLET -> OUTLET_HEADERS;
            case USER -> USER_HEADERS;
            case PRODUCT -> PRODUCT_HEADERS;
            case BEAT -> BEAT_HEADERS;
            case DISTRIBUTOR -> DISTRIBUTOR_HEADERS;
            case WAREHOUSE -> WAREHOUSE_HEADERS;
        };
    }

    private static List<String> requiredHeadersOf(MdmEntity type) {
        return switch (type) {
            case OUTLET -> OUTLET_REQUIRED_HEADERS;
            case USER -> USER_REQUIRED_HEADERS;
            case PRODUCT -> PRODUCT_REQUIRED_HEADERS;
            case BEAT -> BEAT_REQUIRED_HEADERS;
            case DISTRIBUTOR -> DISTRIBUTOR_REQUIRED_HEADERS;
            case WAREHOUSE -> WAREHOUSE_REQUIRED_HEADERS;
        };
    }

    private static List<String[]> guideOf(MdmEntity type) {
        return switch (type) {
            case OUTLET -> OUTLET_GUIDE;
            case USER -> USER_GUIDE;
            case PRODUCT -> PRODUCT_GUIDE;
            case BEAT -> BEAT_GUIDE;
            case DISTRIBUTOR -> DISTRIBUTOR_GUIDE;
            case WAREHOUSE -> WAREHOUSE_GUIDE;
        };
    }

    // ---- Products ------------------------------------------------------

    private List<MdmRowResult> processProducts(Table table, boolean dryRun, User actor) {
        List<MdmRowResult> results = new ArrayList<>();
        Set<String> skusInFile = new HashSet<>();

        for (Row row : table.rows()) {
            int excelRow = row.getRowNum() + 1;
            String skuText = text(table, row, "skuCode");
            try {
                CreateProductRequest request = CreateProductRequest.builder()
                        .skuCode(skuText)
                        .name(text(table, row, "name"))
                        .description(text(table, row, "description"))
                        .brand(text(table, row, "brand"))
                        .category(text(table, row, "category"))
                        .unit(parseEnum(table, row, "unit", ProductUnit.class))
                        .packSize(text(table, row, "packSize"))
                        .hsnCode(text(table, row, "hsnCode"))
                        .imageUrl(text(table, row, "imageUrl"))
                        .mrp(parseMoney(table, row, "mrp"))
                        .sellingPrice(parseMoney(table, row, "sellingPrice"))
                        .build();
                requireValid(request);

                // SKU codes are stored in capitals, so compare them that way
                String sku = request.getSkuCode().trim().toUpperCase(Locale.ROOT);
                if (!skusInFile.add(sku)) {
                    throw badRequest("skuCode " + sku + " appears more than once in the file");
                }
                if (request.getSellingPrice().compareTo(request.getMrp()) > 0) {
                    throw badRequest("sellingPrice cannot be above the MRP");
                }
                if (dryRun && productRepository.existsBySkuCode(sku)) {
                    throw badRequest("SKU code already exists: " + sku);
                }

                if (dryRun) {
                    results.add(result(excelRow, sku, MdmRowResult.Status.VALID, "Ready to import"));
                } else {
                    // Same service call as the product API: same role check, price rules and price history
                    productService.createProduct(request, actor);
                    results.add(result(excelRow, sku, MdmRowResult.Status.CREATED, "Product created"));
                }
            } catch (ResponseStatusException e) {
                results.add(result(excelRow, upperOrNull(skuText), failureStatus(dryRun), e.getReason()));
            } catch (RuntimeException e) {
                log.error("Unexpected error while importing product row {}", excelRow, e);
                results.add(result(excelRow, upperOrNull(skuText), failureStatus(dryRun),
                        "Unexpected error. Please retry."));
            }
        }
        return results;
    }

    // ---- Beats ---------------------------------------------------------

    private List<MdmRowResult> processBeats(Table table, boolean dryRun, User actor) {
        List<MdmRowResult> results = new ArrayList<>();
        Set<String> beatsInFile = new HashSet<>();

        for (Row row : table.rows()) {
            int excelRow = row.getRowNum() + 1;
            String beatId = text(table, row, "beatId");
            try {
                if (beatId == null) {
                    throw badRequest("beatId is required");
                }
                if (text(table, row, "territoryId") == null) {
                    throw badRequest("territoryId is required");
                }
                BeatStatus status = parseEnum(table, row, "beatStatus", BeatStatus.class);
                BeatsRequest request = BeatsRequest.builder()
                        .beatId(beatId)
                        .territoryId(text(table, row, "territoryId"))
                        .state(text(table, row, "state"))
                        .city(text(table, row, "city"))
                        .outletIds(splitList(text(table, row, "outletCodes")))
                        .beatDays(parseEnumList(table, row, "beatDays", BeatDay.class))
                        .frequency(parseEnum(table, row, "frequency", BeatFrequency.class))
                        .beatStatus(status != null ? status : BeatStatus.ACTIVE)
                        .build();
                requireValid(request);

                if (!beatsInFile.add(beatId)) {
                    throw badRequest("beatId " + beatId + " appears more than once in the file");
                }
                requireBeatReferences(request);

                if (dryRun) {
                    results.add(result(excelRow, beatId, MdmRowResult.Status.VALID, "Ready to import"));
                } else {
                    beatService.createBeat(request);
                    results.add(result(excelRow, beatId, MdmRowResult.Status.CREATED, "Beat created"));
                }
            } catch (ResponseStatusException e) {
                results.add(result(excelRow, beatId, failureStatus(dryRun), e.getReason()));
            } catch (RuntimeException e) {
                log.error("Unexpected error while importing beat row {}", excelRow, e);
                results.add(result(excelRow, beatId, failureStatus(dryRun), "Unexpected error. Please retry."));
            }
        }
        return results;
    }

    /**
     * Checks that the territory exists, the beat code is free, every outlet exists, and no outlet is already in
     * another beat. BeatServiceImpl.createBeat reports these with generic errors, so they are checked here first.
     */
    private void requireBeatReferences(BeatsRequest request) {
        if (territoryRepository.findByTerritoryId(request.getTerritoryId()).isEmpty()) {
            throw badRequest("Territory not found: " + request.getTerritoryId());
        }
        if (beatRepository.existsByBeatId(request.getBeatId())) {
            throw badRequest("Beat ID already exists: " + request.getBeatId());
        }
        for (String outletCode : request.getOutletIds()) {
            if (outletRepository.findByOutletCode(outletCode).isEmpty()) {
                throw badRequest("Outlet not found: " + outletCode);
            }
        }
        beatService.requireOutletsAvailableForBeat(request.getBeatId(), request.getOutletIds());
    }

    // ---- Distributors --------------------------------------------------

    private List<MdmRowResult> processDistributors(Table table, boolean dryRun, User actor) {
        List<MdmRowResult> results = new ArrayList<>();
        Set<String> idsInFile = new HashSet<>();
        Set<String> namesInFile = new HashSet<>();
        Map<String, String> outletOwnersInFile = new HashMap<>();

        for (Row row : table.rows()) {
            int excelRow = row.getRowNum() + 1;
            String idText = text(table, row, "distributorId");
            try {
                if (idText == null) {
                    throw badRequest("distributorId is required");
                }
                DistributorRequest request = DistributorRequest.builder()
                        .distributorId(idText)
                        .distributorName(text(table, row, "distributorName"))
                        .address(text(table, row, "address"))
                        .associatedOutlets(splitList(text(table, row, "associatedOutlets")))
                        .build();
                requireValid(request);
                if (request.getDistributorName() == null) {
                    throw badRequest("distributorName is required");
                }

                // IDs are stored in capitals, so compare them that way
                String id = upperOrNull(idText);
                if (!idsInFile.add(id)) {
                    throw badRequest("distributorId " + id + " appears more than once in the file");
                }
                if (!namesInFile.add(lower(request.getDistributorName()))) {
                    throw badRequest("distributorName " + request.getDistributorName()
                            + " appears more than once in the file");
                }

                if (dryRun) {
                    if (distributorRepository.existsByDistributorId(id)) {
                        throw badRequest("Distributor ID already exists: " + id);
                    }
                    if (distributorRepository.existsByDistributorNameIgnoreCase(request.getDistributorName())) {
                        throw badRequest("Distributor name already exists: " + request.getDistributorName());
                    }
                    requireOutletsExist(request.getAssociatedOutlets());
                    // Same rule as the import: no outlet already with another distributor, and none given to two
                    // distributors in this file (rows are not saved yet, so the database cannot catch that)
                    distributorService.requireOutletsAvailable(id, request.getAssociatedOutlets());
                    requireOutletsNotSharedInFile(outletOwnersInFile, id, request.getAssociatedOutlets());
                    results.add(result(excelRow, id, MdmRowResult.Status.VALID, "Ready to import"));
                } else {
                    // Same service call as the distributor API, so the same rules apply
                    distributorService.createDistributor(request, actor);
                    results.add(result(excelRow, id, MdmRowResult.Status.CREATED, "Distributor created"));
                }
            } catch (ResponseStatusException e) {
                results.add(result(excelRow, upperOrNull(idText), failureStatus(dryRun), e.getReason()));
            } catch (RuntimeException e) {
                log.error("Unexpected error while importing distributor row {}", excelRow, e);
                results.add(result(excelRow, upperOrNull(idText), failureStatus(dryRun),
                        "Unexpected error. Please retry."));
            }
        }
        return results;
    }

    /** Every outlet code must match an existing outlet. */
    private void requireOutletsExist(List<String> outletCodes) {
        for (String outletCode : outletCodes) {
            if (outletRepository.findByOutletCode(outletCode).isEmpty()) {
                throw badRequest("Outlet not found: " + outletCode);
            }
        }
    }

    /**
     * Dry run only: an outlet given to one distributor in this file cannot also be given to another one.
     * Checks every outlet first, then records this row's outlets as belonging to its distributor.
     */
    private void requireOutletsNotSharedInFile(Map<String, String> ownersInFile, String distributorId,
                                               List<String> outletCodes) {
        for (String outletCode : outletCodes) {
            String owner = ownersInFile.get(outletCode);
            if (owner != null && !owner.equals(distributorId)) {
                throw badRequest("Outlet " + outletCode + " is already given to distributor " + owner
                        + " in this file. An outlet can belong to only one distributor.");
            }
        }
        for (String outletCode : outletCodes) {
            ownersInFile.put(outletCode, distributorId);
        }
    }

    // ---- Warehouses ----------------------------------------------------

    private List<MdmRowResult> processWarehouses(Table table, boolean dryRun, User actor) {
        List<MdmRowResult> results = new ArrayList<>();
        Set<String> idsInFile = new HashSet<>();
        Set<String> namesInFile = new HashSet<>();

        for (Row row : table.rows()) {
            int excelRow = row.getRowNum() + 1;
            String idText = text(table, row, "warehouseId");
            try {
                if (idText == null) {
                    throw badRequest("warehouseId is required");
                }
                WarehouseRequest request = WarehouseRequest.builder()
                        .warehouseId(idText)
                        .warehouseName(text(table, row, "warehouseName"))
                        .address(text(table, row, "address"))
                        .associatedDistributors(splitList(text(table, row, "associatedDistributors")))
                        .build();
                requireValid(request);
                if (request.getWarehouseName() == null) {
                    throw badRequest("warehouseName is required");
                }

                // IDs are stored in capitals, so compare them that way
                String id = upperOrNull(idText);
                if (!idsInFile.add(id)) {
                    throw badRequest("warehouseId " + id + " appears more than once in the file");
                }
                if (!namesInFile.add(lower(request.getWarehouseName()))) {
                    throw badRequest("warehouseName " + request.getWarehouseName()
                            + " appears more than once in the file");
                }

                if (dryRun) {
                    if (warehouseRepository.existsByWarehouseId(id)) {
                        throw badRequest("Warehouse ID already exists: " + id);
                    }
                    if (warehouseRepository.existsByWarehouseNameIgnoreCase(request.getWarehouseName())) {
                        throw badRequest("Warehouse name already exists: " + request.getWarehouseName());
                    }
                    requireDistributorsExist(request.getAssociatedDistributors());
                    results.add(result(excelRow, id, MdmRowResult.Status.VALID, "Ready to import"));
                } else {
                    // Same service call as the warehouse API, so the same rules apply
                    warehouseService.createWarehouse(request, actor);
                    results.add(result(excelRow, id, MdmRowResult.Status.CREATED, "Warehouse created"));
                }
            } catch (ResponseStatusException e) {
                results.add(result(excelRow, upperOrNull(idText), failureStatus(dryRun), e.getReason()));
            } catch (RuntimeException e) {
                log.error("Unexpected error while importing warehouse row {}", excelRow, e);
                results.add(result(excelRow, upperOrNull(idText), failureStatus(dryRun),
                        "Unexpected error. Please retry."));
            }
        }
        return results;
    }

    /** Every distributor ID must match an existing distributor. IDs are stored in capitals. */
    private void requireDistributorsExist(List<String> distributorIds) {
        for (String distributorId : distributorIds) {
            String id = upperOrNull(distributorId);
            if (distributorRepository.findByDistributorId(id).isEmpty()) {
                throw badRequest("Distributor not found: " + id);
            }
        }
    }

    // ---- Value parsers for products and beats --------------------------

    private BigDecimal parseMoney(Table table, Row row, String column) {
        String value = text(table, row, column);
        if (value == null) {
            return null;
        }
        try {
            return new BigDecimal(value);
        } catch (NumberFormatException e) {
            throw badRequest(column + " must be a number");
        }
    }

    /** Comma, semicolon or pipe separated values, for example "MONDAY, WEDNESDAY". Never null. */
    private <E extends Enum<E>> List<E> parseEnumList(Table table, Row row, String column, Class<E> type) {
        List<E> values = new ArrayList<>();
        for (String item : splitList(text(table, row, column))) {
            String key = item.toUpperCase(Locale.ROOT).replaceAll("[\\s-]+", "_");
            try {
                values.add(Enum.valueOf(type, key));
            } catch (IllegalArgumentException e) {
                throw badRequest("Unknown " + column + ": " + item + ". Allowed: " + allowed(type));
            }
        }
        return values;
    }

    private static List<String> splitList(String text) {
        List<String> items = new ArrayList<>();
        if (text != null) {
            for (String part : text.split("[,;|]")) {
                String item = part.trim();
                if (!item.isEmpty()) {
                    items.add(item);
                }
            }
        }
        return items;
    }

    private static String upperOrNull(String value) {
        return value == null ? null : value.trim().toUpperCase(Locale.ROOT);
    }

    // =====================================================================
    // Reading the spreadsheet
    // =====================================================================

    /** Rows of the first sheet (non-empty ones only) and the column positions by normalised name. */
    private record Table(Map<String, Integer> columns, List<Row> rows, DataFormatter formatter) {
    }

    private Table readTable(MultipartFile file, List<String> requiredHeaders) {
        try (InputStream in = file.getInputStream(); Workbook workbook = new XSSFWorkbook(in)) {
            Sheet sheet = workbook.getSheetAt(0);
            Row header = sheet.getRow(0);
            if (header == null) {
                throw badRequest("The first row must contain the column names");
            }

            DataFormatter formatter = new DataFormatter();
            Map<String, Integer> columns = new HashMap<>();
            for (Cell cell : header) {
                String key = normalise(formatter.formatCellValue(cell));
                if (!key.isEmpty()) {
                    columns.put(key, cell.getColumnIndex());
                }
            }
            for (String required : requiredHeaders) {
                if (!columns.containsKey(normalise(required))) {
                    throw badRequest("Missing column: " + required);
                }
            }

            List<Row> rows = new ArrayList<>();
            for (int i = 1; i <= sheet.getLastRowNum(); i++) {
                Row row = sheet.getRow(i);
                if (row != null && !isBlankRow(row, formatter)) {
                    rows.add(row);
                }
            }
            if (rows.size() > MAX_ROWS) {
                throw badRequest("At most " + MAX_ROWS + " rows per file");
            }
            return new Table(columns, rows, formatter);
        } catch (IOException e) {
            throw badRequest("The file could not be read. Is it a valid .xlsx or .csv file?");
        }
    }

    private Table readCsvTable(MultipartFile file, List<String> requiredHeaders) {
        try (InputStream in = file.getInputStream();
             BufferedReader reader = new BufferedReader(new InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8));
             org.apache.commons.csv.CSVParser parser = org.apache.commons.csv.CSVFormat.DEFAULT
                     .builder().setIgnoreEmptyLines(true).setTrim(true).build().parse(reader)) {

            Workbook workbook = new XSSFWorkbook();
            Sheet sheet = workbook.createSheet("Data");
            int rowIdx = 0;
            for (org.apache.commons.csv.CSVRecord record : parser) {
                Row row = sheet.createRow(rowIdx++);
                for (int c = 0; c < record.size(); c++) {
                    row.createCell(c).setCellValue(record.get(c));
                }
            }
            if (sheet.getRow(0) == null) {
                throw badRequest("The first row must contain the column names");
            }

            DataFormatter formatter = new DataFormatter();
            Map<String, Integer> columns = new HashMap<>();
            Row header = sheet.getRow(0);
            for (Cell cell : header) {
                String key = normalise(formatter.formatCellValue(cell));
                if (!key.isEmpty()) {
                    columns.put(key, cell.getColumnIndex());
                }
            }
            for (String required : requiredHeaders) {
                if (!columns.containsKey(normalise(required))) {
                    throw badRequest("Missing column: " + required);
                }
            }

            List<Row> rows = new ArrayList<>();
            for (int i = 1; i <= sheet.getLastRowNum(); i++) {
                Row row = sheet.getRow(i);
                if (row != null && !isBlankRow(row, formatter)) {
                    rows.add(row);
                }
            }
            if (rows.size() > MAX_ROWS) {
                throw badRequest("At most " + MAX_ROWS + " rows per file");
            }
            return new Table(columns, rows, formatter);
        } catch (ResponseStatusException e) {
            throw e;
        } catch (Exception e) {
            throw badRequest("The file could not be read. Is it a valid CSV file?");
        }
    }

    private boolean isBlankRow(Row row, DataFormatter formatter) {
        for (int c = 0; c < row.getLastCellNum(); c++) {
            Cell cell = row.getCell(c);
            if (cell != null && !formatter.formatCellValue(cell).isBlank()) {
                return false;
            }
        }
        return true;
    }

    /** Text of a cell by column name, or null when the cell is empty. */
    private String text(Table table, Row row, String column) {
        Integer index = table.columns().get(normalise(column));
        if (index == null) {
            return null;
        }
        Cell cell = row.getCell(index);
        if (cell == null) {
            return null;
        }
        String value = table.formatter().formatCellValue(cell).trim();
        return value.isEmpty() ? null : value;
    }

    private <E extends Enum<E>> E parseEnum(Table table, Row row, String column, Class<E> type) {
        String value = text(table, row, column);
        if (value == null) {
            return null;
        }
        String key = value.toUpperCase(Locale.ROOT).replaceAll("[\\s-]+", "_").replace("+", "_PLUS");
        try {
            return Enum.valueOf(type, key);
        } catch (IllegalArgumentException e) {
            throw badRequest("Unknown " + column + ": " + value + ". Allowed: " + allowed(type));
        }
    }

    private Double parseDouble(Table table, Row row, String column) {
        String value = text(table, row, column);
        if (value == null) {
            return null;
        }
        try {
            return Double.valueOf(value);
        } catch (NumberFormatException e) {
            throw badRequest(column + " must be a number");
        }
    }

    private boolean parseBoolean(Table table, Row row, String column) {
        String value = text(table, row, column);
        if (value == null) {
            return false;
        }
        switch (value.toLowerCase(Locale.ROOT)) {
            case "yes", "y", "true", "1" -> {
                return true;
            }
            case "no", "n", "false", "0" -> {
                return false;
            }
            default -> throw badRequest(column + " must be yes or no");
        }
    }

    // =====================================================================
    // Helpers
    // =====================================================================

    private <T> void requireValid(T request) {
        Set<ConstraintViolation<T>> violations = validator.validate(request);
        if (!violations.isEmpty()) {
            String message = violations.stream()
                    .map(v -> v.getPropertyPath() + ": " + v.getMessage())
                    .sorted()
                    .collect(Collectors.joining("; "));
            throw badRequest(message);
        }
    }

    private void requireAdmin(User actor) {
        if (actor == null || actor.getRole() != UserRole.ADMIN) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only an admin can upload master data");
        }
    }

    private MdmRowResult.Status failureStatus(boolean dryRun) {
        return dryRun ? MdmRowResult.Status.INVALID : MdmRowResult.Status.FAILED;
    }

    private MdmRowResult result(int row, String key, MdmRowResult.Status status, String message) {
        return MdmRowResult.builder().row(row).key(key).status(status).message(message).build();
    }

    private static String normalise(String column) {
        return column.replaceAll("[\\s_]", "").toLowerCase(Locale.ROOT);
    }

    private static String lower(String value) {
        return value.trim().toLowerCase(Locale.ROOT);
    }

    private static String lowerOrNull(String value) {
        return value == null ? null : lower(value);
    }

    private static String allowed(Class<? extends Enum<?>> type) {
        return Arrays.stream(type.getEnumConstants()).map(e -> e.name()).collect(Collectors.joining(", "));
    }

    private static String allowedUserRoles() {
        return Arrays.stream(UserRole.values())
                .filter(role -> role != UserRole.ADMIN)
                .map(Enum::name)
                .collect(Collectors.joining(", "));
    }

    private ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
