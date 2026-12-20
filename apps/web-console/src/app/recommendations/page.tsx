"use client";

import React, { useState } from "react";
import Link from "next/link";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { ConsoleShell } from "@/components/ConsoleShell";
import { useWorkspace } from "@/components/Providers";
import { apiFetch } from "@/lib/api";

interface Recommendation {
  id: string;
  findingId: string;
  actionType: string;
  title: string;
  rootCause: string;
  technicalExplanation: string;
  proposedImplementation: string;
  expectedImpact: string;
  assumptions: string;
  operationalRisk: string;
  validationProcedure: string;
  rollbackProcedure: string;
  status: string;
  createdAt: string;
}

function RecommendationsContent() {
  const { selectedEnvId } = useWorkspace();
  const queryClient = useQueryClient();
  const [stagedMsg, setStagedMsg] = useState<string | null>(null);

  const { data = [], isLoading } = useQuery({
    queryKey: ["recommendations", selectedEnvId],
    queryFn: () => apiFetch<Recommendation[]>(`/api/v1/recommendations?environmentId=${selectedEnvId}`),
    enabled: Boolean(selectedEnvId),
  });

  const stageDryRun = useMutation({
    mutationFn: (r: Recommendation) =>
      apiFetch(`/api/v1/optimizations?environmentId=${selectedEnvId}`, {
        method: "POST",
        body: JSON.stringify({
          recommendationId: r.id,
          findingId: r.findingId,
          actionType: r.actionType,
          targetService: "instrumented-service",
          targetOperation: r.title,
          dryRun: true,
          cancellationContractVerified: false,
          rollbackPlan: r.rollbackProcedure,
        }),
      }),
    onSuccess: () => {
      setStagedMsg("Dry-run optimization staged in Optimization Center for approval.");
      void queryClient.invalidateQueries({ queryKey: ["optimizations", selectedEnvId] });
      setTimeout(() => setStagedMsg(null), 4000);
    },
  });

  return (
    <div className="space-y-4 max-w-5xl">
      <div>
        <h1 className="text-base font-semibold">Recommendations</h1>
        <p className="text-xs text-[var(--text-secondary)] mt-0.5">
          Actionable engineering remediations derived directly from verified waste findings, complete with risk, validation, and rollback procedures.
        </p>
      </div>

      {stagedMsg && (
        <div className="border border-[#65E6B4]/40 bg-[#65E6B4]/10 text-[#65E6B4] rounded px-3 py-2 text-xs flex justify-between">
          <span>{stagedMsg}</span>
          <Link href="/optimizations" className="underline font-mono">Open Optimization Center →</Link>
        </div>
      )}

      {isLoading ? (
        <div className="text-xs font-mono text-[var(--text-secondary)]">Generating recommendations from verified findings...</div>
      ) : data.length === 0 ? (
        <div className="border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded-lg p-6 text-xs text-[var(--text-secondary)]">
          No recommendations yet. Once findings are detected in this environment, remediation plans appear here automatically.
        </div>
      ) : (
        <div className="space-y-4">
          {data.map((r) => (
            <div key={r.id} className="border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded-lg p-4 space-y-3 text-xs">
              <div className="flex flex-wrap items-start justify-between gap-2">
                <div>
                  <div className="text-[10px] font-mono text-[var(--accent-info)]">{r.actionType} · RISK: {r.operationalRisk}</div>
                  <div className="text-sm font-semibold mt-0.5">{r.title}</div>
                </div>
                <div className="flex items-center gap-2">
                  <Link href={`/findings/${r.findingId}`} className="px-2.5 py-1.5 rounded border border-[var(--border-subtle)] text-[11px] font-mono hover:border-[var(--accent-primary)]">
                    Evidence
                  </Link>
                  <button
                    type="button"
                    onClick={() => stageDryRun.mutate(r)}
                    className="px-3 py-1.5 rounded text-xs font-semibold bg-[var(--accent-primary)] text-[#080B10] cursor-pointer"
                  >
                    Stage Dry-Run Action
                  </button>
                </div>
              </div>
              <div className="grid grid-cols-1 md:grid-cols-2 gap-3 pt-2 border-t border-[var(--border-subtle)]">
                <div><strong className="text-[var(--text-secondary)]">Root Cause:</strong> {r.rootCause}</div>
                <div><strong className="text-[var(--text-secondary)]">Expected Impact:</strong> {r.expectedImpact}</div>
                <div><strong className="text-[var(--text-secondary)]">Proposed Implementation:</strong> {r.proposedImplementation}</div>
                <div><strong className="text-[var(--text-secondary)]">Assumptions:</strong> {r.assumptions}</div>
                <div><strong className="text-[var(--text-secondary)]">Validation:</strong> {r.validationProcedure}</div>
                <div><strong className="text-[var(--text-secondary)]">Rollback:</strong> {r.rollbackProcedure}</div>
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}

export default function RecommendationsPage() {
  return (
    <ConsoleShell>
      <RecommendationsContent />
    </ConsoleShell>
  );
}
