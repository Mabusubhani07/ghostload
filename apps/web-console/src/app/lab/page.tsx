"use client";

import React, { useState } from "react";
import Link from "next/link";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { ConsoleShell } from "@/components/ConsoleShell";
import { LAB_BASE_URL } from "@/lib/api";
import { FlaskConical, Play, RefreshCw } from "lucide-react";

interface LabStatus {
  service: string;
  controlPlaneUrl: string;
  activeKeyPrefix: string;
  pendingLifecycleEvents: number;
  droppedEvents: number;
  timestamp: string;
}

const SCENARIOS = [
  {
    id: "abandoned_inefficient",
    title: "Scenario 1 — Abandoned Request (Inefficient Path)",
    description:
      "Client disconnects after 180ms while catalog-query-service ignores cancellation and executes SHA-256 aggregation for 1000ms, then discards the result. Should trigger a CONFIRMED GL-RULE-001 finding.",
    badge: "EXPECTED: CONFIRMED WASTE",
    badgeColor: "#FF6467",
  },
  {
    id: "abandoned_optimized",
    title: "Scenario 1B — Abandoned Request (Optimized Cancellation)",
    description:
      "Client disconnects after 180ms; server propagates cancellation immediately and aborts the compute loop. Should produce ZERO waste findings.",
    badge: "EXPECTED: NO WASTE",
    badgeColor: "#65E6B4",
  },
  {
    id: "critical_checkout_disconnect",
    title: "Scenario 10 — Mandatory Side Effect (False-Positive Control)",
    description:
      "Client disconnects mid-checkout, but POST /api/orders/critical-checkout declares mandatorySideEffect=true and commits the transaction. Must NOT be flagged.",
    badge: "EXPECTED: EXCLUDED (FP GUARD)",
    badgeColor: "#63A7FF",
  },
  {
    id: "normal_consumed",
    title: "Baseline — Normal Completed & Consumed Request",
    description:
      "Client remains connected until completion and consumes the generated report payload.",
    badge: "EXPECTED: CONSUMED",
    badgeColor: "#8B98A9",
  },
  {
    id: "duplicate_computation",
    title: "Scenario 2 — Duplicate Computation Burst (GL-RULE-002)",
    description:
      "Executes 4 identical pricing-matrix computations within 500ms sharing the same equivalenceKey and dataVersion.",
    badge: "EXPECTED: CONFIRMED DUPLICATE",
    badgeColor: "#FF6467",
  },
  {
    id: "orphan_background_job",
    title: "Scenario 3 — Orphan Background Job After Order Cancel (GL-RULE-003)",
    description:
      "Schedules a recommendation job, invalidates it when the customer cancels the order, then executes the job anyway via async message correlation.",
    badge: "EXPECTED: CONFIRMED ORPHAN JOB",
    badgeColor: "#FF6467",
  },
  {
    id: "compensation_job_control",
    title: "Scenario 9A — Refund/Audit Compensation Job (FP Control)",
    description:
      "Cancels an order and runs a refund-ledger compensation job marked compensationOrAudit=true. Must NOT be flagged.",
    badge: "EXPECTED: EXCLUDED (FP GUARD)",
    badgeColor: "#63A7FF",
  },
  {
    id: "cache_unused_expiration",
    title: "Scenario 4 — Unused 4 MiB Cache Expiration (GL-RULE-004)",
    description:
      "Allocates and caches a 4 MiB snapshot (160ms fill cost) that expires with zero cache accesses.",
    badge: "EXPECTED: CONFIRMED CACHE WASTE",
    badgeColor: "#FF6467",
  },
  {
    id: "db_result_discarded_and_nplus1",
    title: "Scenario 5 — Discarded DB Query & N+1 Burst (GL-RULE-005)",
    description:
      "Runs a 240ms read query returning 2,500 rows whose result is discarded, plus 12 identical normalized N+1 pricing queries.",
    badge: "EXPECTED: CONFIRMED DB WASTE",
    badgeColor: "#FF6467",
  },
  {
    id: "retry_storm",
    title: "Scenario 6 — Post-Success Duplicate Retry Storm (GL-RULE-006)",
    description:
      "Commits a sandbox payment idempotencyKey, then fires retry attempt #3 on the same key after success.",
    badge: "EXPECTED: CONFIRMED RETRY WASTE",
    badgeColor: "#FF6467",
  },
  {
    id: "legitimate_single_retry_control",
    title: "Scenario 9B — Single Transient Recovery Retry (FP Control)",
    description:
      "Executes retry attempt #1 after a transient connection reset with no prior success. Must NOT be flagged.",
    badge: "EXPECTED: EXCLUDED (FP GUARD)",
    badgeColor: "#63A7FF",
  },
];

