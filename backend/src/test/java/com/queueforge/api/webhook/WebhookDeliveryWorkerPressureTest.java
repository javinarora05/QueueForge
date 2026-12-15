package com.queueforge.api.webhook;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.queueforge.api.metrics.RelayMetrics;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class WebhookDeliveryWorkerPressureTest {
    @Test
    void doesNotAdmitSameDueDeliveryTwiceWhileFirstTaskIsQueued() {
        WebhookDeliveryRepository deliveries = mock(WebhookDeliveryRepository.class);
        ThreadPoolTaskExecutor executor = mock(ThreadPoolTaskExecutor.class);
        PlatformTransactionManager transactionManager = transactionManager();
        UUID deliveryId = UUID.randomUUID();
        when(deliveries.findDueIds(any(), any())).thenReturn(List.of(deliveryId));
        when(executor.getActiveCount()).thenReturn(0);
        when(executor.getMaxPoolSize()).thenReturn(1);
        when(executor.getQueueSize()).thenReturn(0);
        when(executor.getQueueCapacity()).thenReturn(10);

        WebhookDeliveryWorker worker = worker(deliveries, executor, transactionManager);
        worker.dispatchDue();
        worker.dispatchDue();

        verify(executor, times(1)).execute(any(Runnable.class));
    }

    @Test
    void rejectedAdmissionIsRetriedOnLaterPoll() {
        WebhookDeliveryRepository deliveries = mock(WebhookDeliveryRepository.class);
        ThreadPoolTaskExecutor executor = mock(ThreadPoolTaskExecutor.class);
        PlatformTransactionManager transactionManager = transactionManager();
        UUID deliveryId = UUID.randomUUID();
        when(deliveries.findDueIds(any(), any())).thenReturn(List.of(deliveryId));
        when(executor.getActiveCount()).thenReturn(0);
        when(executor.getMaxPoolSize()).thenReturn(1);
        when(executor.getQueueSize()).thenReturn(0);
        when(executor.getQueueCapacity()).thenReturn(1);
        doThrow(new java.util.concurrent.RejectedExecutionException()).when(executor).execute(any(Runnable.class));

        WebhookDeliveryWorker worker = worker(deliveries, executor, transactionManager);
        worker.dispatchDue();
        worker.dispatchDue();

        verify(executor, times(2)).execute(any(Runnable.class));
    }

    private WebhookDeliveryWorker worker(WebhookDeliveryRepository deliveries,
                                         ThreadPoolTaskExecutor executor,
                                         PlatformTransactionManager transactionManager) {
        return new WebhookDeliveryWorker(deliveries, mock(WebhookDeliveryAttemptRepository.class),
                mock(WebhookEndpointRepository.class), mock(WebhookService.class), new ObjectMapper(),
                executor, java.time.Duration.ofSeconds(1), 10, java.time.Duration.ofMinutes(2),
                transactionManager, mock(RelayMetrics.class));
    }

    private PlatformTransactionManager transactionManager() {
        PlatformTransactionManager manager = mock(PlatformTransactionManager.class);
        when(manager.getTransaction(any())).thenReturn(mock(TransactionStatus.class));
        return manager;
    }
}

