import { describe, it, expect } from 'vitest';
import { sanitizeCsvCell } from '../services/api';

describe('CSV Formula Injection Defense (CWE-1236)', () => {
  it('handles null and undefined values safely', () => {
    expect(sanitizeCsvCell(null)).toBe('""');
    expect(sanitizeCsvCell(undefined)).toBe('""');
  });

  it('formats regular alphanumeric strings and numbers safely', () => {
    expect(sanitizeCsvCell('normal_text')).toBe('"normal_text"');
    expect(sanitizeCsvCell(42)).toBe('"42"');
    expect(sanitizeCsvCell(99.5)).toBe('"99.5"');
    expect(sanitizeCsvCell(true)).toBe('"true"');
  });

  it('escapes embedded double quotes properly', () => {
    expect(sanitizeCsvCell('Hello "World"')).toBe('"Hello ""World"""');
  });

  it('prepends single quote to neutralize formula injection starting with =', () => {
    const malicious = "=1+1";
    const sanitized = sanitizeCsvCell(malicious);
    expect(sanitized).toBe("\"'=1+1\"");
  });

  it('prepends single quote to neutralize formula injection starting with +', () => {
    const malicious = "+cmd|' /C calc'!A0";
    const sanitized = sanitizeCsvCell(malicious);
    expect(sanitized).toBe("\"'+cmd|' /C calc'!A0\"");
  });

  it('prepends single quote to neutralize formula injection starting with -', () => {
    const malicious = "-2+3*cmd";
    const sanitized = sanitizeCsvCell(malicious);
    expect(sanitized).toBe("\"'-2+3*cmd\"");
  });

  it('prepends single quote to neutralize formula injection starting with @', () => {
    const malicious = "@SUM(A1:A10)";
    const sanitized = sanitizeCsvCell(malicious);
    expect(sanitized).toBe("\"'@SUM(A1:A10)\"");
  });

  it('prepends single quote to neutralize formula injection starting with tab or carriage return', () => {
    const maliciousTab = "\t=cmd";
    const sanitizedTab = sanitizeCsvCell(maliciousTab);
    expect(sanitizedTab).toBe("\"'\t=cmd\"");

    const maliciousCr = "\r=cmd";
    const sanitizedCr = sanitizeCsvCell(maliciousCr);
    expect(sanitizedCr).toBe("\"'\r=cmd\"");
  });
});
