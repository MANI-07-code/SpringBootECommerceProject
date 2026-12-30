# Run only on the dedicated shop-phase3 Compose stack. Creates one synthetic COD order.
$ErrorActionPreference = 'Stop'
$port = if ($env:SHOP_HTTP_PORT) { [int]$env:SHOP_HTTP_PORT } else { 18094 }
$base = "http://127.0.0.1:$port/api"
if ($port -ne 18094 -or $env:COMPOSE_PROJECT_NAME -notin @('shop-phase3','shop-phase3b')) { throw 'Use only the Phase 3 Compose project' }
$session = New-Object Microsoft.PowerShell.Commands.WebRequestSession
$name = 'it' + [guid]::NewGuid().ToString('N').Substring(0,10)
function Invoke-ShopSql([string]$statement) {
    $result = $statement | docker compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_PASSWORD" mysql -u shop_it -N -B shop_app'
    if ($LASTEXITCODE) { throw 'Fixture query failed' }
    return $result
}
function Invoke-ShopPost([string]$path,$body) {
    $csrf = Invoke-RestMethod "$base/auth/csrf" -WebSession $session
    $headers = @{ 'Idempotency-Key' = $name }
    $headers[$csrf.header] = $csrf.token
    Invoke-RestMethod "$base/$path" -WebSession $session -Headers $headers -ContentType application/json -Method Post -Body ($body | ConvertTo-Json)
}
$account = @{ username=$name; email="$name@example.org"; password=[guid]::NewGuid().ToString('N') }
Invoke-ShopPost 'auth/signup' $account | Out-Null
Invoke-ShopPost 'auth/signin' $account | Out-Null
$address = Invoke-ShopPost 'addresses' @{street='South Street';building='Block A';city='Trichy';state='Tamil Nadu';country='India';pincode='620001'}
$product = [long](Invoke-ShopSql @"
INSERT INTO category(category_name) VALUES ('$name');
INSERT INTO products(product_name,description,price,special_price,quantity,discount,category_id)
 VALUES ('Notebook','Test product',199.99,179.99,1,10,LAST_INSERT_ID());
SELECT LAST_INSERT_ID();
"@)
$before = Invoke-RestMethod "$base/public/products/$product"
if ($before.quantity -ne 1) { throw 'Expected one unit' }
Invoke-ShopPost "carts/products/$product/quantity/1" @{} | Out-Null
$order = Invoke-ShopPost 'order/users/payments/COD' @{addressId=$address.addressId}
$again = Invoke-ShopPost 'order/users/payments/COD' @{addressId=$address.addressId}
if ($order.orderStatus -ne 'CONFIRMED' -or $order.orderId -ne $again.orderId) { throw 'Unexpected checkout state' }
$after = Invoke-RestMethod "$base/public/products/$product"
if ($after.quantity -ne 0) { throw 'Unexpected cached stock' }
$id = [long]$order.orderId
for ($i=0; $i -lt 30; $i++) {
    $rows = Invoke-ShopSql "SELECT count(*) FROM notification n JOIN outbox o ON n.event_id=o.event_id JOIN processed_event p ON p.event_id=o.event_id WHERE o.order_id=$id AND o.state='DONE' AND n.event_type='OrderConfirmed' AND n.state='READY';"
    if ($rows -eq 1) { break }
    Start-Sleep -Seconds 2
}
if ($rows -ne 1) { throw 'Notification was not queued' }
$details = Invoke-RestMethod "$base/orders/$id" -WebSession $session
if ($details.totalAmount -ne 179.99 -or $details.payment.status -ne 'DUE') { throw 'Incorrect COD amount or status' }
if ((Invoke-ShopSql "SELECT count(*) FROM orders WHERE request_key='$name'") -ne 1) { throw 'Duplicate order' }
"Order $id confirmed, one reservation, Kafka processing and one queued notification verified"
$cancelled = Invoke-ShopPost "orders/$id/cancel" @{}
if ($cancelled.orderStatus -ne 'CANCELLED' -or $cancelled.payment.status -ne 'VOID') { throw 'COD cancellation failed' }
if ((Invoke-RestMethod "$base/public/products/$product").quantity -ne 1) { throw 'Inventory not restored' }
Invoke-ShopPost 'auth/signout' @{} | Out-Null
if ((Invoke-WebRequest "$base/orders" -WebSession $session -SkipHttpErrorCheck).StatusCode -ne 401) { throw 'Logout failed' }
'Cancellation, inventory restoration and logout verified'
docker compose --profile app restart app
if ($LASTEXITCODE) { throw 'Restart failed' }
for ($i=0; $i -lt 90; $i++) {
    try {
        if ((Invoke-RestMethod "http://127.0.0.1:$port/actuator/health" -TimeoutSec 3).status -eq 'UP') { break }
    } catch { }
    Start-Sleep -Seconds 2
}
if ($i -eq 90) { throw 'Health failed after restart' }
$session = New-Object Microsoft.PowerShell.Commands.WebRequestSession
Invoke-ShopPost 'auth/signin' $account | Out-Null
$history = @(Invoke-RestMethod "$base/orders" -WebSession $session | ForEach-Object { $_ } | Where-Object { $_.orderId -eq $id })
if ($history.Count -ne 1 -or $history[0].orderStatus -ne 'CANCELLED' -or
    $history[0].totalAmount -ne 179.99 -or (Invoke-RestMethod "$base/public/products/$product").quantity -ne 1) {
    throw 'Order or inventory changed across restart'
}
Invoke-ShopPost 'auth/signout' @{} | Out-Null
'Fresh login, order and inventory survived restart'
