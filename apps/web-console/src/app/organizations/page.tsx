"use client";

import React, { useState } from "react";
import { useMutation, useQuery } from "@tanstack/react-query";
import { ConsoleShell } from "@/components/ConsoleShell";
import { useWorkspace } from "@/components/Providers";
import { apiFetch } from "@/lib/api";

interface MemberItem {
  membershipId: string;
  email: string;
  fullName: string;
  role: string;
  joinedAt: string;
}

function OrganizationsContent() {
  const { organizations, selectedOrgId, refreshWorkspace } = useWorkspace();
  const [newOrgName, setNewOrgName] = useState("");
  const currentOrg = organizations.find((o) => o.organization.id === selectedOrgId);

  const { data: members = [] } = useQuery({
    queryKey: ["org-members", selectedOrgId],
    queryFn: () => apiFetch<MemberItem[]>(`/api/v1/organizations/${selectedOrgId}/members`),
    enabled: Boolean(selectedOrgId),
  });

  const createOrg = useMutation({
    mutationFn: () =>
      apiFetch("/api/v1/organizations", {
        method: "POST",
        body: JSON.stringify({ name: newOrgName }),
      }),
    onSuccess: async () => {
      setNewOrgName("");
      await refreshWorkspace();
    },
  });

  const setMode = useMutation({
    mutationFn: (operatingMode: string) =>
      apiFetch(`/api/v1/organizations/${selectedOrgId}/operating-mode`, {
        method: "PUT",
        body: JSON.stringify({ operatingMode }),
      }),
    onSuccess: () => void refreshWorkspace(),
  });

  return (
    <div className="space-y-5 max-w-5xl">
      <div>
        <h1 className="text-base font-semibold">Organization &amp; Team Management</h1>
        <p className="text-xs text-[var(--text-secondary)] mt-0.5">
          Manage tenant organizations, RBAC memberships, and safety operating modes (OBSERVE / RECOMMEND / CONTROLLED_OPTIMIZATION).
        </p>
      </div>

      {currentOrg && (
        <div className="border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded-lg p-4 space-y-3 text-xs">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div>
              <div className="text-sm font-semibold">{currentOrg.organization.name}</div>
              <div className="font-mono text-[11px] text-[var(--text-secondary)]">
                Slug: {currentOrg.organization.slug} · Your Role: {currentOrg.role}
              </div>
            </div>
            <div className="flex items-center gap-1.5">
              {(["OBSERVE", "RECOMMEND", "CONTROLLED_OPTIMIZATION"] as const).map((mode) => (
                <button
                  key={mode}
                  type="button"
                  onClick={() => setMode.mutate(mode)}
                  className={`px-2.5 py-1 rounded text-[11px] font-mono border cursor-pointer ${
                    currentOrg.organization.operatingMode === mode
                      ? "border-[#65E6B4] bg-[#65E6B4]/15 text-[#65E6B4]"
                      : "border-[var(--border-subtle)] bg-[var(--bg-main)] text-[var(--text-secondary)]"
                  }`}
                >
                  {mode}
                </button>
              ))}
            </div>
          </div>
        </div>
      )}

      <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
        <div className="border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded-lg p-4 space-y-3 text-xs">
          <div className="font-semibold">Members ({members.length})</div>
          {members.map((m) => (
            <div key={m.membershipId} className="p-2.5 rounded bg-[var(--bg-main)] border border-[var(--border-subtle)] flex justify-between">
              <div>
                <div className="font-medium">{m.fullName}</div>
                <div className="text-[10px] font-mono text-[var(--text-secondary)]">{m.email}</div>
              </div>
              <span className="font-mono text-[10px] text-[var(--accent-primary)]">{m.role}</span>
            </div>
          ))}
        </div>

        <form
          onSubmit={(e) => {
            e.preventDefault();
            if (newOrgName.trim()) createOrg.mutate();
          }}
          className="border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded-lg p-4 space-y-3 text-xs"
        >
          <div className="font-semibold">Create Additional Organization</div>
          <input
            value={newOrgName}
            onChange={(e) => setNewOrgName(e.target.value)}
            placeholder="Organization name"
            className="w-full px-3 py-1.5 rounded bg-[var(--bg-main)] border border-[var(--border-subtle)]"
          />
          <button type="submit" className="px-3.5 py-1.5 rounded font-semibold bg-[var(--accent-primary)] text-[#080B10] cursor-pointer">
            Create Organization
          </button>
        </form>
      </div>
    </div>
  );
}

export default function OrganizationsPage() {
  return (
    <ConsoleShell>
      <OrganizationsContent />
    </ConsoleShell>
  );
}
