$ErrorActionPreference = 'Stop'

Write-Host 'QueueForge verification workflow'
Write-Host '1. Ensure Java 21, Docker Engine, Node/npm, and (optionally) k6 are installed.'
Write-Host '2. Copy .env.example to .env and replace local placeholders.'
Write-Host '3. Run backend tests:'
Write-Host '   cd backend; mvn -B test'
Write-Host '4. Run frontend build:'
Write-Host '   cd frontend; npm ci; npm run build'
Write-Host '5. Validate Compose:'
docker compose config | Out-Null
docker compose --profile monitoring config | Out-Null
Write-Host '6. Start the core stack:'
Write-Host '   docker compose up --build'
Write-Host '7. Start monitoring when needed:'
Write-Host '   docker compose --profile monitoring up --build'
Write-Host '8. Run load tests only with a real local API key:'
Write-Host '   k6 run --env BASE_URL=http://localhost:8080 --env API_KEY=<api-key> scripts/load/k6/relay.js'
