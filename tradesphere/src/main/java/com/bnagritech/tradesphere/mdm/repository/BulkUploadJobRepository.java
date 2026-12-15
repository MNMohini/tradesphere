package com.bnagritech.tradesphere.mdm.repository;

import com.bnagritech.tradesphere.mdm.model.BulkUploadJob;
import com.bnagritech.tradesphere.mdm.model.BulkUploadStatus;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.time.Instant;
import java.util.List;

public interface BulkUploadJobRepository extends MongoRepository<BulkUploadJob, String> {

    List<BulkUploadJob> findByUploadedByOrderByCreatedAtDesc(String uploadedBy);

    List<BulkUploadJob> findByStatus(BulkUploadStatus status);

    List<BulkUploadJob> findByStatusIn(List<BulkUploadStatus> statuses);

    List<BulkUploadJob> findByCompletedAtBeforeAndSavedFilePathNotNull(Instant cutoff);
}
