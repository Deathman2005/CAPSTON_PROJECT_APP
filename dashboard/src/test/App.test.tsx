import { render, screen, waitFor, fireEvent } from '@testing-library/react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import App from '../App';

describe('SMS Shield Dashboard App Component', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
    localStorage.clear();
  });

  const setupMockFetch = () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation((url: RequestInfo | URL | string) => {
      const urlStr = typeof url === 'string' ? url : url.toString();

      if (urlStr.includes('/health/providers')) {
        return Promise.resolve({
          ok: true,
          json: async () => ({
            providers: [
              { name: 'urlhaus', status: 'available', latency_ms: 10, message: 'Active' },
              { name: 'google_safe_browsing', status: 'available', latency_ms: 22, message: 'Active' },
            ],
            timestamp: new Date().toISOString(),
          }),
        } as Response);
      }

      if (urlStr.includes('/dashboard/stats')) {
        return Promise.resolve({
          ok: true,
          json: async () => ({
            total_scans: 42,
            safe_scans: 30,
            suspicious_scans: 8,
            malicious_scans: 4,
            unknown_scans: 0,
            total_urls_scanned: 15,
            avg_risk_score: 24.5,
            timestamp: new Date().toISOString(),
          }),
        } as Response);
      }

      if (urlStr.includes('/dashboard/recent-scans')) {
        return Promise.resolve({
          ok: true,
          json: async () => ({
            total_returned: 1,
            items: [
              {
                scan_id: '12345678-abcd-ef01-2345-6789abcdef01',
                timestamp: new Date().toISOString(),
                source_category: 'notification_auto',
                source_package: 'com.google.android.apps.messaging',
                classification: 'MALICIOUS',
                risk_score: 95.0,
                confidence: 0.95,
                url_count: 1,
                detection_reasons: ['Phishing link', 'Bank impersonation'],
                recommendation: 'Do not click links or provide credentials.',
              },
            ],
          }),
        } as Response);
      }

      if (urlStr.includes('/dashboard/threat-distribution')) {
        return Promise.resolve({
          ok: true,
          json: async () => ({
            classifications: [
              { name: 'SAFE', count: 30, percentage: 71.4 },
              { name: 'SUSPICIOUS', count: 8, percentage: 19.0 },
              { name: 'MALICIOUS', count: 4, percentage: 9.6 },
              { name: 'UNKNOWN', count: 0, percentage: 0.0 },
            ],
            sources: [
              { name: 'notification_auto', count: 35, percentage: 83.3 },
              { name: 'manual_paste', count: 7, percentage: 16.7 },
            ],
            timestamp: new Date().toISOString(),
          }),
        } as Response);
      }

      if (urlStr.includes('/ml/models')) {
        return Promise.resolve({
          ok: true,
          json: async () => [
            {
              version_id: 'sms_xgb_v2.1',
              algorithm: 'XGBoost',
              deployed_at: new Date().toISOString(),
              metrics: {
                precision: 0.965,
                recall: 0.941,
                f1_score: 0.953,
                pr_auc: 0.982,
                roc_auc: 0.991,
                accuracy: 0.987,
              },
            },
          ],
        } as Response);
      }

      if (urlStr.includes('/ml/retrain/jobs')) {
        return Promise.resolve({
          ok: true,
          json: async () => [],
        } as Response);
      }

      if (urlStr.includes('/dashboard/audit-logs')) {
        return Promise.resolve({
          ok: true,
          json: async () => ({
            total_returned: 1,
            items: [
              {
                id: 'audit-001',
                actor_username: 'admin',
                action: 'auth_login_success',
                target_resource: '/api/v1/auth/login',
                ip_address: '127.0.0.1',
                status: 'success',
                details: { method: 'jwt_bearer' },
                timestamp: new Date().toISOString(),
              },
            ],
          }),
        } as Response);
      }

      if (urlStr.includes('/auth/me')) {
        return Promise.resolve({
          ok: true,
          json: async () => ({ username: 'admin', role: 'admin' }),
        } as Response);
      }

      // Default health response
      return Promise.resolve({
        ok: true,
        json: async () => ({
          status: 'healthy',
          app_name: 'SMS Shield AI Backend',
          version: '1.0.0',
          environment: 'production',
          timestamp: new Date().toISOString(),
          database: {
            status: 'connected',
            dialect: 'postgresql',
            latency_ms: 1.5,
          },
        }),
      } as Response);
    });
  };

  it('renders login screen when unauthenticated', () => {
    render(<App />);

    expect(screen.getByText('Administrative Control Center')).toBeInTheDocument();
    expect(screen.getByText('Administrator Username')).toBeInTheDocument();
    expect(screen.getByText('Secret Password')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Sign In/i })).toBeInTheDocument();
  });

  it('renders authenticated dashboard with telemetry, stats, and time filtering', async () => {
    setupMockFetch();
    localStorage.setItem('sms_shield_admin_token', 'mock-jwt-token');
    localStorage.setItem('sms_shield_admin_user', JSON.stringify({ username: 'admin', role: 'admin' }));

    render(<App />);

    expect(screen.getByText('SMS SHIELD')).toBeInTheDocument();
    expect(screen.getByText('v1.0.0')).toBeInTheDocument();
    expect(screen.getByText('Total Scans')).toBeInTheDocument();
    expect(screen.getByText('Safe Messages')).toBeInTheDocument();
    expect(screen.getByText('Suspicious Messages')).toBeInTheDocument();
    expect(screen.getByText('Malicious URLs')).toBeInTheDocument();
    expect(screen.getByText('Threat Analytics Window:')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Export Scans CSV/i })).toBeInTheDocument();

    await waitFor(() => {
      expect(screen.getByText('Audit Scan History')).toBeInTheDocument();
      expect(screen.getByText('Zero-Raw-SMS Retention Enforced')).toBeInTheDocument();
      expect(screen.getByText('MALICIOUS')).toBeInTheDocument();
    });
  });

  it('supports navigation tab switching to Model Management and Audit Logs', async () => {
    setupMockFetch();
    localStorage.setItem('sms_shield_admin_token', 'mock-jwt-token');
    localStorage.setItem('sms_shield_admin_user', JSON.stringify({ username: 'admin', role: 'admin' }));

    render(<App />);

    // Switch to Model Management
    const modelTabs = screen.getAllByRole('button', { name: /Model/i });
    fireEvent.click(modelTabs[0]);

    await waitFor(() => {
      expect(screen.getByText(/Machine Learning & XAI Management/i)).toBeInTheDocument();
      expect(screen.getByText(/Trigger Async Retrain/i)).toBeInTheDocument();
    });

    // Switch to Audit Logs
    const auditTabs = screen.getAllByRole('button', { name: /Audit/i });
    fireEvent.click(auditTabs[0]);

    await waitFor(() => {
      expect(screen.getByText(/Security & Audit Trails/i)).toBeInTheDocument();
      expect(screen.getByRole('button', { name: /Export Secure CSV/i })).toBeInTheDocument();
    });
  });

  it('logs out administrator and returns to login screen', async () => {
    setupMockFetch();
    localStorage.setItem('sms_shield_admin_token', 'mock-jwt-token');
    localStorage.setItem('sms_shield_admin_user', JSON.stringify({ username: 'admin', role: 'admin' }));

    render(<App />);

    const logoutBtn = screen.getByTitle('Sign out administrator');
    expect(logoutBtn).toBeInTheDocument();
    fireEvent.click(logoutBtn);

    await waitFor(() => {
      expect(screen.getByText('Administrative Control Center')).toBeInTheDocument();
      expect(localStorage.getItem('sms_shield_admin_token')).toBeNull();
    });
  });
});
