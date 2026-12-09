// "The QR code goes up and everyone signs up at once": VUS new people start at the same moment and each
// signs up, logs in, creates a profile, uploads a student ID photo, and opens Home.
// Password hashing (BCrypt) makes sign-up and login the most CPU-heavy requests of the server.
//   VUS     people (default 30)   RUN_ID  makes the e-mail addresses unique per run
import http from 'k6/http';
import exec from 'k6/execution';
import { Rate, Trend } from 'k6/metrics';
import {
  BASE, PASSWORD, RUN_ID, STUDENT_ID_PNG, TREND_STATS, data, fmt, jsonHeaders, metric, params, signupBody,
  writeSummary,
} from './lib.js';

const VUS = parseInt(__ENV.VUS || '30', 10);
const STEPS = ['signup', 'login', 'profile', 'student_id', 'home'];

const flow = new Trend('signup_flow_ms', true);
const step = new Trend('signup_step_ms', true);
const ok = new Rate('signup_ok');

const thresholds = {
  // Judged in the report: everyone gets through, and 95 % of people are done within 10 seconds.
  signup_ok: ['rate>0.99'],
  signup_flow_ms: ['p(95)<10000'],
};
for (const s of STEPS) thresholds['signup_step_ms{step:' + s + '}'] = ['p(95)>=0'];

export const options = {
  scenarios: {
    signup: { executor: 'per-vu-iterations', vus: VUS, iterations: 1, maxDuration: '5m' },
  },
  thresholds: thresholds,
  summaryTrendStats: TREND_STATS,
};

export function setup() {
  const languages = data(http.get(BASE + '/api/v1/languages')) || [];
  if (languages.length === 0) throw new Error('No languages on the server');
  return { languageIds: [languages[0].id] };
}

function timed(name, res, expectStatus) {
  step.add(res.timings.duration, { step: name });
  return res.status === expectStatus;
}

export default function (setupData) {
  const email = 'lt-burst-' + RUN_ID + '-' + exec.vu.idInTest + '@loadtest.local';
  const started = Date.now();
  let good = timed('signup', http.post(BASE + '/api/v1/auth/signup', signupBody(email), { headers: jsonHeaders() }), 201);
  let token = null;
  if (good) {
    const res = http.post(BASE + '/api/v1/auth/login', JSON.stringify({ email: email, password: PASSWORD }), { headers: jsonHeaders() });
    good = timed('login', res, 200);
    const d = data(res);
    token = d ? d.accessToken : null;
    good = good && !!token;
  }
  if (good) {
    good = timed('profile', http.post(BASE + '/api/v1/users/me/profile', JSON.stringify({
      name: 'Burst Tester ' + exec.vu.idInTest, nationality: 'KR', major: 'Software', languageIds: setupData.languageIds,
    }), params(token)), 201);
  }
  if (good) {
    good = timed('student_id', http.post(BASE + '/api/v1/student-verifications',
      { file: http.file(STUDENT_ID_PNG, 'student-id.png', 'image/png') },
      { headers: { Authorization: 'Bearer ' + token } }), 201);
  }
  if (good) {
    good = timed('home', http.get(BASE + '/api/v1/rooms?page=0&size=20', params(token)), 200);
  }
  ok.add(good);
  if (good) flow.add(Date.now() - started);
}

export function handleSummary(summary) {
  const lines = [
    'signup ' + VUS + ' people at once: ' + fmt((metric(summary, 'signup_ok', 'rate') || 0) * 100, 1) + ' % done, ' +
      'whole flow p50 ' + fmt(metric(summary, 'signup_flow_ms', 'med')) + ' ms, p95 ' +
      fmt(metric(summary, 'signup_flow_ms', 'p(95)')) + ' ms, slowest ' + fmt(metric(summary, 'signup_flow_ms', 'max')) + ' ms',
  ];
  return writeSummary(summary, lines);
}
