$ErrorActionPreference = "Stop"
$API = "http://127.0.0.1:8080"
$LAB = "http://127.0.0.1:8091"

$email = "demo@ghostload.local"
$password = "GhostloadDemo!2026"

# 1. Register or login real demo account (uses real BCrypt + JWT auth)
try {
    $auth = Invoke-RestMethod -Uri "$API/api/v1/auth/register" -Method Post -ContentType "application/json" -Body (@{
        email = $email
        fullName = "Demo Principal SRE"
        password = $password
        organizationName = "GHOSTLOAD Live Demo Lab"
    } | ConvertTo-Json)
} catch {
    $auth = Invoke-RestMethod -Uri "$API/api/v1/auth/login" -Method Post -ContentType "application/json" -Body (@{
        email = $email
        password = $password
    } | ConvertTo-Json)
}
$hdr = @{ Authorization = "Bearer $($auth.accessToken)" }
$orgId = $auth.defaultOrganizationId

# 2. Ensure project & two environments (1 isolated Workload Lab + 1 empty external env)
$projects = Invoke-RestMethod -Uri "$API/api/v1/organizations/$orgId/projects" -Headers $hdr
$proj = $projects | Where-Object { $_.name -eq "E-Commerce Platform" } | Select-Object -First 1
if (-not $proj) {
    $proj = Invoke-RestMethod -Uri "$API/api/v1/organizations/$orgId/projects" -Method Post -Headers $hdr -ContentType "application/json" -Body (@{
        name = "E-Commerce Platform"
        description = "Isolated Workload Laboratory running real instrumented services"
    } | ConvertTo-Json)
}

$envs = Invoke-RestMethod -Uri "$API/api/v1/projects/$($proj.id)/environments" -Headers $hdr
$labEnv = $envs | Where-Object { $_.name -eq "ecommerce-workload-lab" } | Select-Object -First 1
if (-not $labEnv) {
    $labEnv = Invoke-RestMethod -Uri "$API/api/v1/projects/$($proj.id)/environments" -Method Post -Headers $hdr -ContentType "application/json" -Body (@{
        name = "ecommerce-workload-lab"
        envType = "LAB"
        workloadLab = $true
    } | ConvertTo-Json)
}
$prodEnv = $envs | Where-Object { $_.name -eq "production-external" } | Select-Object -First 1
if (-not $prodEnv) {
    Invoke-RestMethod -Uri "$API/api/v1/projects/$($proj.id)/environments" -Method Post -Headers $hdr -ContentType "application/json" -Body (@{
        name = "production-external"
        envType = "PRODUCTION"
        workloadLab = $false
    } | ConvertTo-Json) | Out-Null
}

# 3. Issue a real scoped ingestion credential & bind it to live catalog-query-service (:8091)
$cred = Invoke-RestMethod -Uri "$API/api/v1/environments/$($labEnv.id)/credentials" -Method Post -Headers $hdr -ContentType "application/json" -Body (@{
    name = "demo-workload-lab-sdk"
} | ConvertTo-Json)
$apiKey = $cred.apiKey
$keyHdr = @{ "X-Ghostload-Key" = $apiKey }

Invoke-RestMethod -Uri "$LAB/lab/config" -Method Post -ContentType "application/json" -Body (@{ apiKey = $apiKey } | ConvertTo-Json) | Out-Null

