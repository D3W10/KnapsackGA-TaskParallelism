#!/bin/bash
set -e

echo "Running Java benchmark..."
./build-java.sh -b

echo "Running Rust benchmark..."
./build-rust.sh -b

echo "Running Go benchmark..."
./build-go.sh -b

echo "Combining results..."
if [ -f "resultsJava.csv" ] && [ -f "resultsRust.csv" ] && [ -f "resultsGo.csv" ]; then
    paste -d, resultsJava.csv resultsRust.csv resultsGo.csv > results.csv
    echo "Benchmark complete. Results in results.csv"
else
    echo "Error: One or more result files are missing."
    exit 1
fi