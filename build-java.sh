#!/bin/bash
set -e

mkdir -p out
find java/knapsack -name "*.java" > sources.txt
javac -cp "lib/*" -d out @sources.txt
rm sources.txt
java -cp "out:lib/*" knapsack.Main "$@"