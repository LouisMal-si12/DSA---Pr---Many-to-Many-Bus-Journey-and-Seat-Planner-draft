#!/usr/bin/env bash
# Chạy toàn bộ test tự động. Exit code khác 0 nếu có test lỗi.
cd "$(dirname "$0")/.."
./scripts/build.sh >/dev/null
java -cp out com.busplanner.AllTests "$@"
