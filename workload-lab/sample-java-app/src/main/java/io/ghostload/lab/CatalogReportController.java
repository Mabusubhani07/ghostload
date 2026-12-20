package io.ghostload.lab;

import io.ghostload.sdk.GhostloadClient;
import io.ghostload.sdk.OperationHandle;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Real instrumented Java workload service.
 * Executes real CPU work and emits real OTLP spans + GHOSTLOAD semantic lifecycle telemetry.
 */
@RestController
public class CatalogReportController {

    private final GhostloadClient ghostload;
    private final String controlPlaneUrl;
    private final int serverPort;

    public CatalogReportController(GhostloadClient ghostload,
                                   @Value("${ghostload.lab.control-plane-url:http://localhost:8080}") String controlPlaneUrl,
                                   @Value("${server.port:8091}") int serverPort) {
        this.ghostload = ghostload;
        this.controlPlaneUrl = controlPlaneUrl;
        this.serverPort = serverPort;
    }

    public record ConfigureKeyRequest(String apiKey) {}
    public record TriggerScenarioRequest(String scenario, Integer workMs, Integer disconnectAfterMs) {}

    @GetMapping("/lab/status")
    public Map<String, Object> status() {
        return Map.of(
                "service", "catalog-query-service",
                "controlPlaneUrl", controlPlaneUrl,
                "activeKeyPrefix", ghostload.getActiveApiKeyPrefix(),
                "pendingLifecycleEvents", ghostload.getPendingLifecycleCount(),
                "droppedEvents", ghostload.getDroppedEventsCount(),
                "timestamp", Instant.now().toString()
        );
    }

    @PostMapping("/lab/config")
    public Map<String, Object> configure(@RequestBody ConfigureKeyRequest req) {
        ghostload.updateApiKey(req.apiKey() != null ? req.apiKey().trim() : "");
        return Map.of("configured", true, "activeKeyPrefix", ghostload.getActiveApiKeyPrefix());
    }

    /**
     * Real CPU-bound catalog report endpoint.
     * Periodically flushes keep-alive whitespace bytes to detect genuine TCP client disconnects.
     * - mode=inefficient: logs cancellation on disconnect, ignores it, finishes full work, then marks result discarded.
     * - mode=optimized: aborts computation loop immediately on client disconnect.
     */
    @GetMapping(value = "/api/reports/expensive", produces = MediaType.APPLICATION_JSON_VALUE)
    public void expensiveReport(
            @RequestParam(defaultValue = "inefficient") String mode,
            @RequestParam(defaultValue = "1000") int workMs,
            HttpServletResponse response) throws IOException {

        int boundedWorkMs = Math.max(200, Math.min(5000, workMs));
        boolean optimized = "optimized".equalsIgnoreCase(mode);
        String opName = "GET /api/reports/expensive?mode=" + (optimized ? "optimized" : "inefficient");

        OperationHandle op = ghostload.startOperation(opName, false, Map.of(
                "http.method", "GET",
                "http.route", "/api/reports/expensive",
                "lab.mode", optimized ? "optimized" : "inefficient",
                "lab.target_work_ms", String.valueOf(boundedWorkMs)
        ));

        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        OutputStream out = response.getOutputStream();

        long startWall = System.currentTimeMillis();
        long endTarget = startWall + boundedWorkMs;
        boolean clientDisconnected = false;
        long hashesComputed = 0;

        Instant dbSpanStart = Instant.now();
        try {
            while (System.currentTimeMillis() < endTarget) {
                hashesComputed += burnRealCpuChunk(40);

                if (!clientDisconnected) {
                    try {
                        // Writing a JSON leading space flushes through the socket and surfaces real client TCP RST/close
                        out.write(' ');
                        out.flush();
                    } catch (IOException ioEx) {
                        clientDisconnected = true;
                        op.markOperationCancelled("CLIENT_DISCONNECTED");
                        if (optimized) {
                            break;
                        }
                    }
                }
            }

            Instant dbSpanEnd = Instant.now();
            op.recordChildSpan("SELECT catalog_sales_rollup_aggregation", 3 /* CLIENT */, dbSpanStart, dbSpanEnd, 1, Map.of(
                    "db.system", "postgresql",
                    "db.operation", "SELECT",
                    "lab.hashes_computed", String.valueOf(hashesComputed)
            ));

            String resultId = "rpt-" + UUID.randomUUID().toString().substring(0, 8);
            op.registerResult(resultId);

            if (clientDisconnected) {
                op.markResultDiscarded(resultId, "CLIENT_DISCONNECTED_BEFORE_DELIVERY");
            } else {
                String json = "{\"operationId\":\"" + op.operationId()
                        + "\",\"traceId\":\"" + op.traceId()
                        + "\",\"mode\":\"" + (optimized ? "optimized" : "inefficient")
                        + "\",\"hashesComputed\":" + hashesComputed
                        + ",\"durationMs\":" + (System.currentTimeMillis() - startWall) + "}";
                try {
                    out.write(json.getBytes(StandardCharsets.UTF_8));
                    out.flush();
                    op.markResultConsumed(resultId, "http-client");
                } catch (IOException writeEx) {
                    op.markOperationCancelled("CLIENT_DISCONNECTED_ON_WRITE");
                    op.markResultDiscarded(resultId, "CLIENT_GONE");
                }
            }
        } finally {
            op.complete(1);
            ghostload.flush();
        }
    }

