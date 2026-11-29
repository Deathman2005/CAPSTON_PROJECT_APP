/**
 * API service for fetching backend system telemetry, health status, scan analytics,
 * model management, background retraining, and security audit trails.
 */

import { getAuthHeaders } from './auth';

export interface DatabaseHealth {
  status: 'connected' | 'disconnected' | 'unhealthy';
  dialect: string;
  latency_ms: number | null;
  error?: string | null;
}

export interface HealthResponse {
  status: 'healthy' | 'degraded' | 'unhealthy';
  app_name: string;
  version: string;
  environment: string;
  timestamp: string;
  database: DatabaseHealth;
}

export interface ProviderHealthItem {
  name: string;
  status: 'available' | 'unconfigured' | 'unavailable';
  latency_ms: number | null;
  message: string;
}

export interface ProvidersHealthResponse {
  providers: ProviderHealthItem[];
  timestamp: string;
}

export interface DashboardStats {
  total_scans: number;
  safe_scans: number;
  suspicious_scans: number;
  malicious_scans: number;
  unknown_scans: number;
  total_urls_scanned: number;
  avg_risk_score: number;
  timestamp: string;
}

export interface RecentScanItem {
  scan_id: string;
  timestamp: string;
  source_category: string;
  source_package: string | null;
  classification: 'SAFE' | 'SUSPICIOUS' | 'MALICIOUS' | 'UNKNOWN';
  risk_score: number | null;
  confidence: number;
  url_count: number;
  detection_reasons: string[];
  recommendation: string | null;
}

export interface RecentScansResponse {
  total_returned: number;
  items: RecentScanItem[];
}

export interface ThreatDistributionCategory {
  name: string;
  count: number;
  percentage: number;
}

export interface ThreatDistributionResponse {
  classifications: ThreatDistributionCategory[];
  sources: ThreatDistributionCategory[];
  timestamp: string;
}

export interface AuditLogItem {
  id: string;
  actor_username: string;
  action: string;
  target_resource: string;
  ip_address: string;
  status: string;
  details?: Record<string, any> | null;
  timestamp: string;
}

export interface AuditLogResponse {
  total_returned: number;
  items: AuditLogItem[];
}

export interface ModelMetrics {
  precision: number;
  recall: number;
  f1_score: number;
  pr_auc: number;
  roc_auc: number;
  accuracy: number;
  confusion_matrix?: number[][];
}

export interface ModelCandidateComparison {
  algorithm: string;
  accuracy: number;
  precision: number;
  recall: number;
  f1_score: number;
  pr_auc: number;
  roc_auc: number;
  is_selected?: boolean;
}

export interface ModelVersion {
  version_id: string;
  algorithm: string;
  deployed_at: string;
  metrics: ModelMetrics;
  candidate_comparisons?: ModelCandidateComparison[];
}

export interface RetrainResponse {
  status: string;
  selected_model: string;
  version_id: string;
  test_pr_auc: number;
  test_f1_score: number;
  job_id: string;
}

export interface RetrainJobStatus {
  job_id: string;
  status: 'pending' | 'in_progress' | 'completed' | 'failed';
  progress_pct: number;
  current_step: string;
  result?: Record<string, any> | null;
  error_message?: string | null;
  triggered_by: string;
  created_at: string;
  updated_at: string;
}

const API_BASE_URL = (import.meta.env.VITE_API_BASE_URL || 'http://localhost:8000').trim();

export async function fetchHealth(): Promise<HealthResponse> {
  const response = await fetch(`${API_BASE_URL}/health`);
  if (!response.ok) {
    throw new Error(`Health check returned HTTP ${response.status}`);
  }
  return response.json();
}

export async function fetchProvidersHealth(): Promise<ProvidersHealthResponse> {
  const response = await fetch(`${API_BASE_URL}/api/v1/health/providers`);
  if (!response.ok) {
    throw new Error(`Threat providers check returned HTTP ${response.status}`);
  }
  return response.json();
}

export async function fetchDashboardStats(): Promise<DashboardStats> {
  const response = await fetch(`${API_BASE_URL}/api/v1/dashboard/stats`, {
    headers: {
      ...getAuthHeaders(),
    },
  });
  if (!response.ok) {
    throw new Error(`Dashboard stats returned HTTP ${response.status}`);
  }
  return response.json();
}

