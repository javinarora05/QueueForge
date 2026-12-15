import axios from 'axios'

const client = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080',
  timeout: 10000
})

export function setApiKey(key) {
  if (key) client.defaults.headers.common['X-API-Key'] = key
  else delete client.defaults.headers.common['X-API-Key']
}

export function rateLimitHeaders(response) {
  return {
    limit: response?.headers?.['x-ratelimit-limit'],
    remaining: response?.headers?.['x-ratelimit-remaining'],
    reset: response?.headers?.['x-ratelimit-reset']
  }
}

export const api = {
  listKeys: () => client.get('/api/v1/api-keys'),
  createKey: (body) => client.post('/api/v1/api-keys', body),
  revokeKey: (id) => client.delete(`/api/v1/api-keys/${id}`),
  listWebhooks: () => client.get('/api/v1/webhooks'),
  createWebhook: (body) => client.post('/api/v1/webhooks', body),
  disableWebhook: (id) => client.delete(`/api/v1/webhooks/${id}`),
  testWebhook: (id) => client.post(`/api/v1/webhooks/${id}/test`),
  listDeliveries: (id) => client.get(`/api/v1/webhooks/${id}/deliveries`),
  metrics: () => client.get('/api/v1/metrics'),
  queueStats: () => client.get('/api/v1/queue/stats'),
  workers: () => client.get('/api/v1/workers')
}

export default client
