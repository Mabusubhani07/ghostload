"use client";

import React, { useState } from "react";
import Link from "next/link";
import { useQuery } from "@tanstack/react-query";
import { ConsoleShell } from "@/components/ConsoleShell";
import { useWorkspace } from "@/components/Providers";
import { apiFetch, Finding } from "@/lib/api";
import { ConfidenceBadge, SeverityBadge, StatusBadge } from "@/components/StatusBadges";

function FindingsContent() {
  const { selectedEnvId } = useWorkspace();
  const [statusFilter, setStatusFilter] = useState("ALL");
  const [search, setSearch] = useState("");

  const { data = [], isLoading } = useQuery({
    queryKey: ["findings", selectedEnvId],
    queryFn: () => apiFetch<Finding[]>(`/api/v1/findings?environmentId=${selectedEnvId}&limit=100`),
    enabled: Boolean(selectedEnvId),
  });

  const filtered = data.filter((f) => {
    const matchesStatus = statusFilter === "ALL" || f.status === statusFilter;
    const q = search.trim().toLowerCase();
    const matchesSearch =
      !q ||
      f.title.toLowerCase().includes(q) ||
      f.serviceName.toLowerCase().includes(q) ||
      f.ruleId.toLowerCase().includes(q);
    return matchesStatus && matchesSearch;
  });

  return (
    <div className="space-y-4">
      <div>
        <h1 className="text-base font-semibold">Waste Intelligence</h1>
        <p className="text-xs text-[var(--text-secondary)] mt-0.5">
          Evidence-backed computational waste findings with explicit confidence rubrics and false-positive workflows.
        </p>
      </div>

      <div className="flex flex-wrap gap-2">
        <input
          value={search}
          onChange={(e) => setSearch(e.target.value)}
          placeholder="Search findings by title, service, or rule ID..."
          className="flex-1 min-w-[240px] max-w-md px-3 py-1.5 text-xs rounded bg-[var(--bg-secondary)] border border-[var(--border-subtle)] focus:outline-none focus:border-[var(--accent-primary)]"
        />
        <select
          value={statusFilter}
          onChange={(e) => setStatusFilter(e.target.value)}
          className="text-xs px-2.5 py-1.5 rounded bg-[var(--bg-secondary)] border border-[var(--border-subtle)]"
        >
          <option value="ALL">All Statuses</option>
          <option value="OPEN">OPEN</option>
          <option value="ACKNOWLEDGED">ACKNOWLEDGED</option>
          <option value="RESOLVED">RESOLVED</option>
          <option value="FALSE_POSITIVE">FALSE POSITIVE</option>
          <option value="DISMISSED">DISMISSED</option>
        </select>
      </div>

      <div className="border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded-lg overflow-hidden">
        {isLoading ? (
          <div className="p-6 text-xs font-mono text-[var(--text-secondary)]">Loading findings...</div>
        ) : filtered.length === 0 ? (
          <div className="p-6 text-xs text-[var(--text-secondary)]">
            No waste findings match your filter criteria.
          </div>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-[var(--border-subtle)] bg-[var(--bg-main)] text-[10px] font-mono uppercase text-[var(--text-secondary)]">
                <tr>
                  <th className="px-4 py-2.5">Finding &amp; Rule</th>
                  <th className="px-3 py-2.5">Service</th>
                  <th className="px-3 py-2.5">Severity</th>
                  <th className="px-3 py-2.5">Confidence</th>
                  <th className="px-3 py-2.5 text-right">Post-Cancel</th>
                  <th className="px-3 py-2.5 text-right">Avoidable CPU</th>
                  <th className="px-3 py-2.5 text-right">Count</th>
                  <th className="px-3 py-2.5">Status</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-[var(--border-subtle)]">
                {filtered.map((f) => (
                  <tr key={f.id} className="hover:bg-[var(--bg-elevated)]/60">
                    <td className="px-4 py-3">
                      <Link href={`/findings/${f.id}`} className="font-medium text-[var(--text-primary)] hover:text-[var(--accent-primary)] block">
                        {f.title}
                      </Link>
                      <div className="text-[10px] font-mono text-[var(--text-secondary)] mt-0.5">
                        {f.ruleId} v{f.ruleVersion} · {f.category}
                      </div>
                    </td>
                    <td className="px-3 py-3 font-mono text-[11px]">{f.serviceName}</td>
                    <td className="px-3 py-3"><SeverityBadge severity={f.severity} /></td>
                    <td className="px-3 py-3"><ConfidenceBadge confidence={f.confidence} /></td>
                    <td className="px-3 py-3 text-right font-mono tabular-nums text-[#FF6467]">
                      {f.postCancelDurationMs != null ? `${f.postCancelDurationMs} ms` : "—"}
                    </td>
                    <td className="px-3 py-3 text-right font-mono tabular-nums">
                      {f.avoidableCpuMs != null ? `${f.avoidableCpuMs} ms` : "unavailable"}
                    </td>
                    <td className="px-3 py-3 text-right font-mono tabular-nums">{f.occurrenceCount}</td>
                    <td className="px-3 py-3"><StatusBadge status={f.status} /></td>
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

export default function FindingsPage() {
  return (
    <ConsoleShell>
      <FindingsContent />
    </ConsoleShell>
  );
}
