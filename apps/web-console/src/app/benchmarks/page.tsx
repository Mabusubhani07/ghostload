"use client";

import React, { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { ConsoleShell } from "@/components/ConsoleShell";
import { useWorkspace } from "@/components/Providers";
import { apiFetch } from "@/lib/api";

interface BenchmarkExperiment {
  id: string;
  name: string;
  mode: string;
  randomSeed: number;
  scenariosExecuted: number;
  truePositives: number;
  falsePositives: number;
  falseNegatives: number;
  trueNegatives: number;
  precisionScore: number | null;
  recallScore: number | null;
  f1Score: number | null;
  falsePositiveRate: number | null;
  totalMeasuredCpuMs: number;
  avoidableCpuMs: number;
  detectionLatencyMs: number;
  executedByEmail: string;
  createdAt: string;
}

function BenchmarksContent() {
  const { selectedEnvId } = useWorkspace();
  const queryClient = useQueryClient();
  const [seed, setSeed] = useState("42");

  const { data: experiments = [], isLoading } = useQuery({
    queryKey: ["benchmarks", selectedEnvId],
    queryFn: () => apiFetch<BenchmarkExperiment[]>(`/api/v1/benchmarks/experiments?environmentId=${selectedEnvId}`),
    enabled: Boolean(selectedEnvId),
  });

  const run = useMutation({
    mutationFn: (mode: "BASELINE" | "OPTIMIZED") =>
      apiFetch<BenchmarkExperiment>(`/api/v1/benchmarks/run?environmentId=${selectedEnvId}`, {
        method: "POST",
        body: JSON.stringify({
          name: `E-Commerce 11-Service ${mode} (seed=${seed})`,
          mode,
          seed: parseInt(seed, 10) || 42,
        }),
      }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ["benchmarks", selectedEnvId] });
      void queryClient.invalidateQueries({ queryKey: ["overview", selectedEnvId] });
      void queryClient.invalidateQueries({ queryKey: ["findings", selectedEnvId] });
    },
  });

  const latestBaseline = experiments.find((e) => e.mode === "BASELINE");
  const latestOptimized = experiments.find((e) => e.mode === "OPTIMIZED");

  return (
    <div className="space-y-5 max-w-6xl">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-base font-semibold">Benchmark Laboratory (11-Service E-Commerce Suite)</h1>
          <p className="text-xs text-[var(--text-secondary)] mt-0.5">
            Executes reproducible BASELINE vs. OPTIMIZED workloads across 11 e-commerce services and computes independent ground-truth Precision, Recall, F1, and False Positive Rate.
          </p>
        </div>
        <div className="flex items-center gap-2">
          <input
            value={seed}
            onChange={(e) => setSeed(e.target.value)}
            className="w-24 px-2.5 py-1.5 text-xs font-mono rounded bg-[var(--bg-secondary)] border border-[var(--border-subtle)]"
            title="Reproducible Random Seed"
          />
          <button
            type="button"
            disabled={!selectedEnvId || run.isPending}
            onClick={() => run.mutate("BASELINE")}
            className="px-3 py-1.5 rounded text-xs font-semibold bg-[#FF6467] text-[#080B10] cursor-pointer disabled:opacity-40"
          >
            Run BASELINE
          </button>
          <button
            type="button"
            disabled={!selectedEnvId || run.isPending}
            onClick={() => run.mutate("OPTIMIZED")}
            className="px-3 py-1.5 rounded text-xs font-semibold bg-[#65E6B4] text-[#080B10] cursor-pointer disabled:opacity-40"
          >
            Run OPTIMIZED
          </button>
        </div>
      </div>

      {latestBaseline && latestOptimized && (
        <div className="grid grid-cols-1 md:grid-cols-3 gap-3 text-xs">
          <div className="border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded-lg p-4">
            <div className="text-[11px] text-[var(--text-secondary)]">Baseline Precision / Recall / F1</div>
            <div className="text-lg font-mono font-semibold text-[#65E6B4] mt-1 tabular-nums">
              {latestBaseline.precisionScore !== null ? `${(latestBaseline.precisionScore * 100).toFixed(0)}%` : "—"} /{" "}
              {latestBaseline.recallScore !== null ? `${(latestBaseline.recallScore * 100).toFixed(0)}%` : "—"} /{" "}
              {latestBaseline.f1Score !== null ? `${(latestBaseline.f1Score * 100).toFixed(0)}%` : "—"}
            </div>
            <div className="text-[11px] text-[var(--text-secondary)] mt-0.5">
              TP={latestBaseline.truePositives} FP={latestBaseline.falsePositives} FN={latestBaseline.falseNegatives} TN={latestBaseline.trueNegatives}
            </div>
          </div>
          <div className="border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded-lg p-4">
            <div className="text-[11px] text-[var(--text-secondary)]">Before vs After Avoidable CPU</div>
            <div className="text-lg font-mono font-semibold text-[#63A7FF] mt-1 tabular-nums">
              {latestBaseline.avoidableCpuMs} ms → {latestOptimized.avoidableCpuMs} ms
            </div>
            <div className="text-[11px] text-[var(--text-secondary)] mt-0.5">
              Total CPU: {latestBaseline.totalMeasuredCpuMs} ms → {latestOptimized.totalMeasuredCpuMs} ms
            </div>
          </div>
          <div className="border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded-lg p-4">
            <div className="text-[11px] text-[var(--text-secondary)]">Optimized False Positive Rate</div>
            <div className="text-lg font-mono font-semibold text-[#65E6B4] mt-1 tabular-nums">
              {latestOptimized.falsePositiveRate !== null ? `${(latestOptimized.falsePositiveRate * 100).toFixed(1)}%` : "0.0%"}
            </div>
            <div className="text-[11px] text-[var(--text-secondary)] mt-0.5">
              Detection latency: {latestBaseline.detectionLatencyMs} ms
            </div>
          </div>
        </div>
      )}

      <div className="border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded-lg overflow-hidden">
        {isLoading ? (
          <div className="p-6 text-xs font-mono text-[var(--text-secondary)]">Loading benchmark experiments...</div>
        ) : experiments.length === 0 ? (
          <div className="p-6 text-xs text-[var(--text-secondary)]">
            No benchmark experiments executed yet. Run BASELINE and OPTIMIZED with the same seed to compare measured accuracy and CPU reduction.
          </div>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-[var(--border-subtle)] bg-[var(--bg-main)] text-[10px] font-mono uppercase text-[var(--text-secondary)]">
                <tr>
                  <th className="px-4 py-2.5">Experiment</th>
                  <th className="px-3 py-2.5">Mode</th>
                  <th className="px-3 py-2.5 text-right">TP / FP / FN / TN</th>
                  <th className="px-3 py-2.5 text-right">Precision / Recall</th>
                  <th className="px-3 py-2.5 text-right">Avoidable CPU</th>
                  <th className="px-3 py-2.5 text-right">Latency</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-[var(--border-subtle)]">
                {experiments.map((e) => (
                  <tr key={e.id}>
                    <td className="px-4 py-2.5">
                      <div className="font-medium">{e.name}</div>
                      <div className="text-[10px] font-mono text-[var(--text-secondary)]">
                        {new Date(e.createdAt).toLocaleString()} · seed={e.randomSeed}
                      </div>
                    </td>
                    <td className="px-3 py-2.5 font-mono text-[11px]">{e.mode}</td>
                    <td className="px-3 py-2.5 text-right font-mono tabular-nums">
                      {e.truePositives} / {e.falsePositives} / {e.falseNegatives} / {e.trueNegatives}
                    </td>
                    <td className="px-3 py-2.5 text-right font-mono tabular-nums">
                      {e.precisionScore !== null ? `${(e.precisionScore * 100).toFixed(0)}%` : "—"} /{" "}
                      {e.recallScore !== null ? `${(e.recallScore * 100).toFixed(0)}%` : "—"}
                    </td>
                    <td className="px-3 py-2.5 text-right font-mono tabular-nums text-[#FF6467]">
                      {e.avoidableCpuMs} ms
                    </td>
                    <td className="px-3 py-2.5 text-right font-mono tabular-nums">{e.detectionLatencyMs} ms</td>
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

export default function BenchmarksPage() {
  return (
    <ConsoleShell>
      <BenchmarksContent />
    </ConsoleShell>
  );
}
