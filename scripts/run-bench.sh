#!/usr/bin/env bash
# Chạy benchmark, ghi kết quả vào bench/results.md. Thêm --quick để chạy nhanh.
cd "$(dirname "$0")/.."
./scripts/build.sh >/dev/null
java -cp out com.busplanner.app.BenchmarkMain "$@"
