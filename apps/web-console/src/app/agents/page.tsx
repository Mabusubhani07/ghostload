"use client";

import React from "react";
import { useQuery } from "@tanstack/react-query";
import { ConsoleShell } from "@/components/ConsoleShell";
import { useWorkspace } from "@/components/Providers";
import { apiFetch } from "@/lib/api";

interface AgentItem {
  id: string;
  agentId: string;
  hostname: string;
  serviceName?: string;
  agentVersion: string;
  osName?: string;
  arch?: string;
  cpuCores?: number;
  status: string;
  droppedTelemetryCount: number;
  lastCpuUtilization?: number;
  lastMemoryUsedBytes?: number;
  lastHeartbeatAt: string;
}

interface AttributionResponse {
  doubleCountingProtection: string;
  directAgentCpuCoreSeconds: number;
  directOperationCpuCoreSeconds: number;
  avoidableCpuCoreSeconds: number;
  memoryByteSeconds: number;
}

function AgentsContent() {
  const { selectedEnvId } = useWorkspace();

  const { data: agents = [], isLoading } = useQuery({
    queryKey: ["agents", selectedEnvId],
    queryFn: () => apiFetch<AgentItem[]>(`/api/v1/agents?environmentId=${selectedEnvId}`),
    enabled: Boolean(selectedEnvId),
    refetchInterval: 5000,
  });

  const { data: attribution } = useQuery({
    queryKey: ["resource-attribution", selectedEnvId],
    queryFn: () => apiFetch<AttributionResponse>(`/api/v1/resources/attribution?environmentId=${selectedEnvId}`),
    enabled: Boolean(selectedEnvId),
  });

  return (
    <div className="space-y-5">
      <div>
        <h1 className="text-base font-semibold">Agent Management &amp; Resource Attribution</h1>
        <p className="text-xs text-[var(--text-secondary)] mt-0.5">
          Least-privilege Go infrastructure agents reporting host/container resource counters, heartbeats, and dropped telemetry.
        </p>
      </div>

      {attribution && (
        <div className="grid grid-cols-2 lg:grid-cols-4 gap-3">
          <Box label="Agent Direct CPU" value={`${attribution.directAgentCpuCoreSeconds} core-s`} sub="Host / container counters" />
          <Box label="Operation Direct CPU" value={`${attribution.directOperationCpuCoreSeconds} core-s`} sub="JVM / SDK ThreadMXBean" />
          <Box label="Avoidable CPU" value={`${attribution.avoidableCpuCoreSeconds} core-s`} sub="Non-double-counted findings" alert={attribution.avoidableCpuCoreSeconds > 0} />
          <Box label="Memory Byte-Seconds" value={`${(attribution.memoryByteSeconds / (1024 * 1024)).toFixed(1)} MiB·s`} sub="Direct measured residency" />
        </div>
      )}

      <div className="border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded-lg overflow-hidden">
        {isLoading ? (
          <div className="p-6 text-xs font-mono text-[var(--text-secondary)]">Loading connected agents...</div>
        ) : agents.length === 0 ? (
          <div className="p-6 text-xs text-[var(--text-secondary)] space-y-2">
            <div>No infrastructure monitoring agents connected to this environment yet.</div>
            <pre className="text-[11px] font-mono bg-[var(--bg-main)] p-3 rounded border border-[var(--border-subtle)] overflow-x-auto">{`# Run the lightweight Go monitoring agent (agents/go-agent):
GHOSTLOAD_ENDPOINT=http://localhost:8080 \\
GHOSTLOAD_INGESTION_KEY=<YOUR_SCOPED_KEY> \\
GHOSTLOAD_SERVICE_NAME=catalog-query-service \\
./ghostload-agent`}</pre>
          </div>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-[var(--border-subtle)] bg-[var(--bg-main)] text-[10px] font-mono uppercase text-[var(--text-secondary)]">
                <tr>
                  <th className="px-4 py-2.5">Agent / Host</th>
                  <th className="px-3 py-2.5">Service</th>
                  <th className="px-3 py-2.5">Version / OS</th>
                  <th className="px-3 py-2.5 text-right">CPU / Mem</th>
                  <th className="px-3 py-2.5 text-right">Dropped</th>
                  <th className="px-3 py-2.5">Heartbeat</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-[var(--border-subtle)]">
                {agents.map((a) => (
                  <tr key={a.id}>
                    <td className="px-4 py-2.5">
                      <div className="font-mono font-medium">{a.agentId}</div>
                      <div className="text-[10px] text-[var(--text-secondary)]">{a.hostname} ({a.cpuCores ?? "?"} cores)</div>
                    </td>
                    <td className="px-3 py-2.5 font-mono text-[11px]">{a.serviceName || "—"}</td>
                    <td className="px-3 py-2.5 font-mono text-[11px] text-[var(--text-secondary)]">
                      v{a.agentVersion} · {a.osName || "?"}/{a.arch || "?"}
                    </td>
                    <td className="px-3 py-2.5 text-right font-mono tabular-nums">
                      {a.lastCpuUtilization != null ? `${(a.lastCpuUtilization * 100).toFixed(1)}%` : "—"} /{" "}
                      {a.lastMemoryUsedBytes != null ? `${(a.lastMemoryUsedBytes / (1024 * 1024)).toFixed(0)} MiB` : "—"}
                    </td>
                    <td className="px-3 py-2.5 text-right font-mono tabular-nums">{a.droppedTelemetryCount}</td>
                    <td className="px-3 py-2.5 font-mono text-[11px] text-[#65E6B4]">
                      {new Date(a.lastHeartbeatAt).toLocaleTimeString()}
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

function Box({ label, value, sub, alert = false }: { label: string; value: string; sub: string; alert?: boolean }) {
  return (
    <div className="border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded-lg p-4">
      <div className="text-[11px] text-[var(--text-secondary)]">{label}</div>
      <div className={`text-lg font-mono font-semibold tabular-nums mt-1 ${alert ? "text-[#FF6467]" : "text-[var(--text-primary)]"}`}>
        {value}
      </div>
      <div className="text-[11px] text-[var(--text-secondary)] mt-0.5">{sub}</div>
    </div>
  );
}

export default function AgentsPage() {
  return (
    <ConsoleShell>
      <AgentsContent />
    </ConsoleShell>
  );
}
