"use client";

import React, { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { ConsoleShell } from "@/components/ConsoleShell";
import { useWorkspace } from "@/components/Providers";
import { apiFetch } from "@/lib/api";

interface OptimizationAction {
  id: string;
  actionType: string;
  targetService: string;
  targetOperation: string;
  dryRun: boolean;
  cancellationContractVerified: boolean;
  status: string;
  requestedByEmail: string;
  approvedByEmail?: string;
  rollbackPlan: string;
  baselineAvoidableCpuMs?: number;
  createdAt: string;
  executedAt?: string;
  rolledBackAt?: string;
}

function OptimizationsContent() {
  const { selectedEnvId } = useWorkspace();
  const queryClient = useQueryClient();
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  const { data = [], isLoading } = useQuery({
    queryKey: ["optimizations", selectedEnvId],
    queryFn: () => apiFetch<OptimizationAction[]>(`/api/v1/optimizations?environmentId=${selectedEnvId}`),
    enabled: Boolean(selectedEnvId),
  });

  const runAction = useMutation({
    mutationFn: ({ id, op }: { id: string; op: "approve" | "execute" | "rollback" }) =>
      apiFetch<OptimizationAction>(`/api/v1/optimizations/${id}/${op}`, { method: "POST" }),
    onSuccess: () => {
      setErrorMsg(null);
      void queryClient.invalidateQueries({ queryKey: ["optimizations", selectedEnvId] });
    },
    onError: (err) => setErrorMsg(err instanceof Error ? err.message : "Action failed"),
  });

  return (
    <div className="space-y-4 max-w-5xl">
      <div>
        <h1 className="text-base font-semibold">Optimization Center</h1>
        <p className="text-xs text-[var(--text-secondary)] mt-0.5">
          Controlled, approval-gated, and reversible remediation actions. Defaults to OBSERVE mode; live non-dry-run actions require explicit opt-in and cancellation contracts.
        </p>
      </div>

      {errorMsg && (
        <div className="border border-[#FF6467]/40 bg-[#FF6467]/10 text-[#FF6467] rounded px-3 py-2 text-xs">
          {errorMsg}
        </div>
      )}

      <div className="border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded-lg overflow-hidden">
        {isLoading ? (
          <div className="p-6 text-xs font-mono text-[var(--text-secondary)]">Loading optimization actions...</div>
        ) : data.length === 0 ? (
          <div className="p-6 text-xs text-[var(--text-secondary)]">
            No staged optimization actions yet. Stage a dry-run action from the Recommendations page.
          </div>
        ) : (
          <div className="divide-y divide-[var(--border-subtle)]">
            {data.map((a) => (
              <div key={a.id} className="p-4 text-xs space-y-2">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div>
                    <span className="font-mono text-[10px] px-1.5 py-0.5 rounded border border-[var(--border-subtle)] mr-2">
                      {a.dryRun ? "DRY RUN" : "LIVE CONTROLLED"}
                    </span>
                    <span className="font-semibold">{a.targetOperation}</span>
                    <div className="text-[11px] font-mono text-[var(--text-secondary)] mt-0.5">
                      {a.actionType} · Requested by {a.requestedByEmail}
                      {a.approvedByEmail ? ` · Approved by ${a.approvedByEmail}` : ""}
                    </div>
                  </div>
                  <div className="flex items-center gap-2">
                    <span className="font-mono text-[10px] px-2 py-0.5 rounded border border-[#63A7FF]/40 text-[#63A7FF]">
                      {a.status}
                    </span>
                    {a.status === "PENDING_APPROVAL" && (
                      <button
                        type="button"
                        onClick={() => runAction.mutate({ id: a.id, op: "approve" })}
                        className="px-2.5 py-1 rounded bg-[#65E6B4] text-[#080B10] font-semibold cursor-pointer"
                      >
                        Approve
                      </button>
                    )}
                    {a.status === "APPROVED" && (
                      <button
                        type="button"
                        onClick={() => runAction.mutate({ id: a.id, op: "execute" })}
                        className="px-2.5 py-1 rounded bg-[#63A7FF] text-[#080B10] font-semibold cursor-pointer"
                      >
                        Execute
                      </button>
                    )}
                    {(a.status === "EXECUTED" || a.status === "DRY_RUN_COMPLETED") && (
                      <button
                        type="button"
                        onClick={() => runAction.mutate({ id: a.id, op: "rollback" })}
                        className="px-2.5 py-1 rounded border border-[#FF6467]/50 text-[#FF6467] cursor-pointer"
                      >
                        Rollback
                      </button>
                    )}
                  </div>
                </div>
                <div className="text-[11px] text-[var(--text-secondary)]">
                  <strong>Rollback plan:</strong> {a.rollbackPlan}
                </div>
              </div>
            ))}
          </div>
        )}
      </div>
    </div>
  );
}

export default function OptimizationsPage() {
  return (
    <ConsoleShell>
      <OptimizationsContent />
    </ConsoleShell>
  );
}
