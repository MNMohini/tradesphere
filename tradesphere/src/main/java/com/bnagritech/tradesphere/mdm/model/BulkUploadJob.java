package com.bnagritech.tradesphere.mdm.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Document(collection = "bulk_upload_jobs")
public class BulkUploadJob {

    @Id
    private String id;

    private String entity;

    @Indexed
    private String uploadedBy;

    private String fileName;

    private String savedFilePath;

    private boolean dryRun;

    @Indexed
    private BulkUploadStatus status;

    private int totalRows;
    private int processedRows;
    private int passedRows;
    private int failedRows;

    private String errorMessage;

    private boolean importTriggered;

    @CreatedDate
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;

    private Instant completedAt;
}
