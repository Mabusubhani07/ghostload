"use client";

import React from "react";
import Link from "next/link";
import { useQuery } from "@tanstack/react-query";
import { ConsoleShell } from "@/components/ConsoleShell";
import { useWorkspace } from "@/components/Providers";
import { apiFetch, DatabaseIntelligenceResponse } from "@/lib/api";

function DatabaseIntelligenceContent() {
  const { selectedEnvId } = useWorkspace();

  const { data, isLoading } = useQuery({
    queryKey: ["intel-database", selectedEnvId],
    queryFn: () =>
      apiFetch<DatabaseIntelligenceResponse>(`/api/v1/intelligence/database?environmentId=${selectedEnvId}`),
    enabled: Boolean(selectedEnvId),
    refetchInterval: 5000,
  });

  return (
    <div className="space-y-5">
      <div>
        <h1 className="text-base font-semibold">Database Intelligence</h1>
        <p className="text-xs text-[var(--text-secondary)] mt-0.5">
          Normalized query telemetry tracking discarded result sets, row utilization, and N+1 bursts (write queries excluded from waste flags).
        </p>
      </div>

      {!selectedEnvId ? (
        <div className="text-xs text-[var(--text-secondary)]">Select an environment to inspect database telemetry.</div>
      ) : isLoading || !data ? (
        <div className="text-xs font-mono text-[var(--text-secondary)]">Loading query executions...</div>
      ) : (
        <>
          <div className="grid grid-cols-2 lg:grid-cols-4 gap-3">
            <Stat label="Monitored Queries" value={String(data.totalQueries)} sub={`${data.totalExecutionTimeMs} ms total DB time`} />
            <Stat label="Discarded Queries" value={String(data.discardedQueries)} sub={`${data.discardedExecutionTimeMs} ms wasted`} alert={data.discardedQueries > 0} />
            <Stat label="Rows Returned" value={String(data.totalRowsReturned)} sub={`${data.totalRowsUsed} rows consumed`} />
            <Stat
              label="Row Utilization"
              value={data.rowUtilization !== null ? `${(data.rowUtilization * 100).toFixed(1)}%` : "unavailable"}
              sub={`Measured ${new Date(data.measuredAt).toLocaleTimeString()}`}
            />
          </div>

          <div className="border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded-lg overflow-hidden">
            {data.queries.length === 0 ? (
              <div className="p-6 text-xs text-[var(--text-secondary)]">
                No database query telemetry recorded yet. Run the Database Waste scenario in Workload Laboratory or instrument queries via <code className="font-mono">op.recordDatabaseQuery(...)</code>.
              </div>
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full text-left text-xs">
                  <thead className="border-b border-[var(--border-subtle)] bg-[var(--bg-main)] text-[10px] font-mono uppercase text-[var(--text-secondary)]">
                    <tr>
                      <th className="px-4 py-2.5">Normalized Query Fingerprint</th>
                      <th className="px-3 py-2.5">Service</th>
                      <th className="px-3 py-2.5 text-right">Exec Time</th>
                      <th className="px-3 py-2.5 text-right">Rows Used / Returned</th>
                      <th className="px-3 py-2.5">Classification</th>
                      <th className="px-3 py-2.5">Computation</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-[var(--border-subtle)]">
                    {data.queries.map((q) => (
                      <tr key={q.id} className="hover:bg-[var(--bg-elevated)]/60">
                        <td className="px-4 py-2.5 font-mono text-[11px] max-w-md truncate" title={q.queryFingerprint}>
                          {q.queryFingerprint}
                        </td>
                        <td className="px-3 py-2.5 font-mono text-[11px]">{q.serviceName}</td>
                        <td className="px-3 py-2.5 text-right font-mono tabular-nums">{q.executionTimeMs} ms</td>
                        <td className="px-3 py-2.5 text-right font-mono tabular-nums">
                          {q.rowsUsed} / {q.rowsReturned}
                        </td>
                        <td className="px-3 py-2.5 font-mono text-[10px]">
                          {q.writeOperation ? (
                            <span className="px-1.5 py-0.5 rounded border border-[#63A7FF]/40 bg-[#63A7FF]/10 text-[#63A7FF]">WRITE (EXCLUDED)</span>
                          ) : q.resultDiscarded ? (
                            <span className="px-1.5 py-0.5 rounded border border-[#FF6467]/40 bg-[#FF6467]/15 text-[#FF6467]">DISCARDED</span>
                          ) : (
                            <span className="px-1.5 py-0.5 rounded border border-[#65E6B4]/40 bg-[#65E6B4]/10 text-[#65E6B4]">READ</span>
                          )}
                        </td>
                        <td className="px-3 py-2.5">
                          <Link href={`/computations/${q.computationId}`} className="font-mono text-[11px] text-[var(--accent-primary)] hover:underline">
                            Lineage →
                          </Link>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </div>
        </>
      )}
    </div>
  );
}

function Stat({ label, value, sub, alert = false }: { label: string; value: string; sub: string; alert?: boolean }) {
  return (
    <div className="border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded-lg p-4">
      <div className="text-[11px] text-[var(--text-secondary)]">{label}</div>
      <div className={`text-xl font-mono font-semibold tabular-nums mt-1 ${alert ? "text-[#FF6467]" : "text-[var(--text-primary)]"}`}>
        {value}
      </div>
      <div className="text-[11px] text-[var(--text-secondary)] mt-0.5">{sub}</div>
    </div>
  );
}

export default function DatabaseIntelligencePage() {
  return (
    <ConsoleShell>
      <DatabaseIntelligenceContent />
    </ConsoleShell>
  );
}
