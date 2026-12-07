#!/bin/bash
if [[ -z ${1:-} ]]; then
    echo "Use: $0 <topic>" >&2
    exit 1
fi

topic=$1
echo "topic: $topic"
cd kafka
docker compose down
TOPIC="$topic" docker compose up -d --build
exit 0

