mod knapsack;

use knapsack::ga::KnapsackGA;
use knapsack::individual::GENE_SIZE;
use rand::prelude::*;
use rand::rngs::StdRng;
use std::env;
use std::time::Instant;

fn main() {
    let args: Vec<String> = env::args().collect();
    let mut verbose = false;

    for arg in &args {
        if arg == "-v" {
            verbose = true;
        }
    }

    let mut r = StdRng::seed_from_u64(1);
    let values: Vec<i32> = (0..GENE_SIZE).map(|_| r.gen_range(0..100)).collect();
    let weights: Vec<i32> = (0..GENE_SIZE).map(|_| r.gen_range(0..100)).collect();

    println!("\n\n\n===  Sequential (Rust)  ===\n");
    let start = Instant::now();
    
    let mut ga = KnapsackGA::new();
    ga.run(verbose, &values, &weights);
    
    let duration = start.elapsed();
    println!("Time taken: {}ms", duration.as_millis());
}
