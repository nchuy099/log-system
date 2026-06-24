#!/usr/bin/env bash
set -euo pipefail

for port in 8081 8082 8083; do
  echo "instance on :$port"
  curl --silent --show-error "http://localhost:$port/stats"
  echo
done
