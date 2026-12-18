#!/usr/bin/env bash
set -euo pipefail

DOCKER_BUILDKIT=1 docker build \
  -t herrcht-server:dev \
  .