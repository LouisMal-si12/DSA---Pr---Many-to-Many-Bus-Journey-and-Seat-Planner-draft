#!/usr/bin/env bash
# Chạy 3 kịch bản demo trên console (đề A18, tranh chấp ghế, chuyển tuyến + sự cố).
cd "$(dirname "$0")/.."
./scripts/build.sh >/dev/null
java -cp out com.busplanner.app.DemoMain "$@"
