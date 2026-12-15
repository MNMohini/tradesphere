package com.bnagritech.tradesphere.mdm.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Document(collection = "bulk_upload_failed_rows")
public class BulkUploadFailedRow {

    @Id
    private String id;

    @Indexed
    private String jobId;

    private int row;

    private String key;

    private String reason;
}
