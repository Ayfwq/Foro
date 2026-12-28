#!/bin/sh
(
set -eu

# The MySQL entrypoint starts a temporary socket-only server during initialization.
for database in user item cart trade pay; do
    if [ ! -s "/seed/foro-$database.sql" ]; then
        echo "Missing seed file: foro-$database.sql" >&2
        exit 1
    fi
done

export MYSQL_PWD="$MYSQL_ROOT_PASSWORD"
for database in user item cart trade pay; do
    mysql --user=root --default-character-set=utf8mb4 < "/seed/foro-$database.sql"
done
mysql --user=root < /foro/mysql/00-seata-undo-log.sql
mysql --user=root < /foro/mysql/01-seckill-stock.sql

# MYSQL_USER/MYSQL_PASSWORD create the account before this script runs.
mysql --user=root <<'SQL'
GRANT SELECT, INSERT, UPDATE, DELETE ON `foro-user`.* TO 'foro'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `foro-item`.* TO 'foro'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `foro-cart`.* TO 'foro'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `foro-trade`.* TO 'foro'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `foro-pay`.* TO 'foro'@'%';
SQL
)
