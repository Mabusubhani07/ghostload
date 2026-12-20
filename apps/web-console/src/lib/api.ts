export const API_BASE_URL =
  process.env.NEXT_PUBLIC_API_BASE_URL || "http://localhost:8080";

export const LAB_BASE_URL =
  process.env.NEXT_PUBLIC_LAB_BASE_URL || "http://localhost:8091";

export interface AuthUser {
  userId: string;
  email: string;
  fullName: string;
}

export interface Organization {
  id: string;
  name: string;
  slug: string;
  operatingMode: string;
  createdAt: string;
}

export interface OrganizationWithRole {
  organization: Organization;
  role: string;
}

export interface Project {
  id: string;
  organizationId: string;
  name: string;
  slug: string;
  description?: string;
  createdAt: string;
}

export interface EnvironmentItem {
  id: string;
  organizationId: string;
  projectId: string;
  name: string;
  slug: string;
  envType: string;
  workloadLab: boolean;
  createdAt: string;
}

export interface ApiCredential {
  id: string;
  organizationId: string;
  projectId: string;
  environmentId: string;
  name: string;
  keyPrefix: string;
  scopes: string;
  revoked: boolean;
  revokedAt?: string;
  lastUsedAt?: string;
  createdAt: string;
}

export interface MonitoredService {
  id: string;
  serviceName: string;
  sdkName?: string;
  sdkVersion?: string;
  firstSeenAt: string;
  lastSeenAt: string;
  totalOperations: number;
}

export interface Computation {
  id: string;
  organizationId: string;
  projectId: string;
  environmentId: string;
  operationId: string;
  traceId?: string;
  rootSpanId?: string;
  serviceName: string;
  operationName: string;
  lifecycleState: string;
  mandatorySideEffect: boolean;
  outcomeAchieved: boolean;
  consumed: boolean;
  discarded: boolean;
  cancellationReason?: string;
  startedAt?: string;
  cancelledAt?: string;
  completedAt?: string;
  consumedAt?: string;
  discardedAt?: string;
  durationMs?: number;
  postCancelDurationMs?: number;
  measuredCpuMs?: number;
  postCancelCpuMs?: number;
  telemetryCompleteness: string;
  updatedAt: string;
}

export interface LineageNode {
  id: string;
  nodeKey: string;
  nodeType: string;
  label: string;
  serviceName?: string;
  status: string;
  metadataJson?: string;
  eventTimestamp?: string;
}

export interface LineageEdge {
  id: string;
  sourceNodeKey: string;
  targetNodeKey: string;
  edgeType: string;
  label?: string;
  eventTimestamp?: string;
}

export interface LifecycleEventItem {
  id: string;
  eventId: string;
  eventType: string;
  eventTimestamp: string;
  serviceName: string;
  operationId: string;
  operationName?: string;
  resultId?: string;
  consumerId?: string;
  cancellationReason?: string;
  mandatorySideEffect?: boolean;
  durationMs?: number;
  cpuTimeMs?: number;
  attributesJson?: string;
}

export interface TelemetrySpan {
  id: string;
  traceId: string;
  spanId: string;
  parentSpanId?: string;
  serviceName: string;
  spanName: string;
  spanKind: string;
  statusCode: string;
  startTime: string;
  endTime: string;
  durationMs: number;
  attributesJson?: string;
}

export interface Finding {
  id: string;
  organizationId: string;
  environmentId: string;
  computationId: string;
  ruleId: string;
  ruleVersion: string;
  category: string;
  title: string;
  summary: string;
  serviceName: string;
  operationName: string;
  severity: "CRITICAL" | "HIGH" | "MEDIUM" | "LOW" | "INFO";
  confidence: "CONFIRMED" | "HIGH_CONFIDENCE" | "SUSPECTED" | "INSUFFICIENT_EVIDENCE";
  status: "OPEN" | "ACKNOWLEDGED" | "RESOLVED" | "DISMISSED" | "FALSE_POSITIVE";
  occurrenceCount: number;
  postCancelDurationMs?: number;
  avoidableCpuMs?: number;
  telemetryCompleteness: string;
  alternativeExplanations?: string;
  suggestedRemediation?: string;
  firstDetectedAt: string;
  lastDetectedAt: string;
  resolvedAt?: string;
}

export interface FindingEvidence {
  id: string;
  evidenceType: string;
  referenceId: string;
  summary: string;
  payloadJson?: string;
  observedAt: string;
}

