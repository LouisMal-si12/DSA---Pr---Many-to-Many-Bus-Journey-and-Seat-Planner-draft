#!/usr/bin/env bash
# Mở giao diện đồ hoạ (Swing). Kịch bản mặc định: scenarios/demo_spec.txt
cd "$(dirname "$0")/.."
[ -d out ] || ./scripts/build.sh
java -cp out com.busplanner.gui.App "$@"