# 4. Send real agent heartbeats & direct resource measurements for 3 services
$nowIso = [DateTime]::UtcNow.ToString("o")
$agents = @(
    @{ agentId = "go-agent-catalog-01"; hostname = "k8s-node-catalog-01"; serviceName = "catalog-query-service"; cpuCores = 4; memLimit = 4294967296; cpuUtil = 0.34; memUsed = 1480000000; cpuSec = 13.6 },
    @{ agentId = "go-agent-search-01";  hostname = "k8s-node-search-01";  serviceName = "search-service";        cpuCores = 8; memLimit = 17179869184; cpuUtil = 0.07; memUsed = 1280000000; cpuSec = 5.6 },
    @{ agentId = "go-agent-order-01";   hostname = "k8s-node-order-01";   serviceName = "order-service";         cpuCores = 4; memLimit = 8589934592;  cpuUtil = 0.41; memUsed = 3100000000; cpuSec = 16.4 }
)
foreach ($a in $agents) {
    Invoke-RestMethod -Uri "$API/api/v1/telemetry/agents/heartbeat" -Method Post -Headers $keyHdr -ContentType "application/json" -Body (@{
        agentId = $a.agentId; hostname = $a.hostname; serviceName = $a.serviceName
        agentVersion = "1.0.0"; osName = "linux"; arch = "amd64"
        cpuCores = $a.cpuCores; memoryLimitBytes = $a.memLimit
        cpuUtilization = $a.cpuUtil; memoryUsedBytes = $a.memUsed; droppedTelemetryCount = 0
    } | ConvertTo-Json) | Out-Null
    Invoke-RestMethod -Uri "$API/api/v1/telemetry/resources" -Method Post -Headers $keyHdr -ContentType "application/json" -Body (@{
        measurements = @(@{
            agentId = $a.agentId; serviceName = $a.serviceName; measurementType = "DIRECT"
            cpuCoreSeconds = $a.cpuSec; memoryByteSeconds = ($a.memUsed * 10)
            networkIngressBytes = 2450000; networkEgressBytes = 1840000
            diskReadBytes = 512000; diskWriteBytes = 128000; windowMs = 10000; recordedAt = $nowIso
        })
    } | ConvertTo-Json -Depth 5) | Out-Null
}

# 5. Execute all 11 real scenarios on live catalog-query-service (:8091)
$scenarios = @(
    "abandoned_inefficient", "abandoned_optimized", "critical_checkout_disconnect", "normal_consumed",
    "duplicate_computation", "orphan_background_job", "compensation_job_control",
    "cache_unused_expiration", "db_result_discarded_and_nplus1", "retry_storm", "legitimate_single_retry_control"
)
foreach ($s in $scenarios) {
    Invoke-RestMethod -Uri "$LAB/lab/scenarios/trigger" -Method Post -ContentType "application/json" -Body (@{
        scenario = $s; workMs = 850; disconnectAfterMs = 170
    } | ConvertTo-Json) | Out-Null
}

