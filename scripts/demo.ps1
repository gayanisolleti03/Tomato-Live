# Runs one order from creation to delivery, so tracking can be watched live.
param([string]$Url = "http://localhost:8080")
$ErrorActionPreference = "Stop"
$step = "start"

function Call($method, $path, $token, $body, $extra = @{}) {
    $headers = @{} + $extra
    if ($token) { $headers["Authorization"] = "Bearer $token" }
    $req = @{ Method = $method; Uri = "$Url$path"; Headers = $headers }
    if ($body) { $req.Body = ($body | ConvertTo-Json -Depth 5); $req.ContentType = "application/json" }
    Invoke-RestMethod @req
}

try {
    $step = "create test users"
    $here = @{ lat = 17.385; lng = 78.4867 }
    $users = Call Post "/api/eval/actors" $null @{ riders = 1; restaurants = 1; customers = 1; near = $here; rider_capacity = 2 }
    $customer = $users.customers[0]; $restaurant = $users.restaurants[0]; $rider = $users.riders[0]

    $step = "create order"
    $order = Call Post "/api/orders" $customer.token @{ restaurant_id = $restaurant.id; items = @(@{ name = "Biryani"; quantity = 2; price = 250 }); delivery_location = @{ lat = 17.40; lng = 78.50 } } @{ "Idempotency-Key" = [guid]::NewGuid().ToString() }
    Write-Host "1. Order created: $($order.id)"

    $step = "pay"
    & "$PSScriptRoot\pay.ps1" -OrderId $order.id -Amount 500 -Url $Url | Out-Null
    Write-Host "2. Paid"

    $step = "restaurant accepts and finishes cooking"
    Call Post "/api/orders/$($order.id)/status" $restaurant.token @{ status = "ACCEPTED" } | Out-Null
    Call Post "/api/riders/$($rider.id)/location" $rider.token $here | Out-Null
    Call Post "/api/orders/$($order.id)/status" $restaurant.token @{ status = "READY" } | Out-Null
    Write-Host "3. Order is READY"

    $step = "wait for offer"
    $offer = $null
    for ($i = 0; $i -lt 20 -and -not $offer; $i++) {
        Start-Sleep -Milliseconds 500
        $offer = (Call Get "/api/riders/$($rider.id)/offers" $rider.token).offers | Where-Object { $_.order_id -eq $order.id }
    }
    if (-not $offer) { throw "No offer arrived within 10 seconds" }
    Call Post "/api/riders/$($rider.id)/offers/$($offer.offer_id)/accept" $rider.token | Out-Null
    Write-Host "4. Rider accepted" -ForegroundColor Green

    $watch = "curl.exe -N -H `"Authorization: Bearer $($customer.token)`" $Url/api/orders/$($order.id)/track"
    Set-Clipboard -Value $watch
    Write-Host "`nThe tracking command is copied. Paste it in ANOTHER terminal, then press Enter here." -ForegroundColor Yellow
    Read-Host | Out-Null

    $step = "ride"
    Call Post "/api/orders/$($order.id)/status" $rider.token @{ status = "PICKED_UP" } | Out-Null
    for ($i = 1; $i -le 10; $i++) {
        $pos = @{ lat = 17.385 + 0.0015 * $i; lng = 78.4867 + 0.00133 * $i }
        Call Post "/api/riders/$($rider.id)/location" $rider.token $pos | Out-Null
        Write-Host "   rider moved ($i of 10)"
        Start-Sleep -Seconds 2
    }
    Call Post "/api/orders/$($order.id)/status" $rider.token @{ status = "DELIVERED" } | Out-Null
    Write-Host "5. SUCCESS: delivered" -ForegroundColor Green
}
catch {
    Write-Host "FAILED at: $step" -ForegroundColor Red
    Write-Host $_.Exception.Message
    Write-Host $_.ErrorDetails.Message
}
