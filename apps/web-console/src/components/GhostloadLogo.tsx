"use client";

export function GhostloadLogo({ compact = false }: { compact?: boolean }) {
  return (
    <div className="flex items-center gap-2.5 select-none">
      <svg
        width="26"
        height="26"
        viewBox="0 0 28 28"
        fill="none"
        xmlns="http://www.w3.org/2000/svg"
        aria-label="GHOSTLOAD logo"
        className="shrink-0"
      >
        {/* Outer industrial frame */}
        <rect
          x="1.5"
          y="1.5"
          width="25"
          height="25"
          rx="5"
          stroke="#232B36"
          strokeWidth="1.5"
          fill="#0D1117"
        />
        {/* Active execution origin node */}
        <circle cx="7" cy="14" r="2.6" fill="#65E6B4" />
        {/* Execution path leading to consumer split */}
        <path d="M9.6 14H14.5" stroke="#65E6B4" strokeWidth="1.8" strokeLinecap="round" />
        {/* Vanished/disconnected consumer branch (dashed) */}
        <path
          d="M14.5 14L19 8.5"
          stroke="#8B98A9"
          strokeWidth="1.4"
          strokeDasharray="2 2"
          strokeLinecap="round"
        />
        <circle
          cx="21"
          cy="7"
          r="2.1"
          stroke="#8B98A9"
          strokeWidth="1.3"
          strokeDasharray="1.8 1.5"
        />
        {/* Ghost execution path continuing after consumer disappeared */}
        <path
          d="M14.5 14L20.5 19.5H23"
          stroke="#FF6467"
          strokeWidth="1.8"
          strokeLinecap="round"
          strokeLinejoin="round"
        />
        <circle cx="21.5" cy="19.5" r="2.1" fill="#FF6467" />
      </svg>
      {!compact && (
        <div className="flex flex-col leading-none">
          <span className="text-[13px] font-semibold tracking-[0.14em] text-[var(--text-primary)]">
            GHOSTLOAD
          </span>
          <span className="text-[10px] text-[var(--text-secondary)] tracking-tight mt-0.5">
            Computation Lineage
          </span>
        </div>
      )}
    </div>
  );
}