function LabContent() {
  const queryClient = useQueryClient();
  const [apiKeyInput, setApiKeyInput] = useState("");
  const [configMsg, setConfigMsg] = useState<string | null>(null);
  const [runningScenario, setRunningScenario] = useState<string | null>(null);
  const [lastRun, setLastRun] = useState<Record<string, unknown> | null>(null);

  const { data: status, error, refetch } = useQuery({
    queryKey: ["lab-status"],
    queryFn: async () => {
      const res = await fetch(`${LAB_BASE_URL}/lab/status`);
      if (!res.ok) throw new Error(`Lab service returned HTTP ${res.status}`);
      return res.json() as Promise<LabStatus>;
    },
    retry: false,
  });

  const bindKey = async (e: React.FormEvent) => {
    e.preventDefault();
    setConfigMsg(null);
    try {
      const res = await fetch(`${LAB_BASE_URL}/lab/config`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ apiKey: apiKeyInput.trim() }),
      });
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
      setConfigMsg("Ingestion key bound to live catalog-query-service.");
      setApiKeyInput("");
      void refetch();
    } catch (err) {
      setConfigMsg(`Failed: ${err instanceof Error ? err.message : "Lab service unreachable"}`);
    }
  };

  const runScenario = async (scenarioId: string) => {
    setRunningScenario(scenarioId);
    setLastRun(null);
    try {
      const res = await fetch(`${LAB_BASE_URL}/lab/scenarios/trigger`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ scenario: scenarioId, workMs: 1000, disconnectAfterMs: 180 }),
      });
      const json = await res.json();
      setLastRun(json);
      void refetch();
      void queryClient.invalidateQueries({ queryKey: ["overview"] });
      void queryClient.invalidateQueries({ queryKey: ["findings"] });
      void queryClient.invalidateQueries({ queryKey: ["computations"] });
    } catch (err) {
      setLastRun({ error: err instanceof Error ? err.message : "Failed to run scenario" });
    } finally {
      setRunningScenario(null);
    }
  };

  return (
    <div className="space-y-5 max-w-5xl">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div>
          <div className="flex items-center gap-2">
            <FlaskConical className="w-4 h-4 text-[#A78BFA]" />
            <h1 className="text-base font-semibold">Isolated Workload Laboratory</h1>
          </div>
          <p className="text-xs text-[var(--text-secondary)] mt-0.5">
            Executes real HTTP traffic and real CPU computation on the standalone Java service ({LAB_BASE_URL}) to emit authentic OTLP + semantic telemetry.
          </p>
        </div>
        <button
          type="button"
          onClick={() => refetch()}
          className="inline-flex items-center gap-1.5 text-xs px-3 py-1.5 rounded border border-[var(--border-subtle)] bg-[var(--bg-secondary)] cursor-pointer"
        >
          <RefreshCw className="w-3.5 h-3.5" /> Check Lab Status
        </button>
      </div>

      {/* Live Lab Service Status */}
      <div className="border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded-lg p-4">
        {error ? (
          <div className="text-xs text-[#E6B450]">
            Lab service is currently unreachable at <code className="font-mono">{LAB_BASE_URL}</code>. Start it with{" "}
            <code className="font-mono">.\scripts\ghostload.ps1 run-lab</code> or <code className="font-mono">make run-lab</code>.
          </div>
        ) : status ? (
          <div className="grid grid-cols-2 md:grid-cols-4 gap-3 text-xs font-mono">
            <div>
              <div className="text-[10px] text-[var(--text-secondary)]">SERVICE</div>
              <div className="text-[#65E6B4]">{status.service}</div>
            </div>
            <div>
              <div className="text-[10px] text-[var(--text-secondary)]">ACTIVE KEY PREFIX</div>
              <div>{status.activeKeyPrefix}</div>
            </div>
            <div>
              <div className="text-[10px] text-[var(--text-secondary)]">PENDING SDK EVENTS</div>
              <div className="tabular-nums">{status.pendingLifecycleEvents}</div>
            </div>
            <div>
              <div className="text-[10px] text-[var(--text-secondary)]">DROPPED EVENTS</div>
              <div className="tabular-nums">{status.droppedEvents}</div>
            </div>
          </div>
        ) : (
          <div className="text-xs font-mono text-[var(--text-secondary)]">Checking lab service...</div>
        )}
      </div>

      {/* Bind Ingestion Key */}
      <form
        onSubmit={bindKey}
        className="border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded-lg p-4 space-y-2.5"
      >
        <div className="text-xs font-semibold">Connect Lab Service to Active Environment</div>
        <p className="text-xs text-[var(--text-secondary)]">
          Paste a scoped ingestion key from <Link href="/integrations" className="text-[var(--accent-info)] hover:underline">Integrations &amp; Keys</Link> to stream live telemetry from <code className="font-mono">catalog-query-service</code>.
        </p>
        <div className="flex flex-wrap gap-2">
          <input
            value={apiKeyInput}
            onChange={(e) => setApiKeyInput(e.target.value)}
            placeholder="gl_live_..."
            className="flex-1 min-w-[240px] px-3 py-1.5 text-xs font-mono rounded bg-[var(--bg-main)] border border-[var(--border-subtle)]"
          />
          <button
            type="submit"
            disabled={!apiKeyInput.trim()}
            className="px-3.5 py-1.5 rounded text-xs font-semibold bg-[var(--accent-primary)] text-[#080B10] disabled:opacity-40 cursor-pointer"
          >
            Bind Ingestion Key
          </button>
        </div>
        {configMsg && <div className="text-xs font-mono text-[#65E6B4]">{configMsg}</div>}
      </form>

      {/* Scenarios */}
      <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
        {SCENARIOS.map((sc) => (
          <div key={sc.id} className="border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded-lg p-4 flex flex-col justify-between gap-3">
            <div className="space-y-1.5">
              <div className="text-[10px] font-mono font-semibold" style={{ color: sc.badgeColor }}>
                {sc.badge}
              </div>
              <div className="text-xs font-semibold text-[var(--text-primary)]">{sc.title}</div>
              <p className="text-xs text-[var(--text-secondary)] leading-relaxed">{sc.description}</p>
            </div>
            <button
              type="button"
              disabled={runningScenario !== null || Boolean(error)}
              onClick={() => runScenario(sc.id)}
              className="inline-flex items-center justify-center gap-1.5 px-3 py-2 rounded text-xs font-semibold border border-[var(--border-subtle)] bg-[var(--bg-elevated)] hover:border-[var(--accent-primary)] disabled:opacity-40 cursor-pointer"
            >
              <Play className="w-3.5 h-3.5 text-[var(--accent-primary)]" />
              {runningScenario === sc.id ? "Executing Real Workload..." : "Execute Scenario"}
            </button>
          </div>
        ))}
      </div>

      {lastRun && (
        <div className="border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded-lg p-4 space-y-2">
          <div className="flex items-center justify-between text-xs font-semibold">
            <span>Last Execution Result</span>
            <div className="flex gap-3">
              <Link href="/findings" className="text-[var(--accent-primary)] hover:underline">
                View Findings →
              </Link>
              <Link href="/computations" className="text-[var(--accent-info)] hover:underline">
                View Computations →
              </Link>
            </div>
          </div>
          <pre className="text-[11px] font-mono bg-[var(--bg-main)] p-3 rounded border border-[var(--border-subtle)] overflow-x-auto">
            {JSON.stringify(lastRun, null, 2)}
          </pre>
        </div>
      )}
    </div>
  );
}

export default function LabPage() {
  return (
    <ConsoleShell>
      <LabContent />
    </ConsoleShell>
  );
}
