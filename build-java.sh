#!/bin/bash
set -e

javac -d out java/knapsack/*.java
java -cp out knapsack.Main "$@"