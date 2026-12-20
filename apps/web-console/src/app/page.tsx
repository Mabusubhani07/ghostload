"use client";

import React from "react";
import Link from "next/link";
import { useQuery } from "@tanstack/react-query";
import { ConsoleShell } from "@/components/ConsoleShell";
import { useWorkspace } from "@/components/Providers";
import { apiFetch, OverviewResponse } from "@/lib/api";
import { ConfidenceBadge, SeverityBadge, StatusBadge } from "@/components/StatusBadges";
import { ArrowRight, FlaskConical, KeyRound, Radio, ShieldAlert } from "lucide-react";

function OverviewContent() {
  const { selectedEnvId, selectedEnv } = useWorkspace();

  const { data, isLoading, error, refetch } = useQuery({
    queryKey: ["overview", selectedEnvId],
    queryFn: () => apiFetch<OverviewResponse>(`/api/v1/overview?environmentId=${selectedEnvId}`),
    enabled: Boolean(selectedEnvId),
    refetchInterval: 5000,
  });

  if (!selectedEnvId) {
    return (
      <div className="max-w-2xl mx-auto mt-10 border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded-lg p-7">
        <div className="flex items-center gap-2 text-xs font-mono text-[var(--accent-primary)] mb-2">
          <KeyRound className="w-4 h-4" />
          ONBOARDING REQUIRED
        </div>
        <h1 className="text-lg font-semibold text-[var(--text-primary)] mb-2">
          No Environment Configured Yet
        </h1>
        <p className="text-xs text-[var(--text-secondary)] leading-relaxed mb-5">
          GHOSTLOAD never fabricates metrics or displays placeholder infrastructure. Create a project and environment, issue a scoped ingestion key, and connect an instrumented application or the isolated Workload Laboratory.
        </p>
        <Link
          href="/integrations"
          className="inline-flex items-center gap-2 px-4 py-2 rounded text-xs font-semibold bg-[var(--accent-primary)] text-[#080B10] hover:opacity-90"
        >
          Start Onboarding Workflow
          <ArrowRight className="w-3.5 h-3.5" />
        </Link>
      </div>
    );
  }

  if (isLoading) {
    return (
      <div className="text-xs font-mono text-[var(--text-secondary)] py-8">
        Loading measured telemetry for {selectedEnv?.name}...
      </div>
    );
  }

  if (error || !data) {
    return (
      <div className="border border-[#FF6467]/40 bg-[#FF6467]/10 text-[#FF6467] rounded p-4 text-xs">
        Failed to query overview: {error instanceof Error ? error.message : "Unknown error"}
      </div>
    );
  }

  if (!data.connected) {
    return (
      <div className="space-y-5">
        <div className="flex items-center justify-between">
          <div>
            <h1 className="text-base font-semibold">Platform Overview</h1>
            <p className="text-xs text-[var(--text-secondary)] font-mono mt-0.5">
              Environment: {data.environmentName} · Scope: {data.measurementScope}
            </p>
          </div>
        </div>

        <div className="border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded-lg p-7 max-w-3xl">
          <div className="flex items-center gap-2 text-xs font-mono text-[var(--accent-info)] mb-2">
            <Radio className="w-4 h-4" />
            AWAITING INITIAL TELEMETRY
          </div>
          <h2 className="text-sm font-semibold mb-2">
            Environment &ldquo;{data.environmentName}&rdquo; has no connected services yet
          </h2>
          <p className="text-xs text-[var(--text-secondary)] leading-relaxed mb-5">
            Zero operations and zero findings are recorded. Connect an external application using OpenTelemetry OTLP + the GHOSTLOAD SDK, or run real workloads from the isolated Workload Laboratory.
          </p>
          <div className="flex flex-wrap gap-3">
            <Link
              href="/integrations"
              className="inline-flex items-center gap-2 px-3.5 py-2 rounded text-xs font-semibold bg-[var(--accent-primary)] text-[#080B10]"
            >
              <KeyRound className="w-3.5 h-3.5" />
              Issue Ingestion Key &amp; Setup Guide
            </Link>
            <Link
              href="/lab"
              className="inline-flex items-center gap-2 px-3.5 py-2 rounded text-xs font-medium border border-[var(--border-subtle)] bg-[var(--bg-elevated)] text-[var(--text-primary)] hover:border-[var(--accent-graph)]"
            >
              <FlaskConical className="w-3.5 h-3.5 text-[var(--accent-graph)]" />
              Open Workload Laboratory
            </Link>
          </div>
        </div>
      </div>
    );
  }

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-base font-semibold">Platform Overview</h1>
          <p className="text-[11px] text-[var(--text-secondary)] font-mono mt-0.5">
            {data.measurementScope} · Measured at {new Date(data.measuredAt).toLocaleTimeString()}
          </p>
        </div>
        <button
          type="button"
          onClick={() => refetch()}
          className="text-xs px-3 py-1.5 rounded border border-[var(--border-subtle)] bg-[var(--bg-secondary)] hover:bg-[var(--bg-elevated)] cursor-pointer"
        >
          Refresh
        </button>
      </div>

      {/* KPI Strip */}
      <div className="grid grid-cols-2 lg:grid-cols-4 gap-3">
        <MetricCard
          label="Active Services"
          value={String(data.activeServices)}
          sub={`${data.totalMonitoredOperations} monitored operations`}
          accent="var(--accent-primary)"
        />
        <MetricCard
          label="Open Waste Findings"
          value={String(data.openFindings)}
          sub={`${data.confirmedFindings} confirmed with direct evidence`}
          accent={data.openFindings > 0 ? "var(--accent-critical)" : "var(--accent-primary)"}
        />
        <MetricCard
          label="Confirmed Avoidable CPU"
          value={`${data.confirmedAvoidableCpuMs} ms`}
          sub={`Post-cancel wall time: ${data.totalPostCancelDurationMs} ms`}
          accent="var(--accent-warning)"
        />
        <MetricCard
          label="Measured Waste Ratio"
          value={data.wasteRatio !== null ? `${(data.wasteRatio * 100).toFixed(1)}%` : "unknown"}
          sub={
            data.telemetryCoverage !== null
              ? `Telemetry coverage: ${(data.telemetryCoverage * 100).toFixed(0)}% complete`
              : "Telemetry coverage: unknown"
          }
          accent="var(--accent-info)"
        />
      </div>

      {/* Transparent Financial Status Banner */}
      <div className="border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded px-4 py-3 flex flex-wrap items-center justify-between gap-2 text-xs">
        <div className="flex items-center gap-2">
          <span className="font-mono text-[10px] uppercase px-1.5 py-0.5 rounded border border-[var(--border-subtle)] text-[var(--text-secondary)]">
            FINANCIAL ESTIMATE: {data.estimatedExpenditureStatus.toUpperCase()}
          </span>
          <span className="text-[var(--text-secondary)]">{data.estimatedExpenditureNote}</span>
        </div>
        <span className="font-mono text-[11px] text-[var(--text-secondary)] tabular-nums">
          Total measured CPU: {data.totalMeasuredCpuMs} ms
        </span>
      </div>

      <div className="grid grid-cols-1 xl:grid-cols-3 gap-4">
        {/* Recent Findings */}
        <div className="xl:col-span-2 border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded-lg overflow-hidden">
          <div className="px-4 py-3 border-b border-[var(--border-subtle)] flex items-center justify-between">
            <div className="flex items-center gap-2 text-xs font-semibold">
              <ShieldAlert className="w-4 h-4 text-[#FF6467]" />
              Recent Waste Detections
            </div>
            <Link href="/findings" className="text-xs text-[var(--accent-info)] hover:underline">
              View all findings
            </Link>
          </div>
          {data.recentFindings.length === 0 ? (
            <div className="p-6 text-xs text-[var(--text-secondary)]">
              No computational waste findings detected in this environment.
            </div>
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full text-left text-xs">
                <thead className="border-b border-[var(--border-subtle)] bg-[var(--bg-main)] text-[10px] font-mono uppercase text-[var(--text-secondary)]">
                  <tr>
                    <th className="px-4 py-2.5">Rule / Operation</th>
                    <th className="px-3 py-2.5">Severity</th>
                    <th className="px-3 py-2.5">Confidence</th>
                    <th className="px-3 py-2.5 text-right">Post-Cancel</th>
                    <th className="px-3 py-2.5">Status</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-[var(--border-subtle)]">
                  {data.recentFindings.map((f) => (
                    <tr key={f.id} className="hover:bg-[var(--bg-elevated)]/60">
                      <td className="px-4 py-2.5">
                        <Link href={`/findings/${f.id}`} className="font-medium text-[var(--text-primary)] hover:text-[var(--accent-primary)] block">
                          {f.title}
                        </Link>
                        <div className="text-[11px] font-mono text-[var(--text-secondary)] mt-0.5">
                          {f.ruleId} v{f.ruleVersion} · {f.serviceName} · {f.occurrenceCount}x
                        </div>
                      </td>
                      <td className="px-3 py-2.5"><SeverityBadge severity={f.severity} /></td>
                      <td className="px-3 py-2.5"><ConfidenceBadge confidence={f.confidence} /></td>
                      <td className="px-3 py-2.5 text-right font-mono tabular-nums text-[#FF6467]">
                        {f.postCancelDurationMs != null ? `${f.postCancelDurationMs} ms` : "—"}
                      </td>
                      <td className="px-3 py-2.5"><StatusBadge status={f.status} /></td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>

        {/* Discovered Services */}
        <div className="border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded-lg overflow-hidden">
          <div className="px-4 py-3 border-b border-[var(--border-subtle)] text-xs font-semibold">
            Discovered Services ({data.services.length})
          </div>
          <div className="divide-y divide-[var(--border-subtle)]">
            {data.services.map((svc) => (
              <div key={svc.id} className="px-4 py-3 text-xs">
                <div className="flex items-center justify-between">
                  <span className="font-mono font-medium text-[var(--text-primary)]">{svc.serviceName}</span>
                  <span className="font-mono tabular-nums text-[var(--accent-primary)]">
                    {svc.totalOperations} ops
                  </span>
                </div>
                <div className="flex items-center justify-between text-[11px] text-[var(--text-secondary)] mt-1">
                  <span>{svc.sdkName || "otlp"} {svc.sdkVersion || ""}</span>
                  <span>Last seen {new Date(svc.lastSeenAt).toLocaleTimeString()}</span>
                </div>
              </div>
            ))}
          </div>
        </div>
      </div>
    </div>
  );
}

function MetricCard({ label, value, sub, accent }: { label: string; value: string; sub: string; accent: string }) {
  return (
    <div className="border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded-lg p-4">
      <div className="text-[11px] text-[var(--text-secondary)] font-medium">{label}</div>
      <div className="text-2xl font-mono font-semibold tabular-nums mt-1.5" style={{ color: accent }}>
        {value}
      </div>
      <div className="text-[11px] text-[var(--text-secondary)] mt-1 truncate">{sub}</div>
    </div>
  );
}

export default function OverviewPage() {
  return (
    <ConsoleShell>
      <OverviewContent />
    </ConsoleShell>
  );
}
