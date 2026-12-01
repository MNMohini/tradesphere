package com.bnagritech.tradesphere.mdm.service;

import com.bnagritech.tradesphere.auth.model.User;
import com.bnagritech.tradesphere.mdm.dto.MdmUploadResponse;
import org.springframework.web.multipart.MultipartFile;

/**
 * Bulk master data upload (MDM). Admin only.
 * Every upload first runs as a dry run, so the admin can see every row's problems before anything is saved.
 */
public interface MdmService {

    /** An empty .xlsx file with the right column names and an instructions sheet. */
    byte[] buildTemplate(String entity, User actor);

    /**
     * Checks the rows (dryRun=true) or saves them (dryRun=false).
     * Each row succeeds or fails on its own; a bad row never blocks the others.
     */
    MdmUploadResponse upload(String entity, MultipartFile file, boolean dryRun, User actor);
}
