"use client";

import React, { createContext, useContext, useEffect, useMemo, useState } from "react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import {
  apiFetch,
  AuthUser,
  EnvironmentItem,
  getToken,
  OrganizationWithRole,
  setToken,
} from "@/lib/api";

interface WorkspaceContextValue {
  user: AuthUser | null;
  loadingAuth: boolean;
  organizations: OrganizationWithRole[];
  selectedOrgId: string | null;
  setSelectedOrgId: (id: string) => void;
  environments: EnvironmentItem[];
  selectedEnvId: string | null;
  setSelectedEnvId: (id: string) => void;
  selectedEnv: EnvironmentItem | null;
  theme: "dark" | "light";
  toggleTheme: () => void;
  refreshWorkspace: () => Promise<void>;
  onAuthSuccess: (token: string, defaultOrgId?: string | null) => Promise<void>;
  logout: () => void;
}

const WorkspaceContext = createContext<WorkspaceContextValue | null>(null);

export function useWorkspace() {
  const ctx = useContext(WorkspaceContext);
  if (!ctx) throw new Error("useWorkspace must be used inside Providers");
  return ctx;
}

export function Providers({ children }: { children: React.ReactNode }) {
  const [queryClient] = useState(
    () =>
      new QueryClient({
        defaultOptions: {
          queries: {
            retry: 1,
            refetchOnWindowFocus: false,
          },
        },
      })
  );

  const [user, setUser] = useState<AuthUser | null>(null);
  const [loadingAuth, setLoadingAuth] = useState(true);
  const [organizations, setOrganizations] = useState<OrganizationWithRole[]>([]);
  const [selectedOrgId, setSelectedOrgIdState] = useState<string | null>(null);
  const [environments, setEnvironments] = useState<EnvironmentItem[]>([]);
  const [selectedEnvId, setSelectedEnvIdState] = useState<string | null>(null);
  const [theme, setTheme] = useState<"dark" | "light">("dark");

  useEffect(() => {
    const savedTheme = localStorage.getItem("ghostload_theme");
    if (savedTheme === "light" || savedTheme === "dark") {
      setTheme(savedTheme);
      document.documentElement.setAttribute("data-theme", savedTheme);
    }
  }, []);

  const toggleTheme = () => {
    const next = theme === "dark" ? "light" : "dark";
    setTheme(next);
    localStorage.setItem("ghostload_theme", next);
    document.documentElement.setAttribute("data-theme", next);
  };

  const loadEnvironmentsForOrg = async (orgId: string) => {
    try {
      const envs = await apiFetch<EnvironmentItem[]>(`/api/v1/organizations/${orgId}/environments`);
      setEnvironments(envs);
      const savedEnv = localStorage.getItem("ghostload_env_id");
      if (savedEnv && envs.some((e) => e.id === savedEnv)) {
        setSelectedEnvIdState(savedEnv);
      } else if (envs.length > 0) {
        setSelectedEnvIdState(envs[0].id);
        localStorage.setItem("ghostload_env_id", envs[0].id);
      } else {
        setSelectedEnvIdState(null);
      }
    } catch {
      setEnvironments([]);
      setSelectedEnvIdState(null);
    }
  };

  const refreshWorkspace = async () => {
    const token = getToken();
    if (!token) {
      setUser(null);
      setOrganizations([]);
      setEnvironments([]);
      setLoadingAuth(false);
      return;
    }
    try {
      const me = await apiFetch<{ user: AuthUser; organizations: OrganizationWithRole[] }>("/api/v1/auth/me");
      setUser(me.user);
      setOrganizations(me.organizations);
      const savedOrg = localStorage.getItem("ghostload_org_id");
      const activeOrg =
        (savedOrg && me.organizations.some((o) => o.organization.id === savedOrg) ? savedOrg : null) ||
        me.organizations[0]?.organization.id ||
        null;
      setSelectedOrgIdState(activeOrg);
      if (activeOrg) {
        localStorage.setItem("ghostload_org_id", activeOrg);
        await loadEnvironmentsForOrg(activeOrg);
      }
    } catch {
      setToken(null);
      setUser(null);
    } finally {
      setLoadingAuth(false);
    }
  };

  useEffect(() => {
    void refreshWorkspace();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const setSelectedOrgId = (id: string) => {
    setSelectedOrgIdState(id);
    localStorage.setItem("ghostload_org_id", id);
    void loadEnvironmentsForOrg(id);
  };

  const setSelectedEnvId = (id: string) => {
    setSelectedEnvIdState(id);
    localStorage.setItem("ghostload_env_id", id);
  };

  const onAuthSuccess = async (token: string, defaultOrgId?: string | null) => {
    setToken(token);
    if (defaultOrgId) localStorage.setItem("ghostload_org_id", defaultOrgId);
    setLoadingAuth(true);
    await refreshWorkspace();
  };

  const logout = () => {
    setToken(null);
    localStorage.removeItem("ghostload_org_id");
    localStorage.removeItem("ghostload_env_id");
    setUser(null);
    setOrganizations([]);
    setEnvironments([]);
    setSelectedOrgIdState(null);
    setSelectedEnvIdState(null);
    queryClient.clear();
  };

  const selectedEnv = useMemo(
    () => environments.find((e) => e.id === selectedEnvId) || null,
    [environments, selectedEnvId]
  );

  return (
    <QueryClientProvider client={queryClient}>
      <WorkspaceContext.Provider
        value={{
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
          refreshWorkspace,
          onAuthSuccess,
          logout,
        }}
      >
        {children}
      </WorkspaceContext.Provider>
    </QueryClientProvider>
  );
}
