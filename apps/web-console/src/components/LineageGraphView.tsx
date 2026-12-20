"use client";

import React, { useMemo } from "react";
import {
  Background,
  Controls,
  Edge,
  MarkerType,
  Node,
  ReactFlow,
} from "@xyflow/react";
import { LineageEdge, LineageNode } from "@/lib/api";

const NODE_COLORS: Record<string, string> = {
  CLIENT_REQUEST: "#63A7FF",
  API_REQUEST: "#63A7FF",
  SERVICE_OPERATION: "#A78BFA",
  DATABASE_QUERY: "#E6B450",
  CACHE_OPERATION: "#65E6B4",
  GENERATED_RESULT: "#65E6B4",
  RESULT_CONSUMER: "#65E6B4",
  BUSINESS_OUTCOME: "#65E6B4",
  COMPUTATION: "#A78BFA",
  EXTERNAL_API_CALL: "#E6B450",
};

const EDGE_COLORS: Record<string, string> = {
  TRIGGERED: "#63A7FF",
  CALLED: "#A78BFA",
  PRODUCED: "#65E6B4",
  CONSUMED: "#65E6B4",
  CANCELLED: "#E6B450",
  DISCARDED: "#FF6467",
  INVALIDATED: "#FF6467",
  COMPLETED: "#65E6B4",
};

export function LineageGraphView({
  lineageNodes,
  lineageEdges,
}: {
  lineageNodes: LineageNode[];
  lineageEdges: LineageEdge[];
}) {
  const { nodes, edges } = useMemo(() => {
    const columnForType = (t: string): number => {
      if (t === "CLIENT_REQUEST") return 0;
      if (t === "API_REQUEST" || t === "SERVICE_OPERATION") return 1;
      if (t === "DATABASE_QUERY" || t === "CACHE_OPERATION" || t === "COMPUTATION" || t === "EXTERNAL_API_CALL") return 2;
      if (t === "GENERATED_RESULT" || t === "BUSINESS_OUTCOME") return 3;
      return 4;
    };

    const rowCounter: Record<number, number> = {};
    const rfNodes: Node[] = lineageNodes.map((n) => {
      const col = columnForType(n.nodeType);
      const row = rowCounter[col] || 0;
      rowCounter[col] = row + 1;

      const isBad = n.status === "DISCARDED" || n.status === "CANCELLED" || n.status === "INVALIDATED";
      const borderColor = isBad ? "#FF6467" : NODE_COLORS[n.nodeType] || "#232B36";

      return {
        id: n.nodeKey,
        position: { x: col * 260 + 24, y: row * 120 + 24 },
        data: {
          label: (
            <div className="text-left">
              <div className="text-[9px] font-mono uppercase tracking-wider text-[#8B98A9]">
                {n.nodeType.replace(/_/g, " ")}
              </div>
              <div className="text-xs font-medium text-[#E6EDF3] mt-0.5 break-words max-w-[200px]">
                {n.label}
              </div>
              <div className="flex items-center justify-between gap-2 mt-1.5 text-[10px] font-mono">
                <span className="text-[#8B98A9] truncate max-w-[110px]">{n.serviceName || "—"}</span>
                <span
                  style={{
                    color:
                      n.status === "DISCARDED"
                        ? "#FF6467"
                        : n.status === "CANCELLED"
                        ? "#E6B450"
                        : n.status === "CONSUMED" || n.status === "COMPLETED"
                        ? "#65E6B4"
                        : "#63A7FF",
                  }}
                >
                  {n.status}
                </span>
              </div>
            </div>
          ),
        },
        style: {
          background: "#121821",
          border: `1.5px solid ${borderColor}`,
          borderRadius: "6px",
          padding: "10px 12px",
          minWidth: "210px",
          boxShadow: "none",
        },
      };
    });

    const rfEdges: Edge[] = lineageEdges.map((e) => {
      const color = EDGE_COLORS[e.edgeType] || "#8B98A9";
      const isAlert = e.edgeType === "DISCARDED" || e.edgeType === "CANCELLED";
      return {
        id: e.id,
        source: e.sourceNodeKey,
        target: e.targetNodeKey,
        label: `${e.edgeType}${e.label ? ` (${e.label})` : ""}`,
        animated: isAlert,
        style: { stroke: color, strokeWidth: isAlert ? 2 : 1.5 },
        labelStyle: { fill: "#E6EDF3", fontSize: 10, fontFamily: "monospace" },
        labelBgStyle: { fill: "#0D1117", fillOpacity: 0.9 },
        markerEnd: { type: MarkerType.ArrowClosed, color },
      };
    });

    return { nodes: rfNodes, edges: rfEdges };
  }, [lineageNodes, lineageEdges]);

  if (lineageNodes.length === 0) {
    return (
      <div className="h-[340px] flex items-center justify-center border border-[var(--border-subtle)] rounded bg-[var(--bg-main)] text-xs text-[var(--text-secondary)]">
        No lineage nodes recorded for this computation yet.
      </div>
    );
  }

  return (
    <div className="h-[380px] w-full border border-[var(--border-subtle)] rounded bg-[#080B10]">
      <ReactFlow nodes={nodes} edges={edges} fitView proOptions={{ hideAttribution: true }}>
        <Background color="#232B36" gap={20} size={1} />
        <Controls />
      </ReactFlow>
    </div>
  );
}
