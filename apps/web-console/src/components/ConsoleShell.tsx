"use client";

import React, { useEffect, useState } from "react";
import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import {
  Activity,
  AlertTriangle,
  BarChart3,
  Bell,
  Building2,
  ChevronLeft,
  ChevronRight,
  Command,
  Cpu,
  Database,
  DollarSign,
  FileDown,
  FileSearch,
  FlaskConical,
  GitFork,
  KeyRound,
  Layers,
  LayoutDashboard,
  Lightbulb,
  LogOut,
  Moon,
  Network,
  ScrollText,
  Server,
  Settings,
  Sliders,
  Sun,
  Terminal,
} from "lucide-react";
import { useWorkspace } from "@/components/Providers";
import { AuthScreen } from "@/components/AuthScreen";
import { GhostloadLogo } from "@/components/GhostloadLogo";

const NAV_ITEMS = [
  { href: "/", label: "Platform Overview", icon: LayoutDashboard },
  { href: "/operations", label: "Live Operations", icon: Activity },
  { href: "/topology", label: "Infrastructure Map", icon: Network },
  { href: "/computations", label: "Computation Explorer", icon: GitFork },
  { href: "/findings", label: "Waste Intelligence", icon: AlertTriangle },
  { href: "/services", label: "Service Intelligence", icon: Server },
  { href: "/database", label: "Database Intelligence", icon: Database },
  { href: "/cache", label: "Cache Intelligence", icon: Layers },
  { href: "/jobs", label: "Background Jobs", icon: Cpu },
  { href: "/costs", label: "Cost Intelligence", icon: DollarSign },
  { href: "/recommendations", label: "Recommendations", icon: Lightbulb },
  { href: "/optimizations", label: "Optimization Center", icon: Sliders },
  { href: "/benchmarks", label: "Benchmark Laboratory", icon: BarChart3 },
  { href: "/lab", label: "Live Workload Lab", icon: FlaskConical },
  { href: "/reports", label: "Reports", icon: FileDown },
  { href: "/alerts", label: "Alerts", icon: Bell },
  { href: "/integrations", label: "Integrations & Keys", icon: KeyRound },
  { href: "/agents", label: "Agent Management", icon: Terminal },
  { href: "/organizations", label: "Organizations & RBAC", icon: Building2 },
  { href: "/audit", label: "Audit Logs", icon: ScrollText },
  { href: "/settings", label: "Platform Settings", icon: Settings },
];

