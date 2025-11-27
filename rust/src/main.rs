mod knapsack;
mod actormodel;

use knapsack::ga::KnapsackGA;
use knapsack::ga_actor::KnapsackGAActor;
use knapsack::ga_channels::KnapsackGAChannels;
use knapsack::individual::GENE_SIZE;
use rand::prelude::*;
use rand::rngs::SmallRng;
use std::env;
use std::time::Instant;

fn main() {
    let args: Vec<String> = env::args().collect();
    let mut verbose = false;
    let mut actor_model = false;
    let mut channels = false;
    let mut benchmark = false;

    for arg in &args {
        if arg == "-v" {
            verbose = true;
        } else if arg == "-a" {
            actor_model = true;
        } else if arg == "-c" {
            channels = true;
        } else if arg == "-b" {
            benchmark = true;
        }
    }

    if !benchmark {
        let mut r = SmallRng::seed_from_u64(1);
        let values: Vec<i32> = (0..GENE_SIZE).map(|_| r.gen_range(0..100)).collect();
        let weights: Vec<i32> = (0..GENE_SIZE).map(|_| r.gen_range(0..100)).collect();
        let start: Instant;

        if !actor_model && !channels {
            println!("\n===  Sequential (Rust)  ===\n");
            start = Instant::now();
            KnapsackGA::new(&values, &weights).run(verbose);
        } else if actor_model {
            println!("\n===  Actor Model (Rust)  ===\n");
            start = Instant::now();
            KnapsackGAActor::new(&values, &weights).run(verbose)
        } else if channels {
            println!("\n===  Channels (Rust)  ===\n");
            start = Instant::now();
            KnapsackGAChannels::new(&values, &weights).run(verbose)
        } else {
            start = Instant::now();
        }

        println!("Time taken: {}ms", start.elapsed().as_millis());
    } else {
        benchmark_rust(verbose);
    }
}

fn benchmark_rust(verbose: bool) {
    use std::fs::File;
    use std::io::Write;

    const TOTAL_RUNS: usize = 30;
    const WARMUP_RUNS: usize = 5;
    let methods = ["Sequential", "Actor Model", "Channels"];

    let mut file = File::create("../resultsRust.csv").expect("Unable to create file");

    let mut r = SmallRng::seed_from_u64(1);
    let values: Vec<i32> = (0..GENE_SIZE).map(|_| r.gen_range(0..100)).collect();
    let weights: Vec<i32> = (0..GENE_SIZE).map(|_| r.gen_range(0..100)).collect();

    file.write_all("Sequential (Rust),Actor Model (Rust),Channels (Rust)\n".as_bytes()).expect("Unable to write data");

    for i in 0..(TOTAL_RUNS + WARMUP_RUNS) {
        let mut times = [0u128; 3];

        if i != 0 && !verbose {
            carriage_return(3);
        }
        print!("[{}/{}]", i + 1, TOTAL_RUNS + WARMUP_RUNS);
        if i < WARMUP_RUNS {
            print!("\tWARMUP");
        }
        println!();

        println!("[1/{}]\t{}", methods.len(), methods[0]);
        let start = Instant::now();
        let mut ga = KnapsackGA::new(&values, &weights);
        ga.run(verbose);
        times[0] = start.elapsed().as_millis();

        carriage_return(2);
        println!("[2/{}]\t{}", methods.len(), methods[1]);
        let start = Instant::now();
        let mut ga_actor = KnapsackGAActor::new(&values, &weights);
        ga_actor.run(verbose);
        times[1] = start.elapsed().as_millis();

        carriage_return(2);
        println!("[3/{}]\t{}", methods.len(), methods[2]);
        let start = Instant::now();
        let mut ga_channels = KnapsackGAChannels::new(&values, &weights);
        ga_channels.run(verbose);
        times[2] = start.elapsed().as_millis();

        if i >= WARMUP_RUNS {
            let mut line = format!("{},{},{}", times[0], times[1], times[2]);
            if i != TOTAL_RUNS + WARMUP_RUNS - 1 {
                line = line + "\n";
            }

            file.write_all(line.as_bytes()).expect("Unable to write data");
        }
    }
}

fn carriage_return(amount: i32) {
    for _ in 0..amount {
        print!("\x1b[1A");
        print!("\x1b[2K");
    }
}