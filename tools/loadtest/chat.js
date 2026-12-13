// "Everyone chats at once": VUS users sit in group chats of up to 30 (the room limit), each keeps the
// app's WebSocket open and sends a message every 5 to 15 seconds through the REST API, like the app.
// The first 5 seconds are for connecting; messages are sent until 4 seconds before the end.
// Measured: how long until a message reaches every member's socket, and whether every copy arrives.
//   VUS        users (default 60)  ROOM_SIZE  members per room (default 30, at most 30)
//   DURATION   seconds (default 45)  TOKENS   accounts file written by seed.js
import http from 'k6/http';
import { fail } from 'k6';
import exec from 'k6/execution';
import { SharedArray } from 'k6/data';
import { WebSocket } from 'k6/websockets';
import { setTimeout, clearTimeout } from 'k6/timers';
import { Counter, Rate, Trend } from 'k6/metrics';
import {
  BASE, DURATION_S, RUN_ID, TREND_STATS, WS_URL, data, errorCode, fmt, inChunks, metric, params, readUsers,
  startsAtInDays, writeSummary,
} from './lib.js';

const VUS = parseInt(__ENV.VUS || '60', 10);
const ROOM_SIZE = Math.min(30, parseInt(__ENV.ROOM_SIZE || '30', 10));
const MIN_GAP_MS = 5000;
const MAX_GAP_MS = 15000;
// Everyone connects first; messages go out only after this, so a lost copy is a real loss.
const CONNECT_MS = 5000;
const users = new SharedArray('users', () => readUsers(__ENV.TOKENS || 'tokens.json'));

const delivery = new Trend('chat_delivery_ms', true);
const postLatency = new Trend('chat_post_ms', true);
const connectTime = new Trend('ws_connect_ms', true);
const sent = new Counter('chat_sent');
const expected = new Counter('chat_expected');
const received = new Counter('chat_received');
const postFailed = new Rate('chat_post_failed');
const wsFailed = new Rate('ws_failed');

export const options = {
  scenarios: {
    chat: { executor: 'per-vu-iterations', vus: VUS, iterations: 1, maxDuration: (DURATION_S + 60) + 's' },
  },
  setupTimeout: '5m',
  batch: 20,
  batchPerHost: 20,
  thresholds: {
    // Judged in the report: 95 % of messages on every screen within 1 second, no lost copies, no failed sends.
    chat_delivery_ms: ['p(95)<1000'],
    chat_post_failed: ['rate<0.01'],
    ws_failed: ['rate<0.01'],
  },
  summaryTrendStats: TREND_STATS,
};

// New rooms for this run (members from earlier runs would make the numbers unclear).
export function setup() {
  if (users.length < VUS) fail('Only ' + users.length + ' accounts in the tokens file; seed at least ' + VUS);
  const categories = data(http.get(BASE + '/api/v1/room-categories', params(users[0].token))) || [];
  if (categories.length === 0) fail('No room categories');
  const rooms = [];
  for (let start = 0; start < VUS; start += ROOM_SIZE) {
    const size = Math.min(ROOM_SIZE, VUS - start);
    const host = users[start];
    const res = http.post(BASE + '/api/v1/rooms', JSON.stringify({
      title: 'Load test chat ' + RUN_ID.slice(-6) + '-' + (rooms.length + 1),
      description: 'Created by the local load test.',
      categoryId: categories[0].id,
      startsAt: startsAtInDays(10),
      location: 'Online',
      maxMembers: 30,
      mode: 'REAL_NAME',
      joinPolicy: 'OPEN',
      hostNickname: null,
    }), params(host.token));
    if (res.status !== 201) fail('Create chat room: HTTP ' + res.status + ' ' + errorCode(res));
    const roomId = data(res).id;
    const members = [];
    for (let i = start + 1; i < start + size; i++) members.push(users[i]);
    for (const r of inChunks(members, 20, (u) => ({
      method: 'POST', url: BASE + '/api/v1/rooms/' + roomId + '/join', body: null, params: params(u.token),
    }))) {
      if (r.res.status !== 201 && r.res.status !== 409) fail('Join room ' + roomId + ': HTTP ' + r.res.status + ' ' + errorCode(r.res));
    }
    rooms.push({ id: roomId, size: size, first: start });
  }
  // All virtual users start right after setup: one shared clock for connecting, sending and closing.
  return { rooms: rooms, t0: Date.now() };
}

