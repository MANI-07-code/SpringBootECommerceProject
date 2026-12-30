#!/bin/bash
# MySQL initialization runs only on a new Compose volume.
(
    set -eu
    [[ "$SHOP_RUNTIME_PASSWORD" =~ ^[a-f0-9]{32}$ ]] || exit 1
    MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql --protocol=socket -uroot <<SQL
CREATE USER 'shop_runtime'@'%' IDENTIFIED BY '$SHOP_RUNTIME_PASSWORD' REQUIRE SSL;
GRANT SELECT, INSERT, UPDATE, DELETE ON \`shop\_app\`.* TO 'shop_runtime'@'%';
SQL
)
