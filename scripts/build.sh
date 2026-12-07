#!/usr/bin/env bash
# Biên dịch toàn bộ mã nguồn (main + test) vào thư mục out/ — chỉ cần JDK 11+, không cần Maven.
set -euo pipefail
cd "$(dirname "$0")/.."
rm -rf out && mkdir -p out
find src/main/java src/test/java -name "*.java" > out/sources.txt
javac --release 11 -encoding UTF-8 -d out @out/sources.txt
echo "Biên dịch xong -> out/"
