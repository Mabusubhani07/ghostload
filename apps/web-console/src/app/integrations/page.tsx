"use client";

import React, { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { ConsoleShell } from "@/components/ConsoleShell";
import { useWorkspace } from "@/components/Providers";
import {
  API_BASE_URL,
  ApiCredential,
  apiFetch,
  DetectionRule,
  EnvironmentItem,
  Project,
} from "@/lib/api";
import { CheckCircle2, Copy, KeyRound, Plus, ShieldCheck, Trash2 } from "lucide-react";

function IntegrationsContent() {
  const { selectedOrgId, selectedEnvId, setSelectedEnvId, refreshWorkspace } = useWorkspace();
  const queryClient = useQueryClient();

  const [projectName, setProjectName] = useState("");
  const [projectDesc, setProjectDesc] = useState("");
  const [targetProjectId, setTargetProjectId] = useState("");
  const [envName, setEnvName] = useState("");
  const [envType, setEnvType] = useState("DEVELOPMENT");
  const [isLab, setIsLab] = useState(true);
  const [credName, setCredName] = useState("catalog-java-sdk");
  const [freshKey, setFreshKey] = useState<string | null>(null);
  const [pingResult, setPingResult] = useState<string | null>(null);
  const [copied, setCopied] = useState(false);

  const { data: projects = [] } = useQuery({
    queryKey: ["projects", selectedOrgId],
    queryFn: () => apiFetch<Project[]>(`/api/v1/organizations/${selectedOrgId}/projects`),
    enabled: Boolean(selectedOrgId),
  });

  const { data: credentials = [] } = useQuery({
    queryKey: ["credentials", selectedEnvId],
    queryFn: () => apiFetch<ApiCredential[]>(`/api/v1/environments/${selectedEnvId}/credentials`),
    enabled: Boolean(selectedEnvId),
  });

  const { data: rules = [] } = useQuery({
    queryKey: ["rules"],
    queryFn: () => apiFetch<DetectionRule[]>("/api/v1/rules"),
  });

  const createProject = useMutation({
    mutationFn: () =>
      apiFetch<Project>(`/api/v1/organizations/${selectedOrgId}/projects`, {
        method: "POST",
        body: JSON.stringify({ name: projectName, description: projectDesc }),
      }),
    onSuccess: (p) => {
      setProjectName("");
      setProjectDesc("");
      setTargetProjectId(p.id);
      void queryClient.invalidateQueries({ queryKey: ["projects", selectedOrgId] });
    },
  });

  const createEnv = useMutation({
    mutationFn: () =>
      apiFetch<EnvironmentItem>(`/api/v1/projects/${targetProjectId || projects[0]?.id}/environments`, {
        method: "POST",
        body: JSON.stringify({ name: envName, envType, workloadLab: isLab }),
      }),
    onSuccess: async (env) => {
      setEnvName("");
      await refreshWorkspace();
      setSelectedEnvId(env.id);
    },
  });

  const createCredential = useMutation({
    mutationFn: () =>
      apiFetch<{ credential: ApiCredential; apiKey: string }>(
        `/api/v1/environments/${selectedEnvId}/credentials`,
        {
          method: "POST",
          body: JSON.stringify({ name: credName }),
        }
      ),
    onSuccess: (res) => {
      setFreshKey(res.apiKey);
      void queryClient.invalidateQueries({ queryKey: ["credentials", selectedEnvId] });
    },
  });

  const revokeCredential = useMutation({
    mutationFn: (credId: string) =>
      apiFetch<ApiCredential>(`/api/v1/credentials/${credId}/revoke`, { method: "POST" }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ["credentials", selectedEnvId] });
    },
  });

  const testConnectivity = async (keyToTest: string) => {
    setPingResult("Testing...");
    try {
      const res = await fetch(`${API_BASE_URL}/api/v1/telemetry/ping`, {
        method: "POST",
        headers: { "X-Ghostload-Key": keyToTest },
      });
      const json = await res.json();
      setPingResult(res.ok ? `CONNECTED (${json.keyPrefix} -> env ${json.environmentId})` : `FAILED: ${json.message || res.status}`);
    } catch (e) {
      setPingResult(`ERROR: ${e instanceof Error ? e.message : "Network error"}`);
    }
  };

  const activeProjectId = targetProjectId || projects[0]?.id || "";

  return (
    <div className="space-y-6 max-w-5xl">
      <div>
        <h1 className="text-base font-semibold">Integrations, Onboarding &amp; Scoped Credentials</h1>
        <p className="text-xs text-[var(--text-secondary)] mt-0.5">
          Create projects and environments, generate scoped ingestion keys, validate connectivity, and instrument Java/OTLP services.
        </p>
      </div>

      {/* Step 1 & 2: Project and Environment */}
      <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
        <div className="border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded-lg p-4 space-y-3">
          <div className="text-xs font-semibold">1. Create Project</div>
          <form
            onSubmit={(e) => {
              e.preventDefault();
              if (projectName.trim()) createProject.mutate();
            }}
            className="space-y-2.5"
          >
            <input
              required
              value={projectName}
              onChange={(e) => setProjectName(e.target.value)}
              placeholder="Project name (e.g. e-commerce-core)"
              className="w-full px-3 py-1.5 text-xs rounded bg-[var(--bg-main)] border border-[var(--border-subtle)]"
            />
            <input
              value={projectDesc}
              onChange={(e) => setProjectDesc(e.target.value)}
              placeholder="Optional description"
              className="w-full px-3 py-1.5 text-xs rounded bg-[var(--bg-main)] border border-[var(--border-subtle)]"
            />
            <button
              type="submit"
              disabled={createProject.isPending}
              className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded text-xs font-semibold bg-[var(--bg-elevated)] border border-[var(--border-subtle)] hover:border-[var(--accent-primary)] cursor-pointer"
            >
              <Plus className="w-3.5 h-3.5" /> Create Project
            </button>
          </form>
          {projects.length > 0 && (
            <div className="pt-2 border-t border-[var(--border-subtle)] text-[11px] font-mono text-[var(--text-secondary)]">
              Existing projects: {projects.map((p) => p.name).join(", ")}
            </div>
          )}
        </div>

        <div className="border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded-lg p-4 space-y-3">
          <div className="text-xs font-semibold">2. Create Environment</div>
          <form
            onSubmit={(e) => {
              e.preventDefault();
              if (activeProjectId && envName.trim()) createEnv.mutate();
            }}
            className="space-y-2.5"
          >
            <select
              value={activeProjectId}
              onChange={(e) => setTargetProjectId(e.target.value)}
              className="w-full px-3 py-1.5 text-xs rounded bg-[var(--bg-main)] border border-[var(--border-subtle)]"
            >
              {projects.length === 0 ? (
                <option value="">Create a project first</option>
              ) : (
                projects.map((p) => (
                  <option key={p.id} value={p.id}>
                    {p.name}
                  </option>
                ))
              )}
            </select>
            <div className="grid grid-cols-2 gap-2">
              <input
                required
                value={envName}
                onChange={(e) => setEnvName(e.target.value)}
                placeholder="Env name (e.g. lab-local)"
                className="px-3 py-1.5 text-xs rounded bg-[var(--bg-main)] border border-[var(--border-subtle)]"
              />
              <select
                value={envType}
                onChange={(e) => setEnvType(e.target.value)}
                className="px-3 py-1.5 text-xs rounded bg-[var(--bg-main)] border border-[var(--border-subtle)]"
              >
                <option value="DEVELOPMENT">DEVELOPMENT</option>
                <option value="STAGING">STAGING</option>
                <option value="PRODUCTION">PRODUCTION</option>
                <option value="LAB">LAB</option>
              </select>
            </div>
            <label className="flex items-center gap-2 text-xs text-[var(--text-secondary)]">
              <input type="checkbox" checked={isLab} onChange={(e) => setIsLab(e.target.checked)} />
              Mark as isolated Workload Laboratory environment
            </label>
            <button
              type="submit"
              disabled={!activeProjectId || createEnv.isPending}
              className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded text-xs font-semibold bg-[var(--bg-elevated)] border border-[var(--border-subtle)] hover:border-[var(--accent-primary)] disabled:opacity-40 cursor-pointer"
            >
              <Plus className="w-3.5 h-3.5" /> Create Environment
            </button>
          </form>
        </div>
      </div>

      {/* Step 3: Scoped Ingestion Credentials */}
      <div className="border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded-lg p-4 space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div className="flex items-center gap-2 text-xs font-semibold">
            <KeyRound className="w-4 h-4 text-[var(--accent-primary)]" />
            3. Scoped Ingestion Credentials (Active Environment)
          </div>
          <form
            onSubmit={(e) => {
              e.preventDefault();
              if (selectedEnvId && credName.trim()) createCredential.mutate();
            }}
            className="flex items-center gap-2"
          >
            <input
              value={credName}
              onChange={(e) => setCredName(e.target.value)}
              placeholder="Credential label"
              className="px-2.5 py-1.5 text-xs rounded bg-[var(--bg-main)] border border-[var(--border-subtle)]"
            />
            <button
              type="submit"
              disabled={!selectedEnvId || createCredential.isPending}
              className="px-3 py-1.5 rounded text-xs font-semibold bg-[var(--accent-primary)] text-[#080B10] disabled:opacity-40 cursor-pointer"
            >
              Generate Key
            </button>
          </form>
        </div>

        {freshKey && (
          <div className="rounded border border-[#65E6B4]/50 bg-[#65E6B4]/10 p-3 space-y-2">
            <div className="text-xs font-semibold text-[#65E6B4]">
              New Ingestion Key Created (shown once — copy now):
            </div>
            <div className="flex flex-wrap items-center gap-2">
              <code className="flex-1 text-xs font-mono bg-[var(--bg-main)] px-3 py-1.5 rounded border border-[var(--border-subtle)] break-all">
                {freshKey}
              </code>
              <button
                type="button"
                onClick={() => {
                  void navigator.clipboard.writeText(freshKey);
                  setCopied(true);
                  setTimeout(() => setCopied(false), 2000);
                }}
                className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded text-xs border border-[var(--border-subtle)] bg-[var(--bg-secondary)] cursor-pointer"
              >
                <Copy className="w-3.5 h-3.5" /> {copied ? "Copied" : "Copy"}
              </button>
              <button
                type="button"
                onClick={() => testConnectivity(freshKey)}
                className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded text-xs border border-[#63A7FF]/50 text-[#63A7FF] bg-[var(--bg-secondary)] cursor-pointer"
              >
                <CheckCircle2 className="w-3.5 h-3.5" /> Validate Connectivity
              </button>
            </div>
            {pingResult && <div className="text-[11px] font-mono text-[var(--text-primary)]">{pingResult}</div>}
          </div>
        )}

        {credentials.length === 0 ? (
          <div className="text-xs text-[var(--text-secondary)]">No ingestion credentials issued for this environment yet.</div>
        ) : (
          <table className="w-full text-left text-xs">
            <thead className="border-b border-[var(--border-subtle)] text-[10px] font-mono uppercase text-[var(--text-secondary)]">
              <tr>
                <th className="py-2">Name</th>
                <th className="py-2">Prefix</th>
                <th className="py-2">Scopes</th>
                <th className="py-2">Last Used</th>
                <th className="py-2 text-right">Action</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-[var(--border-subtle)]">
              {credentials.map((c) => (
                <tr key={c.id}>
                  <td className="py-2 font-medium">{c.name}</td>
                  <td className="py-2 font-mono text-[11px]">{c.keyPrefix}…</td>
                  <td className="py-2 font-mono text-[11px] text-[var(--text-secondary)]">{c.scopes}</td>
                  <td className="py-2 font-mono text-[11px] text-[var(--text-secondary)]">
                    {c.lastUsedAt ? new Date(c.lastUsedAt).toLocaleString() : "Never"}
                  </td>
                  <td className="py-2 text-right">
                    {c.revoked ? (
                      <span className="text-[10px] font-mono text-[#FF6467]">REVOKED</span>
                    ) : (
                      <button
                        type="button"
                        onClick={() => revokeCredential.mutate(c.id)}
                        className="inline-flex items-center gap-1 text-xs text-[#FF6467] hover:underline cursor-pointer"
                      >
                        <Trash2 className="w-3 h-3" /> Revoke
                      </button>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </div>

      {/* Step 4: Integration Snippets */}
      <div className="border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded-lg p-4 space-y-3">
        <div className="text-xs font-semibold">4. Java SDK &amp; OTLP HTTP Ingestion Configuration</div>
        <pre className="text-[11px] font-mono bg-[var(--bg-main)] border border-[var(--border-subtle)] rounded p-3 overflow-x-auto text-[var(--text-primary)]">{`// Java 21 SDK (ghostload-sdk-java)
GhostloadClient client = new GhostloadClient(
    GhostloadConfig.defaults("${API_BASE_URL}", "${freshKey || "<YOUR_SCOPED_API_KEY>"}", "your-service-name")
);

try (OperationHandle op = client.startOperation("GET /api/reports/expensive")) {
    // Emit explicit cancellation when client disconnects
    op.markOperationCancelled("CLIENT_DISCONNECTED");
    op.markResultDiscarded("result-id", "CLIENT_GONE");
}

# Validate ingestion endpoint directly:
curl -X POST ${API_BASE_URL}/api/v1/telemetry/ping \\
  -H "X-Ghostload-Key: ${freshKey || "<YOUR_SCOPED_API_KEY>"}"`}</pre>
      </div>

      {/* Step 5: Enabled Detection Rules */}
      <div className="border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded-lg p-4 space-y-3">
        <div className="flex items-center gap-2 text-xs font-semibold">
          <ShieldCheck className="w-4 h-4 text-[var(--accent-primary)]" />
          5. Active Waste Detection Rules ({rules.length})
        </div>
        {rules.map((r) => (
          <div key={r.ruleId} className="rounded border border-[var(--border-subtle)] bg-[var(--bg-main)] p-3 text-xs space-y-1">
            <div className="flex items-center justify-between">
              <span className="font-mono font-semibold text-[var(--accent-primary)]">
                {r.ruleId} v{r.version} — {r.name}
              </span>
              <span className="text-[10px] font-mono text-[var(--text-secondary)]">{r.category}</span>
            </div>
            <p className="text-[var(--text-primary)]">{r.description}</p>
            <p className="text-[11px] text-[var(--text-secondary)]">
              <strong>Required telemetry:</strong> {r.requiredTelemetry}
            </p>
            <p className="text-[11px] text-[var(--text-secondary)]">
              <strong>Known limitations:</strong> {r.knownLimitations}
            </p>
          </div>
        ))}
      </div>
    </div>
  );
}

export default function IntegrationsPage() {
  return (
    <ConsoleShell>
      <IntegrationsContent />
    </ConsoleShell>
  );
}
