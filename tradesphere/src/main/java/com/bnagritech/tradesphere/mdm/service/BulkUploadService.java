package com.bnagritech.tradesphere.mdm.service;

import com.bnagritech.tradesphere.auth.model.User;
import com.bnagritech.tradesphere.mdm.dto.BulkUploadJobResponse;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface BulkUploadService {

    BulkUploadJobResponse startJob(String entity, MultipartFile file, boolean dryRun, User actor);

    BulkUploadJobResponse getJobStatus(String jobId, User actor);

    List<BulkUploadJobResponse> getJobHistory(User actor);

    byte[] getFailedRowsExcel(String jobId, User actor);

    BulkUploadJobResponse startImportFromValidation(String validationJobId, User actor);
}
