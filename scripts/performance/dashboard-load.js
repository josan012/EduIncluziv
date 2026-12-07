import http from 'k6/http';
import { check } from 'k6';

const baseUrl = __ENV.BASE_URL || 'http://localhost:8080';
const virtualUsers = Number(__ENV.VUS || 10);
const sessionCookies = (__ENV.SESSION_COOKIES || '').split(',').map((value) => value.trim()).filter(Boolean);
if (!Number.isInteger(virtualUsers) || virtualUsers < 1) throw new Error('VUS must be a positive integer.');
if (sessionCookies.length < virtualUsers) {
  throw new Error(`Provide at least ${virtualUsers} distinct authenticated session cookies in SESSION_COOKIES.`);
}

export const options = {
  summaryTrendStats: ['avg', 'min', 'med', 'max', 'p(90)', 'p(95)', 'p(99)'],
  scenarios: {
    ordinary_dashboard_reads: {
      executor: 'constant-vus',
      vus: virtualUsers,
      duration: __ENV.DURATION || '2m',
    },
  },
  thresholds: {
    http_req_duration: ['p(95)<2000'],
    http_req_failed: ['rate<0.01'],
  },
};

export default function () {
  const sessionCookie = sessionCookies[(__VU - 1) % sessionCookies.length];
  const response = http.get(`${baseUrl}/api/v1/dashboard`, {
    headers: { Cookie: sessionCookie, Accept: 'application/json' },
    tags: { operation: 'dashboard_read' },
  });
  check(response, {
    'dashboard is available to authenticated specialist': (r) => r.status === 200,
  });
}
