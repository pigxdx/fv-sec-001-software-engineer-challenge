#!/usr/bin/env bash
set -euo pipefail

CSV_PATH="${1:-$HOME/data/ad_data.csv}"
RUNS="${2:-5}"
OUT_DIR="/tmp/adagg-bench-out"
JAR_PATH="target/ad-aggregator.jar"
BENCH_DATE="$(date +%Y-%m-%d)"
LOG_FILE="benchmarks/${BENCH_DATE}-bench.log"

if [[ ! -f "$CSV_PATH" ]]; then
  echo "Input CSV not found: $CSV_PATH" >&2
  exit 1
fi

mkdir -p benchmarks "$OUT_DIR"

main() {
echo "=== Ad Aggregator Benchmark ($BENCH_DATE) ==="
echo "Input: $CSV_PATH ($(ls -lh "$CSV_PATH" | awk '{print $5}'), $(stat -c%s "$CSV_PATH") bytes)"
echo "Runs (fast): $RUNS"
echo "Java: $(java -version 2>&1 | tr '\n' ' ')"
echo "CPU: $(lscpu | awk -F: '/Model name|CPU\(s\):/{gsub(/^[ \t]+/, "", $2); printf "%s ", $2}')($(nproc) logical CPUs)"
echo "Memory: $(free -h | awk '/^Mem:/{print $2 " total, " $7 " available"}')"
echo ""

echo "--- Building JAR (mvn -q package) ---"
mvn -q package
echo ""

run_once() {
  local label="$1"
  local jvm_flags="$2"
  local engine="$3"
  local start_ns end_ns wall_ms tmp_err max_rss_kb elapsed_ms
  tmp_err="$(mktemp)"
  start_ns="$(date +%s%N)"
  # shellcheck disable=SC2086
  /usr/bin/time -v java ${jvm_flags} -jar "$JAR_PATH" --input "$CSV_PATH" --output "$OUT_DIR" --engine "$engine" 2> "$tmp_err"
  end_ns="$(date +%s%N)"
  wall_ms="$(( (end_ns - start_ns) / 1000000 ))"
  max_rss_kb="$(awk -F: '/Maximum resident set size/{gsub(/^[ \t]+/, "", $2); print $2}' "$tmp_err")"
  elapsed_ms="$(sed -n 's/.*elapsed_ms=\([0-9][0-9]*\).*/\1/p' "$tmp_err" | head -n1)"

  echo "[$label] wall_ms=${wall_ms} max_rss_kb=${max_rss_kb:-n/a}"
  grep -E '^(engine=|peak_rss_mb=|rejected\[|sample |Warning:)' "$tmp_err" || true
  rm -f "$tmp_err"
  LAST_WALL_MS="$wall_ms"
  LAST_ELAPSED_MS="${elapsed_ms:-0}"
}

echo "--- Warmup (fast) ---"
java ${JVM_OPTS:-} -jar "$JAR_PATH" --input "$CSV_PATH" --output "$OUT_DIR" --engine fast 2>&1
echo ""

echo "--- Fast engine ($RUNS runs) ---"
declare -a WALL_TIMES=()
declare -a ELAPSED_TIMES=()
for i in $(seq 1 "$RUNS"); do
  run_once "fast #$i" "${JVM_OPTS:-}" "fast"
  WALL_TIMES+=("$LAST_WALL_MS")
  ELAPSED_TIMES+=("$LAST_ELAPSED_MS")
done

median() {
  printf '%s\n' "$@" | sort -n | awk '{a[NR]=$1} END{if (NR%2==1) print a[(NR+1)/2]; else printf "%.1f\n", (a[NR/2]+a[NR/2+1])/2}'
}

echo ""
echo "Fast median wall_ms=$(median "${WALL_TIMES[@]}")"
echo "Fast median elapsed_ms=$(median "${ELAPSED_TIMES[@]}")"
echo ""

echo "--- Fast engine with -Xmx64m ---"
run_once "fast -Xmx64m" "-Xmx64m" "fast"
echo ""

echo "--- Simple engine (1 run) ---"
run_once "simple" "" "simple"
}

main 2>&1 | tee "$LOG_FILE"
