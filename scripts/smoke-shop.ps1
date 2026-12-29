# Run only on the dedicated shop-phase2 Compose stack. Creates one synthetic COD order.
$ErrorActionPreference = 'Stop'
$port = if ($env:SHOP_HTTP_PORT) { [int]$env:SHOP_HTTP_PORT } else { 18091 }
$base = "http://127.0.0.1:$port/api"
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
    $rows = Invoke-ShopSql "SELECT count(*) FROM notification n JOIN outbox o ON n.event_id=o.event_id WHERE o.order_id=$id AND o.state='DONE' AND n.event_type='OrderConfirmed' AND n.state='READY';"
    if ($rows -eq 1) { Write-Output 'COD, duplicate key, cache refresh and one queued notification verified'; exit 0 }
    Start-Sleep -Seconds 2
}
throw 'Notification was not queued'
