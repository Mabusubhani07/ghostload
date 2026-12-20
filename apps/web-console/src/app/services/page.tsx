"use client";

import React from "react";
import { useQuery } from "@tanstack/react-query";
import { ConsoleShell } from "@/components/ConsoleShell";
import { useWorkspace } from "@/components/Providers";
import { apiFetch } from "@/lib/api";

interface ServiceProfile {
  serviceName: string;
  sdkName?: string;
  sdkVersion?: string;
  lastSeenAt: string;
  totalOperations: number;
  observedSampleCount: number;
  p50LatencyMs: number | null;
  p95LatencyMs: number | null;
  totalMeasuredCpuMs: number;
  avoidableCpuMs: number;
  efficiencyScore: number | null;
  instrumentationCoverage: number | null;
  activeFindings: number;
  wasteByCategory: Record<string, number>;
}

function ServicesContent() {
  const { selectedEnvId } = useWorkspace();

  const { data = [], isLoading } = useQuery({
    queryKey: ["service-profiles", selectedEnvId],
    queryFn: () => apiFetch<ServiceProfile[]>(`/api/v1/services/profiles?environmentId=${selectedEnvId}`),
    enabled: Boolean(selectedEnvId),
    refetchInterval: 5000,
  });

  return (
    <div className="space-y-5">
      <div>
        <h1 className="text-base font-semibold">Service Intelligence</h1>
        <p className="text-xs text-[var(--text-secondary)] mt-0.5">
          Per-service latency percentiles, measured CPU, non-double-counted efficiency scores, and waste category breakdowns.
        </p>
      </div>

      {!selectedEnvId ? (
        <div className="text-xs text-[var(--text-secondary)]">Select an environment to inspect service profiles.</div>
      ) : isLoading ? (
        <div className="text-xs font-mono text-[var(--text-secondary)]">Loading service profiles...</div>
      ) : data.length === 0 ? (
        <div className="border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded-lg p-6 text-xs text-[var(--text-secondary)]">
          No instrumented services have reported telemetry yet.
        </div>
      ) : (
        <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
          {data.map((s) => (
            <div key={s.serviceName} className="border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded-lg p-4 space-y-3">
              <div className="flex items-start justify-between gap-2">
                <div>
                  <div className="font-mono text-sm font-semibold text-[var(--text-primary)]">{s.serviceName}</div>
                  <div className="text-[11px] font-mono text-[var(--text-secondary)]">
                    {s.sdkName || "otlp"} {s.sdkVersion || ""} · Last seen {new Date(s.lastSeenAt).toLocaleTimeString()}
                  </div>
                </div>
                <span className={`text-[10px] font-mono px-2 py-0.5 rounded border ${
                  s.activeFindings > 0 ? "border-[#FF6467]/40 bg-[#FF6467]/15 text-[#FF6467]" : "border-[#65E6B4]/40 bg-[#65E6B4]/10 text-[#65E6B4]"
                }`}>
                  {s.activeFindings} active findings
                </span>
              </div>

              <div className="grid grid-cols-4 gap-2 pt-2 border-t border-[var(--border-subtle)] text-xs font-mono tabular-nums">
                <div>
                  <div className="text-[10px] text-[var(--text-secondary)]">OPS</div>
                  <div>{s.totalOperations}</div>
                </div>
                <div>
                  <div className="text-[10px] text-[var(--text-secondary)]">P50 / P95</div>
                  <div>{s.p50LatencyMs ?? "—"} / {s.p95LatencyMs ?? "—"} ms</div>
                </div>
                <div>
                  <div className="text-[10px] text-[var(--text-secondary)]">AVOIDABLE CPU</div>
                  <div className="text-[#FF6467]">{s.avoidableCpuMs} ms</div>
                </div>
                <div>
                  <div className="text-[10px] text-[var(--text-secondary)]">EFFICIENCY</div>
                  <div className="text-[#65E6B4]">
                    {s.efficiencyScore !== null ? `${(s.efficiencyScore * 100).toFixed(1)}%` : "unknown"}
                  </div>
                </div>
              </div>

              {Object.keys(s.wasteByCategory).length > 0 && (
                <div className="flex flex-wrap gap-1.5 pt-2 border-t border-[var(--border-subtle)]">
                  {Object.entries(s.wasteByCategory).map(([cat, count]) => (
                    <span key={cat} className="text-[10px] font-mono px-1.5 py-0.5 rounded border border-[var(--border-subtle)] bg-[var(--bg-main)] text-[var(--text-secondary)]">
                      {cat}: {count}
                    </span>
                  ))}
                </div>
              )}
            </div>
          ))}
        </div>
      )}
    </div>
  );
}

export default function ServicesPage() {
  return (
    <ConsoleShell>
      <ServicesContent />
    </ConsoleShell>
  );
}
