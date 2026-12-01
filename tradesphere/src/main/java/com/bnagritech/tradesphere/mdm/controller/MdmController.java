package com.bnagritech.tradesphere.mdm.controller;

import com.bnagritech.tradesphere.auth.model.User;
import com.bnagritech.tradesphere.mdm.dto.MdmEntity;
import com.bnagritech.tradesphere.mdm.dto.MdmUploadResponse;
import com.bnagritech.tradesphere.mdm.service.MdmService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.Locale;

@RestController
@RequestMapping("/api/mdm")
@RequiredArgsConstructor
public class MdmController {

    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private final MdmService mdmService;

    // GET /api/mdm/templates/{entity}    
    @GetMapping("/templates/{entity}")
    public ResponseEntity<byte[]> downloadTemplate(
            @PathVariable String entity,
            @AuthenticationPrincipal User currentUser) {
        String fileName = MdmEntity.parse(entity).name().toLowerCase(Locale.ROOT) + "-template.xlsx";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + fileName + "\"")
                .contentType(MediaType.parseMediaType(XLSX))
                .body(mdmService.buildTemplate(entity, currentUser));
    }

    // POST /api/mdm/{entity}/upload?dryRun=true   (multipart form, file field named "file")
    // dryRun defaults to true, so an upload saves nothing unless the caller asks for it
    @PostMapping(value = "/{entity}/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<MdmUploadResponse> upload(
            @PathVariable String entity,
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "dryRun", defaultValue = "true") boolean dryRun,
            @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(mdmService.upload(entity, file, dryRun, currentUser));
    }
}
