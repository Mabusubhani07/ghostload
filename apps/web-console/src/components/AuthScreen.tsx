"use client";

import React, { useState } from "react";
import { apiFetch } from "@/lib/api";
import { useWorkspace } from "@/components/Providers";
import { GhostloadLogo } from "@/components/GhostloadLogo";
import { FlaskConical, ShieldCheck, Terminal } from "lucide-react";

export function AuthScreen() {
  const { onAuthSuccess } = useWorkspace();
  const [mode, setMode] = useState<"login" | "register">("login");
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [fullName, setFullName] = useState("");
  const [organizationName, setOrganizationName] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const handleDemoLogin = async () => {
    setError(null);
    setSubmitting(true);
    try {
      const res = await apiFetch<{ accessToken: string; defaultOrganizationId?: string }>("/api/v1/auth/login", {
        method: "POST",
        body: JSON.stringify({
          email: "demo@ghostload.local",
          password: "GhostloadDemo!2026",
        }),
      });
      await onAuthSuccess(res.accessToken, res.defaultOrganizationId);
    } catch (err) {
      setError(
        err instanceof Error
          ? `Demo Lab login failed (${err.message}). Run scripts/seed-demo-lab.ps1 first.`
          : "Demo Lab unavailable"
      );
    } finally {
      setSubmitting(false);
    }
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    setSubmitting(true);
    try {
      const endpoint = mode === "register" ? "/api/v1/auth/register" : "/api/v1/auth/login";
      const payload =
        mode === "register"
          ? { email, fullName, password, organizationName }
          : { email, password };
      const res = await apiFetch<{ accessToken: string; defaultOrganizationId?: string }>(endpoint, {
        method: "POST",
        body: JSON.stringify(payload),
      });
      await onAuthSuccess(res.accessToken, res.defaultOrganizationId);
    } catch (err) {
      setError(err instanceof Error ? err.message : "Authentication failed");
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="min-h-screen bg-[var(--bg-main)] flex flex-col justify-center items-center px-4">
      <div className="w-full max-w-md border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded-lg p-7">
        <div className="flex items-center justify-between mb-6">
          <GhostloadLogo />
          <span className="text-[11px] font-mono px-2 py-0.5 rounded border border-[var(--border-subtle)] text-[var(--text-secondary)]">
            v0.2.0
          </span>
        </div>

        <p className="text-xs text-[var(--text-secondary)] mb-5 leading-relaxed">
          See the computation nobody uses. Authenticate with your control-plane account to inspect computation lineage, waste detections, and real infrastructure telemetry.
        </p>

        <div className="grid grid-cols-2 gap-1 p-1 bg-[var(--bg-main)] rounded border border-[var(--border-subtle)] mb-5">
          <button
            type="button"
            onClick={() => {
              setMode("login");
              setError(null);
            }}
            className={`text-xs font-medium py-1.5 rounded transition-colors ${
              mode === "login"
                ? "bg-[var(--bg-elevated)] text-[var(--text-primary)] border border-[var(--border-subtle)]"
                : "text-[var(--text-secondary)] hover:text-[var(--text-primary)]"
            }`}
          >
            Sign In
          </button>
          <button
            type="button"
            onClick={() => {
              setMode("register");
              setError(null);
            }}
            className={`text-xs font-medium py-1.5 rounded transition-colors ${
              mode === "register"
                ? "bg-[var(--bg-elevated)] text-[var(--text-primary)] border border-[var(--border-subtle)]"
                : "text-[var(--text-secondary)] hover:text-[var(--text-primary)]"
            }`}
          >
            Create Account
          </button>
        </div>

        <form onSubmit={handleSubmit} className="space-y-3.5">
          {mode === "register" && (
            <>
              <div>
                <label className="block text-xs text-[var(--text-secondary)] mb-1">Full Name</label>
                <input
                  type="text"
                  required
                  value={fullName}
                  onChange={(e) => setFullName(e.target.value)}
                  placeholder="Priya Sharma"
                  className="w-full px-3 py-2 text-sm rounded bg-[var(--bg-main)] border border-[var(--border-subtle)] text-[var(--text-primary)] focus:outline-none focus:border-[var(--accent-primary)]"
                />
              </div>
              <div>
                <label className="block text-xs text-[var(--text-secondary)] mb-1">Organization Name</label>
                <input
                  type="text"
                  required
                  value={organizationName}
                  onChange={(e) => setOrganizationName(e.target.value)}
                  placeholder="Core Infrastructure Engineering"
                  className="w-full px-3 py-2 text-sm rounded bg-[var(--bg-main)] border border-[var(--border-subtle)] text-[var(--text-primary)] focus:outline-none focus:border-[var(--accent-primary)]"
                />
              </div>
            </>
          )}

          <div>
            <label className="block text-xs text-[var(--text-secondary)] mb-1">Work Email</label>
            <input
              type="email"
              required
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              placeholder="sre@company.internal"
              className="w-full px-3 py-2 text-sm rounded bg-[var(--bg-main)] border border-[var(--border-subtle)] text-[var(--text-primary)] focus:outline-none focus:border-[var(--accent-primary)]"
            />
          </div>

          <div>
            <label className="block text-xs text-[var(--text-secondary)] mb-1">Password</label>
            <input
              type="password"
              required
              minLength={8}
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              placeholder="Minimum 8 characters"
              className="w-full px-3 py-2 text-sm rounded bg-[var(--bg-main)] border border-[var(--border-subtle)] text-[var(--text-primary)] focus:outline-none focus:border-[var(--accent-primary)]"
            />
          </div>

          {error && (
            <div className="text-xs px-3 py-2 rounded border border-[#FF6467]/40 bg-[#FF6467]/10 text-[#FF6467]">
              {error}
            </div>
          )}

          <button
            type="submit"
            disabled={submitting}
            className="w-full py-2 px-4 rounded text-xs font-semibold bg-[var(--accent-primary)] text-[#080B10] hover:opacity-90 disabled:opacity-50 transition-opacity cursor-pointer"
          >
            {submitting
              ? "Authenticating..."
              : mode === "register"
              ? "Create Organization & Account"
              : "Sign In to Console"}
          </button>
        </form>

        <div className="mt-4 pt-4 border-t border-[var(--border-subtle)] space-y-2">
          <button
            type="button"
            disabled={submitting}
            onClick={handleDemoLogin}
            className="w-full flex items-center justify-center gap-2 py-2 px-4 rounded text-xs font-medium border border-[#A78BFA]/50 bg-[#A78BFA]/10 text-[#A78BFA] hover:bg-[#A78BFA]/20 disabled:opacity-50 transition-colors cursor-pointer"
          >
            <FlaskConical className="w-3.5 h-3.5" />
            Launch Live Workload Lab Demo (Real Telemetry)
          </button>
          <p className="text-[10px] font-mono text-center text-[var(--text-secondary)]">
            Isolated lab org · demo@ghostload.local · 12 active detection rules
          </p>
        </div>

        <div className="mt-4 pt-3 border-t border-[var(--border-subtle)] flex items-center justify-between text-[11px] text-[var(--text-secondary)]">
          <span className="flex items-center gap-1.5">
            <ShieldCheck className="w-3.5 h-3.5 text-[var(--accent-primary)]" />
            Tenant-Isolated RBAC
          </span>
          <span className="flex items-center gap-1.5 font-mono">
            <Terminal className="w-3.5 h-3.5" />
            Mode: OBSERVE
          </span>
        </div>
      </div>
    </div>
  );
}