export async function fetchRecentScans(limit: number = 20): Promise<RecentScansResponse> {
  const response = await fetch(`${API_BASE_URL}/api/v1/dashboard/recent-scans?limit=${limit}`, {
    headers: {
      ...getAuthHeaders(),
    },
  });
  if (!response.ok) {
    throw new Error(`Recent scans returned HTTP ${response.status}`);
  }
  return response.json();
}

export async function fetchThreatDistribution(): Promise<ThreatDistributionResponse> {
  const response = await fetch(`${API_BASE_URL}/api/v1/dashboard/threat-distribution`, {
    headers: {
      ...getAuthHeaders(),
    },
  });
  if (!response.ok) {
    throw new Error(`Threat distribution returned HTTP ${response.status}`);
  }
  return response.json();
}

export async function fetchAuditLogs(limit: number = 50, action?: string): Promise<AuditLogResponse> {
  const query = action ? `?limit=${limit}&action=${encodeURIComponent(action)}` : `?limit=${limit}`;
  const response = await fetch(`${API_BASE_URL}/api/v1/dashboard/audit-logs${query}`, {
    headers: {
      ...getAuthHeaders(),
    },
  });
  if (!response.ok) {
    throw new Error(`Audit logs returned HTTP ${response.status}`);
  }
  return response.json();
}

export async function fetchModels(): Promise<ModelVersion[]> {
  const response = await fetch(`${API_BASE_URL}/api/v1/ml/models`, {
    headers: {
      ...getAuthHeaders(),
    },
  });
  if (!response.ok) {
    throw new Error(`Model metrics returned HTTP ${response.status}`);
  }
  return response.json();
}

export async function triggerRetrain(asyncMode: boolean = true): Promise<RetrainResponse> {
  const response = await fetch(`${API_BASE_URL}/api/v1/ml/retrain?async_mode=${asyncMode}`, {
    method: 'POST',
    headers: {
      ...getAuthHeaders(),
    },
  });
  if (!response.ok) {
    throw new Error(`Retraining request failed with status ${response.status}`);
  }
  return response.json();
}

export async function fetchRetrainStatus(jobId: string): Promise<RetrainJobStatus> {
  const response = await fetch(`${API_BASE_URL}/api/v1/ml/retrain/status/${jobId}`, {
    headers: {
      ...getAuthHeaders(),
    },
  });
  if (!response.ok) {
    throw new Error(`Retrain job status returned HTTP ${response.status}`);
  }
  return response.json();
}

export async function fetchRetrainJobs(limit: number = 10): Promise<RetrainJobStatus[]> {
  const response = await fetch(`${API_BASE_URL}/api/v1/ml/retrain/jobs?limit=${limit}`, {
    headers: {
      ...getAuthHeaders(),
    },
  });
  if (!response.ok) {
    throw new Error(`Retrain jobs history returned HTTP ${response.status}`);
  }
  return response.json();
}

/**
 * Sanitizes a string cell value to mitigate CSV Formula Injection (CWE-1236).
 * Prepend a single quote if the value starts with `=`, `+`, `-`, `@`, `\t`, `\r`.
 */
export function sanitizeCsvCell(value: any): string {
  if (value === null || value === undefined) {
    return '""';
  }
  let str = String(value);

  // Strip formula injection trigger characters from start of cell
  if (/^[=+\-@\t\r]/.test(str)) {
    str = `'${str}`;
  }

  // Escape inner double quotes
  const escaped = str.replace(/"/g, '""');
  return `"${escaped}"`;
}

/**
 * Exports data to a secure CSV file with formula injection mitigation and browser download trigger.
 */
export function exportToSecureCsv(filename: string, headers: string[], rows: (string | number | boolean | null | undefined)[][]): void {
  const headerLine = headers.map(sanitizeCsvCell).join(',');
  const rowLines = rows.map((row) => row.map(sanitizeCsvCell).join(','));
  const csvContent = [headerLine, ...rowLines].join('\r\n');

  const blob = new Blob([csvContent], { type: 'text/csv;charset=utf-8;' });
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.setAttribute('href', url);
  link.setAttribute('download', filename.endsWith('.csv') ? filename : `${filename}.csv`);
  document.body.appendChild(link);
  link.click();
  document.body.removeChild(link);
  URL.revokeObjectURL(url);
}
