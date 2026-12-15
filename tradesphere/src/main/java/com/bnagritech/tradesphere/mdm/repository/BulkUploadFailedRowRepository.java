package com.bnagritech.tradesphere.mdm.repository;

import com.bnagritech.tradesphere.mdm.model.BulkUploadFailedRow;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface BulkUploadFailedRowRepository extends MongoRepository<BulkUploadFailedRow, String> {

    List<BulkUploadFailedRow> findByJobIdOrderByRowAsc(String jobId);

    void deleteByJobId(String jobId);

    long countByJobId(String jobId);
}
