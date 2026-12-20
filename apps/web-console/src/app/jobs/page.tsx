"use client";

import React from "react";
import Link from "next/link";
import { useQuery } from "@tanstack/react-query";
import { ConsoleShell } from "@/components/ConsoleShell";
import { useWorkspace } from "@/components/Providers";
import { apiFetch, BackgroundJobsResponse } from "@/lib/api";

function BackgroundJobsContent() {
  const { selectedEnvId } = useWorkspace();

  const { data, isLoading } = useQuery({
    queryKey: ["intel-jobs", selectedEnvId],
    queryFn: () =>
      apiFetch<BackgroundJobsResponse>(`/api/v1/intelligence/jobs?environmentId=${selectedEnvId}`),
    enabled: Boolean(selectedEnvId),
    refetchInterval: 5000,
  });

  return (
    <div className="space-y-5">
      <div>
        <h1 className="text-base font-semibold">Background Jobs</h1>
        <p className="text-xs text-[var(--text-secondary)] mt-0.5">
          Tracks scheduled, running, completed, invalidated, and orphaned background jobs linked across async boundaries. Compensation and audit jobs are explicitly safeguarded.
        </p>
      </div>

      {!selectedEnvId ? (
        <div className="text-xs text-[var(--text-secondary)]">Select an environment to inspect background jobs.</div>
      ) : isLoading || !data ? (
        <div className="text-xs font-mono text-[var(--text-secondary)]">Loading background jobs...</div>
      ) : (
        <>
          <div className="grid grid-cols-2 lg:grid-cols-4 gap-3">
            <Stat label="Total Tracked Jobs" value={String(data.totalJobs)} sub={`${data.completedJobs} completed cleanly`} />
            <Stat label="Orphaned Jobs" value={String(data.orphanedJobs)} sub="Executed after invalidation" alert={data.orphanedJobs > 0} />
            <Stat label="Invalidated (Halted)" value={String(data.invalidatedJobs)} sub="Stopped before running" />
            <Stat label="Compensation / Audit" value={String(data.compensationJobs)} sub="Excluded from orphan flags" />
          </div>

          <div className="border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded-lg overflow-hidden">
            {data.jobs.length === 0 ? (
              <div className="p-6 text-xs text-[var(--text-secondary)]">
                No background jobs recorded yet. Run the Orphan Background Job or Compensation Job scenarios in Workload Laboratory.
              </div>
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full text-left text-xs">
                  <thead className="border-b border-[var(--border-subtle)] bg-[var(--bg-main)] text-[10px] font-mono uppercase text-[var(--text-secondary)]">
                    <tr>
                      <th className="px-4 py-2.5">Job Name / ID</th>
                      <th className="px-3 py-2.5">Service</th>
                      <th className="px-3 py-2.5">State</th>
                      <th className="px-3 py-2.5">Invalidation Reason</th>
                      <th className="px-3 py-2.5 text-right">Duration / CPU</th>
                      <th className="px-3 py-2.5">Lineage</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-[var(--border-subtle)]">
                    {data.jobs.map((j) => (
                      <tr key={j.id} className="hover:bg-[var(--bg-elevated)]/60">
                        <td className="px-4 py-2.5">
                          <div className="font-medium text-[var(--text-primary)]">{j.jobName}</div>
                          <div className="text-[10px] font-mono text-[var(--text-secondary)]">
                            {j.jobId} {j.compensationOrAudit ? "· COMPENSATION/AUDIT" : ""}
                          </div>
                        </td>
                        <td className="px-3 py-2.5 font-mono text-[11px]">{j.serviceName}</td>
                        <td className="px-3 py-2.5 font-mono text-[10px]">
                          <span
                            className={`px-1.5 py-0.5 rounded border ${
                              j.state === "ORPHANED"
                                ? "border-[#FF6467]/40 bg-[#FF6467]/15 text-[#FF6467]"
                                : j.state === "INVALIDATED"
                                ? "border-[#E6B450]/40 bg-[#E6B450]/10 text-[#E6B450]"
                                : "border-[#65E6B4]/40 bg-[#65E6B4]/10 text-[#65E6B4]"
                            }`}
                          >
                            {j.state}
                          </span>
                        </td>
                        <td className="px-3 py-2.5 font-mono text-[11px] text-[var(--text-secondary)]">
                          {j.invalidationReason || "—"}
                        </td>
                        <td className="px-3 py-2.5 text-right font-mono tabular-nums">
                          {j.durationMs != null ? `${j.durationMs}ms` : "—"} / {j.cpuTimeMs != null ? `${j.cpuTimeMs}ms` : "—"}
                        </td>
                        <td className="px-3 py-2.5">
                          {j.executionComputationId || j.originComputationId ? (
                            <Link
                              href={`/computations/${j.executionComputationId || j.originComputationId}`}
                              className="font-mono text-[11px] text-[var(--accent-primary)] hover:underline"
                            >
                              Graph →
                            </Link>
                          ) : "—"}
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

export default function BackgroundJobsPage() {
  return (
    <ConsoleShell>
      <BackgroundJobsContent />
    </ConsoleShell>
  );
}
