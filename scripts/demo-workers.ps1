param(
    [string]$BaseUrl = 'http://localhost:8080'
)

$types = @('SEND_EMAIL', 'GENERATE_REPORT', 'PROCESS_PAYMENT')
for ($index = 1; $index -le 20; $index++) {
    $type = $types[($index - 1) % $types.Count]
    $payload = switch ($type) {
        'SEND_EMAIL' { @{ to = "demo-$index@example.com"; subject = "QueueForge job $index" } }
        'GENERATE_REPORT' { @{ report = "daily-$index" } }
        'PROCESS_PAYMENT' { @{ paymentReference = "demo-$index"; amount = 100 + $index } }
    }
    Invoke-RestMethod -Method Post -Uri "$BaseUrl/api/v1/jobs" -ContentType 'application/json' -Body (@{
        type = $type
        payload = $payload
    } | ConvertTo-Json -Depth 5) | Select-Object id,type,status
}

Write-Host "`nQueue statistics:" -ForegroundColor Cyan
Invoke-RestMethod -Uri "$BaseUrl/api/v1/queue/stats" | ConvertTo-Json

Write-Host "`nWorkers:" -ForegroundColor Cyan
Invoke-RestMethod -Uri "$BaseUrl/api/v1/workers" | ConvertTo-Json
