package com.bnagritech.tradesphere.trip.scheduler;

import com.bnagritech.tradesphere.trip.service.TripService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Runs under the @EnableScheduling already declared in MdmAsyncConfig. Does nothing while the trip feature is off. */
@Slf4j
@Component
@RequiredArgsConstructor
public class TripScheduler {

    private final TripService tripService;

    /** Every night at 00:35 IST, just after the visit job: closes trips from earlier days that were never ended. */
    @Scheduled(cron = "0 35 0 * * *", zone = "Asia/Kolkata")
    public void closeStaleTrips() {
        int closed = tripService.closeStaleTrips();
        if (closed > 0) {
            log.info("Nightly trip job: {} stale trips closed", closed);
        }
    }
}
