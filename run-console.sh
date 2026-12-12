#!/usr/bin/env bash
set -e

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
cd "$SCRIPT_DIR/backend"
mvn exec:java -Dexec.mainClass="com.throttlix.server.ServerConsole"
