# QueueForge API examples

Replace BASE_URL, API_KEY, JOB_ID, ENDPOINT_ID, DELIVERY_ID, and KEY_ID with local values. Business endpoints use X-API-Key; raw keys are returned only when created.

## Bootstrap a local tenant

~~~powershell
curl.exe -X POST BASE_URL/api/v1/bootstrap `
  -H "Content-Type: application/json" `
  -H "X-Bootstrap-Token: BOOTSTRAP_TOKEN" `
  -d '{"tenantName":"local-demo"}'
~~~

The response contains the one-time apiKey.rawKey value. Do not commit it.

## Create an API key

~~~powershell
curl.exe -X POST BASE_URL/api/v1/api-keys `
  -H "X-API-Key: API_KEY" -H "Content-Type: application/json" `
  -d '{"name":"demo-client"}'
~~~

## Submit an asynchronous job

~~~powershell
curl.exe -X POST BASE_URL/api/v1/jobs `
  -H "X-API-Key: API_KEY" -H "Content-Type: application/json" `
  -d '{"type":"SEND_EMAIL","payload":{"to":"demo@example.com"},"maxAttempts":5}'
~~~

The response is 202 Accepted; execution happens outside the request thread.

## Submit idempotently and repeat

~~~powershell
curl.exe -X POST BASE_URL/api/v1/jobs `
  -H "X-API-Key: API_KEY" -H "Idempotency-Key: demo-order-001" `
  -H "Content-Type: application/json" `
  -d '{"type":"GENERATE_REPORT","payload":{"report":"daily"}}'

curl.exe -i -X POST BASE_URL/api/v1/jobs `
  -H "X-API-Key: API_KEY" -H "Idempotency-Key: demo-order-001" `
  -H "Content-Type: application/json" `
  -d '{"type":"GENERATE_REPORT","payload":{"report":"daily"}}'
~~~

The second identical request returns the original job with Idempotent-Replay: true. Reusing the key with a different payload returns 409 Conflict.

## Inspect jobs, attempts, queue, and workers

~~~powershell
curl.exe -H "X-API-Key: API_KEY" "BASE_URL/api/v1/jobs?page=0&size=20"
curl.exe -H "X-API-Key: API_KEY" BASE_URL/api/v1/jobs/JOB_ID
curl.exe -H "X-API-Key: API_KEY" BASE_URL/api/v1/jobs/JOB_ID/attempts
curl.exe -H "X-API-Key: API_KEY" BASE_URL/api/v1/queue/stats
curl.exe -H "X-API-Key: API_KEY" BASE_URL/api/v1/workers
~~~

## DLQ listing and replay

~~~powershell
curl.exe -H "X-API-Key: API_KEY" BASE_URL/api/v1/dlq
curl.exe -X POST -H "X-API-Key: API_KEY" BASE_URL/api/v1/dlq/JOB_ID/replay
~~~

## Webhook endpoint and delivery history

~~~powershell
curl.exe -X POST BASE_URL/api/v1/webhooks `
  -H "X-API-Key: API_KEY" -H "Content-Type: application/json" `
  -d '{"name":"local-receiver","targetUrl":"http://host.docker.internal:9000/webhook","secret":"LOCAL_SECRET","subscribedEvents":["job.completed"],"active":true,"maxAttempts":5}'

curl.exe -H "X-API-Key: API_KEY" BASE_URL/api/v1/webhooks/ENDPOINT_ID/deliveries
curl.exe -X POST -H "X-API-Key: API_KEY" BASE_URL/api/v1/webhooks/ENDPOINT_ID/test
curl.exe -X POST -H "X-API-Key: API_KEY" BASE_URL/api/v1/webhooks/ENDPOINT_ID/deliveries/DELIVERY_ID/replay
~~~

Use a local receiver only. SSRF validation may reject destinations that resolve to private or loopback addresses, depending on runtime network.

## API-key listing and revocation

~~~powershell
curl.exe -H "X-API-Key: API_KEY" BASE_URL/api/v1/api-keys
curl.exe -X DELETE -H "X-API-Key: API_KEY" BASE_URL/api/v1/api-keys/KEY_ID
~~~

## Rate-limit handling

Responses include X-RateLimit-Limit, X-RateLimit-Remaining, and X-RateLimit-Reset. A rejected request returns 429 Too Many Requests and may include Retry-After.

~~~powershell
curl.exe -i -H "X-API-Key: API_KEY" BASE_URL/api/v1/jobs
~~~

Do not retry immediately or indefinitely; wait for the advertised interval.

## Operational endpoints

~~~powershell
curl.exe BASE_URL/actuator/health
curl.exe BASE_URL/actuator/health/readiness
curl.exe -H "X-API-Key: API_KEY" BASE_URL/api/v1/metrics
~~~

