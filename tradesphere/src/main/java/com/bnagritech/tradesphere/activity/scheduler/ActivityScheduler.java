package com.bnagritech.tradesphere.activity.scheduler;

import com.bnagritech.tradesphere.activity.service.ActivityService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Needs @EnableScheduling on the application class or a config class (already there for the visit job). */
@Slf4j
@Component
@RequiredArgsConstructor
public class ActivityScheduler {

    private final ActivityService activityService;

    /** Every night at 00:40 IST: planned activities from earlier days that were never started become MISSED. */
    @Scheduled(cron = "0 40 0 * * *", zone = "Asia/Kolkata")
    public void markMissedActivities() {
        int changed = activityService.markMissedActivities();
        log.info("Marked {} planned activities as MISSED", changed);
    }
}
