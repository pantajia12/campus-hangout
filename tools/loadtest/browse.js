// "Many people use the app at once": VUS signed-in users go through the main screens again and again,
// with 1 to 2 seconds between screens like a person reading (Home, a hangout, Chats, Friends, My).
//   VUS       concurrent users (default 50)
//   DURATION  seconds (default 45)
//   TOKENS    accounts file written by seed.js
import http from 'k6/http';
import { sleep } from 'k6';
import exec from 'k6/execution';
import { SharedArray } from 'k6/data';
import { Rate, Trend, Counter } from 'k6/metrics';
import { BASE, DURATION_S, TREND_STATS, data, fmt, metric, params, readUsers, writeSummary } from './lib.js';

const VUS = parseInt(__ENV.VUS || '50', 10);
const users = new SharedArray('users', () => readUsers(__ENV.TOKENS || 'tokens.json'));

const SCREENS = ['rooms', 'room', 'chats', 'recommendations', 'me'];
const latency = new Trend('api_ms', true);
const failed = new Rate('api_failed');
const requests = new Counter('api_requests');

const thresholds = {
  // Judged in the report: under 1 % errors and 95 % of answers within 1 second.
  api_failed: ['rate<0.01'],
  api_ms: ['p(95)<1000'],
};
// One line per screen in the summary (a threshold makes k6 keep the per-screen numbers).
for (const s of SCREENS) thresholds['api_ms{screen:' + s + '}'] = ['p(95)>=0'];

export const options = {
  scenarios: {
    browse: { executor: 'constant-vus', vus: VUS, duration: DURATION_S + 's', gracefulStop: '15s' },
  },
  thresholds: thresholds,
  summaryTrendStats: TREND_STATS,
  discardResponseBodies: false,
};

export function setup() {
  const list = data(http.get(BASE + '/api/v1/rooms?page=0&size=100', params(users[0].token)));
  const roomIds = list && list.items ? list.items.map((r) => r.id) : [];
  if (roomIds.length === 0) throw new Error('No rooms to browse: run seed.js first');
  return { roomIds: roomIds };
}

function call(screen, path, token) {
  const res = http.get(BASE + path, params(token, { screen: screen }));
  const ok = res.status === 200;
  latency.add(res.timings.duration, { screen: screen });
  failed.add(!ok, { screen: screen });
  requests.add(1);
  sleep(1 + Math.random());
  return res;
}

export default function (setupData) {
  const user = users[(exec.vu.idInTest - 1) % users.length];
  const roomId = setupData.roomIds[Math.floor(Math.random() * setupData.roomIds.length)];
  call('rooms', '/api/v1/rooms?page=0&size=20', user.token);
  call('room', '/api/v1/rooms/' + roomId, user.token);
  call('chats', '/api/v1/me/chats', user.token);
  call('recommendations', '/api/v1/friends/recommendations', user.token);
  call('me', '/api/v1/users/me', user.token);
}

export function handleSummary(summary) {
  const count = metric(summary, 'api_requests', 'count') || 0;
  // The whole run, including the last iterations that finish after DURATION.
  const seconds = Math.max(1, (summary.state.testRunDurationMs || DURATION_S * 1000) / 1000);
  const lines = [
    'browse ' + VUS + ' users, ' + DURATION_S + ' s: ' + count + ' requests (' + fmt(count / seconds, 1) + '/s), ' +
      'errors ' + fmt((metric(summary, 'api_failed', 'rate') || 0) * 100, 2) + ' %, ' +
      'p50 ' + fmt(metric(summary, 'api_ms', 'med')) + ' ms, p95 ' + fmt(metric(summary, 'api_ms', 'p(95)')) + ' ms, ' +
      'p99 ' + fmt(metric(summary, 'api_ms', 'p(99)')) + ' ms',
  ];
  return writeSummary(summary, lines);
}