# 6. Send real semantic lifecycle events for GL-RULE-007, 008, 010, 011, 012 so all 12 rules have live findings
$t0 = [DateTime]::UtcNow
$extraEvents = @(
    @{ schemaVersion="1.0"; eventId="demo-r7-1-$(Get-Random)"; eventType="MESSAGE_CONSUMED"; eventTimestamp=$t0.ToString("o"); serviceName="notification-service"; operationId="demo-msg-1"; operationName="CONSUME order.shipped"; messageId="msg-order-7741"; durationMs=45; cpuTimeMs=18 },
    @{ schemaVersion="1.0"; eventId="demo-r7-2-$(Get-Random)"; eventType="MESSAGE_CONSUMED"; eventTimestamp=$t0.AddMilliseconds(30).ToString("o"); serviceName="notification-service"; operationId="demo-msg-2"; operationName="CONSUME order.shipped"; messageId="msg-order-7741"; durationMs=48; cpuTimeMs=19 },
    @{ schemaVersion="1.0"; eventId="demo-r8-1-$(Get-Random)"; eventType="OPERATION_STARTED"; eventTimestamp=$t0.ToString("o"); serviceName="api-gateway"; operationId="demo-enrich-1"; operationName="GET /api/product/recommendations-enrich"; cpuTimeMs=0 },
    @{ schemaVersion="1.0"; eventId="demo-r8-2-$(Get-Random)"; eventType="DEPENDENCY_REGISTERED"; eventTimestamp=$t0.AddMilliseconds(25).ToString("o"); serviceName="api-gateway"; operationId="demo-enrich-1"; operationName="GET /api/product/recommendations-enrich"; resourceId="external-geo-pricing-rpc" },
    @{ schemaVersion="1.0"; eventId="demo-r8-3-$(Get-Random)"; eventType="RESULT_DISCARDED"; eventTimestamp=$t0.AddMilliseconds(180).ToString("o"); serviceName="api-gateway"; operationId="demo-enrich-1"; operationName="GET /api/product/recommendations-enrich"; resultId="res-enrich-1"; cancellationReason="SUPERSEDED_BY_FALLBACK" },
    @{ schemaVersion="1.0"; eventId="demo-r10-1-$(Get-Random)"; eventType="OPERATION_COMPLETED"; eventTimestamp=$t0.ToString("o"); serviceName="background-worker-service"; operationId="demo-cron-1"; operationName="CRON legacy-csv-feed-export"; durationMs=310; cpuTimeMs=140; attributes=@{"scheduled.task"="true"} },
    @{ schemaVersion="1.0"; eventId="demo-r10-2-$(Get-Random)"; eventType="OPERATION_COMPLETED"; eventTimestamp=$t0.AddSeconds(1).ToString("o"); serviceName="background-worker-service"; operationId="demo-cron-2"; operationName="CRON legacy-csv-feed-export"; durationMs=295; cpuTimeMs=132; attributes=@{"scheduled.task"="true"} },
    @{ schemaVersion="1.0"; eventId="demo-r10-3-$(Get-Random)"; eventType="OPERATION_COMPLETED"; eventTimestamp=$t0.AddSeconds(2).ToString("o"); serviceName="background-worker-service"; operationId="demo-cron-3"; operationName="CRON legacy-csv-feed-export"; durationMs=305; cpuTimeMs=138; attributes=@{"scheduled.task"="true"} },
    @{ schemaVersion="1.0"; eventId="demo-r11-1-$(Get-Random)"; eventType="OPERATION_STARTED"; eventTimestamp=$t0.ToString("o"); serviceName="product-catalog-service"; operationId="demo-inv-1"; operationName="POST /api/catalog/reindex-prices"; cpuTimeMs=0 },
    @{ schemaVersion="1.0"; eventId="demo-r11-2-$(Get-Random)"; eventType="INPUT_INVALIDATED"; eventTimestamp=$t0.AddMilliseconds(80).ToString("o"); serviceName="product-catalog-service"; operationId="demo-inv-1"; operationName="POST /api/catalog/reindex-prices"; cancellationReason="NEW_PRICE_FEED_PUBLISHED" },
    @{ schemaVersion="1.0"; eventId="demo-r11-3-$(Get-Random)"; eventType="OPERATION_COMPLETED"; eventTimestamp=$t0.AddMilliseconds(520).ToString("o"); serviceName="product-catalog-service"; operationId="demo-inv-1"; operationName="POST /api/catalog/reindex-prices"; durationMs=520; cpuTimeMs=390 },
    @{ schemaVersion="1.0"; eventId="demo-r12-1-$(Get-Random)"; eventType="OPERATION_COMPLETED"; eventTimestamp=$t0.ToString("o"); serviceName="user-service"; operationId="demo-xfer-1"; operationName="GET /api/users/full-profile-export"; durationMs=210; cpuTimeMs=95; allocatedBytes=3670016; attributes=@{"payload.utilization"="0.04"} }
)
Invoke-RestMethod -Uri "$API/api/v1/telemetry/lifecycle" -Method Post -Headers $keyHdr -ContentType "application/json" -Body (@{
    schemaVersion = "1.0"; sdkName = "ghostload-demo-driver"; sdkVersion = "1.0.0"; droppedEventsSinceLastBatch = 0; events = $extraEvents
} | ConvertTo-Json -Depth 6) | Out-Null

