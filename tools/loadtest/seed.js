// Creates (or reuses) the load-test accounts and some upcoming hangouts, then saves the accounts' tokens
// to TOKENS (JSON) for the other scenarios. Safe to run again: existing accounts only log in.
//   USERS  accounts to prepare (default 300)
//   ROOMS  "Load test hangout" rooms that should exist for browsing (default 40)
import http from 'k6/http';
import { fail } from 'k6';
import {
  BASE, PASSWORD, STUDENT_ID_PNG, data, errorCode, inChunks, jsonHeaders, params, requireOk,
  signupBody, startsAtInDays, userEmail, writeSummary,
} from './lib.js';

const USERS = parseInt(__ENV.USERS || '300', 10);
const ROOMS = parseInt(__ENV.ROOMS || '40', 10);
const CHUNK = 20;
const ROOM_TITLE = 'Load test hangout';

export const options = {
  vus: 1,
  iterations: 1,
  setupTimeout: '20m',
  batch: CHUNK,
  batchPerHost: CHUNK,
  summaryTrendStats: ['avg', 'med', 'p(95)', 'max', 'count'],
};

function login(emails) {
  return inChunks(emails, CHUNK, (email) => ({
    method: 'POST',
    url: BASE + '/api/v1/auth/login',
    body: JSON.stringify({ email: email, password: PASSWORD }),
    params: { headers: jsonHeaders(), tags: { step: 'login' } },
  }));
}

export function setup() {
  const ping = http.get(BASE + '/api/v1/ping');
  requireOk(ping, 'Server check (' + BASE + ')');

  const languages = data(http.get(BASE + '/api/v1/languages')) || [];
  if (languages.length === 0) fail('No languages on the server (migrations missing?)');
  const languageIds = languages.slice(0, 2).map((l) => l.id);

  const emails = [];
  for (let i = 0; i < USERS; i++) emails.push(userEmail(i));
  const tokens = {};
  const started = Date.now();

  // 1. Log in; accounts that do not exist yet sign up first.
  // Progress lines: BCrypt makes this the slow part (a few minutes on 2 cores the first time).
  console.log('Logging in ' + USERS + ' test accounts...');
  let missing = [];
  for (const r of login(emails)) {
    const d = data(r.res);
    if (r.res.status === 200 && d && d.accessToken) tokens[r.item] = d.accessToken;
    else missing.push(r.item);
  }
  let created = 0;
  if (missing.length > 0) {
    console.log('Signing up ' + missing.length + ' new test accounts...');
    for (const r of inChunks(missing, CHUNK, (email) => ({
      method: 'POST', url: BASE + '/api/v1/auth/signup', body: signupBody(email), params: { headers: jsonHeaders() },
    }))) {
      if (r.res.status === 201) created++;
      else if (r.res.status !== 409) fail('Sign-up of ' + r.item + ' failed: HTTP ' + r.res.status + ' ' + errorCode(r.res));
    }
    for (const r of login(missing)) {
      const d = data(r.res);
      if (r.res.status !== 200 || !d) {
        fail('Login of ' + r.item + ' failed: HTTP ' + r.res.status + ' ' + errorCode(r.res) +
          ' (an older test database with another password? run-loadtest.ps1 -Reset)');
      }
      tokens[r.item] = d.accessToken;
    }
  }

  // 2. Profile and student ID for accounts that do not have them yet.
  console.log('Accounts ready (' + created + ' new, ' + Math.round((Date.now() - started) / 1000) + ' s). Profiles and student IDs...');
  const users = [];
  const me = inChunks(emails, CHUNK, (email) => ({
    method: 'GET', url: BASE + '/api/v1/users/me', params: params(tokens[email]),
  }));
  const needProfile = [];
  const needId = [];
  for (const r of me) {
    const d = data(r.res);
    if (r.res.status !== 200 || !d) fail('GET /users/me for ' + r.item + ': HTTP ' + r.res.status);
    users.push({ email: r.item, userId: d.userId, token: tokens[r.item] });
    if (!d.profile) needProfile.push(r.item);
    if (!d.verified) needId.push(r.item);
  }
  for (const r of inChunks(needProfile, CHUNK, (email) => ({
    method: 'POST',
    url: BASE + '/api/v1/users/me/profile',
    body: JSON.stringify({
      name: 'Load Tester ' + email.slice(8, 12),
      nationality: ['KR', 'US', 'JP', 'CN', 'NO', 'IT'][parseInt(email.slice(8, 12), 10) % 6],
      major: 'Software',
      languageIds: languageIds,
    }),
    params: params(tokens[email]),
  }))) {
    if (r.res.status !== 201 && r.res.status !== 409) fail('Profile of ' + r.item + ': HTTP ' + r.res.status + ' ' + errorCode(r.res));
  }
  for (const r of inChunks(needId, CHUNK, (email) => ({
    method: 'POST',
    url: BASE + '/api/v1/student-verifications',
    body: { file: http.file(STUDENT_ID_PNG, 'student-id.png', 'image/png') },
    params: { headers: { Authorization: 'Bearer ' + tokens[email] } },
  }))) {
    if (r.res.status !== 201 && r.res.status !== 409) fail('Student ID of ' + r.item + ': HTTP ' + r.res.status + ' ' + errorCode(r.res));
  }
  if (needId.length > 0) {
    const check = data(http.get(BASE + '/api/v1/users/me', params(tokens[needId[0]])));
    if (!check || !check.verified) {
      fail('Student IDs are not approved right away. Start the server with STUDENT_VERIFICATION_AUTO_APPROVE=true.');
    }
  }

  // 3. Upcoming hangouts to browse (hosted by the first accounts).
  const categories = data(http.get(BASE + '/api/v1/room-categories', params(users[0].token))) || [];
  if (categories.length === 0) fail('No room categories on the server');
  const list = data(http.get(BASE + '/api/v1/rooms?size=100&q=' + encodeURIComponent(ROOM_TITLE), params(users[0].token)));
  const existing = list && list.items ? list.items.length : 0;
  let roomsCreated = 0;
  for (let i = existing; i < ROOMS; i++) {
    const host = users[i % users.length];
    const res = http.post(BASE + '/api/v1/rooms', JSON.stringify({
      title: ROOM_TITLE + ' ' + (i + 1),
      description: 'Created by the local load test.',
      categoryId: categories[i % categories.length].id,
      startsAt: startsAtInDays(20 + (i % 7)),
      location: 'Main gate',
      maxMembers: 30,
      mode: 'REAL_NAME',
      joinPolicy: 'OPEN',
      hostNickname: null,
    }), params(host.token));
    requireOk(res, 'Create room ' + (i + 1));
    roomsCreated++;
  }

  return {
    users: users,
    created: created,
    roomsCreated: roomsCreated,
    seconds: Math.round((Date.now() - started) / 100) / 10,
  };
}

export default function () {}

export function handleSummary(summary) {
  const s = summary.setup_data || {};
  const out = writeSummary(summary, [
    'seed: ' + (s.users ? s.users.length : 0) + ' accounts ready (' + (s.created || 0) + ' new), ' +
      (s.roomsCreated || 0) + ' rooms created, ' + (s.seconds || 0) + ' s',
  ]);
  if (__ENV.TOKENS && s.users) {
    out[__ENV.TOKENS] = JSON.stringify({ createdAt: new Date().toISOString(), base: BASE, users: s.users });
  }
  return out;
}
