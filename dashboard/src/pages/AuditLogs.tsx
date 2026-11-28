import React, { useState, useEffect, useCallback } from 'react';
import {
  FileText,
  Download,
  Filter,
  RefreshCw,
  CheckCircle2,
  XCircle,
  AlertTriangle,
  Loader2,
} from 'lucide-react';
import { fetchAuditLogs, exportToSecureCsv, AuditLogItem } from '../services/api';

export const AuditLogs: React.FC = () => {
  const [logs, setLogs] = useState<AuditLogItem[]>([]);
  const [actionFilter, setActionFilter] = useState<string>('');
  const [limit, setLimit] = useState<number>(50);
  const [isLoading, setIsLoading] = useState<boolean>(true);
  const [error, setError] = useState<string | null>(null);

  const loadLogs = useCallback(async () => {
    setIsLoading(true);
    try {
      const data = await fetchAuditLogs(limit, actionFilter || undefined);
      setLogs(data.items);
      setError(null);
    } catch (err: any) {
      setError(err.message || 'Failed to retrieve audit trail.');
    } finally {
      setIsLoading(false);
    }
  }, [actionFilter, limit]);

  useEffect(() => {
    loadLogs();
  }, [loadLogs]);

  const handleExportCsv = () => {
    if (logs.length === 0) return;

    const headers = [
      'Audit ID',
      'Timestamp (UTC)',
      'Actor Username',
      'Action Taken',
      'Target Resource',
      'Client IP',
      'Execution Status',
      'Details JSON',
    ];

    const rows = logs.map((log) => [
      log.id,
      log.timestamp,
      log.actor_username,
      log.action,
      log.target_resource,
      log.ip_address,
      log.status,
      log.details ? JSON.stringify(log.details) : '',
    ]);

    exportToSecureCsv(
      `sms_shield_audit_trail_${new Date().toISOString().slice(0, 10)}`,
      headers,
      rows
    );
  };

  return (
    <div className="space-y-6">
      {/* Header */}
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4 pb-4 border-b border-slate-800">
        <div>
          <div className="flex items-center space-x-2.5">
            <FileText className="w-6 h-6 text-cyan-400" />
            <h1 className="text-xl font-bold tracking-tight text-white">Security & Audit Trails</h1>
          </div>
          <p className="text-xs text-slate-400 mt-1">
            Immutable chronological logging of administrative logins, retraining events, and operational telemetry.
          </p>
        </div>

        <div className="flex items-center space-x-3">
          <button
            onClick={loadLogs}
            disabled={isLoading}
            className="p-2 rounded-xl bg-slate-900 hover:bg-slate-800 text-slate-300 border border-slate-800 transition disabled:opacity-50"
            title="Refresh Logs"
          >
            <RefreshCw className={`w-4 h-4 ${isLoading ? 'animate-spin text-cyan-400' : ''}`} />
          </button>

          <button
            onClick={handleExportCsv}
            disabled={logs.length === 0 || isLoading}
            className="px-3.5 py-2 rounded-xl bg-slate-900 hover:bg-slate-800 text-cyan-400 border border-cyan-500/30 hover:border-cyan-500/60 font-semibold text-xs transition flex items-center space-x-2 disabled:opacity-50"
            title="Download CSV (with formula injection defense)"
          >
            <Download className="w-4 h-4" />
            <span>Export Secure CSV</span>
          </button>
        </div>
      </div>

      {/* Error Alert */}
      {error && (
        <div className="bg-rose-950/40 border border-rose-800/60 rounded-xl p-4 flex items-start space-x-3 text-rose-200">
          <AlertTriangle className="w-5 h-5 text-rose-400 flex-shrink-0 mt-0.5" />
          <div className="text-sm">
            <p className="font-semibold text-rose-300">Audit Service Notice</p>
            <p className="text-rose-200/80 mt-0.5">{error}</p>
          </div>
        </div>
      )}

      {/* Filter Toolbar */}
      <div className="flex flex-wrap items-center justify-between gap-3 bg-slate-900 border border-slate-800 p-3.5 rounded-xl text-xs">
        <div className="flex items-center space-x-2">
          <Filter className="w-4 h-4 text-cyan-400" />
          <span className="text-slate-400 font-semibold uppercase text-[10px] tracking-wider">Filter Action:</span>
          <select
            value={actionFilter}
            onChange={(e) => setActionFilter(e.target.value)}
            className="bg-slate-950 border border-slate-800 rounded-lg px-2.5 py-1.5 text-slate-200 focus:outline-none focus:border-cyan-500"
          >
            <option value="">All Actions</option>
            <option value="auth_login_success">auth_login_success</option>
            <option value="auth_login_failed">auth_login_failed</option>
            <option value="ml_retrain">ml_retrain</option>
          </select>
        </div>

        <div className="flex items-center space-x-2">
          <span className="text-slate-400 font-semibold uppercase text-[10px] tracking-wider">Entries Limit:</span>
          <select
            value={limit}
            onChange={(e) => setLimit(Number(e.target.value))}
            className="bg-slate-950 border border-slate-800 rounded-lg px-2.5 py-1.5 text-slate-200 focus:outline-none focus:border-cyan-500"
          >
            <option value={20}>20</option>
            <option value={50}>50</option>
            <option value={100}>100</option>
            <option value={200}>200</option>
          </select>
          <span className="text-slate-500 font-mono">({logs.length} loaded)</span>
        </div>
      </div>

      {/* Audit Log Table */}
      <div className="bg-slate-900 border border-slate-800 rounded-xl overflow-hidden shadow-lg">
        {isLoading ? (
          <div className="text-center py-12 text-slate-500 text-sm">
            <Loader2 className="w-6 h-6 animate-spin mx-auto mb-2 text-cyan-400" />
            Loading security audit records...
          </div>
        ) : logs.length === 0 ? (
          <div className="text-center py-12 text-slate-500 text-sm">
            No audit records found matching the active filter.
          </div>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead className="bg-slate-950 text-slate-400 uppercase font-mono text-[10px] border-b border-slate-800">
                <tr>
                  <th className="px-4 py-3.5">Timestamp</th>
                  <th className="px-4 py-3.5">Actor</th>
                  <th className="px-4 py-3.5">Action</th>
                  <th className="px-4 py-3.5">Target</th>
                  <th className="px-4 py-3.5">Client IP</th>
                  <th className="px-4 py-3.5">Status</th>
                  <th className="px-4 py-3.5">Details</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-800/60 text-slate-300">
                {logs.map((log) => {
                  const isSuccess = log.status === 'success' || log.status === 'completed';
                  const isFailed = log.status === 'failed';
                  return (
                    <tr key={log.id} className="hover:bg-slate-800/40 transition">
                      <td className="px-4 py-3 font-mono text-slate-400 whitespace-nowrap">
                        {new Date(log.timestamp).toLocaleString()}
                      </td>
                      <td className="px-4 py-3 font-semibold text-white">
                        {log.actor_username}
                      </td>
                      <td className="px-4 py-3 font-mono">
                        <span
                          className={`px-2 py-0.5 rounded text-[11px] font-semibold border ${
                            log.action.includes('success')
                              ? 'bg-emerald-950/60 text-emerald-400 border-emerald-800/60'
                              : log.action.includes('failed')
                              ? 'bg-rose-950/60 text-rose-400 border-rose-800/60'
                              : 'bg-cyan-950/60 text-cyan-400 border-cyan-800/60'
                          }`}
                        >
                          {log.action}
                        </span>
                      </td>
                      <td className="px-4 py-3 text-slate-300 font-mono text-[11px]">
                        {log.target_resource}
                      </td>
                      <td className="px-4 py-3 font-mono text-slate-400">
                        {log.ip_address}
                      </td>
                      <td className="px-4 py-3 whitespace-nowrap">
                        <span
                          className={`inline-flex items-center space-x-1 text-[10px] uppercase font-bold font-mono px-2 py-0.5 rounded border ${
                            isSuccess
                              ? 'bg-emerald-950 text-emerald-400 border-emerald-800'
                              : isFailed
                              ? 'bg-rose-950 text-rose-400 border-rose-800'
                              : 'bg-amber-950 text-amber-400 border-amber-800'
                          }`}
                        >
                          {isSuccess && <CheckCircle2 className="w-3 h-3 mr-1" />}
                          {isFailed && <XCircle className="w-3 h-3 mr-1" />}
                          <span>{log.status}</span>
                        </span>
                      </td>
                      <td className="px-4 py-3 text-slate-400 font-mono text-[11px] max-w-xs truncate">
                        {log.details ? JSON.stringify(log.details) : '—'}
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}
      </div>
    </div>
  );
};
