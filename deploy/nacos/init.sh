#!/bin/sh
set -eu

base=http://nacos:8848/nacos/v1
attempt=0
until curl -fsS --max-time 3 "$base/console/health/readiness" >/dev/null 2>&1; do
    attempt=$((attempt + 1))
    if [ "$attempt" -ge 150 ]; then
        echo 'Nacos readiness timed out' >&2
        exit 1
    fi
    sleep 2
done

for id in shared-jdbc.yaml shared-log.yaml shared-swagger.yaml shared-sentinel.yaml shared-feign.yaml shared-seata.yaml shared-amqp.yaml gateway-routes.json; do
    [ -s "/config/$id" ] || { echo "Missing Nacos config: $id" >&2; exit 1; }
    if [ "${NACOS_REPLACE_CONFIGS:-false}" != true ]; then
        status=$(curl -sS --max-time 10 -o /dev/null -w '%{http_code}' -G "$base/cs/configs" \
            --data-urlencode "dataId=$id" --data-urlencode 'group=DEFAULT_GROUP')
        case "$status" in
            200) echo "Kept existing $id"; continue ;;
            404) ;;
            *) echo "Unexpected Nacos status $status for $id" >&2; exit 1 ;;
        esac
    fi
    result=$(curl -fsS --max-time 15 -X POST "$base/cs/configs" \
        --data-urlencode "dataId=$id" --data-urlencode 'group=DEFAULT_GROUP' \
        --data-urlencode "type=${id##*.}" --data-urlencode "content@/config/$id")
    [ "$result" = true ] || { echo "Nacos rejected $id" >&2; exit 1; }
    echo "Published $id"
done
