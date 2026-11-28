import React from 'react';
import { Shield, Activity, RefreshCw, BarChart3, Cpu, FileText, LogOut, User } from 'lucide-react';
import { StatusBadge } from './StatusBadge';
import { AdminUser } from '../services/auth';

export type DashboardTab = 'overview' | 'models' | 'audit';

interface NavbarProps {
  backendStatus: 'healthy' | 'degraded' | 'unhealthy' | 'checking';
  onRefresh: () => void;
  isRefreshing: boolean;
  activeTab: DashboardTab;
  onSelectTab: (tab: DashboardTab) => void;
  currentUser: AdminUser | null;
  onLogout: () => void;
}

export const Navbar: React.FC<NavbarProps> = ({
  backendStatus,
  onRefresh,
  isRefreshing,
  activeTab,
  onSelectTab,
  currentUser,
  onLogout,
}) => {
  return (
    <header className="border-b border-slate-800 bg-slate-950/80 backdrop-blur sticky top-0 z-50">
      <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 h-16 flex items-center justify-between">
        {/* Brand Logo & Title */}
        <div className="flex items-center space-x-3">
          <div className="bg-cyan-500/10 border border-cyan-500/30 p-2 rounded-lg text-cyan-400">
            <Shield className="w-6 h-6" />
          </div>
          <div>
            <div className="flex items-center space-x-2">
              <span className="font-bold text-lg text-white tracking-tight">SMS SHIELD</span>
              <span className="text-xs uppercase px-1.5 py-0.5 rounded bg-cyan-950 text-cyan-400 border border-cyan-800 font-mono">
                v1.0.0
              </span>
            </div>
            <p className="text-xs text-slate-400 hidden sm:block">AI Threat Intelligence & Malicious URL Shield</p>
          </div>
        </div>

        {/* Navigation Tabs */}
        {currentUser && (
          <nav className="hidden md:flex items-center space-x-1 bg-slate-900/90 border border-slate-800 p-1 rounded-xl">
            <button
              onClick={() => onSelectTab('overview')}
              className={`flex items-center space-x-2 px-3.5 py-1.5 rounded-lg text-xs font-medium transition ${
                activeTab === 'overview'
                  ? 'bg-cyan-500/15 text-cyan-400 border border-cyan-500/30 shadow-sm'
                  : 'text-slate-400 hover:text-slate-200 hover:bg-slate-800/60'
              }`}
            >
              <BarChart3 className="w-3.5 h-3.5" />
              <span>Overview</span>
            </button>
            <button
              onClick={() => onSelectTab('models')}
              className={`flex items-center space-x-2 px-3.5 py-1.5 rounded-lg text-xs font-medium transition ${
                activeTab === 'models'
                  ? 'bg-cyan-500/15 text-cyan-400 border border-cyan-500/30 shadow-sm'
                  : 'text-slate-400 hover:text-slate-200 hover:bg-slate-800/60'
              }`}
            >
              <Cpu className="w-3.5 h-3.5" />
              <span>Model Management</span>
            </button>
            <button
              onClick={() => onSelectTab('audit')}
              className={`flex items-center space-x-2 px-3.5 py-1.5 rounded-lg text-xs font-medium transition ${
                activeTab === 'audit'
                  ? 'bg-cyan-500/15 text-cyan-400 border border-cyan-500/30 shadow-sm'
                  : 'text-slate-400 hover:text-slate-200 hover:bg-slate-800/60'
              }`}
            >
              <FileText className="w-3.5 h-3.5" />
              <span>Audit Logs</span>
            </button>
          </nav>
        )}

        {/* Status, Telemetry & User Session Actions */}
        <div className="flex items-center space-x-3">
          <div className="flex items-center space-x-2 bg-slate-900 border border-slate-800 px-3 py-1.5 rounded-lg text-xs">
            <Activity className="w-3.5 h-3.5 text-slate-400" />
            <span className="text-slate-400 hidden lg:inline">Backend API:</span>
            {backendStatus === 'checking' ? (
              <span className="text-slate-400 animate-pulse font-mono">CHECKING...</span>
            ) : (
              <StatusBadge status={backendStatus} />
            )}
          </div>

          <button
            onClick={onRefresh}
            disabled={isRefreshing}
            className="p-2 rounded-lg bg-slate-900 hover:bg-slate-800 text-slate-300 border border-slate-800 transition disabled:opacity-50"
            title="Refresh System Telemetry"
          >
            <RefreshCw className={`w-4 h-4 ${isRefreshing ? 'animate-spin text-cyan-400' : ''}`} />
          </button>

          {currentUser && (
            <div className="flex items-center space-x-2 pl-2 border-l border-slate-800">
              <div className="hidden sm:flex items-center space-x-2 bg-slate-900 border border-slate-800 px-2.5 py-1.5 rounded-lg text-xs">
                <div className="w-5 h-5 rounded-full bg-cyan-500/20 text-cyan-400 flex items-center justify-center font-bold text-[10px]">
                  <User className="w-3 h-3" />
                </div>
                <span className="text-slate-200 font-medium">{currentUser.username}</span>
                <span className="text-[10px] uppercase font-mono px-1 py-0.5 rounded bg-slate-800 text-slate-400 border border-slate-700">
                  {currentUser.role}
                </span>
              </div>

              <button
                onClick={onLogout}
                className="p-2 rounded-lg bg-slate-900 hover:bg-rose-950/40 text-slate-400 hover:text-rose-400 border border-slate-800 hover:border-rose-900/50 transition"
                title="Sign out administrator"
              >
                <LogOut className="w-4 h-4" />
              </button>
            </div>
          )}
        </div>
      </div>

      {/* Mobile Navigation Tabs Bar */}
      {currentUser && (
        <div className="md:hidden flex items-center justify-around border-t border-slate-800/80 bg-slate-950/90 px-2 py-2">
          <button
            onClick={() => onSelectTab('overview')}
            className={`flex items-center space-x-1.5 px-3 py-1 rounded-lg text-xs font-medium transition ${
              activeTab === 'overview'
                ? 'bg-cyan-500/15 text-cyan-400 border border-cyan-500/30'
                : 'text-slate-400'
            }`}
          >
            <BarChart3 className="w-3.5 h-3.5" />
            <span>Overview</span>
          </button>
          <button
            onClick={() => onSelectTab('models')}
            className={`flex items-center space-x-1.5 px-3 py-1 rounded-lg text-xs font-medium transition ${
              activeTab === 'models'
                ? 'bg-cyan-500/15 text-cyan-400 border border-cyan-500/30'
                : 'text-slate-400'
            }`}
          >
            <Cpu className="w-3.5 h-3.5" />
            <span>Models</span>
          </button>
          <button
            onClick={() => onSelectTab('audit')}
            className={`flex items-center space-x-1.5 px-3 py-1 rounded-lg text-xs font-medium transition ${
              activeTab === 'audit'
                ? 'bg-cyan-500/15 text-cyan-400 border border-cyan-500/30'
                : 'text-slate-400'
            }`}
          >
            <FileText className="w-3.5 h-3.5" />
            <span>Audit</span>
          </button>
        </div>
      )}
    </header>
  );
};
