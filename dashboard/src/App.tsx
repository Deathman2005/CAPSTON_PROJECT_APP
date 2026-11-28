import { useState, useEffect, useCallback } from 'react';
import { Navbar, DashboardTab } from './components/Navbar';
import { Overview } from './pages/Overview';
import { ModelManagement } from './pages/ModelManagement';
import { AuditLogs } from './pages/AuditLogs';
import { Login } from './pages/Login';
import {
  fetchHealth,
  fetchProvidersHealth,
  fetchDashboardStats,
  fetchThreatDistribution,
  fetchRecentScans,
  HealthResponse,
  ProvidersHealthResponse,
  DashboardStats,
  ThreatDistributionResponse,
  RecentScanItem,
} from './services/api';
import {
  getStoredUser,
  logout,
  verifySession,
  AdminUser,
} from './services/auth';

export function App() {
  const [currentUser, setCurrentUser] = useState<AdminUser | null>(() => getStoredUser());
  const [activeTab, setActiveTab] = useState<DashboardTab>('overview');
  const [health, setHealth] = useState<HealthResponse | null>(null);
  const [providers, setProviders] = useState<ProvidersHealthResponse | null>(null);
  const [stats, setStats] = useState<DashboardStats | null>(null);
  const [distribution, setDistribution] = useState<ThreatDistributionResponse | null>(null);
  const [recentScans, setRecentScans] = useState<RecentScanItem[]>([]);
  const [backendStatus, setBackendStatus] = useState<'healthy' | 'degraded' | 'unhealthy' | 'checking'>('checking');
  const [error, setError] = useState<string | null>(null);
  const [isRefreshing, setIsRefreshing] = useState(false);

  // Check and verify session on load
  useEffect(() => {
    async function checkAuth() {
      if (currentUser) {
        const verified = await verifySession();
        if (!verified) {
          logout();
          setCurrentUser(null);
        }
      }
    }
    checkAuth();
  }, []);

  const handleLogout = useCallback(() => {
    logout();
    setCurrentUser(null);
    setActiveTab('overview');
  }, []);

  const handleLoginSuccess = useCallback((user: AdminUser) => {
    setCurrentUser(user);
    setActiveTab('overview');
  }, []);

  const loadTelemetry = useCallback(async () => {
    if (!currentUser) return;

    setIsRefreshing(true);
    try {
      const [healthData, providersData, statsData, distData, scansData] = await Promise.all([
        fetchHealth(),
        fetchProvidersHealth().catch(() => null),
        fetchDashboardStats().catch((err: any) => {
          if (err.message && err.message.includes('401')) {
            handleLogout();
          }
          return null;
        }),
        fetchThreatDistribution().catch(() => null),
        fetchRecentScans(25).catch(() => ({ total_returned: 0, items: [] })),
      ]);

      setHealth(healthData);
      setProviders(providersData);
      setStats(statsData);
      setDistribution(distData);
      setRecentScans(scansData?.items || []);
      setBackendStatus(healthData.status);
      setError(null);
    } catch (err: any) {
      setBackendStatus('unhealthy');
      setError(err instanceof Error ? err.message : 'Unable to connect to backend server');
    } finally {
      setIsRefreshing(false);
    }
  }, [currentUser, handleLogout]);

  useEffect(() => {
    if (currentUser) {
      loadTelemetry();
      const interval = setInterval(loadTelemetry, 15000);
      return () => clearInterval(interval);
    }
  }, [currentUser, loadTelemetry]);

  // If user is not authenticated, render Login view
  if (!currentUser) {
    return <Login onLoginSuccess={handleLoginSuccess} />;
  }

  return (
    <div className="min-h-screen bg-slate-950 text-slate-100 flex flex-col font-sans">
      <Navbar
        backendStatus={backendStatus}
        onRefresh={loadTelemetry}
        isRefreshing={isRefreshing}
        activeTab={activeTab}
        onSelectTab={setActiveTab}
        currentUser={currentUser}
        onLogout={handleLogout}
      />
      <main className="flex-1 max-w-7xl w-full mx-auto px-4 sm:px-6 lg:px-8 py-8">
        {activeTab === 'overview' && (
          <Overview
            health={health}
            providers={providers}
            stats={stats}
            distribution={distribution}
            recentScans={recentScans}
            error={error}
          />
        )}
        {activeTab === 'models' && <ModelManagement />}
        {activeTab === 'audit' && <AuditLogs />}
      </main>
      <footer className="border-t border-slate-900 bg-slate-950/40 py-6 text-center text-xs text-slate-500">
        <p>SMS Shield — AI-Powered Real-Time SMS Scam and Malicious URL Detection &copy; {new Date().getFullYear()}</p>
        <p className="mt-1">Zero-raw-SMS retention &bull; Privacy-first architecture &bull; Production Ready</p>
      </footer>
    </div>
  );
}

export default App;
