package com.bnagritech.tradesphere.mdm.service.impl;

import com.bnagritech.tradesphere.auth.dto.CreateUserRequest;
import com.bnagritech.tradesphere.auth.dto.TempPasswordResponse;
import com.bnagritech.tradesphere.auth.model.User;
import com.bnagritech.tradesphere.auth.repository.UserRepository;
import com.bnagritech.tradesphere.auth.service.UserService;
import com.bnagritech.tradesphere.beat.dto.BeatsRequest;
import com.bnagritech.tradesphere.beat.model.Beat;
import com.bnagritech.tradesphere.beat.repository.BeatRepository;
import com.bnagritech.tradesphere.beat.service.BeatService;
import com.bnagritech.tradesphere.common.enums.*;
import com.bnagritech.tradesphere.distributor.dto.DistributorRequest;
import com.bnagritech.tradesphere.distributor.model.Distributor;
import com.bnagritech.tradesphere.distributor.repository.DistributorRepository;
import com.bnagritech.tradesphere.distributor.service.DistributorService;
import com.bnagritech.tradesphere.mdm.dto.BulkUploadJobResponse;
import com.bnagritech.tradesphere.mdm.dto.MdmEntity;
import com.bnagritech.tradesphere.mdm.model.BulkUploadFailedRow;
import com.bnagritech.tradesphere.mdm.model.BulkUploadJob;
import com.bnagritech.tradesphere.mdm.model.BulkUploadStatus;
import com.bnagritech.tradesphere.mdm.repository.BulkUploadFailedRowRepository;
import com.bnagritech.tradesphere.mdm.repository.BulkUploadJobRepository;
import com.bnagritech.tradesphere.mdm.service.BulkUploadService;
import com.bnagritech.tradesphere.mdm.util.CsvFileReader;
import com.bnagritech.tradesphere.mdm.util.StreamingExcelReader;
import com.bnagritech.tradesphere.mdm.util.StreamingExcelReader.ParsedRow;
import com.bnagritech.tradesphere.mdm.util.StreamingExcelReader.ParsedSheet;
import com.bnagritech.tradesphere.outlet.dto.CreateOutletRequest;
import com.bnagritech.tradesphere.outlet.dto.OutletAddressDto;
import com.bnagritech.tradesphere.outlet.dto.OutletLocationDto;
import com.bnagritech.tradesphere.outlet.model.Outlet;
import com.bnagritech.tradesphere.outlet.repository.OutletRepository;
import com.bnagritech.tradesphere.outlet.service.OutletService;
import com.bnagritech.tradesphere.product.dto.CreateProductRequest;
import com.bnagritech.tradesphere.product.model.Product;
import com.bnagritech.tradesphere.product.repository.ProductRepository;
import com.bnagritech.tradesphere.product.service.ProductService;
import com.bnagritech.tradesphere.territory.model.Territory;
import com.bnagritech.tradesphere.territory.repository.TerritoryRepository;
import com.bnagritech.tradesphere.warehouse.dto.WarehouseRequest;
import com.bnagritech.tradesphere.warehouse.model.Warehouse;
import com.bnagritech.tradesphere.warehouse.repository.WarehouseRepository;
import com.bnagritech.tradesphere.warehouse.service.WarehouseService;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Async;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class BulkUploadServiceImpl implements BulkUploadService {

    private static final int BATCH_SIZE = 500;
    private static final Path UPLOAD_DIR = Path.of("uploads", "mdm-bulk");

    // Required headers per entity (must match MdmServiceImpl's normalised names)
    private static final List<String> PRODUCT_REQUIRED = List.of("skuCode", "name", "category", "unit", "mrp", "sellingPrice");
    private static final List<String> USER_REQUIRED = List.of("userName", "fullName", "phoneNumber", "role", "managerUserName");
    private static final List<String> OUTLET_REQUIRED = List.of("name", "phoneNumber", "type", "address", "city", "state", "pinCode", "latitude", "longitude");
    private static final List<String> BEAT_REQUIRED = List.of("beatId", "territoryId", "beatDays");
    private static final List<String> DISTRIBUTOR_REQUIRED = List.of("distributorId", "distributorName");
    private static final List<String> WAREHOUSE_REQUIRED = List.of("warehouseId", "warehouseName");

    private final BulkUploadJobRepository jobRepository;
    private final BulkUploadFailedRowRepository failedRowRepository;
    private final MongoTemplate mongoTemplate;
    private final Validator validator;

    private final OutletService outletService;
    private final UserService userService;
    private final ProductService productService;
    private final BeatService beatService;
    private final DistributorService distributorService;
    private final WarehouseService warehouseService;

    private final UserRepository userRepository;
    private final ProductRepository productRepository;
    private final OutletRepository outletRepository;
    private final BeatRepository beatRepository;
    private final TerritoryRepository territoryRepository;
    private final DistributorRepository distributorRepository;
    private final WarehouseRepository warehouseRepository;

    // =====================================================================
    // Public API
    // =====================================================================

    @Override
    public BulkUploadJobResponse startJob(String entity, MultipartFile file, boolean dryRun, User actor) {
        requireAdmin(actor);
        MdmEntity type = MdmEntity.parse(entity);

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

        Path savedFile = saveFile(file);

        BulkUploadJob job = BulkUploadJob.builder()
                .entity(type.name())
                .uploadedBy(actor.getUsername())
                .fileName(fileName)
                .savedFilePath(savedFile.toString())
                .dryRun(dryRun)
                .status(BulkUploadStatus.PENDING)
                .build();
        job = jobRepository.save(job);

        log.info("Bulk upload job {} created: entity={}, dryRun={}, file={}", job.getId(), type, dryRun, fileName);
        processJobAsync(job.getId(), actor);
        return BulkUploadJobResponse.from(job);
    }

    @Override
    public BulkUploadJobResponse getJobStatus(String jobId, User actor) {
        requireAdmin(actor);
        BulkUploadJob job = jobRepository.findById(jobId)
                .orElseThrow(() -> notFound("Job not found"));
        if (!job.getUploadedBy().equals(actor.getUsername())
                && actor.getRole() != UserRole.ADMIN) {
            throw notFound("Job not found");
        }
        return BulkUploadJobResponse.from(job);
    }

    @Override
    public List<BulkUploadJobResponse> getJobHistory(User actor) {
        requireAdmin(actor);
        return jobRepository.findByUploadedByOrderByCreatedAtDesc(actor.getUsername())
                .stream().map(BulkUploadJobResponse::from).toList();
    }

    @Override
    public byte[] getFailedRowsExcel(String jobId, User actor) {
        requireAdmin(actor);
        BulkUploadJob job = jobRepository.findById(jobId)
                .orElseThrow(() -> notFound("Job not found"));
        if (!job.getUploadedBy().equals(actor.getUsername())) {
            throw notFound("Job not found");
        }

        List<BulkUploadFailedRow> failed = failedRowRepository.findByJobIdOrderByRowAsc(jobId);
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Failed Rows");
            CellStyle headerStyle = wb.createCellStyle();
            Font bold = wb.createFont();
            bold.setBold(true);
            headerStyle.setFont(bold);

            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("Row");
            header.createCell(1).setCellValue("Key");
            header.createCell(2).setCellValue("Error");
            for (int c = 0; c < 3; c++) header.getCell(c).setCellStyle(headerStyle);

            int r = 1;
            for (BulkUploadFailedRow fr : failed) {
                Row row = sheet.createRow(r++);
                row.createCell(0).setCellValue(fr.getRow());
                row.createCell(1).setCellValue(fr.getKey() != null ? fr.getKey() : "");
                row.createCell(2).setCellValue(fr.getReason() != null ? fr.getReason() : "");
            }
            sheet.setColumnWidth(0, 10 * 256);
            sheet.setColumnWidth(1, 30 * 256);
            sheet.setColumnWidth(2, 80 * 256);

            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not generate the failed rows file");
        }
    }

    @Override
    public BulkUploadJobResponse startImportFromValidation(String validationJobId, User actor) {
        requireAdmin(actor);
        BulkUploadJob validationJob = jobRepository.findById(validationJobId)
                .orElseThrow(() -> notFound("Job not found"));
        if (!validationJob.getUploadedBy().equals(actor.getUsername())) {
            throw notFound("Job not found");
        }
        if (!validationJob.isDryRun()) {
            throw badRequest("This job was not a validation run");
        }
        if (validationJob.getStatus() != BulkUploadStatus.COMPLETED) {
            throw badRequest("Validation has not completed yet");
        }
        if (validationJob.getSavedFilePath() == null || !Files.exists(Path.of(validationJob.getSavedFilePath()))) {
            throw badRequest("The uploaded file has been cleaned up. Please upload again.");
        }

        validationJob.setImportTriggered(true);
        jobRepository.save(validationJob);

        BulkUploadJob importJob = BulkUploadJob.builder()
                .entity(validationJob.getEntity())
                .uploadedBy(actor.getUsername())
                .fileName(validationJob.getFileName())
                .savedFilePath(validationJob.getSavedFilePath())
                .dryRun(false)
                .status(BulkUploadStatus.PENDING)
                .build();
        importJob = jobRepository.save(importJob);

        log.info("Import job {} started from validation job {}", importJob.getId(), validationJobId);
        processJobAsync(importJob.getId(), actor);
        return BulkUploadJobResponse.from(importJob);
    }

    // =====================================================================
    // Async processing
    // =====================================================================

    @Async("mdmBulkExecutor")
    public void processJobAsync(String jobId, User actor) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(actor, null, actor.getAuthorities()));
        try {
            BulkUploadJob job = jobRepository.findById(jobId).orElse(null);
            if (job == null || job.getStatus() != BulkUploadStatus.PENDING) return;

            job.setStatus(BulkUploadStatus.PROCESSING);
            jobRepository.save(job);

            MdmEntity type = MdmEntity.parse(job.getEntity());
            Path filePath = Path.of(job.getSavedFilePath());
            ParsedSheet sheet = isCsvFile(job.getFileName())
                    ? CsvFileReader.read(filePath, requiredHeadersOf(type))
                    : StreamingExcelReader.read(filePath, requiredHeadersOf(type));

            List<ParsedRow> rows = sheet.rows();
            job.setTotalRows(rows.size());
            jobRepository.save(job);

            if (rows.isEmpty()) {
                job.setStatus(BulkUploadStatus.COMPLETED);
                job.setCompletedAt(Instant.now());
                jobRepository.save(job);
                return;
            }

            switch (type) {
                case PRODUCT -> processProductRows(job, rows, actor);
                case USER -> processUserRows(job, rows, actor);
                case OUTLET -> processOutletRows(job, rows, actor);
                case BEAT -> processBeatRows(job, rows, actor);
                case DISTRIBUTOR -> processDistributorRows(job, rows, actor);
                case WAREHOUSE -> processWarehouseRows(job, rows, actor);
            }

            job.setStatus(BulkUploadStatus.COMPLETED);
            job.setCompletedAt(Instant.now());
            jobRepository.save(job);

            log.info("Bulk upload job {} completed: passed={}, failed={}", jobId, job.getPassedRows(), job.getFailedRows());
        } catch (Exception e) {
            log.error("Bulk upload job {} failed", jobId, e);
            jobRepository.findById(jobId).ifPresent(job -> {
                job.setStatus(BulkUploadStatus.FAILED);
                job.setErrorMessage(e.getMessage() != null ? e.getMessage() : "Unexpected error");
                job.setCompletedAt(Instant.now());
                jobRepository.save(job);
            });
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    // =====================================================================
    // Products
    // =====================================================================

    private void processProductRows(BulkUploadJob job, List<ParsedRow> rows, User actor) {
        boolean dryRun = job.isDryRun();
        Set<String> existingSkus = new HashSet<>(mongoTemplate.findDistinct("skuCode", Product.class, String.class));
        Set<String> skusInFile = new HashSet<>();
        BatchProgress bp = new BatchProgress(job);

        for (ParsedRow row : rows) {
            String skuText = v(row, "skucode");
            String sku = skuText == null ? null : skuText.trim().toUpperCase(Locale.ROOT);
            try {
                CreateProductRequest request = CreateProductRequest.builder()
                        .skuCode(skuText)
                        .name(v(row, "name"))
                        .description(v(row, "description"))
                        .brand(v(row, "brand"))
                        .category(v(row, "category"))
                        .unit(parseEnum(row, "unit", ProductUnit.class))
                        .packSize(v(row, "packsize"))
                        .hsnCode(v(row, "hsncode"))
                        .imageUrl(v(row, "imageurl"))
                        .mrp(parseMoney(row, "mrp"))
                        .sellingPrice(parseMoney(row, "sellingprice"))
                        .build();
                requireValid(request);

                if (sku == null || sku.isEmpty()) throw badRequest("skuCode is required");
                if (!skusInFile.add(sku)) {
                    throw badRequest("skuCode " + sku + " appears more than once in the file");
                }
                if (request.getSellingPrice() != null && request.getMrp() != null
                        && request.getSellingPrice().compareTo(request.getMrp()) > 0) {
                    throw badRequest("sellingPrice cannot be above the MRP");
                }
                if (existingSkus.contains(sku)) {
                    throw badRequest("SKU code already exists: " + sku);
                }

                if (dryRun) {
                    bp.pass();
                } else {
                    productService.createProduct(request, actor);
                    existingSkus.add(sku);
                    bp.pass();
                }
            } catch (ResponseStatusException e) {
                bp.fail(row.excelRowNum(), sku, e.getReason());
            } catch (RuntimeException e) {
                log.error("Error processing product row {}", row.excelRowNum(), e);
                bp.fail(row.excelRowNum(), sku, "Unexpected error. Please retry.");
            }
            bp.tick(row.excelRowNum());
        }
        bp.flush();
    }

    // =====================================================================
    // Users (with topological sort for manager ordering)
    // =====================================================================

    private void processUserRows(BulkUploadJob job, List<ParsedRow> rows, User actor) {
        boolean dryRun = job.isDryRun();

        Set<String> existingUserNames = new HashSet<>(mongoTemplate.findDistinct("userName", User.class, String.class));
        Set<String> existingPhones = new HashSet<>(mongoTemplate.findDistinct("phoneNumber", User.class, String.class));
        Set<String> existingEmails = new HashSet<>();
        mongoTemplate.findDistinct("email", User.class, String.class)
                .forEach(e -> { if (e != null) existingEmails.add(e.toLowerCase(Locale.ROOT)); });

        Map<String, User> allUsers = new HashMap<>();
        userRepository.findAll().forEach(u -> allUsers.put(u.getUsername().toLowerCase(Locale.ROOT), u));

        rows = topologicalSortUsers(rows, allUsers.keySet());

        Set<String> namesInFile = new HashSet<>();
        Set<String> phonesInFile = new HashSet<>();
        Set<String> emailsInFile = new HashSet<>();
        BatchProgress bp = new BatchProgress(job);

        for (ParsedRow row : rows) {
            String userName = v(row, "username");
            String login = userName == null ? null : userName.trim().toLowerCase(Locale.ROOT);
            try {
                if (userName == null) throw badRequest("userName is required");
                String roleText = v(row, "role");
                if (roleText == null) throw badRequest("role is required");
                UserRole role = parseRole(roleText);

                String managerUserName = v(row, "managerusername");
                if (role != UserRole.ADMIN && managerUserName == null) throw badRequest("managerUserName is required for " + role);

                User manager = null;
                if (managerUserName != null) {
                    String managerLogin = managerUserName.trim().toLowerCase(Locale.ROOT);
                    manager = allUsers.get(managerLogin);
                    if (manager == null) throw badRequest("Manager not found: " + managerUserName);
                    if (manager.getStatus() != UserStatus.ACTIVE) {
                        throw badRequest("The manager is not active: " + managerUserName);
                    }
                    if (!manager.getRole().allowedChildren().contains(role)) {
                        throw badRequest(role + " cannot report to " + manager.getRole());
                    }
                }

                String phone = v(row, "phonenumber");
                String email = v(row, "email");
                String territoryIdsText = v(row, "territoryids");
                List<String> tIds = territoryIdsText == null ? List.of()
                        : Arrays.stream(territoryIdsText.split(","))
                                .map(String::trim).filter(s -> !s.isEmpty()).toList();
                CreateUserRequest request = CreateUserRequest.builder()
                        .userName(userName)
                        .fullName(v(row, "fullname"))
                        .email(email)
                        .phoneNumber(phone)
                        .role(role)
                        .managerId(manager != null ? manager.getId() : null)
                        .territoryIds(tIds)
                        .build();
                requireValid(request);

                if (!namesInFile.add(login)) {
                    throw badRequest("userName " + userName + " appears more than once in the file");
                }
                if (phone != null && !phonesInFile.add(phone)) {
                    throw badRequest("phoneNumber " + phone + " appears more than once in the file");
                }
                if (email != null && !emailsInFile.add(email.toLowerCase(Locale.ROOT))) {
                    throw badRequest("email " + email + " appears more than once in the file");
                }
                if (existingUserNames.contains(login)) {
                    throw badRequest("userName is already used: " + userName);
                }
                if (phone != null && existingPhones.contains(phone)) {
                    throw badRequest("phoneNumber is already used: " + phone);
                }
                if (email != null && existingEmails.contains(email.toLowerCase(Locale.ROOT))) {
                    throw badRequest("email is already used: " + email);
                }

                if (dryRun) {
                    // Mark as "would exist" for subsequent rows that reference this user as manager
                    existingUserNames.add(login);
                    bp.pass();
                } else {
                    TempPasswordResponse created = userService.createUser(request);
                    existingUserNames.add(login);
                    if (phone != null) existingPhones.add(phone);
                    if (email != null) existingEmails.add(email.toLowerCase(Locale.ROOT));
                    User newUser = userRepository.findByUserName(login).orElse(null);
                    if (newUser != null) allUsers.put(login, newUser);
                    bp.pass();
                }
            } catch (ResponseStatusException e) {
                bp.fail(row.excelRowNum(), login, e.getReason());
            } catch (RuntimeException e) {
                log.error("Error processing user row {}", row.excelRowNum(), e);
                bp.fail(row.excelRowNum(), login, "Unexpected error. Please retry.");
            }
            bp.tick(row.excelRowNum());
        }
        bp.flush();
    }

    private List<ParsedRow> topologicalSortUsers(List<ParsedRow> rows, Set<String> existingUserNames) {
        Map<String, ParsedRow> byUserName = new LinkedHashMap<>();
        for (ParsedRow row : rows) {
            String un = v(row, "username");
            if (un != null) byUserName.put(un.trim().toLowerCase(Locale.ROOT), row);
        }

        Set<String> fileNames = byUserName.keySet();
        Map<String, List<String>> dependents = new HashMap<>();
        Map<String, Integer> inDegree = new HashMap<>();
        fileNames.forEach(n -> inDegree.put(n, 0));

        for (ParsedRow row : rows) {
            String un = v(row, "username");
            String mgr = v(row, "managerusername");
            if (un == null || mgr == null) continue;
            String unLow = un.trim().toLowerCase(Locale.ROOT);
            String mgrLow = mgr.trim().toLowerCase(Locale.ROOT);
            if (fileNames.contains(mgrLow) && !existingUserNames.contains(mgrLow)) {
                dependents.computeIfAbsent(mgrLow, k -> new ArrayList<>()).add(unLow);
                inDegree.merge(unLow, 1, Integer::sum);
            }
        }

        Deque<String> queue = new ArrayDeque<>();
        for (Map.Entry<String, Integer> e : inDegree.entrySet()) {
            if (e.getValue() == 0) queue.add(e.getKey());
        }

        List<ParsedRow> sorted = new ArrayList<>(rows.size());
        Set<String> visited = new HashSet<>();
        while (!queue.isEmpty()) {
            String current = queue.poll();
            if (byUserName.containsKey(current) && visited.add(current)) {
                sorted.add(byUserName.get(current));
            }
            for (String dep : dependents.getOrDefault(current, List.of())) {
                int deg = inDegree.merge(dep, -1, Integer::sum);
                if (deg == 0) queue.add(dep);
            }
        }

        for (ParsedRow row : rows) {
            String un = v(row, "username");
            String key = un == null ? null : un.trim().toLowerCase(Locale.ROOT);
            if (key == null || !visited.contains(key)) {
                sorted.add(row);
            }
        }
        return sorted;
    }

    // =====================================================================
    // Outlets
    // =====================================================================

    private void processOutletRows(BulkUploadJob job, List<ParsedRow> rows, User actor) {
        boolean dryRun = job.isDryRun();
        Set<String> existingCodes = new HashSet<>(mongoTemplate.findDistinct("externalCode", Outlet.class, String.class));
        existingCodes.remove(null);
        Set<String> codesInFile = new HashSet<>();
        BatchProgress bp = new BatchProgress(job);

        for (ParsedRow row : rows) {
            String externalCode = v(row, "externalcode");
            try {
                CreateOutletRequest request = buildOutletRequest(row);
                requireValid(request);

                if (externalCode != null) {
                    if (!codesInFile.add(externalCode)) {
                        throw badRequest("externalCode " + externalCode + " appears more than once in the file");
                    }
                    if (existingCodes.contains(externalCode)) {
                        throw badRequest("externalCode is already used by another outlet");
                    }
                }

                if (dryRun) {
                    bp.pass();
                } else {
                    outletService.createOutlet(request, actor);
                    if (externalCode != null) existingCodes.add(externalCode);
                    bp.pass();
                }
            } catch (ResponseStatusException e) {
                bp.fail(row.excelRowNum(), externalCode, e.getReason());
            } catch (RuntimeException e) {
                log.error("Error processing outlet row {}", row.excelRowNum(), e);
                bp.fail(row.excelRowNum(), externalCode, "Unexpected error. Please retry.");
            }
            bp.tick(row.excelRowNum());
        }
        bp.flush();
    }

    private CreateOutletRequest buildOutletRequest(ParsedRow row) {
        OutletAddressDto address = OutletAddressDto.builder()
                .address(v(row, "address")).area(v(row, "area"))
                .city(v(row, "city")).state(v(row, "state"))
                .pinCode(v(row, "pincode")).landmark(v(row, "landmark")).build();

        OutletLocationDto location = OutletLocationDto.builder()
                .latitude(parseDouble(row, "latitude"))
                .longitude(parseDouble(row, "longitude"))
                .accuracyMeters(parseDouble(row, "accuracymeters"))
                .build();

        return CreateOutletRequest.builder()
                .outletCode(v(row, "outletcode"))
                .externalCode(v(row, "externalcode")).name(v(row, "name"))
                .ownerName(v(row, "ownername")).phoneNumber(v(row, "phonenumber"))
                .alternatePhoneNumber(v(row, "alternatephonenumber"))
                .email(v(row, "email")).gstNumber(v(row, "gstnumber"))
                .type(parseEnum(row, "type", OutletType.class))
                .grade(parseEnum(row, "grade", OutletGrade.class))
                .address(address).location(location)
                .territoryId(v(row, "territoryid")).beatId(v(row, "beatid"))
                .ignoreDuplicateWarning(parseBoolean(row, "ignoreduplicatewarning"))
                .build();
    }

    // =====================================================================
    // Beats
    // =====================================================================

    private void processBeatRows(BulkUploadJob job, List<ParsedRow> rows, User actor) {
        boolean dryRun = job.isDryRun();
        Set<String> existingBeatIds = new HashSet<>(mongoTemplate.findDistinct("beatId", Beat.class, String.class));
        Set<String> existingTerritories = new HashSet<>(mongoTemplate.findDistinct("territoryId", Territory.class, String.class));
        Set<String> existingOutletCodes = new HashSet<>(mongoTemplate.findDistinct("outletCode", Outlet.class, String.class));
        Set<String> beatsInFile = new HashSet<>();
        BatchProgress bp = new BatchProgress(job);

        for (ParsedRow row : rows) {
            String beatId = v(row, "beatid");
            try {
                if (beatId == null) throw badRequest("beatId is required");
                String territoryId = v(row, "territoryid");
                if (territoryId == null) throw badRequest("territoryId is required");

                BeatStatus status = parseEnum(row, "beatstatus", BeatStatus.class);
                BeatsRequest request = BeatsRequest.builder()
                        .beatId(beatId).territoryId(territoryId)
                        .state(v(row, "state")).city(v(row, "city"))
                        .outletIds(splitList(v(row, "outletcodes")))
                        .beatDays(parseEnumList(row, "beatdays", BeatDay.class))
                        .frequency(parseEnum(row, "frequency", BeatFrequency.class))
                        .beatStatus(status != null ? status : BeatStatus.ACTIVE)
                        .build();
                requireValid(request);

                if (!beatsInFile.add(beatId)) {
                    throw badRequest("beatId " + beatId + " appears more than once in the file");
                }
                if (existingBeatIds.contains(beatId)) {
                    throw badRequest("Beat ID already exists: " + beatId);
                }
                if (!existingTerritories.contains(territoryId)) {
                    throw badRequest("Territory not found: " + territoryId);
                }
                for (String oc : request.getOutletIds()) {
                    if (!existingOutletCodes.contains(oc)) throw badRequest("Outlet not found: " + oc);
                }

                if (dryRun) {
                    bp.pass();
                } else {
                    beatService.createBeat(request);
                    existingBeatIds.add(beatId);
                    bp.pass();
                }
            } catch (ResponseStatusException e) {
                bp.fail(row.excelRowNum(), beatId, e.getReason());
            } catch (RuntimeException e) {
                log.error("Error processing beat row {}", row.excelRowNum(), e);
                bp.fail(row.excelRowNum(), beatId, "Unexpected error. Please retry.");
            }
            bp.tick(row.excelRowNum());
        }
        bp.flush();
    }

    // =====================================================================
    // Distributors
    // =====================================================================

    /**
     * Dry run only: an outlet given to one distributor in this file cannot also be given to another one.
     * Checks every outlet first, then records this row's outlets as belonging to its distributor.
     */
    private void requireOutletsNotSharedInFile(Map<String, String> ownersInFile, String distributorId,
                                               List<String> outletCodes) {
        for (String oc : outletCodes) {
            String owner = ownersInFile.get(oc);
            if (owner != null && !owner.equals(distributorId)) {
                throw badRequest("Outlet " + oc + " is already given to distributor " + owner
                        + " in this file. An outlet can belong to only one distributor.");
            }
        }
        for (String oc : outletCodes) {
            ownersInFile.put(oc, distributorId);
        }
    }

    private void processDistributorRows(BulkUploadJob job, List<ParsedRow> rows, User actor) {
        boolean dryRun = job.isDryRun();
        Set<String> existingIds = new HashSet<>(mongoTemplate.findDistinct("distributorId", Distributor.class, String.class));
        Set<String> existingNames = new HashSet<>();
        mongoTemplate.findDistinct("distributorName", Distributor.class, String.class)
                .forEach(n -> { if (n != null) existingNames.add(n.toLowerCase(Locale.ROOT)); });
        Set<String> existingOutletCodes = new HashSet<>(mongoTemplate.findDistinct("outletCode", Outlet.class, String.class));

        Set<String> idsInFile = new HashSet<>();
        Set<String> namesInFile = new HashSet<>();
        Map<String, String> outletOwnersInFile = new HashMap<>();
        BatchProgress bp = new BatchProgress(job);

        for (ParsedRow row : rows) {
            String idText = v(row, "distributorid");
            String id = idText == null ? null : idText.trim().toUpperCase(Locale.ROOT);
            try {
                if (idText == null) throw badRequest("distributorId is required");
                DistributorRequest request = DistributorRequest.builder()
                        .distributorId(idText)
                        .distributorName(v(row, "distributorname"))
                        .address(v(row, "address"))
                        .associatedOutlets(splitList(v(row, "associatedoutlets")))
                        .build();
                requireValid(request);
                if (request.getDistributorName() == null) throw badRequest("distributorName is required");

                if (!idsInFile.add(id)) throw badRequest("distributorId " + id + " appears more than once in the file");
                String nameLower = request.getDistributorName().toLowerCase(Locale.ROOT);
                if (!namesInFile.add(nameLower)) {
                    throw badRequest("distributorName " + request.getDistributorName() + " appears more than once in the file");
                }
                if (existingIds.contains(id)) throw badRequest("Distributor ID already exists: " + id);
                if (existingNames.contains(nameLower)) {
                    throw badRequest("Distributor name already exists: " + request.getDistributorName());
                }
                for (String oc : request.getAssociatedOutlets()) {
                    if (!existingOutletCodes.contains(oc)) throw badRequest("Outlet not found: " + oc);
                }

                if (dryRun) {
                    // Same rule as the import: no outlet already with another distributor, and none given to two
                    // distributors in this file (rows are not saved yet, so the database cannot catch that)
                    distributorService.requireOutletsAvailable(id, request.getAssociatedOutlets());
                    requireOutletsNotSharedInFile(outletOwnersInFile, id, request.getAssociatedOutlets());
                    bp.pass();
                } else {
                    distributorService.createDistributor(request, actor);
                    existingIds.add(id);
                    existingNames.add(nameLower);
                    bp.pass();
                }
            } catch (ResponseStatusException e) {
                bp.fail(row.excelRowNum(), id, e.getReason());
            } catch (RuntimeException e) {
                log.error("Error processing distributor row {}", row.excelRowNum(), e);
                bp.fail(row.excelRowNum(), id, "Unexpected error. Please retry.");
            }
            bp.tick(row.excelRowNum());
        }
        bp.flush();
    }

    // =====================================================================
    // Warehouses
    // =====================================================================

    private void processWarehouseRows(BulkUploadJob job, List<ParsedRow> rows, User actor) {
        boolean dryRun = job.isDryRun();
        Set<String> existingIds = new HashSet<>(mongoTemplate.findDistinct("warehouseId", Warehouse.class, String.class));
        Set<String> existingNames = new HashSet<>();
        mongoTemplate.findDistinct("warehouseName", Warehouse.class, String.class)
                .forEach(n -> { if (n != null) existingNames.add(n.toLowerCase(Locale.ROOT)); });
        Set<String> existingDistIds = new HashSet<>(mongoTemplate.findDistinct("distributorId", Distributor.class, String.class));

        Set<String> idsInFile = new HashSet<>();
        Set<String> namesInFile = new HashSet<>();
        BatchProgress bp = new BatchProgress(job);

        for (ParsedRow row : rows) {
            String idText = v(row, "warehouseid");
            String id = idText == null ? null : idText.trim().toUpperCase(Locale.ROOT);
            try {
                if (idText == null) throw badRequest("warehouseId is required");
                WarehouseRequest request = WarehouseRequest.builder()
                        .warehouseId(idText)
                        .warehouseName(v(row, "warehousename"))
                        .address(v(row, "address"))
                        .associatedDistributors(splitList(v(row, "associateddistributors")))
                        .build();
                requireValid(request);
                if (request.getWarehouseName() == null) throw badRequest("warehouseName is required");

                if (!idsInFile.add(id)) throw badRequest("warehouseId " + id + " appears more than once in the file");
                String nameLower = request.getWarehouseName().toLowerCase(Locale.ROOT);
                if (!namesInFile.add(nameLower)) {
                    throw badRequest("warehouseName " + request.getWarehouseName() + " appears more than once in the file");
                }
                if (existingIds.contains(id)) throw badRequest("Warehouse ID already exists: " + id);
                if (existingNames.contains(nameLower)) {
                    throw badRequest("Warehouse name already exists: " + request.getWarehouseName());
                }
                for (String did : request.getAssociatedDistributors()) {
                    String dUpper = did.trim().toUpperCase(Locale.ROOT);
                    if (!existingDistIds.contains(dUpper)) throw badRequest("Distributor not found: " + dUpper);
                }

                if (dryRun) {
                    bp.pass();
                } else {
                    warehouseService.createWarehouse(request, actor);
                    existingIds.add(id);
                    existingNames.add(nameLower);
                    bp.pass();
                }
            } catch (ResponseStatusException e) {
                bp.fail(row.excelRowNum(), id, e.getReason());
            } catch (RuntimeException e) {
                log.error("Error processing warehouse row {}", row.excelRowNum(), e);
                bp.fail(row.excelRowNum(), id, "Unexpected error. Please retry.");
            }
            bp.tick(row.excelRowNum());
        }
        bp.flush();
    }

    // =====================================================================
    // Batch progress tracker
    // =====================================================================

    private class BatchProgress {
        final BulkUploadJob job;
        final List<BulkUploadFailedRow> failedBatch = new ArrayList<>();
        int processed, passed, failed;

        BatchProgress(BulkUploadJob job) { this.job = job; }

        void pass() { passed++; }

        void fail(int excelRow, String key, String reason) {
            failed++;
            failedBatch.add(BulkUploadFailedRow.builder()
                    .jobId(job.getId()).row(excelRow).key(key).reason(reason).build());
        }

        void tick(int excelRow) {
            processed++;
            if (processed % BATCH_SIZE == 0) flush();
        }

        void flush() {
            if (!failedBatch.isEmpty()) {
                failedRowRepository.saveAll(failedBatch);
                failedBatch.clear();
            }
            job.setProcessedRows(processed);
            job.setPassedRows(passed);
            job.setFailedRows(failed);
            jobRepository.save(job);
        }
    }

    // =====================================================================
    // Value parsers (same logic as MdmServiceImpl, works with ParsedRow)
    // =====================================================================

    private static String v(ParsedRow row, String normalizedCol) {
        return row.values().get(normalizedCol);
    }

    private <E extends Enum<E>> E parseEnum(ParsedRow row, String col, Class<E> type) {
        String val = v(row, col);
        if (val == null) return null;
        String key = val.toUpperCase(Locale.ROOT).replaceAll("[\\s-]+", "_").replace("+", "_PLUS");
        try {
            return Enum.valueOf(type, key);
        } catch (IllegalArgumentException e) {
            throw badRequest("Unknown " + col + ": " + val + ". Allowed: " + allowed(type));
        }
    }

    private <E extends Enum<E>> List<E> parseEnumList(ParsedRow row, String col, Class<E> type) {
        List<E> values = new ArrayList<>();
        for (String item : splitList(v(row, col))) {
            String key = item.toUpperCase(Locale.ROOT).replaceAll("[\\s-]+", "_");
            try {
                values.add(Enum.valueOf(type, key));
            } catch (IllegalArgumentException e) {
                throw badRequest("Unknown " + col + ": " + item + ". Allowed: " + allowed(type));
            }
        }
        return values;
    }

    private UserRole parseRole(String text) {
        String key = text.trim().toUpperCase(Locale.ROOT).replaceAll("[\\s-]+", "_");
        try {
            return UserRole.valueOf(key);
        } catch (IllegalArgumentException e) {
            throw badRequest("Unknown role: " + text);
        }
    }

    private Double parseDouble(ParsedRow row, String col) {
        String val = v(row, col);
        if (val == null) return null;
        try { return Double.valueOf(val); }
        catch (NumberFormatException e) { throw badRequest(col + " must be a number"); }
    }

    private BigDecimal parseMoney(ParsedRow row, String col) {
        String val = v(row, col);
        if (val == null) return null;
        try { return new BigDecimal(val); }
        catch (NumberFormatException e) { throw badRequest(col + " must be a number"); }
    }

    private boolean parseBoolean(ParsedRow row, String col) {
        String val = v(row, col);
        if (val == null) return false;
        return switch (val.toLowerCase(Locale.ROOT)) {
            case "yes", "y", "true", "1" -> true;
            case "no", "n", "false", "0" -> false;
            default -> throw badRequest(col + " must be yes or no");
        };
    }

    private static List<String> splitList(String text) {
        List<String> items = new ArrayList<>();
        if (text != null) {
            for (String part : text.split("[,;|]")) {
                String item = part.trim();
                if (!item.isEmpty()) items.add(item);
            }
        }
        return items;
    }

    private <T> void requireValid(T request) {
        Set<ConstraintViolation<T>> violations = validator.validate(request);
        if (!violations.isEmpty()) {
            String msg = violations.stream().map(v -> v.getPropertyPath() + ": " + v.getMessage())
                    .sorted().collect(Collectors.joining("; "));
            throw badRequest(msg);
        }
    }

    private static <E extends Enum<E>> String allowed(Class<E> type) {
        return Arrays.stream(type.getEnumConstants()).map(Enum::name).collect(Collectors.joining(", "));
    }

    private static List<String> requiredHeadersOf(MdmEntity type) {
        return switch (type) {
            case PRODUCT -> PRODUCT_REQUIRED;
            case USER -> USER_REQUIRED;
            case OUTLET -> OUTLET_REQUIRED;
            case BEAT -> BEAT_REQUIRED;
            case DISTRIBUTOR -> DISTRIBUTOR_REQUIRED;
            case WAREHOUSE -> WAREHOUSE_REQUIRED;
        };
    }

    // =====================================================================
    // File + auth helpers
    // =====================================================================

    private Path saveFile(MultipartFile file) {
        try {
            Path dir = UPLOAD_DIR.toAbsolutePath();
            Files.createDirectories(dir);
            String ext = isCsvFile(file.getOriginalFilename()) ? ".csv" : ".xlsx";
            String unique = UUID.randomUUID() + ext;
            Path target = dir.resolve(unique);
            file.transferTo(target.toFile());
            return target;
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not save the uploaded file");
        }
    }

    private static boolean isCsvFile(String fileName) {
        return fileName != null && fileName.toLowerCase(Locale.ROOT).endsWith(".csv");
    }

    private void requireAdmin(User actor) {
        if (actor == null || actor.getRole() != UserRole.ADMIN) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only an admin can use bulk upload");
        }
    }

    private ResponseStatusException badRequest(String msg) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, msg);
    }

    private ResponseStatusException notFound(String msg) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, msg);
    }
}
