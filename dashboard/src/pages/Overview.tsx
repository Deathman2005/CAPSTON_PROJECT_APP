import React, { useState, useMemo } from 'react';
import {
  Database,
  Globe,
  Radio,
  Clock,
  ShieldCheck,
  AlertTriangle,
  Flame,
  CheckCircle2,
  Terminal,
  Calendar,
  Download,
} from 'lucide-react';
import {
  HealthResponse,
  ProvidersHealthResponse,
  DashboardStats,
  ThreatDistributionResponse,
  RecentScanItem,
  exportToSecureCsv,
} from '../services/api';
import { MetricCard } from '../components/MetricCard';
import { StatusBadge } from '../components/StatusBadge';
import { ThreatChart } from '../components/ThreatChart';
import { RecentScansTable } from '../components/RecentScansTable';

export type TimeRangeOption = 'all' | '24h' | '7d' | '30d';

interface OverviewProps {
  health: HealthResponse | null;
  providers: ProvidersHealthResponse | null;
  stats: DashboardStats | null;
  distribution: ThreatDistributionResponse | null;
  recentScans: RecentScanItem[];
  error: string | null;
}

export const Overview: React.FC<OverviewProps> = ({
  health,
  providers,
  stats,
  distribution,
  recentScans,
  error,
}) => {
  const [timeRange, setTimeRange] = useState<TimeRangeOption>('all');

  // Filter recent scans based on time window
  const filteredScans = useMemo(() => {
    if (timeRange === 'all') return recentScans;
    const now = Date.now();
    const cutoff =
      timeRange === '24h'
        ? now - 24 * 3600 * 1000
        : timeRange === '7d'
        ? now - 7 * 24 * 3600 * 1000
        : now - 30 * 24 * 3600 * 1000;

    return recentScans.filter((s) => {
      const scanTime = new Date(s.timestamp).getTime();
      return !isNaN(scanTime) && scanTime >= cutoff;
    });
  }, [recentScans, timeRange]);

  // Compute dynamic threat distribution for the selected time range when filtered
  const effectiveDistribution = useMemo(() => {
    if (timeRange === 'all' || filteredScans.length === 0) {
      return distribution;
    }

    const counts: Record<string, number> = {
      SAFE: 0,
      SUSPICIOUS: 0,
      MALICIOUS: 0,
      UNKNOWN: 0,
    };
    const sources: Record<string, number> = {};

    filteredScans.forEach((s) => {
      const c = s.classification.toUpperCase();
      counts[c] = (counts[c] || 0) + 1;
      const src = s.source_category || 'unknown';
      sources[src] = (sources[src] || 0) + 1;
    });

    const total = filteredScans.length;
    return {
      classifications: Object.entries(counts).map(([name, count]) => ({
        name,
        count,
        percentage: total > 0 ? Math.round((count / total) * 1000) / 10 : 0,
      })),
      sources: Object.entries(sources).map(([name, count]) => ({
        name,
        count,
        percentage: total > 0 ? Math.round((count / total) * 1000) / 10 : 0,
      })),
      timestamp: new Date().toISOString(),
    };
  }, [distribution, filteredScans, timeRange]);

  // Handle secure CSV export with CWE-1236 injection mitigation
  const handleExportScansCsv = () => {
    if (filteredScans.length === 0) return;

    const headers = [
      'Scan ID',
      'Timestamp (UTC)',
      'Channel',
      'Source Package',
      'Verdict',
      'Risk Score',
      'Confidence',
      'URL Count',
      'Triggered Indicators',
      'Recommended Action',
    ];

    const rows = filteredScans.map((s) => [
      s.scan_id,
      s.timestamp,
      s.source_category,
      s.source_package || '',
      s.classification,
      s.risk_score !== null ? s.risk_score : '',
      s.confidence,
      s.url_count,
      s.detection_reasons.join('; '),
      s.recommendation || '',
    ]);

    exportToSecureCsv(
      `sms_shield_scans_${timeRange}_${new Date().toISOString().slice(0, 10)}`,
      headers,
      rows
    );
  };

  return (
    <div className="space-y-6">
      {/* Top Banner / Error */}
      {error && (
        <div className="bg-rose-950/40 border border-rose-800/60 rounded-xl p-4 flex items-start space-x-3 text-rose-200">
          <AlertTriangle className="w-5 h-5 text-rose-400 flex-shrink-0 mt-0.5" />
          <div className="text-sm">
            <p className="font-semibold text-rose-300">Backend Connection Notice</p>
            <p className="text-rose-200/80 mt-0.5">{error}</p>
            <p className="text-xs text-rose-300/70 mt-1">
              Ensure the FastAPI backend is running (<code className="bg-rose-900/40 px-1 py-0.5 rounded font-mono">uvicorn app.main:app --port 8000</code>).
            </p>
          </div>
        </div>
      )}

      {/* Analytics Controls & Time Range Filter Bar */}
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4 bg-slate-900 border border-slate-800 rounded-xl p-4">
        <div className="flex items-center space-x-2">
          <Calendar className="w-4 h-4 text-cyan-400" />
          <span className="text-xs font-semibold uppercase tracking-wider text-slate-300">
            Threat Analytics Window:
          </span>
          <div className="flex items-center space-x-1 ml-2 bg-slate-950 p-1 rounded-lg border border-slate-800">
            <button
              onClick={() => setTimeRange('all')}
              className={`px-3 py-1 rounded text-xs font-medium transition ${
                timeRange === 'all'
                  ? 'bg-cyan-500/20 text-cyan-400 border border-cyan-500/30 font-semibold'
                  : 'text-slate-400 hover:text-slate-200'
              }`}
            >
              All Time
            </button>
            <button
              onClick={() => setTimeRange('24h')}
              className={`px-3 py-1 rounded text-xs font-medium transition ${
                timeRange === '24h'
                  ? 'bg-cyan-500/20 text-cyan-400 border border-cyan-500/30 font-semibold'
                  : 'text-slate-400 hover:text-slate-200'
              }`}
            >
              24 Hours
            </button>
            <button
              onClick={() => setTimeRange('7d')}
              className={`px-3 py-1 rounded text-xs font-medium transition ${
                timeRange === '7d'
                  ? 'bg-cyan-500/20 text-cyan-400 border border-cyan-500/30 font-semibold'
                  : 'text-slate-400 hover:text-slate-200'
              }`}
            >
              7 Days
            </button>
            <button
              onClick={() => setTimeRange('30d')}
              className={`px-3 py-1 rounded text-xs font-medium transition ${
                timeRange === '30d'
                  ? 'bg-cyan-500/20 text-cyan-400 border border-cyan-500/30 font-semibold'
                  : 'text-slate-400 hover:text-slate-200'
              }`}
            >
              30 Days
            </button>
          </div>
        </div>

        <div className="flex items-center space-x-3">
          <span className="text-xs text-slate-400">
            Showing <strong className="text-slate-200">{filteredScans.length}</strong> inquiries
          </span>
          <button
            onClick={handleExportScansCsv}
            disabled={filteredScans.length === 0}
            className="px-3.5 py-1.5 rounded-lg bg-slate-950 hover:bg-slate-800 text-cyan-400 border border-cyan-500/30 hover:border-cyan-500/60 font-semibold text-xs transition flex items-center space-x-1.5 disabled:opacity-40"
            title="Download CSV report (with formula injection defense)"
          >
            <Download className="w-3.5 h-3.5" />
            <span>Export Scans CSV</span>
          </button>
        </div>
      </div>

      {/* Primary Metrics */}
      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
        <MetricCard
          title="Total Scans"
          value={timeRange === 'all' ? (stats?.total_scans ?? 0) : filteredScans.length}
          subtitle={timeRange === 'all' ? 'All-time inquiries' : `Inquiries in last ${timeRange}`}
          icon={Radio}
        />
        <MetricCard
          title="Safe Messages"
          value={
            timeRange === 'all'
              ? (stats?.safe_scans ?? 0)
              : filteredScans.filter((s) => s.classification.toUpperCase() === 'SAFE').length
          }
          subtitle="Verified authentic SMS"
          icon={CheckCircle2}
          variant="safe"
        />
        <MetricCard
          title="Suspicious Messages"
          value={
            timeRange === 'all'
              ? (stats?.suspicious_scans ?? 0)
              : filteredScans.filter((s) => s.classification.toUpperCase() === 'SUSPICIOUS').length
          }
          subtitle="Social engineering & fraud lures"
          icon={AlertTriangle}
          variant="warning"
        />
        <MetricCard
          title="Malicious URLs"
          value={
            timeRange === 'all'
              ? (stats?.malicious_scans ?? 0)
              : filteredScans.filter((s) => s.classification.toUpperCase() === 'MALICIOUS').length
          }
          subtitle="Active phishing & malware links"
          icon={Flame}
          variant="danger"
        />
      </div>

      {/* Visual Threat Charts (Recharts) */}
      <ThreatChart distribution={effectiveDistribution} />

      {/* Recent Scans Audit Trail */}
      <RecentScansTable scans={filteredScans} />

      {/* System Infrastructure Telemetry Grid */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
        {/* Backend & Database Telemetry */}
        <div className="bg-slate-900 border border-slate-800 rounded-xl p-6 space-y-4">
          <div className="flex items-center justify-between pb-3 border-b border-slate-800">
            <div className="flex items-center space-x-2.5">
              <Database className="w-5 h-5 text-cyan-400" />
              <h2 className="font-semibold text-white">Database & Core Backend</h2>
            </div>
            {health ? (
              <StatusBadge status={health.database.status} />
            ) : (
              <StatusBadge status="disconnected" label="OFFLINE" />
            )}
          </div>

          <div className="space-y-3 text-sm">
            <div className="flex items-center justify-between py-1 border-b border-slate-800/40">
              <span className="text-slate-400">Application</span>
              <span className="text-slate-200 font-medium">{health?.app_name || 'SMS Shield Backend'}</span>
            </div>
            <div className="flex items-center justify-between py-1 border-b border-slate-800/40">
              <span className="text-slate-400">Backend Version</span>
              <span className="text-slate-200 font-mono">{health?.version || '0.1.0'}</span>
            </div>
            <div className="flex items-center justify-between py-1 border-b border-slate-800/40">
              <span className="text-slate-400">Environment</span>
              <span className="text-slate-200 capitalize">{health?.environment || 'development'}</span>
            </div>
            <div className="flex items-center justify-between py-1 border-b border-slate-800/40">
              <span className="text-slate-400">Database Engine</span>
              <span className="text-slate-200 font-mono">{health?.database.dialect.toUpperCase() || 'POSTGRESQL / SQLITE'}</span>
            </div>
            <div className="flex items-center justify-between py-1">
              <span className="text-slate-400">Query Ping Latency</span>
              <span className="text-emerald-400 font-mono font-medium">
                {health?.database.latency_ms !== null && health?.database.latency_ms !== undefined
                  ? `${health.database.latency_ms} ms`
                  : 'N/A'}
              </span>
            </div>
          </div>
        </div>

        {/* Threat Intelligence Providers Status */}
        <div className="bg-slate-900 border border-slate-800 rounded-xl p-6 space-y-4">
          <div className="flex items-center justify-between pb-3 border-b border-slate-800">
            <div className="flex items-center space-x-2.5">
              <Globe className="w-5 h-5 text-cyan-400" />
              <h2 className="font-semibold text-white">Threat Intelligence Adapters</h2>
            </div>
            <span className="text-xs text-cyan-400 font-mono">LIVE CONNECTIVITY</span>
          </div>

          <div className="space-y-3">
            {providers?.providers.map((p) => (
              <div
                key={p.name}
                className="p-3 rounded-lg bg-slate-950/60 border border-slate-800/80 flex items-start justify-between space-x-3"
              >
                <div>
                  <p className="text-sm font-medium text-white capitalize">
                    {p.name.replace(/_/g, ' ')}
                  </p>
                  <p className="text-xs text-slate-400 mt-0.5">{p.message}</p>
                </div>
                <StatusBadge status={p.status} />
              </div>
            )) || (
              <div className="text-center py-6 text-slate-500 text-sm">
                Awaiting backend connection to inspect threat intelligence adapters.
              </div>
            )}
          </div>
        </div>
      </div>

      {/* Engineering Architecture & Privacy Guarantee */}
      <div className="bg-slate-900 border border-slate-800 rounded-xl p-6">
        <div className="flex items-center space-x-2.5 pb-4 border-b border-slate-800">
          <Terminal className="w-5 h-5 text-cyan-400" />
          <h2 className="font-semibold text-white">Security & Privacy Assurance Ledger</h2>
        </div>

        <div className="grid grid-cols-1 md:grid-cols-3 gap-4 mt-4">
          <div className="p-4 rounded-lg bg-slate-950/60 border border-slate-800">
            <div className="flex items-center space-x-2 text-cyan-400 mb-2">
              <ShieldCheck className="w-4 h-4" />
              <h3 className="font-medium text-sm text-white">Zero Raw SMS Retention</h3>
            </div>
            <p className="text-xs text-slate-400">
              Message bodies and OTP codes are strictly parsed in memory and never stored in the database, log files, or audit tables.
            </p>
          </div>

          <div className="p-4 rounded-lg bg-slate-950/60 border border-slate-800">
            <div className="flex items-center space-x-2 text-cyan-400 mb-2">
              <Clock className="w-4 h-4" />
              <h3 className="font-medium text-sm text-white">Dual ML Pipeline</h3>
            </div>
            <p className="text-xs text-slate-400">
              Real-time SMS NLP classifier combined with URL lexical feature model and multi-feed threat intelligence aggregator.
            </p>
          </div>

          <div className="p-4 rounded-lg bg-slate-950/60 border border-slate-800">
            <div className="flex items-center space-x-2 text-cyan-400 mb-2">
              <Globe className="w-4 h-4" />
              <h3 className="font-medium text-sm text-white">SSRF & Anti-Abuse Isolation</h3>
            </div>
            <p className="text-xs text-slate-400">
              Zero automated network crawling of suspect targets. Protected against private IP space SSRF and DNS rebinding attacks.
            </p>
          </div>
        </div>
      </div>
    </div>
  );
};
