"use client";

import React, { useState } from "react";
import Link from "next/link";
import { useParams } from "next/navigation";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { ConsoleShell } from "@/components/ConsoleShell";
import { apiFetch, Finding, FindingComment, FindingEvidence } from "@/lib/api";
import { ConfidenceBadge, SeverityBadge, StatusBadge } from "@/components/StatusBadges";
import { ArrowLeft, GitFork, MessageSquare } from "lucide-react";

interface FindingDetailBundle {
  finding: Finding;
  evidence: FindingEvidence[];
  comments: FindingComment[];
}

function FindingDetailContent() {
  const params = useParams<{ id: string }>();
  const id = params?.id;
  const queryClient = useQueryClient();
  const [commentBody, setCommentBody] = useState("");
  const [actionError, setActionError] = useState<string | null>(null);

  const { data, isLoading, error } = useQuery({
    queryKey: ["finding-detail", id],
    queryFn: () => apiFetch<FindingDetailBundle>(`/api/v1/findings/${id}`),
    enabled: Boolean(id),
  });

  const statusMutation = useMutation({
    mutationFn: (status: Finding["status"]) =>
      apiFetch<Finding>(`/api/v1/findings/${id}/status`, {
        method: "PATCH",
        body: JSON.stringify({ status }),
      }),
    onSuccess: () => {
      setActionError(null);
      void queryClient.invalidateQueries({ queryKey: ["finding-detail", id] });
      void queryClient.invalidateQueries({ queryKey: ["findings"] });
      void queryClient.invalidateQueries({ queryKey: ["overview"] });
    },
    onError: (err) => setActionError(err instanceof Error ? err.message : "Failed to update status"),
  });

  const commentMutation = useMutation({
    mutationFn: (body: string) =>
      apiFetch<FindingComment>(`/api/v1/findings/${id}/comments`, {
        method: "POST",
        body: JSON.stringify({ body }),
      }),
    onSuccess: () => {
      setCommentBody("");
      setActionError(null);
      void queryClient.invalidateQueries({ queryKey: ["finding-detail", id] });
    },
    onError: (err) => setActionError(err instanceof Error ? err.message : "Failed to post comment"),
  });

  if (isLoading) {
    return <div className="text-xs font-mono text-[var(--text-secondary)]">Loading finding evidence...</div>;
  }

  if (error || !data) {
    return (
      <div className="border border-[#FF6467]/40 bg-[#FF6467]/10 text-[#FF6467] rounded p-4 text-xs">
        {error instanceof Error ? error.message : "Finding not found"}
      </div>
    );
  }

  const { finding: f, evidence, comments } = data;

  return (
    <div className="space-y-5 max-w-5xl">
      <div>
        <Link href="/findings" className="inline-flex items-center gap-1.5 text-xs text-[var(--text-secondary)] hover:text-[var(--text-primary)] mb-1">
          <ArrowLeft className="w-3.5 h-3.5" /> Back to Waste Intelligence
        </Link>
        <div className="flex flex-wrap items-start justify-between gap-3">
          <div>
            <h1 className="text-base font-semibold text-[var(--text-primary)]">{f.title}</h1>
            <div className="flex flex-wrap items-center gap-2 mt-2">
              <SeverityBadge severity={f.severity} />
              <ConfidenceBadge confidence={f.confidence} />
              <StatusBadge status={f.status} />
              <span className="text-[11px] font-mono text-[var(--text-secondary)]">
                {f.ruleId} v{f.ruleVersion} · {f.serviceName} · {f.occurrenceCount} occurrence(s)
              </span>
            </div>
          </div>
          <Link
            href={`/computations/${f.computationId}`}
            className="inline-flex items-center gap-1.5 px-3 py-2 rounded text-xs font-semibold bg-[var(--accent-primary)] text-[#080B10] hover:opacity-90"
          >
            <GitFork className="w-3.5 h-3.5" />
            Inspect Computation Lineage Graph
          </Link>
        </div>
      </div>

      {actionError && (
        <div className="border border-[#FF6467]/40 bg-[#FF6467]/10 text-[#FF6467] rounded p-3 text-xs">
          {actionError}
        </div>
      )}

      {/* Triage Actions */}
      <div className="flex flex-wrap items-center gap-2 border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded-lg px-4 py-3">
        <span className="text-[11px] font-mono text-[var(--text-secondary)] mr-2">TRIAGE ACTIONS:</span>
        {(["ACKNOWLEDGED", "RESOLVED", "FALSE_POSITIVE", "OPEN"] as const).map((st) => (
          <button
            key={st}
            type="button"
            disabled={statusMutation.isPending || f.status === st}
            onClick={() => statusMutation.mutate(st)}
            className="text-xs px-2.5 py-1 rounded border border-[var(--border-subtle)] bg-[var(--bg-main)] hover:border-[var(--accent-primary)] disabled:opacity-40 cursor-pointer"
          >
            Mark {st.replace(/_/g, " ")}
          </button>
        ))}
      </div>

      {/* Analysis & Remediation */}
      <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
        <div className="border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded-lg p-4 space-y-3">
          <h2 className="text-xs font-semibold uppercase tracking-wider text-[var(--text-secondary)]">
            Measured Finding Summary
          </h2>
          <p className="text-xs leading-relaxed text-[var(--text-primary)]">{f.summary}</p>
          <div className="grid grid-cols-2 gap-2 pt-2 border-t border-[var(--border-subtle)] text-xs font-mono">
            <div>
              <div className="text-[10px] text-[var(--text-secondary)]">POST-CANCEL WALL TIME</div>
              <div className="text-[#FF6467] font-semibold tabular-nums">{f.postCancelDurationMs ?? 0} ms</div>
            </div>
            <div>
              <div className="text-[10px] text-[var(--text-secondary)]">AVOIDABLE THREAD CPU</div>
              <div className="text-[var(--text-primary)] font-semibold tabular-nums">
                {f.avoidableCpuMs != null ? `${f.avoidableCpuMs} ms` : "unavailable"}
              </div>
            </div>
          </div>
        </div>

        <div className="border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded-lg p-4 space-y-3">
          <h2 className="text-xs font-semibold uppercase tracking-wider text-[var(--text-secondary)]">
            Suggested Remediation &amp; Caveats
          </h2>
          <p className="text-xs leading-relaxed text-[var(--text-primary)]">{f.suggestedRemediation}</p>
          {f.alternativeExplanations && (
            <div className="pt-2 border-t border-[var(--border-subtle)]">
              <div className="text-[10px] font-mono uppercase text-[#E6B450] mb-1">Known Alternative Explanations</div>
              <p className="text-xs text-[var(--text-secondary)] leading-relaxed">{f.alternativeExplanations}</p>
            </div>
          )}
        </div>
      </div>

      {/* Supporting Evidence */}
      <div className="border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded-lg overflow-hidden">
        <div className="px-4 py-3 border-b border-[var(--border-subtle)] flex items-center justify-between">
          <span className="text-xs font-semibold">Supporting Telemetry Evidence ({evidence.length})</span>
          <span className="text-[10px] font-mono text-[var(--text-secondary)]">
            Telemetry Completeness: {f.telemetryCompleteness}
          </span>
        </div>
        <div className="divide-y divide-[var(--border-subtle)]">
          {evidence.map((ev) => (
            <div key={ev.id} className="px-4 py-3 text-xs space-y-1">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <div className="flex items-center gap-2">
                  <span className="font-mono text-[10px] px-1.5 py-0.5 rounded border border-[var(--border-subtle)] bg-[var(--bg-main)] text-[var(--accent-info)]">
                    {ev.evidenceType}
                  </span>
                  <Link
                    href={`/computations/${f.computationId}`}
                    className="font-mono text-[11px] text-[var(--accent-primary)] hover:underline"
                  >
                    ref: {ev.referenceId}
                  </Link>
                </div>
                <span className="font-mono text-[10px] text-[var(--text-secondary)] tabular-nums">
                  {new Date(ev.observedAt).toISOString()}
                </span>
              </div>
              <p className="text-[var(--text-primary)]">{ev.summary}</p>
              {ev.payloadJson && ev.payloadJson !== "{}" && (
                <pre className="text-[10px] font-mono text-[var(--text-secondary)] bg-[var(--bg-main)] px-2.5 py-1.5 rounded border border-[var(--border-subtle)] overflow-x-auto">
                  {ev.payloadJson}
                </pre>
              )}
            </div>
          ))}
        </div>
      </div>

      {/* Comments */}
      <div className="border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded-lg p-4 space-y-3">
        <div className="flex items-center gap-2 text-xs font-semibold">
          <MessageSquare className="w-3.5 h-3.5 text-[var(--accent-info)]" />
          Investigation Notes ({comments.length})
        </div>
        {comments.length > 0 && (
          <div className="space-y-2">
            {comments.map((cm) => (
              <div key={cm.id} className="rounded border border-[var(--border-subtle)] bg-[var(--bg-main)] px-3 py-2 text-xs">
                <div className="flex items-center justify-between text-[10px] font-mono text-[var(--text-secondary)] mb-1">
                  <span>{cm.authorEmail}</span>
                  <span>{new Date(cm.createdAt).toLocaleString()}</span>
                </div>
                <p className="text-[var(--text-primary)]">{cm.body}</p>
              </div>
            ))}
          </div>
        )}
        <form
          onSubmit={(e) => {
            e.preventDefault();
            if (commentBody.trim()) commentMutation.mutate(commentBody.trim());
          }}
          className="flex gap-2"
        >
          <input
            value={commentBody}
            onChange={(e) => setCommentBody(e.target.value)}
            placeholder="Add an engineering note or remediation reference..."
            className="flex-1 px-3 py-1.5 text-xs rounded bg-[var(--bg-main)] border border-[var(--border-subtle)] focus:outline-none focus:border-[var(--accent-primary)]"
          />
          <button
            type="submit"
            disabled={commentMutation.isPending || !commentBody.trim()}
            className="px-3.5 py-1.5 rounded text-xs font-semibold bg-[var(--bg-elevated)] border border-[var(--border-subtle)] hover:border-[var(--accent-primary)] disabled:opacity-40 cursor-pointer"
          >
            Post Note
          </button>
        </form>
      </div>
    </div>
  );
}

export default function FindingDetailPage() {
  return (
    <ConsoleShell>
      <FindingDetailContent />
    </ConsoleShell>
  );
}
