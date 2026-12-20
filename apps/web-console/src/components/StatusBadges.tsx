"use client";

export function SeverityBadge({ severity }: { severity: string }) {
  const styles: Record<string, string> = {
    CRITICAL: "border-[#FF6467]/50 bg-[#FF6467]/15 text-[#FF6467]",
    HIGH: "border-[#E6B450]/50 bg-[#E6B450]/15 text-[#E6B450]",
    MEDIUM: "border-[#63A7FF]/50 bg-[#63A7FF]/15 text-[#63A7FF]",
    LOW: "border-[#8B98A9]/40 bg-[#8B98A9]/10 text-[#8B98A9]",
    INFO: "border-[#8B98A9]/40 bg-[#8B98A9]/10 text-[#8B98A9]",
  };
  return (
    <span className={`inline-flex items-center px-1.5 py-0.5 text-[10px] font-mono font-semibold rounded border ${styles[severity] || styles.INFO}`}>
      {severity}
    </span>
  );
}

export function ConfidenceBadge({ confidence }: { confidence: string }) {
  const styles: Record<string, string> = {
    CONFIRMED: "border-[#65E6B4]/50 bg-[#65E6B4]/15 text-[#65E6B4]",
    HIGH_CONFIDENCE: "border-[#63A7FF]/50 bg-[#63A7FF]/15 text-[#63A7FF]",
    SUSPECTED: "border-[#E6B450]/50 bg-[#E6B450]/15 text-[#E6B450]",
    INSUFFICIENT_EVIDENCE: "border-[#8B98A9]/40 bg-[#8B98A9]/10 text-[#8B98A9]",
  };
  return (
    <span className={`inline-flex items-center px-1.5 py-0.5 text-[10px] font-mono font-medium rounded border ${styles[confidence] || styles.INSUFFICIENT_EVIDENCE}`}>
      {confidence.replace(/_/g, " ")}
    </span>
  );
}

export function LifecycleBadge({ state }: { state: string }) {
  const styles: Record<string, string> = {
    CONSUMED: "border-[#65E6B4]/50 bg-[#65E6B4]/10 text-[#65E6B4]",
    DISCARDED: "border-[#FF6467]/50 bg-[#FF6467]/15 text-[#FF6467]",
    CANCELLED: "border-[#E6B450]/50 bg-[#E6B450]/15 text-[#E6B450]",
    COMPLETED: "border-[#63A7FF]/50 bg-[#63A7FF]/10 text-[#63A7FF]",
    RUNNING: "border-[#A78BFA]/50 bg-[#A78BFA]/15 text-[#A78BFA]",
    UNVERIFIED: "border-[#8B98A9]/40 bg-[#8B98A9]/10 text-[#8B98A9]",
  };
  return (
    <span className={`inline-flex items-center px-1.5 py-0.5 text-[10px] font-mono rounded border ${styles[state] || styles.UNVERIFIED}`}>
      {state}
    </span>
  );
}

export function StatusBadge({ status }: { status: string }) {
  const styles: Record<string, string> = {
    OPEN: "border-[#FF6467]/40 bg-[#FF6467]/10 text-[#FF6467]",
    ACKNOWLEDGED: "border-[#E6B450]/40 bg-[#E6B450]/10 text-[#E6B450]",
    RESOLVED: "border-[#65E6B4]/40 bg-[#65E6B4]/10 text-[#65E6B4]",
    FALSE_POSITIVE: "border-[#8B98A9]/40 bg-[#8B98A9]/10 text-[#8B98A9]",
    DISMISSED: "border-[#8B98A9]/40 bg-[#8B98A9]/10 text-[#8B98A9]",
  };
  return (
    <span className={`inline-flex items-center px-1.5 py-0.5 text-[10px] font-mono rounded border ${styles[status] || styles.DISMISSED}`}>
      {status.replace(/_/g, " ")}
    </span>
  );
}