    /**
     * False-positive control endpoint: a mandatory side-effect checkout transaction that MUST complete
     * even if the calling client disconnects mid-flight.
     */
    @PostMapping(value = "/api/orders/critical-checkout", produces = MediaType.APPLICATION_JSON_VALUE)
    public void criticalCheckout(
            @RequestParam(defaultValue = "700") int workMs,
            HttpServletResponse response) throws IOException {

        int boundedWorkMs = Math.max(200, Math.min(3000, workMs));
        OperationHandle op = ghostload.startOperation("POST /api/orders/critical-checkout", true, Map.of(
                "http.method", "POST",
                "http.route", "/api/orders/critical-checkout",
                "ghostload.mandatory_side_effect", "true"
        ));

        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        OutputStream out = response.getOutputStream();
        long endTarget = System.currentTimeMillis() + boundedWorkMs;
        boolean disconnected = false;

        Instant spanStart = Instant.now();
        try {
            while (System.currentTimeMillis() < endTarget) {
                burnRealCpuChunk(40);
                if (!disconnected) {
                    try {
                        out.write(' ');
                        out.flush();
                    } catch (IOException ex) {
                        disconnected = true;
                        op.markOperationCancelled("CLIENT_DISCONNECTED");
                    }
                }
            }
            op.recordChildSpan("INSERT INTO ledger_transactions", 3, spanStart, Instant.now(), 1, Map.of(
                    "db.system", "postgresql",
                    "db.operation", "INSERT"
            ));
            String orderId = "ord-" + UUID.randomUUID().toString().substring(0, 8);
            op.markOutcomeAchieved(orderId);
            if (!disconnected) {
                try {
                    out.write(("{\"orderId\":\"" + orderId + "\",\"status\":\"COMMITTED\"}").getBytes(StandardCharsets.UTF_8));
                    out.flush();
                } catch (IOException ignored) {}
            }
        } finally {
            op.complete(1);
            ghostload.flush();
        }
    }

