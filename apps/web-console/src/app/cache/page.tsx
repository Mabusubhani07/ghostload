"use client";

import React from "react";
import Link from "next/link";
import { useQuery } from "@tanstack/react-query";
import { ConsoleShell } from "@/components/ConsoleShell";
import { useWorkspace } from "@/components/Providers";
import { apiFetch, CacheIntelligenceResponse } from "@/lib/api";

function CacheIntelligenceContent() {
  const { selectedEnvId } = useWorkspace();

  const { data, isLoading } = useQuery({
    queryKey: ["intel-cache", selectedEnvId],
    queryFn: () =>
      apiFetch<CacheIntelligenceResponse>(`/api/v1/intelligence/cache?environmentId=${selectedEnvId}`),
    enabled: Boolean(selectedEnvId),
    refetchInterval: 5000,
  });

  return (
    <div className="space-y-5">
      <div>
        <h1 className="text-base font-semibold">Cache Intelligence</h1>
        <p className="text-xs text-[var(--text-secondary)] mt-0.5">
          Measured cache insertions, access frequency, fill cost, and unused expirations. Active entries are never prematurely flagged.
        </p>
      </div>

      {!selectedEnvId ? (
        <div className="text-xs text-[var(--text-secondary)]">Select an environment to inspect cache activity.</div>
      ) : isLoading || !data ? (
        <div className="text-xs font-mono text-[var(--text-secondary)]">Loading cache entries...</div>
      ) : (
        <>
          <div className="grid grid-cols-2 lg:grid-cols-4 gap-3">
            <Stat label="Tracked Cache Entries" value={String(data.totalEntries)} sub={`${data.totalHits} hits / ${data.totalMisses} misses`} />
            <Stat label="Unused Expirations" value={String(data.unusedExpirations)} sub={`${data.wastedFillCostMs} ms fill cost`} alert={data.unusedExpirations > 0} />
            <Stat label="Wasted Cache Memory" value={`${(data.wastedBytes / (1024 * 1024)).toFixed(2)} MB`} sub="Expired with zero accesses" alert={data.wastedBytes > 0} />
            <Stat
              label="Observed Hit Ratio"
              value={data.hitRatio !== null ? `${(data.hitRatio * 100).toFixed(1)}%` : "unavailable"}
              sub={`Measured ${new Date(data.measuredAt).toLocaleTimeString()}`}
            />
          </div>

          <div className="border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded-lg overflow-hidden">
            {data.entries.length === 0 ? (
              <div className="p-6 text-xs text-[var(--text-secondary)]">
                No cache telemetry recorded yet. Run the Unused Cache Expiration scenario in Workload Laboratory or instrument via <code className="font-mono">op.registerCacheInsert(...)</code>.
              </div>
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full text-left text-xs">
                  <thead className="border-b border-[var(--border-subtle)] bg-[var(--bg-main)] text-[10px] font-mono uppercase text-[var(--text-secondary)]">
                    <tr>
                      <th className="px-4 py-2.5">Cache Key</th>
                      <th className="px-3 py-2.5">Service</th>
                      <th className="px-3 py-2.5 text-right">Size</th>
                      <th className="px-3 py-2.5 text-right">Fill Cost</th>
                      <th className="px-3 py-2.5 text-right">Accesses</th>
                      <th className="px-3 py-2.5">Status</th>
                      <th className="px-3 py-2.5">Lineage</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-[var(--border-subtle)]">
                    {data.entries.map((c) => (
                      <tr key={c.id} className="hover:bg-[var(--bg-elevated)]/60">
                        <td className="px-4 py-2.5 font-mono text-[11px]">{c.cacheKey}</td>
                        <td className="px-3 py-2.5 font-mono text-[11px]">{c.serviceName}</td>
                        <td className="px-3 py-2.5 text-right font-mono tabular-nums">{(c.sizeBytes / 1024).toFixed(0)} KiB</td>
                        <td className="px-3 py-2.5 text-right font-mono tabular-nums">{c.fillCostMs} ms</td>
                        <td className="px-3 py-2.5 text-right font-mono tabular-nums">{c.accessCount}</td>
                        <td className="px-3 py-2.5 font-mono text-[10px]">
                          {c.expiredUnused ? (
                            <span className="px-1.5 py-0.5 rounded border border-[#FF6467]/40 bg-[#FF6467]/15 text-[#FF6467]">EXPIRED UNUSED</span>
                          ) : c.expiredAt ? (
                            <span className="px-1.5 py-0.5 rounded border border-[#8B98A9]/40 text-[#8B98A9]">EXPIRED (USED)</span>
                          ) : (
                            <span className="px-1.5 py-0.5 rounded border border-[#65E6B4]/40 bg-[#65E6B4]/10 text-[#65E6B4]">ACTIVE</span>
                          )}
                        </td>
                        <td className="px-3 py-2.5">
                          {c.computationId ? (
                            <Link href={`/computations/${c.computationId}`} className="font-mono text-[11px] text-[var(--accent-primary)] hover:underline">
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

export default function CacheIntelligencePage() {
  return (
    <ConsoleShell>
      <CacheIntelligenceContent />
    </ConsoleShell>
  );
}
