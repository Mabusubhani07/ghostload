"use client";

import React, { useEffect, useState } from "react";
import { useMutation, useQuery } from "@tanstack/react-query";
import { ConsoleShell } from "@/components/ConsoleShell";
import { useWorkspace } from "@/components/Providers";
import { apiFetch } from "@/lib/api";

interface PlatformSettings {
  retentionDays: number;
  observationWindowMs: number;
  abandonedMinPostCancelMs: number;
}

function SettingsContent() {
  const { selectedOrgId, theme, toggleTheme } = useWorkspace();
  const [retentionDays, setRetentionDays] = useState("30");
  const [obsWindow, setObsWindow] = useState("30000");
  const [postCancel, setPostCancel] = useState("150");
  const [saved, setSaved] = useState(false);

  const { data } = useQuery({
    queryKey: ["settings", selectedOrgId],
    queryFn: () => apiFetch<PlatformSettings>(`/api/v1/settings?organizationId=${selectedOrgId}`),
    enabled: Boolean(selectedOrgId),
  });

  useEffect(() => {
    if (data) {
      setRetentionDays(String(data.retentionDays));
      setObsWindow(String(data.observationWindowMs));
      setPostCancel(String(data.abandonedMinPostCancelMs));
    }
  }, [data]);

  const update = useMutation({
    mutationFn: () =>
      apiFetch(`/api/v1/settings?organizationId=${selectedOrgId}`, {
        method: "PUT",
        body: JSON.stringify({
          retentionDays: parseInt(retentionDays, 10) || 30,
          observationWindowMs: parseInt(obsWindow, 10) || 30000,
          abandonedMinPostCancelMs: parseInt(postCancel, 10) || 150,
        }),
      }),
    onSuccess: () => {
      setSaved(true);
      setTimeout(() => setSaved(false), 3000);
    },
  });

  return (
    <div className="space-y-5 max-w-3xl">
      <div>
        <h1 className="text-base font-semibold">Platform Settings</h1>
        <p className="text-xs text-[var(--text-secondary)] mt-0.5">
          Configure data retention policies, lineage observation windows, detection thresholds, and appearance.
        </p>
      </div>

      <form
        onSubmit={(e) => {
          e.preventDefault();
          if (selectedOrgId) update.mutate();
        }}
        className="border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded-lg p-5 space-y-4 text-xs"
      >
        <div className="grid grid-cols-1 md:grid-cols-3 gap-3">
          <label className="space-y-1">
            <span className="text-[var(--text-secondary)]">Telemetry Retention (days)</span>
            <input value={retentionDays} onChange={(e) => setRetentionDays(e.target.value)} className="w-full px-3 py-1.5 rounded bg-[var(--bg-main)] border border-[var(--border-subtle)] font-mono" />
          </label>
          <label className="space-y-1">
            <span className="text-[var(--text-secondary)]">Observation Window (ms)</span>
            <input value={obsWindow} onChange={(e) => setObsWindow(e.target.value)} className="w-full px-3 py-1.5 rounded bg-[var(--bg-main)] border border-[var(--border-subtle)] font-mono" />
          </label>
          <label className="space-y-1">
            <span className="text-[var(--text-secondary)]">Min Post-Cancel Threshold (ms)</span>
            <input value={postCancel} onChange={(e) => setPostCancel(e.target.value)} className="w-full px-3 py-1.5 rounded bg-[var(--bg-main)] border border-[var(--border-subtle)] font-mono" />
          </label>
        </div>

        <div className="flex items-center justify-between pt-3 border-t border-[var(--border-subtle)]">
          <button type="button" onClick={toggleTheme} className="px-3 py-1.5 rounded border border-[var(--border-subtle)] bg-[var(--bg-main)] cursor-pointer">
            Theme: {theme.toUpperCase()} (Switch)
          </button>
          <button type="submit" className="px-4 py-1.5 rounded font-semibold bg-[var(--accent-primary)] text-[#080B10] cursor-pointer">
            Save Settings
          </button>
        </div>
        {saved && <div className="font-mono text-[#65E6B4]">Settings persisted and audited.</div>}
      </form>
    </div>
  );
}

export default function SettingsPage() {
  return (
    <ConsoleShell>
      <SettingsContent />
    </ConsoleShell>
  );
}
