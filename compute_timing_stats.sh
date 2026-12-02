#!/usr/bin/env bash
set -euo pipefail

TIMING_FILE="${1:-timing.txt}"

if [ ! -f "$TIMING_FILE" ]; then
  echo "File not found: $TIMING_FILE" >&2
  exit 1
fi

calc_slice() {
  local name="$1"
  local start="$2"
  local end="$3"

  local count
  count=$(sed -n "${start},${end}p" "$TIMING_FILE" | wc -l | tr -d ' ')
  if [ "$count" -eq 0 ]; then
    echo "$name: 0 samples"
    return
  fi

  local ts_stats tj_stats
  ts_stats=$(sed -n "${start},${end}p" "$TIMING_FILE" | cut -d',' -f1 | sort -n | awk '
    {
      vals[NR] = $1 / 1000000.0
      sum += vals[NR]
      sumsq += vals[NR] * vals[NR]
    }
    END {
      n = NR
      avg = sum / n
      if (n % 2 == 1) {
        med = vals[(n + 1) / 2]
      } else {
        med = (vals[n / 2] + vals[n / 2 + 1]) / 2.0
      }
      var = (n > 1) ? (sumsq - (sum * sum) / n) / (n - 1) : 0
      if (var < 0) var = 0
      std = sqrt(var)
      printf "%.3f %.3f %.3f", avg, med, std
    }')

  tj_stats=$(sed -n "${start},${end}p" "$TIMING_FILE" | cut -d',' -f2 | sort -n | awk '
    {
      vals[NR] = $1 / 1000000.0
      sum += vals[NR]
      sumsq += vals[NR] * vals[NR]
    }
    END {
      n = NR
      avg = sum / n
      if (n % 2 == 1) {
        med = vals[(n + 1) / 2]
      } else {
        med = (vals[n / 2] + vals[n / 2 + 1]) / 2.0
      }
      var = (n > 1) ? (sumsq - (sum * sum) / n) / (n - 1) : 0
      if (var < 0) var = 0
      std = sqrt(var)
      printf "%.3f %.3f %.3f", avg, med, std
    }')

  printf "%-16s (%4d): Ts avg=%s med=%s std=%s | Tj avg=%s med=%s std=%s (ms)\n" \
    "$name" "$count" $ts_stats $tj_stats
}

{
  calc_slice "Movies-100"     1     2500
  calc_slice "Movies-200"     2501  7500
  calc_slice "SingleMovie100" 7501  10000
  calc_slice "SingleMovie200" 10001 15000
} | tee final_results.txt
