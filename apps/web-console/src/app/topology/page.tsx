"use client";

import React, { useMemo, useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { Background, Controls, Edge, MarkerType, Node, ReactFlow } from "@xyflow/react";
import { ConsoleShell } from "@/components/ConsoleShell";
import { useWorkspace } from "@/components/Providers";
import { apiFetch } from "@/lib/api";

interface TopoNode {
  id: string;
  label: string;
  kind: string;
  operations: number;
  activeFindings: number;
  sdk?: string;
}

interface TopoEdge {
  id: string;
  source: string;
  target: string;
  kind: string;
  callCount: number;
  wasteCount: number;
}

interface TopologyResponse {
  environmentId: string;
  observedAt: string;
  nodes: TopoNode[];
  edges: TopoEdge[];
}

function TopologyContent() {
  const { selectedEnvId } = useWorkspace();
  const [wasteOverlay, setWasteOverlay] = useState(true);
  const [selectedNode, setSelectedNode] = useState<TopoNode | null>(null);

  const { data, isLoading } = useQuery({
    queryKey: ["topology", selectedEnvId],
    queryFn: () => apiFetch<TopologyResponse>(`/api/v1/topology?environmentId=${selectedEnvId}`),
    enabled: Boolean(selectedEnvId),
    refetchInterval: 5000,
  });

  const { nodes, edges } = useMemo(() => {
    if (!data) return { nodes: [], edges: [] };
    const colFor = (kind: string) =>
      kind === "MICROSERVICE" ? 0 : kind === "QUEUE" ? 1 : 2;
    const rowCounts: Record<number, number> = {};

    const rfNodes: Node[] = data.nodes.map((n) => {
      const col = colFor(n.kind);
      const row = rowCounts[col] || 0;
      rowCounts[col] = row + 1;
      const hasWaste = wasteOverlay && n.activeFindings > 0;
      const border = hasWaste
        ? "#FF6467"
        : n.kind === "DATABASE"
        ? "#E6B450"
        : n.kind === "CACHE"
        ? "#65E6B4"
        : n.kind === "QUEUE"
        ? "#A78BFA"
        : "#63A7FF";

      return {
        id: n.id,
        position: { x: col * 300 + 30, y: row * 130 + 30 },
        data: {
          raw: n,
          label: (
            <div className="text-left min-w-[190px]">
              <div className="text-[9px] font-mono uppercase text-[#8B98A9]">{n.kind}</div>
              <div className="text-xs font-semibold text-[#E6EDF3] mt-0.5">{n.label}</div>
              <div className="flex items-center justify-between mt-1.5 text-[10px] font-mono tabular-nums">
                <span className="text-[#8B98A9]">{n.operations} ops</span>
                {n.activeFindings > 0 ? (
                  <span className="text-[#FF6467]">{n.activeFindings} findings</span>
                ) : (
                  <span className="text-[#65E6B4]">healthy</span>
                )}
              </div>
            </div>
          ),
        },
        style: {
          background: "#121821",
          border: `1.5px solid ${border}`,
          borderRadius: "6px",
          padding: "10px 12px",
          boxShadow: "none",
        },
      };
    });

    const rfEdges: Edge[] = data.edges.map((e) => {
      const alert = wasteOverlay && e.wasteCount > 0;
      const color = alert ? "#FF6467" : "#63A7FF";
      return {
        id: e.id,
        source: e.source,
        target: e.target,
        label: `${e.kind} (${e.callCount}x${e.wasteCount > 0 ? `, ${e.wasteCount} waste` : ""})`,
        animated: alert,
        style: { stroke: color, strokeWidth: alert ? 2 : 1.5 },
        labelStyle: { fill: "#E6EDF3", fontSize: 10, fontFamily: "monospace" },
        labelBgStyle: { fill: "#0D1117", fillOpacity: 0.9 },
        markerEnd: { type: MarkerType.ArrowClosed, color },
      };
    });

    return { nodes: rfNodes, edges: rfEdges };
  }, [data, wasteOverlay]);

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-base font-semibold">Infrastructure Map</h1>
          <p className="text-xs text-[var(--text-secondary)] mt-0.5">
            Observed service, database, cache, and queue topology constructed strictly from ingested telemetry.
          </p>
        </div>
        <label className="flex items-center gap-2 text-xs font-mono cursor-pointer">
          <input
            type="checkbox"
            checked={wasteOverlay}
            onChange={(e) => setWasteOverlay(e.target.checked)}
          />
          Waste Overlay
        </label>
      </div>

      {!selectedEnvId ? (
        <div className="text-xs text-[var(--text-secondary)]">Select an environment to inspect observed topology.</div>
      ) : isLoading ? (
        <div className="text-xs font-mono text-[var(--text-secondary)]">Building topology from observed telemetry...</div>
      ) : nodes.length === 0 ? (
        <div className="border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded-lg p-6 text-xs text-[var(--text-secondary)]">
          No services or dependencies have been observed in this environment yet.
        </div>
      ) : (
        <div className="grid grid-cols-1 xl:grid-cols-4 gap-4">
          <div className="xl:col-span-3 h-[480px] border border-[var(--border-subtle)] rounded-lg bg-[#080B10] overflow-hidden">
            <ReactFlow
              nodes={nodes}
              edges={edges}
              fitView
              proOptions={{ hideAttribution: true }}
              onNodeClick={(_, node) => setSelectedNode((node.data as { raw?: TopoNode }).raw || null)}
            >
              <Background color="#232B36" gap={20} size={1} />
              <Controls />
            </ReactFlow>
          </div>
          <div className="border border-[var(--border-subtle)] bg-[var(--bg-secondary)] rounded-lg p-4 space-y-3 text-xs">
            <div className="text-[11px] font-mono uppercase text-[var(--text-secondary)]">
              Node Inspector
            </div>
            {selectedNode ? (
              <div className="space-y-2">
                <div className="font-semibold text-sm">{selectedNode.label}</div>
                <div className="font-mono text-[11px] text-[var(--accent-info)]">{selectedNode.kind}</div>
                <div className="pt-2 border-t border-[var(--border-subtle)] space-y-1 font-mono text-[11px] tabular-nums">
                  <div>Observed Ops: {selectedNode.operations}</div>
                  <div>Active Findings: {selectedNode.activeFindings}</div>
                  {selectedNode.sdk && <div>SDK: {selectedNode.sdk}</div>}
                </div>
              </div>
            ) : (
              <p className="text-[var(--text-secondary)]">
                Click any node in the observed topology map to inspect its operations and waste signals.
              </p>
            )}
          </div>
        </div>
      )}
    </div>
  );
}

export default function TopologyPage() {
  return (
    <ConsoleShell>
      <TopologyContent />
    </ConsoleShell>
  );
}