export default function (setupData) {
  const index = exec.vu.idInTest - 1;
  const user = users[index];
  const room = setupData.rooms.find((r) => index >= r.first && index < r.first + r.size);
  const sendFrom = setupData.t0 + CONNECT_MS;
  const stopSendingAt = setupData.t0 + (DURATION_S - 4) * 1000;
  const closeAt = setupData.t0 + (DURATION_S + 2) * 1000;
  const openedAt = Date.now();
  let timer = null;
  let closed = false;

  const ws = new WebSocket(WS_URL, null, { headers: { Authorization: 'Bearer ' + user.token } });

  function sendNext() {
    if (closed || Date.now() > stopSendingAt) return;
    const content = 'lt|' + index + '|' + Date.now();
    http.asyncRequest('POST', BASE + '/api/v1/rooms/' + room.id + '/messages', JSON.stringify({ content: content }),
      params(user.token, { name: 'POST /rooms/{id}/messages' })).then((res) => {
      const ok = res.status === 201;
      postFailed.add(!ok);
      postLatency.add(res.timings.duration);
      if (ok) {
        sent.add(1);
        // Every member of the room has a socket open, the sender included.
        expected.add(room.size);
      }
    });
    timer = setTimeout(sendNext, MIN_GAP_MS + Math.random() * (MAX_GAP_MS - MIN_GAP_MS));
  }

  ws.onopen = () => {
    wsFailed.add(false);
    connectTime.add(Date.now() - openedAt);
    // Spread the first messages so the users do not all send in the same second.
    timer = setTimeout(sendNext, Math.max(0, sendFrom - Date.now()) + Math.random() * MAX_GAP_MS);
    setTimeout(() => {
      closed = true;
      if (timer) clearTimeout(timer);
      ws.close();
    }, Math.max(1000, closeAt - Date.now()));
  };

  ws.onmessage = (event) => {
    let msg;
    try {
      msg = JSON.parse(event.data);
    } catch (e) {
      return;
    }
    if (msg.type !== 'MESSAGE_CREATED' || !msg.message || typeof msg.message.content !== 'string') return;
    const parts = msg.message.content.split('|');
    if (parts[0] !== 'lt' || parts.length !== 3) return;
    delivery.add(Date.now() - parseInt(parts[2], 10));
    received.add(1);
  };

  ws.onerror = (e) => {
    if (!closed) {
      wsFailed.add(true);
      closed = true;
      if (timer) clearTimeout(timer);
    }
  };
}

export function handleSummary(summary) {
  const exp = metric(summary, 'chat_expected', 'count') || 0;
  const got = metric(summary, 'chat_received', 'count') || 0;
  const lines = [
    'chat ' + VUS + ' users in rooms of ' + ROOM_SIZE + ', ' + DURATION_S + ' s: ' +
      (metric(summary, 'chat_sent', 'count') || 0) + ' messages, ' + got + ' of ' + exp + ' copies arrived (' +
      fmt(exp > 0 ? (got / exp) * 100 : 0, 1) + ' %), delivery p50 ' + fmt(metric(summary, 'chat_delivery_ms', 'med')) +
      ' ms, p95 ' + fmt(metric(summary, 'chat_delivery_ms', 'p(95)')) + ' ms, send p95 ' +
      fmt(metric(summary, 'chat_post_ms', 'p(95)')) + ' ms',
  ];
  return writeSummary(summary, lines);
}
