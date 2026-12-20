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
     * Executes a real HTTP scenario against this running server using a real HTTP client with genuine
     * socket disconnect timeout, so engineers can reproduce Scenario 1, Optimized Cancellation, and
     * Scenario 10 (False-Positive Control) deterministically.
     */
    @PostMapping("/lab/scenarios/trigger")
    public Map<String, Object> triggerScenario(@RequestBody TriggerScenarioRequest req) {
        String scenario = req.scenario() != null ? req.scenario() : "abandoned_inefficient";
        int workMs = req.workMs() != null ? req.workMs() : 1000;
        int disconnectMs = req.disconnectAfterMs() != null ? req.disconnectAfterMs() : 180;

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
