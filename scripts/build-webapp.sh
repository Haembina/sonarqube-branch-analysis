#!/usr/bin/env bash
# Copyright (C) 2026 Haembina
# SPDX-License-Identifier: LGPL-3.0-or-later
set -euo pipefail

root=$(CDPATH='' cd -- "$(dirname "$0")/.." && pwd)
cd "${root}"

export NX_DAEMON=false

bash scripts/fetch-webapp.sh
(cd sonarqube-webapp && "${root}/node_modules/.bin/corepack" yarn nx run sq-server:build)
