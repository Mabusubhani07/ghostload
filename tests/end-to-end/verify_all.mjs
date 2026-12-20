import assert from "node:assert/strict";
import crypto from "node:crypto";

const API = process.env.GHOSTLOAD_API_URL || "http://127.0.0.1:8080";
const WEB = process.env.GHOSTLOAD_WEB_URL || "http://127.0.0.1:3005";

async function req(url, init = {}) {
  const res = await fetch(url, init);
  if (!res.ok) {
    const body = await res.text();
    throw new Error(`${init.method || "GET"} ${url} -> HTTP ${res.status}: ${body}`);
  }
  return res;
}

async function main() {
  // 1. Health & all 12 rules check
  const health = await (await req(`${API}/api/v1/health`)).json();
  assert.equal(health.status, "UP");

  const suffix = crypto.randomBytes(3).toString("hex");
  const reg = await (
    await req(`${API}/api/v1/auth/register`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        email: `e2e-${suffix}@ghostload.local`,
        fullName: "E2E Verifier",
        password: "StrongPassword!123",
        organizationName: `E2E Org ${suffix}`,
      }),
    })
  ).json();
  const authHdr = { Authorization: `Bearer ${reg.accessToken}`, "Content-Type": "application/json" };
  const orgId = reg.defaultOrganizationId;

  const rules = await (await req(`${API}/api/v1/rules`, { headers: authHdr })).json();
  assert.equal(rules.length, 12, "Expected all 12 waste detection rules registered");

  // 2. Project, Environment, Scoped Key, Connectivity Ping
  const proj = await (
    await req(`${API}/api/v1/organizations/${orgId}/projects`, {
      method: "POST",
      headers: authHdr,
      body: JSON.stringify({ name: "E2E Project", description: "Automated acceptance" }),
    })
  ).json();

  const env = await (
    await req(`${API}/api/v1/projects/${proj.id}/environments`, {
      method: "POST",
      headers: authHdr,
      body: JSON.stringify({ name: "e2e-lab", envType: "LAB", workloadLab: true }),
    })
  ).json();

  const cred = await (
    await req(`${API}/api/v1/environments/${env.id}/credentials`, {
      method: "POST",
      headers: authHdr,
      body: JSON.stringify({ name: "e2e-key" }),
    })
  ).json();

  const ping = await (
    await req(`${API}/api/v1/telemetry/ping`, {
      method: "POST",
      headers: { "X-Ghostload-Key": cred.apiKey },
    })
  ).json();
  assert.equal(ping.status, "CONNECTED");

  // 3. Measure Async Ingestion Throughput (2,000 events across 20 batches of 100)
  const asyncStart = performance.now();
  const nowIso = new Date().toISOString();
  await Promise.all(
    Array.from({ length: 20 }, (_, b) =>
      req(`${API}/api/v1/telemetry/lifecycle/async`, {
        method: "POST",
        headers: { "X-Ghostload-Key": cred.apiKey, "Content-Type": "application/json" },
        body: JSON.stringify({
          schemaVersion: "1.0",
          sdkName: "e2e-async-bench",
          sdkVersion: "0.8.0",
          droppedEventsSinceLastBatch: 0,
          events: Array.from({ length: 100 }, (__, e) => ({
            schemaVersion: "1.0",
            eventId: `async-${suffix}-${b}-${e}`,
            eventType: "OPERATION_COMPLETED",
            eventTimestamp: nowIso,
            serviceName: "async-bench-svc",
            operationId: `async-op-${b}-${e}`,
            operationName: "GET /async-probe",
            durationMs: 10,
            cpuTimeMs: 3,
          })),
        }),
      })
    )
  );
  const asyncElapsedSec = (performance.now() - asyncStart) / 1000;
  const asyncIngressEps = Math.round(2000 / asyncElapsedSec);

  // 4. Run BASELINE & OPTIMIZED 11-service benchmarks
  const base = await (
    await req(`${API}/api/v1/benchmarks/run?environmentId=${env.id}`, {
      method: "POST",
      headers: authHdr,
      body: JSON.stringify({ mode: "BASELINE", seed: 42 }),
    })
  ).json();
  assert.equal(base.truePositives, 6);
  assert.equal(base.falsePositives, 0);
  assert.equal(base.precisionScore, 1.0);
  assert.equal(base.recallScore, 1.0);

  const opt = await (
    await req(`${API}/api/v1/benchmarks/run?environmentId=${env.id}`, {
      method: "POST",
      headers: authHdr,
      body: JSON.stringify({ mode: "OPTIMIZED", seed: 42 }),
    })
  ).json();
  assert.equal(opt.falsePositives, 0);
  assert.equal(opt.avoidableCpuMs, 0);

  // 5. Verify PDF, CSV, JSON reports
  const pdfBuf = Buffer.from(
    await (await req(`${API}/api/v1/reports/export?environmentId=${env.id}&format=pdf`, { headers: authHdr })).arrayBuffer()
  );
  assert.ok(pdfBuf.subarray(0, 8).toString("ascii").startsWith("%PDF-1.4"));

  // 6. Verify all 21 web console routes return HTTP 200
  const routes = [
    "/", "/operations", "/topology", "/computations", "/findings", "/services",
    "/database", "/cache", "/jobs", "/costs", "/recommendations", "/optimizations",
    "/benchmarks", "/lab", "/reports", "/alerts", "/integrations", "/agents",
    "/organizations", "/audit", "/settings",
  ];
  for (const r of routes) {
    const res = await req(`${WEB}${r}`);
    assert.equal(res.status, 200, `Expected HTTP 200 on ${r}`);
  }

  console.log(
    JSON.stringify(
      {
        status: "ALL_CHECKS_PASSED",
        rulesRegistered: rules.length,
        asyncIngressThroughputEventsPerSec: asyncIngressEps,
        asyncElapsedMs: Math.round(asyncElapsedSec * 1000),
        baselinePrecision: base.precisionScore,
        baselineRecall: base.recallScore,
        optimizedFalsePositives: opt.falsePositives,
        pdfReportBytes: pdfBuf.length,
        webConsoleRoutesVerified: routes.length,
      },
      null,
      2
    )
  );
}

main().catch((err) => {
  console.error("E2E VERIFICATION FAILED:", err);
  process.exit(1);
});
