#!/bin/bash
set -e

cd rust
cargo run --release -- "$@"