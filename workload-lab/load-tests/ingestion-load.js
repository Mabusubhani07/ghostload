import http from "k6/http";
import { check, sleep } from "k6";

/**
 * GHOSTLOAD Ingestion & API Performance Load Test (k6).
 * Run with:
 *   GHOSTLOAD_URL=http://localhost:8080 GHOSTLOAD_KEY=gl_live_... k6 run workload-lab/load-tests/ingestion-load.js
 */
export const options = {
  scenarios: {
    ingestion_ramp: {
      executor: "ramping-vus",
      startVUs: 1,
      stages: [
        { duration: "15s", target: 10 },
        { duration: "30s", target: 25 },
        { duration: "15s", target: 0 },
      ],
    },
  },
  thresholds: {
    http_req_duration: ["p(95)<300"],
    http_req_failed: ["rate<0.01"],
  },
};

const BASE = __ENV.GHOSTLOAD_URL || "http://localhost:8080";
const KEY = __ENV.GHOSTLOAD_KEY || "";

export default function () {
  const opId = `k6-op-${__VU}-${__ITER}-${Date.now()}`;
  const now = new Date().toISOString();
  const payload = JSON.stringify({
    schemaVersion: "1.0",
    sdkName: "k6-load-driver",
    sdkVersion: "0.7.0",
    droppedEventsSinceLastBatch: 0,
    events: [
      {
        schemaVersion: "1.0",
        eventId: `${opId}-start`,
        eventType: "OPERATION_STARTED",
        eventTimestamp: now,
        serviceName: "k6-checkout-service",
        operationId: opId,
        operationName: "POST /api/v1/checkout",
      },
      {
        schemaVersion: "1.0",
        eventId: `${opId}-end`,
        eventType: "OPERATION_COMPLETED",
        eventTimestamp: now,
        serviceName: "k6-checkout-service",
        operationId: opId,
        operationName: "POST /api/v1/checkout",
        durationMs: 42,
        cpuTimeMs: 18,
      },
    ],
  });

  const res = http.post(`${BASE}/api/v1/telemetry/lifecycle`, payload, {
    headers: {
      "Content-Type": "application/json",
      "X-Ghostload-Key": KEY,
    },
  });

  check(res, {
    "ingestion status 200": (r) => r.status === 200,
  });
  sleep(0.05);
}
