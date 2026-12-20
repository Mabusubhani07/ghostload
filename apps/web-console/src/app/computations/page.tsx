"use client";

import React, { useState } from "react";
import Link from "next/link";
import { useQuery } from "@tanstack/react-query";
import { ConsoleShell } from "@/components/ConsoleShell";
import { useWorkspace } from "@/components/Providers";
import { apiFetch, Computation } from "@/lib/api";
import { LifecycleBadge } from "@/components/StatusBadges";

function ComputationsContent() {
  const { selectedEnvId } = useWorkspace();
  const [search, setSearch] = useState("");

  const { data = [], isLoading } = useQuery({
    queryKey: ["computations", selectedEnvId],
    queryFn: () => apiFetch<Computation[]>(`/api/v1/computations?environmentId=${selectedEnvId}&limit=100`),
    enabled: Boolean(selectedEnvId),
  });

  const filtered = data.filter((c) => {
    const q = search.trim().toLowerCase();
    return (
      !q ||
      c.operationName.toLowerCase().includes(q) ||
      c.serviceName.toLowerCase().includes(q) ||
      (c.traceId || "").toLowerCase().includes(q)
    );
  });

  return (
    <div className="space-y-4">
      <div>
        <h1 className="text-base font-semibold">Computation Explorer</h1>
        <p className="text-xs text-[var(--text-secondary)] mt-0.5">
          Select any computation to inspect its directed lineage graph, OTLP span waterfall, cancellation point, and result consumption evidence.
        </p>
      </div>

      <input
        value={search}
        onChange={(e) => setSearch(e.target.value)}
        placeholder="Search computations by operation name, service, or trace ID..."
        className="w-full max-w-lg px-3 py-1.5 text-xs rounded bg-[var(--bg-secondary)] border border-[var(--border-subtle)] focus:outline-none focus:border-[var(--accent-primary)]"
      />

      <div className="border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded-lg overflow-hidden">
        {isLoading ? (
          <div className="p-6 text-xs font-mono text-[var(--text-secondary)]">Loading computations...</div>
        ) : filtered.length === 0 ? (
          <div className="p-6 text-xs text-[var(--text-secondary)]">No computations recorded in this environment yet.</div>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-[var(--border-subtle)] bg-[var(--bg-main)] text-[10px] font-mono uppercase text-[var(--text-secondary)]">
                <tr>
                  <th className="px-4 py-2.5">Operation / Trace</th>
                  <th className="px-3 py-2.5">State</th>
                  <th className="px-3 py-2.5">Telemetry</th>
                  <th className="px-3 py-2.5 text-right">Total Wall</th>
                  <th className="px-3 py-2.5 text-right">Post-Cancel</th>
                  <th className="px-3 py-2.5 text-right">Measured CPU</th>
                  <th className="px-3 py-2.5">Inspect</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-[var(--border-subtle)]">
                {filtered.map((c) => (
                  <tr key={c.id} className="hover:bg-[var(--bg-elevated)]/60">
                    <td className="px-4 py-2.5">
                      <div className="font-medium text-[var(--text-primary)]">{c.operationName}</div>
                      <div className="text-[10px] font-mono text-[var(--text-secondary)] mt-0.5">
                        {c.serviceName} · trace:{c.traceId || "none"}
                      </div>
                    </td>
                    <td className="px-3 py-2.5"><LifecycleBadge state={c.lifecycleState} /></td>
                    <td className="px-3 py-2.5 font-mono text-[10px] text-[var(--text-secondary)]">{c.telemetryCompleteness}</td>
                    <td className="px-3 py-2.5 text-right font-mono tabular-nums">{c.durationMs ?? "—"} ms</td>
                    <td className="px-3 py-2.5 text-right font-mono tabular-nums text-[#FF6467]">
                      {c.postCancelDurationMs ? `${c.postCancelDurationMs} ms` : "—"}
                    </td>
                    <td className="px-3 py-2.5 text-right font-mono tabular-nums">
                      {c.measuredCpuMs != null ? `${c.measuredCpuMs} ms` : "unavailable"}
                    </td>
                    <td className="px-3 py-2.5">
                      <Link
                        href={`/computations/${c.id}`}
                        className="text-xs font-mono text-[var(--accent-primary)] hover:underline"
                      >
                        Open Graph →
                      </Link>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>
    </div>
  );
}

export default function ComputationsPage() {
  return (
    <ConsoleShell>
      <ComputationsContent />
    </ConsoleShell>
  );
}
