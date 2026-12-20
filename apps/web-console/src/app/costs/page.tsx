"use client";

import React, { useEffect, useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { ConsoleShell } from "@/components/ConsoleShell";
import { useWorkspace } from "@/components/Providers";
import { apiFetch } from "@/lib/api";

interface PricingModel {
  currency: string;
  cpuPerCoreHour: number;
  memoryPerGibHour: number;
  storagePerGibMonth: number;
  networkEgressPerGib: number;
  dbQueryPerHour: number;
  reclaimabilityFactor: number;
  notes?: string;
}

interface CostSummary {
  currency: string;
  pricingModel: PricingModel;
  measuredExpenditureStatus: string;
  measuredQuantities: {
    totalCpuCoreHours: number;
    avoidableCpuCoreHours: number;
    memoryGibHours: number;
    discardedDbQueryHours: number;
    unusedCacheGibHours: number;
    observedWindowHours: number;
  };
  estimatedObservedInfraCost: number;
  estimatedAvoidableCost: number;
  potentialReclaimableSavings: number;
  projectedMonthlyAvoidableEstimate: number;
  projectedMonthlyReclaimableEstimate: number;
  wasteCostRatio: number | null;
  assumptions: string[];
  byService: { serviceName: string; estimatedAvoidableCost: number; potentialReclaimableSavings: number }[];
  byCategory: { category: string; estimatedAvoidableCost: number; potentialReclaimableSavings: number }[];
  calculatedAt: string;
}

function CostIntelligenceContent() {
  const { selectedEnvId } = useWorkspace();
  const queryClient = useQueryClient();

  const { data, isLoading } = useQuery({
    queryKey: ["cost-summary", selectedEnvId],
    queryFn: () => apiFetch<CostSummary>(`/api/v1/costs/summary?environmentId=${selectedEnvId}`),
    enabled: Boolean(selectedEnvId),
  });

  const [currency, setCurrency] = useState("USD");
  const [cpuPrice, setCpuPrice] = useState("0.048");
  const [memPrice, setMemPrice] = useState("0.006");
  const [dbPrice, setDbPrice] = useState("0.12");
  const [reclaim, setReclaim] = useState("0.65");
  const [savedNotice, setSavedNotice] = useState<string | null>(null);

  useEffect(() => {
    if (data?.pricingModel) {
      setCurrency(data.pricingModel.currency);
      setCpuPrice(String(data.pricingModel.cpuPerCoreHour));
      setMemPrice(String(data.pricingModel.memoryPerGibHour));
      setDbPrice(String(data.pricingModel.dbQueryPerHour));
      setReclaim(String(data.pricingModel.reclaimabilityFactor));
    }
  }, [data]);

  const updatePricing = useMutation({
    mutationFn: () =>
      apiFetch<PricingModel>(`/api/v1/costs/pricing?environmentId=${selectedEnvId}`, {
        method: "PUT",
        body: JSON.stringify({
          currency,
          cpuPerCoreHour: parseFloat(cpuPrice) || 0,
          memoryPerGibHour: parseFloat(memPrice) || 0,
          storagePerGibMonth: 0.1,
          networkEgressPerGib: 0.09,
          dbQueryPerHour: parseFloat(dbPrice) || 0,
          reclaimabilityFactor: parseFloat(reclaim) || 0.65,
          notes: "Configured via Cost Intelligence console",
        }),
      }),
    onSuccess: () => {
      setSavedNotice("Pricing model updated and audited.");
      void queryClient.invalidateQueries({ queryKey: ["cost-summary", selectedEnvId] });
      setTimeout(() => setSavedNotice(null), 3000);
    },
  });

  const sym = currency === "INR" ? "₹" : currency === "EUR" ? "€" : "$";

  return (
    <div className="space-y-5 max-w-6xl">
      <div>
        <h1 className="text-base font-semibold">Cost Intelligence</h1>
        <p className="text-xs text-[var(--text-secondary)] mt-0.5">
          Transparently distinguishes measured resource consumption, estimated expenditure, and reclaimability-adjusted potential savings.
        </p>
      </div>

      {!selectedEnvId ? (
        <div className="text-xs text-[var(--text-secondary)]">Select an environment to inspect cost attribution.</div>
      ) : isLoading || !data ? (
        <div className="text-xs font-mono text-[var(--text-secondary)]">Computing cost attribution...</div>
      ) : (
        <>
          <div className="grid grid-cols-2 lg:grid-cols-4 gap-3">
            <Card
              label="Estimated Observed Infra Cost"
              value={`${sym}${data.estimatedObservedInfraCost.toFixed(5)}`}
              sub={`Measured CPU: ${data.measuredQuantities.totalCpuCoreHours.toFixed(5)} core-h`}
            />
            <Card
              label="Estimated Avoidable Waste"
              value={`${sym}${data.estimatedAvoidableCost.toFixed(5)}`}
              sub={`Projected 30d: ${sym}${data.projectedMonthlyAvoidableEstimate.toFixed(2)}`}
              color="#FF6467"
            />
            <Card
              label="Potential Reclaimable Savings"
              value={`${sym}${data.potentialReclaimableSavings.toFixed(5)}`}
              sub={`Projected 30d (${Math.round(data.pricingModel.reclaimabilityFactor * 100)}% reclaim): ${sym}${data.projectedMonthlyReclaimableEstimate.toFixed(2)}`}
              color="#65E6B4"
            />
            <Card
              label="Measured Cloud Invoice"
              value="unavailable"
              sub={data.measuredExpenditureStatus}
              color="#8B98A9"
            />
          </div>

          <div className="grid grid-cols-1 lg:grid-cols-3 gap-4">
            {/* Editable Pricing Config */}
            <form
              onSubmit={(e) => {
                e.preventDefault();
                updatePricing.mutate();
              }}
              className="border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded-lg p-4 space-y-3"
            >
              <div className="text-xs font-semibold">Pricing Configuration ({currency})</div>
              <div className="grid grid-cols-2 gap-2 text-xs">
                <label className="space-y-1">
                  <span className="text-[11px] text-[var(--text-secondary)]">Currency</span>
                  <select
                    value={currency}
                    onChange={(e) => {
                      const next = e.target.value;
                      setCurrency(next);
                      if (next === "INR" && cpuPrice === "0.048") {
                        setCpuPrice("4.00");
                        setMemPrice("0.50");
                        setDbPrice("10.00");
                      } else if (next === "USD" && cpuPrice === "4.00") {
                        setCpuPrice("0.048");
                        setMemPrice("0.006");
                        setDbPrice("0.12");
                      }
                    }}
                    className="w-full px-2 py-1.5 rounded bg-[var(--bg-main)] border border-[var(--border-subtle)] font-mono"
                  >
                    <option value="USD">USD ($)</option>
                    <option value="INR">INR (₹)</option>
                    <option value="EUR">EUR (€)</option>
                  </select>
                </label>
                <label className="space-y-1">
                  <span className="text-[11px] text-[var(--text-secondary)]">CPU / core-hr</span>
                  <input value={cpuPrice} onChange={(e) => setCpuPrice(e.target.value)} className="w-full px-2 py-1.5 rounded bg-[var(--bg-main)] border border-[var(--border-subtle)] font-mono" />
                </label>
                <label className="space-y-1">
                  <span className="text-[11px] text-[var(--text-secondary)]">Mem / GiB-hr</span>
                  <input value={memPrice} onChange={(e) => setMemPrice(e.target.value)} className="w-full px-2 py-1.5 rounded bg-[var(--bg-main)] border border-[var(--border-subtle)] font-mono" />
                </label>
                <label className="space-y-1">
                  <span className="text-[11px] text-[var(--text-secondary)]">DB Query / hr</span>
                  <input value={dbPrice} onChange={(e) => setDbPrice(e.target.value)} className="w-full px-2 py-1.5 rounded bg-[var(--bg-main)] border border-[var(--border-subtle)] font-mono" />
                </label>
              </div>
              <label className="block space-y-1 text-xs">
                <span className="text-[11px] text-[var(--text-secondary)]">Reclaimability Factor (0.0 – 1.0)</span>
                <input value={reclaim} onChange={(e) => setReclaim(e.target.value)} className="w-full px-2 py-1.5 rounded bg-[var(--bg-main)] border border-[var(--border-subtle)] font-mono" />
              </label>
              <button
                type="submit"
                disabled={updatePricing.isPending}
                className="w-full py-1.5 rounded text-xs font-semibold bg-[var(--accent-primary)] text-[#080B10] cursor-pointer"
              >
                Save Pricing Model
              </button>
              {savedNotice && <div className="text-[11px] font-mono text-[#65E6B4]">{savedNotice}</div>}
            </form>

            {/* Breakdown */}
            <div className="lg:col-span-2 border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded-lg p-4 space-y-4">
              <div className="text-xs font-semibold">Estimated Avoidable Cost by Service &amp; Category</div>
              <div className="grid grid-cols-1 md:grid-cols-2 gap-4 text-xs">
                <div>
                  <div className="text-[10px] font-mono uppercase text-[var(--text-secondary)] mb-2">By Service</div>
                  {data.byService.length === 0 ? (
                    <div className="text-[var(--text-secondary)]">No avoidable cost attributed yet.</div>
                  ) : (
                    <div className="space-y-1.5">
                      {data.byService.map((row) => (
                        <div key={row.serviceName} className="flex justify-between font-mono text-[11px] px-2.5 py-1.5 rounded bg-[var(--bg-main)] border border-[var(--border-subtle)]">
                          <span>{row.serviceName}</span>
                          <span className="tabular-nums text-[#FF6467]">{sym}{row.estimatedAvoidableCost.toFixed(6)}</span>
                        </div>
                      ))}
                    </div>
                  )}
                </div>
                <div>
                  <div className="text-[10px] font-mono uppercase text-[var(--text-secondary)] mb-2">By Waste Category</div>
                  {data.byCategory.length === 0 ? (
                    <div className="text-[var(--text-secondary)]">No categories attributed yet.</div>
                  ) : (
                    <div className="space-y-1.5">
                      {data.byCategory.map((row) => (
                        <div key={row.category} className="flex justify-between font-mono text-[11px] px-2.5 py-1.5 rounded bg-[var(--bg-main)] border border-[var(--border-subtle)]">
                          <span>{row.category}</span>
                          <span className="tabular-nums text-[#E6B450]">{sym}{row.estimatedAvoidableCost.toFixed(6)}</span>
                        </div>
                      ))}
                    </div>
                  )}
                </div>
              </div>

              <div className="pt-3 border-t border-[var(--border-subtle)] space-y-1">
                <div className="text-[10px] font-mono uppercase text-[var(--text-secondary)]">Estimation Assumptions &amp; Scope</div>
                {data.assumptions.map((a, idx) => (
                  <p key={idx} className="text-[11px] text-[var(--text-secondary)]">• {a}</p>
                ))}
              </div>
            </div>
          </div>
        </>
      )}
    </div>
  );
}

function Card({ label, value, sub, color }: { label: string; value: string; sub: string; color?: string }) {
  return (
    <div className="border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded-lg p-4">
      <div className="text-[11px] text-[var(--text-secondary)]">{label}</div>
      <div className="text-xl font-mono font-semibold tabular-nums mt-1" style={{ color: color || "var(--text-primary)" }}>
        {value}
      </div>
      <div className="text-[11px] text-[var(--text-secondary)] mt-1">{sub}</div>
    </div>
  );
}

export default function CostsPage() {
  return (
    <ConsoleShell>
      <CostIntelligenceContent />
    </ConsoleShell>
  );
}
