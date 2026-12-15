import http from 'k6/http'
import { check, sleep } from 'k6'

const base = __ENV.BASE_URL || 'http://localhost:8080'
const apiKey = __ENV.API_KEY || 'replace-with-api-key'
const headers = { 'Content-Type': 'application/json', 'X-API-Key': apiKey }

export const options = {
  scenarios: {
    submissions: { executor: 'ramping-vus', startVUs: 1, stages: [{ duration: '10s', target: 10 }, { duration: '30s', target: 10 }, { duration: '10s', target: 0 }], exec: 'submit' },
    rate_limit: { executor: 'constant-vus', vus: 2, duration: '20s', startTime: '55s', exec: 'rateLimit' }
  },
  thresholds: { http_req_failed: ['rate<0.10'], http_req_duration: ['p(95)<1000'] }
}

export function submit() {
  const key = `load-${__VU}-${__ITER}`
  const response = http.post(`${base}/api/v1/jobs`, JSON.stringify({ type: 'GENERATE_REPORT', payload: { loadKey: key } }), { headers: { ...headers, 'Idempotency-Key': key } })
  check(response, { 'job accepted or replayed': r => r.status === 202 || r.status === 200 })
  sleep(0.1)
}

export function rateLimit() {
  const response = http.get(`${base}/api/v1/metrics`, { headers })
  check(response, { 'rate limit response is deliberate': r => r.status === 200 || r.status === 429 })
  sleep(0.1)
}
