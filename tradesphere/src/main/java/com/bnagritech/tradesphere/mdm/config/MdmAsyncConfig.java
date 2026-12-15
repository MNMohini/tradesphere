package com.bnagritech.tradesphere.mdm.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;

@Configuration
@EnableAsync
@EnableScheduling
public class MdmAsyncConfig {

    @Bean("mdmBulkExecutor")
    public Executor mdmBulkExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(2);
        executor.setQueueCapacity(10);
        executor.setThreadNamePrefix("mdm-bulk-");
        executor.setRejectedExecutionHandler((runnable, pool) -> {
            throw new java.util.concurrent.RejectedExecutionException(
                    "Too many bulk uploads queued. Please wait for current uploads to finish.");
        });
        executor.initialize();
        return executor;
    }
}