export interface FindingComment {
  id: string;
  authorEmail: string;
  body: string;
  createdAt: string;
}

export interface DetectionRule {
  ruleId: string;
  version: string;
  name: string;
  category: string;
  description: string;
  requiredTelemetry: string;
  knownLimitations: string;
  defaultThresholdsJson: string;
  enabledByDefault: boolean;
}

export interface AuditEvent {
  id: string;
  actorEmail?: string;
  action: string;
  resourceType: string;
  resourceId?: string;
  detailsJson?: string;
  correlationId?: string;
  createdAt: string;
}

export interface OverviewResponse {
  environmentId: string;
  environmentName: string;
  isWorkloadLab: boolean;
  connected: boolean;
  activeServices: number;
  totalMonitoredOperations: number;
  openFindings: number;
  confirmedFindings: number;
  confirmedAvoidableCpuMs: number;
  totalMeasuredCpuMs: number;
  totalPostCancelDurationMs: number;
  wasteRatio: number | null;
  telemetryCoverage: number | null;
  estimatedExpenditureStatus: string;
  estimatedExpenditureNote: string;
  measurementScope: string;
  measuredAt: string;
  services: MonitoredService[];
  recentFindings: Finding[];
}

export interface QueryExecutionItem {
  id: string;
  computationId: string;
  serviceName: string;
  queryFingerprint: string;
  executionTimeMs: number;
  rowsReturned: number;
  rowsUsed: number;
  writeOperation: boolean;
  resultDiscarded: boolean;
  executedAt: string;
}

export interface DatabaseIntelligenceResponse {
  environmentId: string;
  measuredAt: string;
  totalQueries: number;
  discardedQueries: number;
  totalExecutionTimeMs: number;
  discardedExecutionTimeMs: number;
  totalRowsReturned: number;
  totalRowsUsed: number;
  rowUtilization: number | null;
  queries: QueryExecutionItem[];
}

export interface CacheEntryItem {
  id: string;
  computationId?: string;
  serviceName: string;
  cacheKey: string;
  sizeBytes: number;
  ttlMs: number;
  fillCostMs: number;
  accessCount: number;
  hitCount: number;
  missCount: number;
  expiredUnused: boolean;
  expiryReason?: string;
  insertedAt: string;
  expiredAt?: string;
}

export interface CacheIntelligenceResponse {
  environmentId: string;
  measuredAt: string;
  totalEntries: number;
  unusedExpirations: number;
  totalHits: number;
  totalMisses: number;
  hitRatio: number | null;
  wastedFillCostMs: number;
  wastedBytes: number;
  entries: CacheEntryItem[];
}

export interface BackgroundJobItem {
  id: string;
  jobId: string;
  originComputationId?: string;
  executionComputationId?: string;
  serviceName: string;
  jobName: string;
  state: string;
  compensationOrAudit: boolean;
  invalidationReason?: string;
  scheduledAt?: string;
  invalidatedAt?: string;
  startedAt?: string;
  completedAt?: string;
  durationMs?: number;
  cpuTimeMs?: number;
  updatedAt: string;
}

export interface BackgroundJobsResponse {
  environmentId: string;
  measuredAt: string;
  totalJobs: number;
  orphanedJobs: number;
  invalidatedJobs: number;
  completedJobs: number;
  compensationJobs: number;
  jobs: BackgroundJobItem[];
}

export function getToken(): string | null {
  if (typeof window === "undefined") return null;
  return localStorage.getItem("ghostload_token");
}

export function setToken(token: string | null) {
  if (typeof window === "undefined") return;
  if (token) localStorage.setItem("ghostload_token", token);
  else localStorage.removeItem("ghostload_token");
}

export async function apiFetch<T>(path: string, init: RequestInit = {}): Promise<T> {
  const token = getToken();
  const headers = new Headers(init.headers || {});
  if (!headers.has("Content-Type") && init.body) {
    headers.set("Content-Type", "application/json");
  }
  if (token && !headers.has("Authorization")) {
    headers.set("Authorization", `Bearer ${token}`);
  }
  const res = await fetch(`${API_BASE_URL}${path}`, {
    ...init,
    headers,
  });
  if (!res.ok) {
    let msg = `HTTP ${res.status}`;
    try {
      const errBody = await res.json();
      if (errBody?.message) msg = errBody.message;
    } catch {
      // ignore non-JSON body
    }
    throw new Error(msg);
  }
  return res.json() as Promise<T>;
}
