"use client";

import React from "react";
import { useQuery } from "@tanstack/react-query";
import { ConsoleShell } from "@/components/ConsoleShell";
import { useWorkspace } from "@/components/Providers";
import { apiFetch, AuditEvent } from "@/lib/api";

function AuditContent() {
  const { selectedOrgId } = useWorkspace();

  const { data = [], isLoading } = useQuery({
    queryKey: ["audit-logs", selectedOrgId],
    queryFn: () => apiFetch<AuditEvent[]>(`/api/v1/audit?organizationId=${selectedOrgId}&limit=100`),
    enabled: Boolean(selectedOrgId),
  });

  return (
    <div className="space-y-4">
      <div>
        <h1 className="text-base font-semibold">Audit Logs</h1>
        <p className="text-xs text-[var(--text-secondary)] mt-0.5">
          Immutable security and operational audit records for authentication, projects, credentials, and finding triage.
        </p>
      </div>

      <div className="border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded-lg overflow-hidden">
        {isLoading ? (
          <div className="p-6 text-xs font-mono text-[var(--text-secondary)]">Loading audit trail...</div>
        ) : data.length === 0 ? (
          <div className="p-6 text-xs text-[var(--text-secondary)]">No audit events recorded yet.</div>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-[var(--border-subtle)] bg-[var(--bg-main)] text-[10px] font-mono uppercase text-[var(--text-secondary)]">
                <tr>
                  <th className="px-4 py-2.5">Timestamp</th>
                  <th className="px-3 py-2.5">Action</th>
                  <th className="px-3 py-2.5">Actor</th>
                  <th className="px-3 py-2.5">Resource</th>
                  <th className="px-3 py-2.5">Details</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-[var(--border-subtle)]">
                {data.map((ev) => (
                  <tr key={ev.id}>
                    <td className="px-4 py-2.5 font-mono text-[11px] text-[var(--text-secondary)] tabular-nums">
                      {new Date(ev.createdAt).toLocaleString()}
                    </td>
                    <td className="px-3 py-2.5 font-mono text-[11px] text-[var(--accent-primary)]">{ev.action}</td>
                    <td className="px-3 py-2.5 font-mono text-[11px]">{ev.actorEmail || "system"}</td>
                    <td className="px-3 py-2.5 font-mono text-[11px] text-[var(--text-secondary)]">
                      {ev.resourceType} {ev.resourceId ? `(${ev.resourceId.slice(0, 8)}…)` : ""}
                    </td>
                    <td className="px-3 py-2.5 font-mono text-[10px] text-[var(--text-secondary)] max-w-xs truncate">
                      {ev.detailsJson || "—"}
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

export default function AuditPage() {
  return (
    <ConsoleShell>
      <AuditContent />
    </ConsoleShell>
  );
}