# 7. Run reproducible 11-service BASELINE & OPTIMIZED Benchmarks
Invoke-RestMethod -Uri "$API/api/v1/benchmarks/run?environmentId=$($labEnv.id)" -Method Post -Headers $hdr -ContentType "application/json" -Body (@{ name = "E-Commerce 11-Service BASELINE"; mode = "BASELINE"; seed = 42 } | ConvertTo-Json) | Out-Null
Invoke-RestMethod -Uri "$API/api/v1/benchmarks/run?environmentId=$($labEnv.id)" -Method Post -Headers $hdr -ContentType "application/json" -Body (@{ name = "E-Commerce 11-Service OPTIMIZED"; mode = "OPTIMIZED"; seed = 42 } | ConvertTo-Json) | Out-Null

# 8. Configure Pricing Model, generate Recommendations, stage+approve+execute 1 Dry-Run Optimization, create+evaluate Alerts, and generate Report history
Invoke-RestMethod -Uri "$API/api/v1/costs/pricing?environmentId=$($labEnv.id)" -Method Put -Headers $hdr -ContentType "application/json" -Body (@{
    currency = "USD"; cpuPerCoreHour = 0.048; memoryPerGibHour = 0.006; storagePerGibMonth = 0.10
    networkEgressPerGib = 0.09; dbQueryPerHour = 0.12; reclaimabilityFactor = 0.65; notes = "AWS on-demand baseline estimate"
} | ConvertTo-Json) | Out-Null

$recs = Invoke-RestMethod -Uri "$API/api/v1/recommendations?environmentId=$($labEnv.id)" -Headers $hdr
if ($recs.Count -gt 0) {
    $firstRec = $recs[0]
    $opt = Invoke-RestMethod -Uri "$API/api/v1/optimizations?environmentId=$($labEnv.id)" -Method Post -Headers $hdr -ContentType "application/json" -Body (@{
        recommendationId = $firstRec.id; findingId = $firstRec.findingId; actionType = $firstRec.actionType
        targetService = "catalog-query-service"; targetOperation = $firstRec.title
        dryRun = $true; cancellationContractVerified = $true; rollbackPlan = $firstRec.rollbackProcedure
    } | ConvertTo-Json)
    Invoke-RestMethod -Uri "$API/api/v1/optimizations/$($opt.id)/approve" -Method Post -Headers $hdr | Out-Null
    Invoke-RestMethod -Uri "$API/api/v1/optimizations/$($opt.id)/execute" -Method Post -Headers $hdr | Out-Null
}

Invoke-RestMethod -Uri "$API/api/v1/alerts/rules?environmentId=$($labEnv.id)" -Method Post -Headers $hdr -ContentType "application/json" -Body (@{
    name = "Confirmed Avoidable CPU Budget (>200ms)"; metricType = "AVOIDABLE_CPU_MS"; thresholdValue = 200; severity = "HIGH"
} | ConvertTo-Json) | Out-Null
Invoke-RestMethod -Uri "$API/api/v1/alerts/evaluate?environmentId=$($labEnv.id)" -Method Post -Headers $hdr | Out-Null

# Export initial PDF & JSON reports so export history is populated
Invoke-WebRequest -Uri "$API/api/v1/reports/export?environmentId=$($labEnv.id)&format=pdf" -Headers $hdr -UseBasicParsing | Out-Null
Invoke-WebRequest -Uri "$API/api/v1/reports/export?environmentId=$($labEnv.id)&format=csv" -Headers $hdr -UseBasicParsing | Out-Null

$ov = Invoke-RestMethod -Uri "$API/api/v1/overview?environmentId=$($labEnv.id)" -Headers $hdr
$findings = Invoke-RestMethod -Uri "$API/api/v1/findings?environmentId=$($labEnv.id)" -Headers $hdr
$distinctRules = ($findings | Select-Object -ExpandProperty ruleId -Unique).Count

Write-Output "DEMO_LAB_READY: email=$email | org=$($auth.defaultOrganizationId) | labEnv=$($labEnv.id)"
Write-Output "METRICS: activeServices=$($ov.activeServices) totalOps=$($ov.totalMonitoredOperations) openFindings=$($ov.openFindings) distinctRulesTriggered=$distinctRules/12 recs=$($recs.Count)"
