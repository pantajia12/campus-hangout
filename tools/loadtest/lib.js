// Shared helpers for the k6 scenarios in this folder (see README.md).
// Every value comes from environment variables set by run-loadtest.ps1, with defaults for running k6 by hand.
import http from 'k6/http';
import { fail } from 'k6';
import encoding from 'k6/encoding';

export const BASE = (__ENV.BASE_URL || 'http://127.0.0.1:18080').replace(/\/+$/, '');
export const WS_URL = BASE.replace(/^http/, 'ws') + '/ws';
export const PASSWORD = __ENV.LT_PASSWORD || 'LoadTest2026!';
export const DURATION_S = parseInt(__ENV.DURATION || '45', 10);
export const RUN_ID = __ENV.RUN_ID || String(Date.now());

// Load-test accounts: lt-user-0001@loadtest.local ... (the local test database only).
export function userEmail(i) {
  return 'lt-user-' + String(i + 1).padStart(4, '0') + '@loadtest.local';
}

// A tiny valid PNG (48 x 30): the "student ID" photo. The test server approves it right away.
const PNG_B64 = 'iVBORw0KGgoAAAANSUhEUgAAADAAAAAeCAIAAADlxgqWAAAAMklEQVR42u3OMQ0AAAgDsPlXgwh0oAUTHBxNKqCpnlciJCQkJCQkJCQkJCQkJCQkdGkBIKUOBPcwkrQAAAAASUVORK5CYII=';
export const STUDENT_ID_PNG = encoding.b64decode(PNG_B64, 'std', 'b');

export function jsonHeaders(token) {
  const headers = { 'Content-Type': 'application/json' };
  if (token) headers.Authorization = 'Bearer ' + token;
  return headers;
}

export function params(token, tags) {
  return { headers: jsonHeaders(token), tags: tags || {}, timeout: '30s' };
}

export function body(res) {
  try {
    return res.json();
  } catch (e) {
    return null;
  }
}

export function data(res) {
  const b = body(res);
  return b && b.data !== undefined ? b.data : null;
}

export function errorCode(res) {
  const b = body(res);
  return b && b.error ? b.error.code : '';
}

// Runs requests in parallel groups (http.batch), so seeding 300 accounts takes seconds, not minutes.
export function inChunks(items, size, makeRequest) {
  const out = [];
  for (let i = 0; i < items.length; i += size) {
    const part = items.slice(i, i + size);
    const responses = http.batch(part.map(makeRequest));
    for (let j = 0; j < part.length; j++) out.push({ item: part[j], res: responses[j] });
  }
  return out;
}

export function signupBody(email) {
  return JSON.stringify({ email: email, password: PASSWORD, termsAgreed: true, privacyAgreed: true, ageConfirmed: true });
}

export function startsAtInDays(days) {
  const d = new Date(Date.now() + days * 24 * 3600 * 1000);
  d.setUTCMinutes(0, 0, 0);
  return d.toISOString().replace('.000Z', 'Z');
}

// Accounts written by seed.js (handleSummary) and shared by all virtual users.
export function readUsers(path) {
  let parsed;
  try {
    parsed = JSON.parse(open(path));
  } catch (e) {
    throw new Error('Cannot read ' + path + ' (run seed.js first): ' + e);
  }
  if (!parsed.users || parsed.users.length === 0) throw new Error(path + ' has no users');
  return parsed.users;
}

export function requireOk(res, what) {
  if (res.status < 200 || res.status >= 300) {
    fail(what + ' failed: HTTP ' + res.status + ' ' + (res.body ? String(res.body).slice(0, 200) : res.error));
  }
}

// Percentiles shown in the summary (also used by the report).
export const TREND_STATS = ['avg', 'min', 'med', 'p(90)', 'p(95)', 'p(99)', 'max', 'count'];

// handleSummary helper: the raw summary for the report, plus one readable line per metric on the screen.
export function writeSummary(data, lines) {
  const out = { stdout: lines.join('\n') + '\n' };
  // setup_data can hold tokens: not needed in the report.
  const copy = Object.assign({}, data);
  delete copy.setup_data;
  if (__ENV.SUMMARY) out[__ENV.SUMMARY] = JSON.stringify(copy, null, 1);
  return out;
}

export function metric(data, name, stat) {
  const m = data.metrics[name];
  if (!m || !m.values) return null;
  const v = m.values[stat];
  return v === undefined ? null : v;
}

export function fmt(v, digits) {
  if (v === null || v === undefined || isNaN(v)) return '-';
  return Number(v).toFixed(digits === undefined ? 0 : digits);
}