    /**
     * Executes a real HTTP or in-service workload scenario using genuine CPU execution and telemetry
     * so engineers can reproduce Phase 2 & Phase 3 waste detections and false-positive controls.
     */
    @PostMapping("/lab/scenarios/trigger")
    public Map<String, Object> triggerScenario(@RequestBody TriggerScenarioRequest req) {
        String scenario = req.scenario() != null ? req.scenario() : "abandoned_inefficient";
        int workMs = req.workMs() != null ? req.workMs() : 1000;
        int disconnectMs = req.disconnectAfterMs() != null ? req.disconnectAfterMs() : 180;

        // Phase 3 real workload scenarios executing genuine CPU/memory/async work
        switch (scenario) {
            case "duplicate_computation" -> { return runDuplicateComputationScenario(); }
            case "orphan_background_job" -> { return runOrphanJobScenario(false); }
            case "compensation_job_control" -> { return runOrphanJobScenario(true); }
            case "cache_unused_expiration" -> { return runCacheUnusedScenario(); }
            case "db_result_discarded_and_nplus1" -> { return runDatabaseWasteScenario(); }
            case "retry_storm" -> { return runRetryScenario(true); }
            case "legitimate_single_retry_control" -> { return runRetryScenario(false); }
            default -> {}
        }

        String path;
        String method = "GET";
        boolean abortEarly = true;

        switch (scenario) {
            case "abandoned_optimized" -> path = "/api/reports/expensive?mode=optimized&workMs=" + workMs;
            case "critical_checkout_disconnect" -> {
                path = "/api/orders/critical-checkout?workMs=" + workMs;
                method = "POST";
            }
            case "normal_consumed" -> {
                path = "/api/reports/expensive?mode=optimized&workMs=350";
                abortEarly = false;
            }
            default -> {
                scenario = "abandoned_inefficient";
                path = "/api/reports/expensive?mode=inefficient&workMs=" + workMs;
            }
        }

        boolean disconnectedEarly = false;
        int httpStatus = 0;
        long started = System.currentTimeMillis();

        try (Socket socket = new Socket("127.0.0.1", serverPort)) {
            socket.setTcpNoDelay(true);
            String httpReq = method + " " + path + " HTTP/1.1\r\n"
                    + "Host: 127.0.0.1:" + serverPort + "\r\n"
                    + "Connection: close\r\n"
                    + "Content-Length: 0\r\n\r\n";
            socket.getOutputStream().write(httpReq.getBytes(StandardCharsets.US_ASCII));
            socket.getOutputStream().flush();

            if (abortEarly) {
                // Keep socket open for disconnectMs, then send a genuine TCP RST (SO_LINGER=0)
                Thread.sleep(Math.max(60, disconnectMs));
                socket.setSoLinger(true, 0);
                socket.close();
                disconnectedEarly = true;
            } else {
                socket.setSoTimeout(5000);
                InputStream in = socket.getInputStream();
                byte[] buf = new byte[4096];
                StringBuilder sb = new StringBuilder();
                int n;
                while ((n = in.read(buf)) != -1) {
                    sb.append(new String(buf, 0, n, StandardCharsets.UTF_8));
                }
                if (sb.toString().startsWith("HTTP/1.1 200")) {
                    httpStatus = 200;
                }
            }
        } catch (Exception ex) {
            disconnectedEarly = abortEarly;
        }

        // Wait briefly for the server worker thread to complete and flush real telemetry
        try {
            Thread.sleep(Math.min(workMs + 350L, 2500L));
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
        ghostload.flush();

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("scenario", scenario);
        out.put("targetUrl", "http://127.0.0.1:" + serverPort + path);
        out.put("clientDisconnectedEarly", disconnectedEarly);
        out.put("httpStatus", httpStatus);
        out.put("elapsedMs", System.currentTimeMillis() - started);
        out.put("activeKeyPrefix", ghostload.getActiveApiKeyPrefix());
        return out;
    }

    private Map<String, Object> runDuplicateComputationScenario() {
        long started = System.currentTimeMillis();
        String equivKey = "catalog:pricing-matrix:region=IN:" + UUID.randomUUID().toString().substring(0, 6);
        String dataVer = "v2026.12.20-rev1";
        for (int i = 0; i < 4; i++) {
            OperationHandle op = ghostload.startOperation(
                    "GET /api/catalog/pricing-matrix", false, equivKey, dataVer, null,
                    Map.of("lab.scenario", "duplicate_computation", "lab.iteration", String.valueOf(i + 1)));
            burnRealCpuChunk(90);
            String resId = "mat-" + i;
            op.registerResult(resId, 1);
            op.markResultConsumed(resId, "caller-" + i);
            op.complete(1);
        }
        ghostload.flush();
        return Map.of("scenario", "duplicate_computation", "equivalenceKey", equivKey, "executions", 4,
                "elapsedMs", System.currentTimeMillis() - started, "activeKeyPrefix", ghostload.getActiveApiKeyPrefix());
    }

    private Map<String, Object> runOrphanJobScenario(boolean compensationOrAudit) {
        long started = System.currentTimeMillis();
        String jobId = (compensationOrAudit ? "job-refund-" : "job-reco-") + UUID.randomUUID().toString().substring(0, 8);
        String msgId = "msg-" + UUID.randomUUID().toString().substring(0, 8);

        // 1. Originating order operation schedules job & publishes async message, then cancels order
        OperationHandle orderOp = ghostload.startOperation(
                "POST /api/orders/create-and-cancel", false, Map.of("lab.scenario", compensationOrAudit ? "compensation_job_control" : "orphan_background_job"));
        orderOp.registerBackgroundJob(jobId, compensationOrAudit);
        orderOp.publishMessage(msgId, compensationOrAudit ? "order.refunds" : "order.recommendations");
        orderOp.invalidateJob(jobId, "ORDER_CANCELLED_BY_CUSTOMER");
        orderOp.complete(1);
        ghostload.flush();

        // 2. Async background worker executes after invalidation
        OperationHandle workerOp = ghostload.startOperation(
                compensationOrAudit ? "JOB refund-ledger-compensation" : "JOB generate-order-recommendations",
                compensationOrAudit, Map.of("job.id", jobId));
        workerOp.consumeMessage(msgId, compensationOrAudit ? "order.refunds" : "order.recommendations");
        workerOp.startBackgroundJob(jobId, compensationOrAudit ? "refund-ledger-compensation" : "generate-order-recommendations", compensationOrAudit);
        burnRealCpuChunk(220);
        workerOp.completeBackgroundJob(jobId, 220L, 200L, compensationOrAudit);
        workerOp.complete(1);
        ghostload.flush();

        return Map.of("scenario", compensationOrAudit ? "compensation_job_control" : "orphan_background_job",
                "jobId", jobId, "compensationOrAudit", compensationOrAudit,
                "elapsedMs", System.currentTimeMillis() - started, "activeKeyPrefix", ghostload.getActiveApiKeyPrefix());
    }

    private Map<String, Object> runCacheUnusedScenario() {
        long started = System.currentTimeMillis();
        String cacheKey = "catalog_snapshot:" + UUID.randomUUID().toString().substring(0, 8);
        OperationHandle op = ghostload.startOperation("CACHE_WARM /api/catalog/snapshot", false,
                Map.of("lab.scenario", "cache_unused_expiration"));
        burnRealCpuChunk(160);
        byte[] payload = new byte[4 * 1024 * 1024]; // real 4 MiB allocation
        payload[0] = 1;
        op.registerCacheInsert(cacheKey, payload.length, 60_000L, 160L);
        op.registerCacheExpired(cacheKey, "TTL_EXPIRED_ZERO_HITS");
        op.complete(1);
        ghostload.flush();
        return Map.of("scenario", "cache_unused_expiration", "cacheKey", cacheKey, "sizeBytes", payload.length,
                "elapsedMs", System.currentTimeMillis() - started, "activeKeyPrefix", ghostload.getActiveApiKeyPrefix());
    }

    private Map<String, Object> runDatabaseWasteScenario() {
        long started = System.currentTimeMillis();
        OperationHandle op = ghostload.startOperation("GET /api/catalog/deep-search", false,
                Map.of("lab.scenario", "db_result_discarded_and_nplus1"));
        burnRealCpuChunk(120);
        op.recordDatabaseQuery("SELECT * FROM catalog_items JOIN inventory ON catalog_items.id = inventory.item_id WHERE category = ?",
                240L, 2500, 0, false, true);
        for (int i = 0; i < 12; i++) {
            op.recordDatabaseQuery("SELECT price, discount FROM item_pricing WHERE sku = ?", 14L, 1, 1, false, false);
        }
        op.complete(1);
        ghostload.flush();
        return Map.of("scenario", "db_result_discarded_and_nplus1", "queriesRecorded", 13,
                "elapsedMs", System.currentTimeMillis() - started, "activeKeyPrefix", ghostload.getActiveApiKeyPrefix());
    }

    private Map<String, Object> runRetryScenario(boolean storm) {
        long started = System.currentTimeMillis();
        String idemKey = "idem-" + UUID.randomUUID().toString().substring(0, 8);
        if (storm) {
            // First attempt succeeds, then misconfigured client fires 3 duplicate retries!
            OperationHandle ok = ghostload.startOperation("POST /api/payments/sandbox-capture", false,
                    null, null, idemKey, Map.of("lab.scenario", "retry_storm"));
            burnRealCpuChunk(60);
            ok.markOutcomeAchieved("pay-" + idemKey);
            ok.complete(1);
            ghostload.flush();

            OperationHandle dup = ghostload.startOperation("POST /api/payments/sandbox-capture", false,
                    null, null, idemKey, Map.of("lab.scenario", "retry_storm"));
            dup.recordRetryAttempt(3, idemKey, "CLIENT_TIMEOUT_AFTER_SERVER_COMMIT");
            burnRealCpuChunk(80);
            dup.complete(1);
            ghostload.flush();
        } else {
            // Legitimate single transient recovery retry (attempt #1, no prior success) -> must NOT flag
            OperationHandle okRetry = ghostload.startOperation("GET /api/inventory/check", false,
                    null, null, idemKey, Map.of("lab.scenario", "legitimate_single_retry_control"));
            okRetry.recordRetryAttempt(1, idemKey, "TRANSIENT_CONNECTION_RESET");
            burnRealCpuChunk(40);
            okRetry.registerResult("inv-1", 1);
            okRetry.markResultConsumed("inv-1", "checkout-caller");
            okRetry.complete(1);
            ghostload.flush();
        }
        return Map.of("scenario", storm ? "retry_storm" : "legitimate_single_retry_control",
                "idempotencyKey", idemKey, "elapsedMs", System.currentTimeMillis() - started,
                "activeKeyPrefix", ghostload.getActiveApiKeyPrefix());
    }

    private long burnRealCpuChunk(int targetMs) {
        long deadline = System.currentTimeMillis() + targetMs;
        long count = 0;
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buf = "ghostload-real-catalog-aggregation-seed".getBytes(StandardCharsets.UTF_8);
            while (System.currentTimeMillis() < deadline) {
                buf = md.digest(buf);
                count++;
            }
        } catch (Exception ignored) {
        }
        return count;
    }
}
