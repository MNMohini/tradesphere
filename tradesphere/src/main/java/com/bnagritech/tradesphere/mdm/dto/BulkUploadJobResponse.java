package com.bnagritech.tradesphere.mdm.dto;

import com.bnagritech.tradesphere.mdm.model.BulkUploadJob;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class BulkUploadJobResponse {

    private String id;
    private String entity;
    private String uploadedBy;
    private String fileName;
    private boolean dryRun;
    private String status;
    private int totalRows;
    private int processedRows;
    private int passedRows;
    private int failedRows;
    private String errorMessage;
    private boolean importTriggered;
    private Instant createdAt;
    private Instant completedAt;

    public static BulkUploadJobResponse from(BulkUploadJob job) {
        return BulkUploadJobResponse.builder()
                .id(job.getId())
                .entity(job.getEntity())
                .uploadedBy(job.getUploadedBy())
                .fileName(job.getFileName())
                .dryRun(job.isDryRun())
                .status(job.getStatus().name())
                .totalRows(job.getTotalRows())
                .processedRows(job.getProcessedRows())
                .passedRows(job.getPassedRows())
                .failedRows(job.getFailedRows())
                .errorMessage(job.getErrorMessage())
                .importTriggered(job.isImportTriggered())
                .createdAt(job.getCreatedAt())
                .completedAt(job.getCompletedAt())
                .build();
    }
}
