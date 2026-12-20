package io.ghostload.controlplane.service;

import io.ghostload.contracts.v1.LifecycleBatchV1;
import io.ghostload.controlplane.config.IngestionPrincipal;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Asynchronous bounded ingestion buffer with backpressure shedding and graceful drain.
 * Decouples HTTP ingestion latency from database/lineage persistence.
 */
@Service
public class AsyncTelemetryProcessor {

    private static final Logger log = LoggerFactory.getLogger(AsyncTelemetryProcessor.class);
    private static final int QUEUE_CAPACITY = 8192;

    private record QueuedBatch(IngestionPrincipal principal, LifecycleBatchV1 batch) {}

    private final TelemetryIngestionService ingestionService;
    private final ArrayBlockingQueue<QueuedBatch> queue = new ArrayBlockingQueue<>(QUEUE_CAPACITY);
    private final ExecutorService workers;
    private final AtomicBoolean running = new AtomicBoolean(true);
    private final AtomicLong enqueuedEvents = new AtomicLong(0);
    private final AtomicLong processedEvents = new AtomicLong(0);
    private final AtomicLong shedBatches = new AtomicLong(0);

    public AsyncTelemetryProcessor(TelemetryIngestionService ingestionService) {
        this.ingestionService = ingestionService;
        int threads = Math.max(2, Math.min(4, Runtime.getRuntime().availableProcessors() / 2));
        this.workers = Executors.newFixedThreadPool(threads, r -> {
            Thread t = new Thread(r, "ghostload-async-ingest");
            t.setDaemon(true);
            return t;
        });
        for (int i = 0; i < threads; i++) {
            this.workers.submit(this::drainLoop);
        }
    }

    public boolean enqueue(IngestionPrincipal principal, LifecycleBatchV1 batch) {
        int count = (batch != null && batch.events() != null) ? batch.events().size() : 0;
        if (count == 0) return true;
        boolean ok = queue.offer(new QueuedBatch(principal, batch));
        if (ok) {
            enqueuedEvents.addAndGet(count);
        } else {
            shedBatches.incrementAndGet();
        }
        return ok;
    }

    public Map<String, Object> stats() {
        return Map.of(
                "queueCapacity", QUEUE_CAPACITY,
                "pendingBatches", queue.size(),
                "enqueuedEvents", enqueuedEvents.get(),
                "processedEvents", processedEvents.get(),
                "shedBatches", shedBatches.get()
        );
    }

    private void drainLoop() {
        while (running.get() || !queue.isEmpty()) {
            try {
                QueuedBatch item = queue.poll(200, TimeUnit.MILLISECONDS);
                if (item == null) continue;
                var ack = ingestionService.ingestLifecycleBatch(item.principal(), item.batch());
                processedEvents.addAndGet(ack.accepted() + ack.deduplicated());
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                break;
            } catch (Exception ex) {
                log.warn("Async telemetry batch processing error: {}", ex.getMessage());
            }
        }
    }

    @PreDestroy
    public void shutdown() {
        running.set(false);
        workers.shutdown();
        try {
            workers.awaitTermination(3, TimeUnit.SECONDS);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
    }
}
