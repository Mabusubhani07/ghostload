"use client";

import React, { useState } from "react";
import Link from "next/link";
import { useQuery } from "@tanstack/react-query";
import { ConsoleShell } from "@/components/ConsoleShell";
import { useWorkspace } from "@/components/Providers";
import { apiFetch, Computation } from "@/lib/api";
import { LifecycleBadge } from "@/components/StatusBadges";
import { Pause, Play, Search } from "lucide-react";

function LiveOperationsContent() {
  const { selectedEnvId } = useWorkspace();
  const [paused, setPaused] = useState(false);
  const [search, setSearch] = useState("");
  const [stateFilter, setStateFilter] = useState("ALL");

  const { data = [], isLoading } = useQuery({
    queryKey: ["live-operations", selectedEnvId],
    queryFn: () => apiFetch<Computation[]>(`/api/v1/computations?environmentId=${selectedEnvId}&limit=100`),
    enabled: Boolean(selectedEnvId),
    refetchInterval: paused ? false : 2500,
  });

  const filtered = data.filter((c) => {
    const matchesState = stateFilter === "ALL" || c.lifecycleState === stateFilter;
    const q = search.trim().toLowerCase();
    const matchesSearch =
      !q ||
      c.operationName.toLowerCase().includes(q) ||
      c.serviceName.toLowerCase().includes(q) ||
      c.operationId.toLowerCase().includes(q) ||
      (c.traceId || "").toLowerCase().includes(q);
    return matchesState && matchesSearch;
  });

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-base font-semibold">Live Operations</h1>
          <p className="text-xs text-[var(--text-secondary)] mt-0.5">
            Real-time bounded stream of incoming operations (max 100 retained in view).
          </p>
        </div>
        <button
          type="button"
          onClick={() => setPaused((p) => !p)}
          className="inline-flex items-center gap-1.5 text-xs px-3 py-1.5 rounded border border-[var(--border-subtle)] bg-[var(--bg-secondary)] hover:bg-[var(--bg-elevated)] cursor-pointer"
        >
          {paused ? <Play className="w-3.5 h-3.5 text-[#65E6B4]" /> : <Pause className="w-3.5 h-3.5 text-[#E6B450]" />}
          {paused ? "Resume Stream" : "Pause Stream"}
        </button>
      </div>

      <div className="flex flex-wrap gap-2">
        <div className="relative flex-1 min-w-[220px]">
          <Search className="w-3.5 h-3.5 absolute left-3 top-2.5 text-[var(--text-secondary)]" />
          <input
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder="Filter by service, operation, operationId, or traceId..."
            className="w-full pl-8 pr-3 py-1.5 text-xs rounded bg-[var(--bg-secondary)] border border-[var(--border-subtle)] focus:outline-none focus:border-[var(--accent-primary)]"
          />
        </div>
        <select
          value={stateFilter}
          onChange={(e) => setStateFilter(e.target.value)}
          className="text-xs px-2.5 py-1.5 rounded bg-[var(--bg-secondary)] border border-[var(--border-subtle)]"
        >
          <option value="ALL">All States</option>
          <option value="DISCARDED">DISCARDED</option>
          <option value="CANCELLED">CANCELLED</option>
          <option value="CONSUMED">CONSUMED</option>
          <option value="UNVERIFIED">UNVERIFIED</option>
          <option value="RUNNING">RUNNING</option>
        </select>
      </div>

      <div className="border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded-lg overflow-hidden">
        {!selectedEnvId ? (
          <div className="p-6 text-xs text-[var(--text-secondary)]">Select or create an environment first.</div>
        ) : isLoading ? (
          <div className="p-6 text-xs font-mono text-[var(--text-secondary)]">Polling operations...</div>
        ) : filtered.length === 0 ? (
          <div className="p-6 text-xs text-[var(--text-secondary)]">No matching operations recorded yet.</div>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-[var(--border-subtle)] bg-[var(--bg-main)] text-[10px] font-mono uppercase text-[var(--text-secondary)]">
                <tr>
                  <th className="px-4 py-2.5">Operation</th>
                  <th className="px-3 py-2.5">Service</th>
                  <th className="px-3 py-2.5">Lifecycle</th>
                  <th className="px-3 py-2.5 text-right">Wall Time</th>
                  <th className="px-3 py-2.5 text-right">Post-Cancel</th>
                  <th className="px-3 py-2.5 text-right">CPU</th>
                  <th className="px-3 py-2.5">Updated</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-[var(--border-subtle)]">
                {filtered.map((c) => (
                  <tr key={c.id} className="hover:bg-[var(--bg-elevated)]/60">
                    <td className="px-4 py-2.5">
                      <Link href={`/computations/${c.id}`} className="font-medium text-[var(--text-primary)] hover:text-[var(--accent-primary)]">
                        {c.operationName}
                      </Link>
                      <div className="text-[10px] font-mono text-[var(--text-secondary)] mt-0.5">
                        {c.operationId} {c.mandatorySideEffect ? "· MANDATORY_SIDE_EFFECT" : ""}
                      </div>
                    </td>
                    <td className="px-3 py-2.5 font-mono text-[11px]">{c.serviceName}</td>
                    <td className="px-3 py-2.5"><LifecycleBadge state={c.lifecycleState} /></td>
                    <td className="px-3 py-2.5 text-right font-mono tabular-nums">
                      {c.durationMs != null ? `${c.durationMs} ms` : "—"}
                    </td>
                    <td className="px-3 py-2.5 text-right font-mono tabular-nums text-[#FF6467]">
                      {c.postCancelDurationMs != null && c.postCancelDurationMs > 0 ? `${c.postCancelDurationMs} ms` : "—"}
                    </td>
                    <td className="px-3 py-2.5 text-right font-mono tabular-nums">
                      {c.measuredCpuMs != null ? `${c.measuredCpuMs} ms` : "—"}
                    </td>
                    <td className="px-3 py-2.5 font-mono text-[11px] text-[var(--text-secondary)]">
                      {new Date(c.updatedAt).toLocaleTimeString()}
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

export default function LiveOperationsPage() {
  return (
    <ConsoleShell>
      <LiveOperationsContent />
    </ConsoleShell>
  );
}
