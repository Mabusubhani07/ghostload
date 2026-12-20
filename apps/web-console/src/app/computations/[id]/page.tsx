"use client";

import React from "react";
import Link from "next/link";
import { useParams } from "next/navigation";
import { useQuery } from "@tanstack/react-query";
import { ConsoleShell } from "@/components/ConsoleShell";
import {
  apiFetch,
  Computation,
  Finding,
  LifecycleEventItem,
  LineageEdge,
  LineageNode,
  TelemetrySpan,
} from "@/lib/api";
import { LineageGraphView } from "@/components/LineageGraphView";
import { ConfidenceBadge, LifecycleBadge, SeverityBadge } from "@/components/StatusBadges";
import { ArrowLeft } from "lucide-react";

interface ComputationDetailBundle {
  computation: Computation;
  nodes: LineageNode[];
  edges: LineageEdge[];
  lifecycleEvents: LifecycleEventItem[];
  spans: TelemetrySpan[];
  findings: Finding[];
}

function ComputationDetailContent() {
  const params = useParams<{ id: string }>();
  const id = params?.id;

  const { data, isLoading, error } = useQuery({
    queryKey: ["computation-detail", id],
    queryFn: () => apiFetch<ComputationDetailBundle>(`/api/v1/computations/${id}`),
    enabled: Boolean(id),
  });

  if (isLoading) {
    return <div className="text-xs font-mono text-[var(--text-secondary)]">Loading computation lineage...</div>;
  }

  if (error || !data) {
    return (
      <div className="border border-[#FF6467]/40 bg-[#FF6467]/10 text-[#FF6467] rounded p-4 text-xs">
        {error instanceof Error ? error.message : "Computation not found"}
      </div>
    );
  }

  const { computation: c, nodes, edges, lifecycleEvents, spans, findings } = data;

  const minStartMs = spans.length
    ? Math.min(...spans.map((s) => new Date(s.startTime).getTime()))
    : c.startedAt
    ? new Date(c.startedAt).getTime()
    : 0;
  const maxEndMs = spans.length
    ? Math.max(...spans.map((s) => new Date(s.endTime).getTime()))
    : c.completedAt
    ? new Date(c.completedAt).getTime()
    : minStartMs + 1;
  const totalSpanWindow = Math.max(1, maxEndMs - minStartMs);
  const cancelOffsetPct =
    c.cancelledAt && minStartMs > 0
      ? Math.max(0, Math.min(100, ((new Date(c.cancelledAt).getTime() - minStartMs) / totalSpanWindow) * 100))
      : null;

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <Link href="/computations" className="inline-flex items-center gap-1.5 text-xs text-[var(--text-secondary)] hover:text-[var(--text-primary)] mb-1">
            <ArrowLeft className="w-3.5 h-3.5" /> Back to Computation Explorer
          </Link>
          <h1 className="text-base font-semibold flex items-center gap-2.5 flex-wrap">
            <span>{c.operationName}</span>
            <LifecycleBadge state={c.lifecycleState} />
            {c.mandatorySideEffect && (
              <span className="text-[10px] font-mono px-1.5 py-0.5 rounded border border-[#63A7FF]/40 bg-[#63A7FF]/10 text-[#63A7FF]">
                MANDATORY SIDE EFFECT
              </span>
            )}
          </h1>
          <div className="text-[11px] font-mono text-[var(--text-secondary)] mt-1">
            Service: {c.serviceName} · OpID: {c.operationId} · TraceID: {c.traceId || "unavailable"} · Completeness: {c.telemetryCompleteness}
          </div>
        </div>
      </div>

      {/* Summary metrics */}
      <div className="grid grid-cols-2 lg:grid-cols-5 gap-3">
        <InfoBox label="Wall-Clock Duration" value={c.durationMs != null ? `${c.durationMs} ms` : "unknown"} />
        <InfoBox
          label="Post-Cancel Wall Time"
          value={c.postCancelDurationMs != null ? `${c.postCancelDurationMs} ms` : "0 ms"}
          highlight={Boolean(c.postCancelDurationMs && c.postCancelDurationMs > 0)}
        />
        <InfoBox label="Measured Thread CPU" value={c.measuredCpuMs != null ? `${c.measuredCpuMs} ms` : "unavailable"} />
        <InfoBox
          label="Post-Cancel CPU"
          value={c.postCancelCpuMs != null ? `${c.postCancelCpuMs} ms` : "unavailable"}
          highlight={Boolean(c.postCancelCpuMs && c.postCancelCpuMs > 0)}
        />
        <InfoBox label="Result Consumption" value={c.consumed ? "CONSUMED" : c.discarded ? "DISCARDED" : c.outcomeAchieved ? "OUTCOME ACHIEVED" : "UNVERIFIED"} />
      </div>

      {/* Linked Findings */}
      {findings.length > 0 && (
        <div className="border border-[#FF6467]/40 bg-[#FF6467]/5 rounded-lg p-4 space-y-2">
          <div className="text-xs font-semibold text-[#FF6467]">Linked Waste Findings ({findings.length})</div>
          {findings.map((f) => (
            <div key={f.id} className="flex flex-wrap items-center justify-between gap-2 text-xs bg-[var(--bg-secondary)] border border-[var(--border-subtle)] rounded px-3 py-2">
              <div>
                <Link href={`/findings/${f.id}`} className="font-medium hover:text-[var(--accent-primary)]">
                  {f.title}
                </Link>
                <div className="text-[11px] font-mono text-[var(--text-secondary)]">{f.ruleId} v{f.ruleVersion}</div>
              </div>
              <div className="flex items-center gap-2">
                <SeverityBadge severity={f.severity} />
                <ConfidenceBadge confidence={f.confidence} />
                <Link href={`/findings/${f.id}`} className="text-xs font-mono text-[var(--accent-primary)] hover:underline">
                  Inspect Evidence →
                </Link>
              </div>
            </div>
          ))}
        </div>
      )}

      {/* Interactive Directed Lineage Graph */}
      <div className="space-y-2">
        <div className="flex items-center justify-between">
          <h2 className="text-xs font-semibold uppercase tracking-wider text-[var(--text-secondary)]">
            Directed Computation Lineage Graph ({nodes.length} nodes · {edges.length} edges)
          </h2>
        </div>
        <LineageGraphView lineageNodes={nodes} lineageEdges={edges} />
      </div>

      {/* OTLP Span Waterfall */}
      <div className="border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded-lg overflow-hidden">
        <div className="px-4 py-3 border-b border-[var(--border-subtle)] flex items-center justify-between">
          <span className="text-xs font-semibold">OTLP Span Waterfall ({spans.length})</span>
          {cancelOffsetPct !== null && (
            <span className="text-[11px] font-mono text-[#FF6467]">
              Red marker = Client Cancellation ({c.cancellationReason || "CANCELLED"})
            </span>
          )}
        </div>
        {spans.length === 0 ? (
          <div className="p-4 text-xs text-[var(--text-secondary)]">No OTLP trace spans correlated to this computation yet.</div>
        ) : (
          <div className="divide-y divide-[var(--border-subtle)]">
            {spans.map((sp) => {
              const sMs = new Date(sp.startTime).getTime();
              const eMs = new Date(sp.endTime).getTime();
              const leftPct = Math.max(0, ((sMs - minStartMs) / totalSpanWindow) * 100);
              const widthPct = Math.max(1.5, ((eMs - sMs) / totalSpanWindow) * 100);
              const ranAfterCancel = c.cancelledAt && eMs > new Date(c.cancelledAt).getTime();
              return (
                <div key={sp.id} className="grid grid-cols-12 items-center px-4 py-2.5 text-xs gap-3">
                  <div className="col-span-4 truncate">
                    <div className="font-mono text-[11px] text-[var(--text-primary)] truncate">{sp.spanName}</div>
                    <div className="text-[10px] text-[var(--text-secondary)]">{sp.serviceName} · {sp.spanKind}</div>
                  </div>
                  <div className="col-span-6 relative h-5 bg-[var(--bg-main)] rounded border border-[var(--border-subtle)]">
                    <div
                      className="absolute top-1 bottom-1 rounded"
                      style={{
                        left: `${leftPct}%`,
                        width: `${Math.min(100 - leftPct, widthPct)}%`,
                        backgroundColor: ranAfterCancel ? "#FF6467" : "#63A7FF",
                      }}
                    />
                    {cancelOffsetPct !== null && (
                      <div
                        className="absolute top-0 bottom-0 w-0.5 bg-[#E6B450]"
                        style={{ left: `${cancelOffsetPct}%` }}
                        title={`Cancelled at ${c.cancelledAt}`}
                      />
                    )}
                  </div>
                  <div className="col-span-2 text-right font-mono tabular-nums text-[11px]">
                    {sp.durationMs} ms
                  </div>
                </div>
              );
            })}
          </div>
        )}
      </div>

      {/* Semantic Lifecycle Event Timeline */}
      <div className="border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded-lg overflow-hidden">
        <div className="px-4 py-3 border-b border-[var(--border-subtle)] text-xs font-semibold">
          Semantic Lifecycle Event Timeline ({lifecycleEvents.length})
        </div>
        <div className="divide-y divide-[var(--border-subtle)]">
          {lifecycleEvents.map((ev) => (
            <div key={ev.id} className="px-4 py-2.5 flex flex-wrap items-start justify-between gap-2 text-xs">
              <div>
                <div className="flex items-center gap-2">
                  <span className="font-mono text-[11px] font-semibold text-[var(--accent-primary)]">{ev.eventType}</span>
                  <span className="font-mono text-[10px] text-[var(--text-secondary)]">event:{ev.eventId}</span>
                </div>
                <div className="text-[11px] text-[var(--text-secondary)] mt-0.5 space-x-3">
                  {ev.cancellationReason && <span>Reason: <strong className="text-[#FF6467]">{ev.cancellationReason}</strong></span>}
                  {ev.resultId && <span>Result: <code className="text-[var(--text-primary)]">{ev.resultId}</code></span>}
                  {ev.consumerId && <span>Consumer: <code className="text-[var(--text-primary)]">{ev.consumerId}</code></span>}
                  {ev.cpuTimeMs != null && <span>Cumulative CPU: {ev.cpuTimeMs} ms</span>}
                </div>
                {ev.attributesJson && ev.attributesJson !== "{}" && (
                  <pre className="mt-1 text-[10px] font-mono text-[var(--text-secondary)] bg-[var(--bg-main)] px-2 py-1 rounded border border-[var(--border-subtle)] overflow-x-auto">
                    {ev.attributesJson}
                  </pre>
                )}
              </div>
              <div className="font-mono text-[11px] text-[var(--text-secondary)] tabular-nums">
                {new Date(ev.eventTimestamp).toISOString()}
              </div>
            </div>
          ))}
        </div>
      </div>
    </div>
  );
}

function InfoBox({ label, value, highlight = false }: { label: string; value: string; highlight?: boolean }) {
  return (
    <div className="border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded p-3">
      <div className="text-[10px] font-mono uppercase text-[var(--text-secondary)]">{label}</div>
      <div className={`text-sm font-mono font-semibold tabular-nums mt-1 ${highlight ? "text-[#FF6467]" : "text-[var(--text-primary)]"}`}>
        {value}
      </div>
    </div>
  );
}

export default function ComputationDetailPage() {
  return (
    <ConsoleShell>
      <ComputationDetailContent />
    </ConsoleShell>
  );
}
