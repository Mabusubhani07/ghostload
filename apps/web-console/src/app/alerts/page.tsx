"use client";

import React, { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { ConsoleShell } from "@/components/ConsoleShell";
import { useWorkspace } from "@/components/Providers";
import { apiFetch } from "@/lib/api";

interface AlertRule {
  id: string;
  name: string;
  metricType: string;
  thresholdValue: number;
  severity: string;
  enabled: boolean;
}

interface AlertEvent {
  id: string;
  severity: string;
  title: string;
  message: string;
  status: string;
  acknowledgedByEmail?: string;
  triggeredAt: string;
}

function AlertsContent() {
  const { selectedEnvId } = useWorkspace();
  const queryClient = useQueryClient();
  const [name, setName] = useState("Avoidable CPU Threshold");
  const [metricType, setMetricType] = useState("AVOIDABLE_CPU_MS");
  const [threshold, setThreshold] = useState("200");
  const [severity, setSeverity] = useState("HIGH");

  const { data: rules = [] } = useQuery({
    queryKey: ["alert-rules", selectedEnvId],
    queryFn: () => apiFetch<AlertRule[]>(`/api/v1/alerts/rules?environmentId=${selectedEnvId}`),
    enabled: Boolean(selectedEnvId),
  });

  const { data: events = [] } = useQuery({
    queryKey: ["alert-events", selectedEnvId],
    queryFn: () => apiFetch<AlertEvent[]>(`/api/v1/alerts?environmentId=${selectedEnvId}`),
    enabled: Boolean(selectedEnvId),
  });

  const createRule = useMutation({
    mutationFn: () =>
      apiFetch(`/api/v1/alerts/rules?environmentId=${selectedEnvId}`, {
        method: "POST",
        body: JSON.stringify({ name, metricType, thresholdValue: parseFloat(threshold) || 1, severity }),
      }),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ["alert-rules", selectedEnvId] }),
  });

  const evaluate = useMutation({
    mutationFn: () => apiFetch(`/api/v1/alerts/evaluate?environmentId=${selectedEnvId}`, { method: "POST" }),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ["alert-events", selectedEnvId] }),
  });

  const ack = useMutation({
    mutationFn: (id: string) => apiFetch(`/api/v1/alerts/${id}/acknowledge`, { method: "POST" }),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ["alert-events", selectedEnvId] }),
  });

  return (
    <div className="space-y-5 max-w-5xl">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div>
          <h1 className="text-base font-semibold">Alerts</h1>
          <p className="text-xs text-[var(--text-secondary)] mt-0.5">
            Configure waste threshold rules, evaluate against live findings, and acknowledge triggered alert events.
          </p>
        </div>
        <button
          type="button"
          disabled={!selectedEnvId || evaluate.isPending}
          onClick={() => evaluate.mutate()}
          className="px-3 py-1.5 rounded text-xs font-semibold bg-[var(--accent-primary)] text-[#080B10] cursor-pointer"
        >
          Evaluate Rules Now
        </button>
      </div>

      <form
        onSubmit={(e) => {
          e.preventDefault();
          if (selectedEnvId) createRule.mutate();
        }}
        className="border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded-lg p-4 grid grid-cols-1 md:grid-cols-5 gap-2 text-xs"
      >
        <input value={name} onChange={(e) => setName(e.target.value)} placeholder="Rule name" className="md:col-span-2 px-2.5 py-1.5 rounded bg-[var(--bg-main)] border border-[var(--border-subtle)]" />
        <select value={metricType} onChange={(e) => setMetricType(e.target.value)} className="px-2 py-1.5 rounded bg-[var(--bg-main)] border border-[var(--border-subtle)] font-mono">
          <option value="AVOIDABLE_CPU_MS">AVOIDABLE_CPU_MS</option>
          <option value="OPEN_FINDINGS">OPEN_FINDINGS</option>
        </select>
        <input value={threshold} onChange={(e) => setThreshold(e.target.value)} placeholder="Threshold" className="px-2.5 py-1.5 rounded bg-[var(--bg-main)] border border-[var(--border-subtle)] font-mono" />
        <button type="submit" className="px-3 py-1.5 rounded font-semibold bg-[var(--bg-elevated)] border border-[var(--border-subtle)] hover:border-[var(--accent-primary)] cursor-pointer">
          Add Alert Rule
        </button>
      </form>

      <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
        <div className="border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded-lg p-4 space-y-2 text-xs">
          <div className="font-semibold">Configured Alert Rules ({rules.length})</div>
          {rules.length === 0 ? (
            <div className="text-[var(--text-secondary)]">No alert rules configured.</div>
          ) : (
            rules.map((r) => (
              <div key={r.id} className="p-2.5 rounded bg-[var(--bg-main)] border border-[var(--border-subtle)] flex justify-between">
                <div>
                  <div className="font-medium">{r.name}</div>
                  <div className="text-[10px] font-mono text-[var(--text-secondary)]">{r.metricType} &gt;= {r.thresholdValue}</div>
                </div>
                <span className="font-mono text-[10px] text-[#E6B450]">{r.severity}</span>
              </div>
            ))
          )}
        </div>

        <div className="border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded-lg p-4 space-y-2 text-xs">
          <div className="font-semibold">Alert History ({events.length})</div>
          {events.length === 0 ? (
            <div className="text-[var(--text-secondary)]">No alert events triggered yet.</div>
          ) : (
            events.map((ev) => (
              <div key={ev.id} className="p-2.5 rounded bg-[var(--bg-main)] border border-[var(--border-subtle)] space-y-1">
                <div className="flex justify-between">
                  <span className="font-semibold text-[#FF6467]">{ev.title}</span>
                  <span className="font-mono text-[10px]">{ev.status}</span>
                </div>
                <div className="text-[var(--text-secondary)]">{ev.message}</div>
                {ev.status === "OPEN" && (
                  <button type="button" onClick={() => ack.mutate(ev.id)} className="text-[11px] font-mono text-[var(--accent-primary)] hover:underline cursor-pointer">
                    Acknowledge →
                  </button>
                )}
              </div>
            ))
          )}
        </div>
      </div>
    </div>
  );
}

export default function AlertsPage() {
  return (
    <ConsoleShell>
      <AlertsContent />
    </ConsoleShell>
  );
}
