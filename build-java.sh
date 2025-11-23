#!/bin/bash
set -e

mkdir -p out
find java/knapsack -name "*.java" > sources.txt
javac -d out @sources.txt
rm sources.txt
java -cp out knapsack.Main "$@"