export function ConsoleShell({ children }: { children: React.ReactNode }) {
  const {
    user,
    loadingAuth,
    organizations,
    selectedOrgId,
    setSelectedOrgId,
    environments,
    selectedEnvId,
    setSelectedEnvId,
    selectedEnv,
    theme,
    toggleTheme,
    logout,
  } = useWorkspace();

  const pathname = usePathname();
  const router = useRouter();
  const [collapsed, setCollapsed] = useState(false);
  const [paletteOpen, setPaletteOpen] = useState(false);
  const [paletteQuery, setPaletteQuery] = useState("");

  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === "k") {
        e.preventDefault();
        setPaletteOpen((v) => !v);
      } else if (e.key === "Escape") {
        setPaletteOpen(false);
      }
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, []);

  if (loadingAuth) {
    return (
      <div className="min-h-screen bg-[var(--bg-main)] flex items-center justify-center text-xs font-mono text-[var(--text-secondary)]">
        Initializing control plane session...
      </div>
    );
  }

  if (!user) {
    return <AuthScreen />;
  }

  const filteredNav = NAV_ITEMS.filter((item) =>
    item.label.toLowerCase().includes(paletteQuery.toLowerCase())
  );

  return (
    <div className="min-h-screen flex bg-[var(--bg-main)] text-[var(--text-primary)]">
      {/* Sidebar */}
      <aside
        className={`shrink-0 border-r border-[var(--border-subtle)] bg-[var(--bg-secondary)] flex flex-col transition-all duration-150 ${
          collapsed ? "w-16" : "w-60"
        }`}
      >
        <div className="h-14 px-3.5 border-b border-[var(--border-subtle)] flex items-center justify-between">
          <Link href="/" className="overflow-hidden">
            <GhostloadLogo compact={collapsed} />
          </Link>
          <button
            type="button"
            onClick={() => setCollapsed((c) => !c)}
            title={collapsed ? "Expand sidebar" : "Collapse sidebar"}
            className="p-1 rounded text-[var(--text-secondary)] hover:text-[var(--text-primary)] hover:bg-[var(--bg-elevated)] cursor-pointer"
          >
            {collapsed ? <ChevronRight className="w-4 h-4" /> : <ChevronLeft className="w-4 h-4" />}
          </button>
        </div>

        <nav className="flex-1 p-2 space-y-0.5 overflow-y-auto">
          {NAV_ITEMS.map((item) => {
            const Icon = item.icon;
            const active =
              item.href === "/" ? pathname === "/" : pathname.startsWith(item.href);
            return (
              <Link
                key={item.href}
                href={item.href}
                className={`flex items-center gap-2.5 px-2.5 py-2 rounded text-xs font-medium transition-colors ${
                  active
                    ? "bg-[var(--bg-elevated)] text-[var(--accent-primary)] border border-[var(--border-subtle)]"
                    : "text-[var(--text-secondary)] hover:text-[var(--text-primary)] hover:bg-[var(--bg-elevated)]/60 border border-transparent"
                }`}
              >
                <Icon className="w-4 h-4 shrink-0" />
                {!collapsed && <span className="truncate">{item.label}</span>}
              </Link>
            );
          })}
        </nav>

        <div className="p-3 border-t border-[var(--border-subtle)] text-[11px] space-y-2">
          {!collapsed && (
            <div className="px-2 py-1.5 rounded bg-[var(--bg-main)] border border-[var(--border-subtle)]">
              <div className="text-[var(--text-primary)] font-medium truncate">{user.fullName}</div>
              <div className="text-[var(--text-secondary)] font-mono text-[10px] truncate">{user.email}</div>
            </div>
          )}
          <button
            type="button"
            onClick={logout}
            className="w-full flex items-center justify-center gap-2 px-2.5 py-1.5 rounded border border-[var(--border-subtle)] text-[var(--text-secondary)] hover:text-[#FF6467] hover:border-[#FF6467]/40 transition-colors cursor-pointer"
          >
            <LogOut className="w-3.5 h-3.5" />
            {!collapsed && <span>Sign Out</span>}
          </button>
        </div>
      </aside>

      {/* Main Content */}
      <div className="flex-1 flex flex-col min-w-0">
        {/* Top Bar */}
        <header className="h-14 px-5 border-b border-[var(--border-subtle)] bg-[var(--bg-secondary)] flex items-center justify-between gap-4">
          <div className="flex items-center gap-2.5 min-w-0">
            {/* Org selector */}
            <select
              aria-label="Select organization"
              value={selectedOrgId || ""}
              onChange={(e) => setSelectedOrgId(e.target.value)}
              className="text-xs px-2.5 py-1.5 rounded bg-[var(--bg-main)] border border-[var(--border-subtle)] text-[var(--text-primary)] font-medium max-w-[180px]"
            >
              {organizations.map((o) => (
                <option key={o.organization.id} value={o.organization.id}>
                  {o.organization.name}
                </option>
              ))}
            </select>

            <span className="text-[var(--border-subtle)]">/</span>

            {/* Environment selector */}
            {environments.length > 0 ? (
              <select
                aria-label="Select environment"
                value={selectedEnvId || ""}
                onChange={(e) => setSelectedEnvId(e.target.value)}
                className="text-xs px-2.5 py-1.5 rounded bg-[var(--bg-main)] border border-[var(--border-subtle)] text-[var(--text-primary)] font-mono max-w-[180px]"
              >
                {environments.map((env) => (
                  <option key={env.id} value={env.id}>
                    {env.name} ({env.envType})
                  </option>
                ))}
              </select>
            ) : (
              <Link
                href="/integrations"
                className="text-xs px-2.5 py-1.5 rounded border border-[#E6B450]/40 bg-[#E6B450]/10 text-[#E6B450] hover:bg-[#E6B450]/20"
              >
                + Create Environment
              </Link>
            )}

            {selectedEnv?.workloadLab && (
              <span className="text-[10px] font-mono px-2 py-0.5 rounded border border-[#A78BFA]/50 bg-[#A78BFA]/15 text-[#A78BFA]">
                WORKLOAD LAB
              </span>
            )}
          </div>

          <div className="flex items-center gap-2">
            <button
              type="button"
              onClick={() => setPaletteOpen(true)}
              className="hidden sm:flex items-center gap-2 text-xs px-2.5 py-1.5 rounded bg-[var(--bg-main)] border border-[var(--border-subtle)] text-[var(--text-secondary)] hover:text-[var(--text-primary)] cursor-pointer"
            >
              <FileSearch className="w-3.5 h-3.5" />
              <span>Jump to...</span>
              <kbd className="text-[10px] font-mono px-1 rounded bg-[var(--bg-elevated)] border border-[var(--border-subtle)]">
                Ctrl K
              </kbd>
            </button>

            <span className="hidden md:inline-flex items-center text-[10px] font-mono px-2 py-1 rounded border border-[var(--border-subtle)] bg-[var(--bg-main)] text-[var(--accent-primary)]">
              MODE: OBSERVE
            </span>

            <button
              type="button"
              onClick={toggleTheme}
              title="Toggle Dark / Light Theme"
              className="p-1.5 rounded border border-[var(--border-subtle)] bg-[var(--bg-main)] text-[var(--text-secondary)] hover:text-[var(--text-primary)] cursor-pointer"
            >
              {theme === "dark" ? <Sun className="w-3.5 h-3.5" /> : <Moon className="w-3.5 h-3.5" />}
            </button>
          </div>
        </header>

        <main className="flex-1 p-5 overflow-y-auto">{children}</main>
      </div>

      {/* Command Palette */}
      {paletteOpen && (
        <div
          className="fixed inset-0 z-50 bg-black/60 flex items-start justify-center pt-24 px-4"
          onClick={() => setPaletteOpen(false)}
        >
          <div
            className="w-full max-w-md rounded-lg border border-[var(--border-subtle)] bg-[var(--bg-secondary)] overflow-hidden"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="flex items-center gap-2 px-3 py-2.5 border-b border-[var(--border-subtle)]">
              <Command className="w-4 h-4 text-[var(--text-secondary)]" />
              <input
                autoFocus
                value={paletteQuery}
                onChange={(e) => setPaletteQuery(e.target.value)}
                placeholder="Navigate console..."
                className="w-full bg-transparent text-xs text-[var(--text-primary)] focus:outline-none"
              />
            </div>
            <div className="p-1.5 max-h-64 overflow-y-auto">
              {filteredNav.map((item) => {
                const Icon = item.icon;
                return (
                  <button
                    key={item.href}
                    type="button"
                    onClick={() => {
                      router.push(item.href);
                      setPaletteOpen(false);
                      setPaletteQuery("");
                    }}
                    className="w-full flex items-center gap-2.5 px-3 py-2 rounded text-xs text-left text-[var(--text-primary)] hover:bg-[var(--bg-elevated)] cursor-pointer"
                  >
                    <Icon className="w-3.5 h-3.5 text-[var(--accent-primary)]" />
                    <span>{item.label}</span>
                  </button>
                );
              })}
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
