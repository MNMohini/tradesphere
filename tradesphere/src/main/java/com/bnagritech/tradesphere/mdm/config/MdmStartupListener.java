package com.bnagritech.tradesphere.mdm.config;

import com.bnagritech.tradesphere.mdm.model.BulkUploadJob;
import com.bnagritech.tradesphere.mdm.model.BulkUploadStatus;
import com.bnagritech.tradesphere.mdm.repository.BulkUploadFailedRowRepository;
import com.bnagritech.tradesphere.mdm.repository.BulkUploadJobRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class MdmStartupListener {

    private final BulkUploadJobRepository jobRepository;
    private final BulkUploadFailedRowRepository failedRowRepository;

    @EventListener(ApplicationReadyEvent.class)
    public void markStaleJobs() {
        List<BulkUploadJob> stale = jobRepository.findByStatusIn(
                List.of(BulkUploadStatus.PROCESSING, BulkUploadStatus.PENDING));

        for (BulkUploadJob job : stale) {
            job.setStatus(BulkUploadStatus.FAILED);
            job.setErrorMessage("Server restarted during upload");
            job.setCompletedAt(Instant.now());
            jobRepository.save(job);
            log.warn("Marked stale bulk upload job {} as FAILED (was {})", job.getId(), job.getEntity());
        }
        if (!stale.isEmpty()) {
            log.info("Marked {} stale bulk upload job(s) as FAILED on startup", stale.size());
        }
    }

    @Scheduled(fixedDelay = 3_600_000)
    public void cleanupOldFiles() {
        Instant cutoff = Instant.now().minus(24, ChronoUnit.HOURS);
        List<BulkUploadJob> old = jobRepository.findByCompletedAtBeforeAndSavedFilePathNotNull(cutoff);

        int deleted = 0;
        for (BulkUploadJob job : old) {
            String filePath = job.getSavedFilePath();
            if (filePath != null) {
                try {
                    Path path = Path.of(filePath);
                    if (Files.exists(path)) {
                        Files.delete(path);
                        deleted++;
                    }
                } catch (IOException e) {
                    log.warn("Could not delete old upload file {}: {}", filePath, e.getMessage());
                }
                job.setSavedFilePath(null);
                jobRepository.save(job);
            }
        }
        if (deleted > 0) {
            log.info("Cleaned up {} old bulk upload file(s)", deleted);
        }
    }
}
