#!/usr/bin/env bash
# Build, measure and draw charts.
set -euo pipefail
cd "$(dirname "$0")/../.."

mvn -B -q clean package -DskipTests
mkdir -p target/perf tests/performance/results
javac -d target/perf -cp target/kyu-campus-grade.jar tests/performance/Benchmark.java

{
    echo "Date: $(date -Is)"
    echo "OS: $(uname -sr)"
    echo "CPU: $(lscpu | sed -n 's/^Model name: *//p'), $(nproc) logical cores"
    echo "RAM: $(free -h | awk '/^Mem:/{print $2}')"
    echo "Java: $(java -version 2>&1 | head -n 1)"
    echo "Load average before run: $(cut -d' ' -f1-3 /proc/loadavg)"
    echo "Network: loopback only (client and server on one machine)"
} > tests/performance/results/environment.txt

java -cp target/kyu-campus-grade.jar:target/perf \
    Benchmark run tests/performance/results/results.csv \
    | tee tests/performance/results/benchmark-output.log

python3 tests/performance/plot.py
