# Sends a signed test payment, like the mock provider would.
param(
    [Parameter(Mandatory)][string]$OrderId,
    [Parameter(Mandatory)][decimal]$Amount,
    [string]$EventId = "evt_$([guid]::NewGuid().ToString('N'))",
    [string]$Url = "http://localhost:8080"
)
if (-not $env:PAYMENT_WEBHOOK_SECRET) { throw "Set `$env:PAYMENT_WEBHOOK_SECRET first" }
$body = "{`"id`":`"$EventId`",`"type`":`"payment.succeeded`",`"data`":{`"order_id`":`"$OrderId`",`"amount`":$($Amount.ToString([cultureinfo]::InvariantCulture))}}"
$t = [DateTimeOffset]::UtcNow.ToUnixTimeSeconds()
$hmac = [System.Security.Cryptography.HMACSHA256]::new([Text.Encoding]::UTF8.GetBytes($env:PAYMENT_WEBHOOK_SECRET))
$sig = -join ($hmac.ComputeHash([Text.Encoding]::UTF8.GetBytes("$t.$body")) | ForEach-Object { $_.ToString('x2') })
Write-Host "Event id: $EventId"
Invoke-RestMethod -Method Post -Uri "$Url/api/payments/webhook" -ContentType "application/json" -Headers @{ "X-Signature" = "t=$t,v1=$sig" } -Body $body
