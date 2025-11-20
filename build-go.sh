#!/bin/bash
set -e

cd go
go build -o knapsack_ga_actor KnapsackGAActor.go
./knapsack_ga_actor "$@"