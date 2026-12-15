package com.queueforge.api.worker;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;

@Configuration
public class WorkerConfiguration {

    @Bean(name = "jobWorkerExecutor")
    ThreadPoolTaskExecutor jobWorkerExecutor(
            @Value("${queueforge.worker.concurrency:3}") int concurrency) {
        int safeConcurrency = Math.max(1, Math.min(concurrency, 64));
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(safeConcurrency);
        executor.setMaxPoolSize(safeConcurrency);
        executor.setQueueCapacity(0);
        executor.setThreadNamePrefix("queueforge-worker-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(10);
        executor.initialize();
        return executor;
    }

    @Bean(name = "webhookDeliveryExecutor")
    ThreadPoolTaskExecutor webhookDeliveryExecutor(
            @Value("${queueforge.webhook.concurrency:4}") int concurrency) {
        int safeConcurrency = Math.max(1, Math.min(concurrency, 32));
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(safeConcurrency);
        executor.setMaxPoolSize(safeConcurrency);
        executor.setQueueCapacity(100);
        executor.setThreadNamePrefix("queueforge-webhook-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(10);
        executor.initialize();
        return executor;
    }

    @Bean(destroyMethod = "shutdown")
    ScheduledExecutorService workerLeaseScheduler() {
        return Executors.newScheduledThreadPool(2, runnable -> {
            Thread thread = new Thread(runnable, "queueforge-lease-renewer");
            thread.setDaemon(true);
            return thread;
        });
    }
}
