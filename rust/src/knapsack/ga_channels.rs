use crate::knapsack::individual::Individual;
use rand::prelude::*;
use rand::rngs::StdRng;
use std::sync::mpsc::{self, Sender};
use std::sync::Arc;
use std::thread;

const N_GENERATIONS: i32 = 500;
const POP_SIZE: usize = 100000;
const PROB_MUTATION: f64 = 0.5;
const TOURNAMENT_SIZE: usize = 3;

pub struct KnapsackGAChannels {
    population: Vec<Individual>,
    values: Arc<Vec<i32>>,
    weights: Arc<Vec<i32>>,
}

impl KnapsackGAChannels {
    pub fn new(values: &[i32], weights: &[i32]) -> Self {
        let mut rng = thread_rng();
        let population: Vec<Individual> = (0..POP_SIZE)
            .map(|_| Individual::new_random(&mut rng))
            .collect();

        Self {
            population,
            values: Arc::new(values.to_vec()),
            weights: Arc::new(weights.to_vec()),
        }
    }

    pub fn run(&mut self, verbose: bool) {
        let num_workers = std::thread::available_parallelism().unwrap().get();
        
        let (tx_res, rx_res) = mpsc::channel();
        let mut crossover_senders: Vec<Sender<(Individual, Individual)>> = Vec::new();

        for _ in 0..num_workers {
            let (tx_cross, rx_cross) = mpsc::channel::<(Individual, Individual)>();
            let (tx_mut, rx_mut) = mpsc::channel::<Individual>();
            let (tx_fit, rx_fit) = mpsc::channel::<Individual>();

            let tx_res_clone = tx_res.clone();
            let values_clone = self.values.clone();
            let weights_clone = self.weights.clone();

            // Crossover Thread
            thread::spawn(move || {
                let mut rng = StdRng::from_entropy();
                while let Ok((p1, p2)) = rx_cross.recv() {
                    let child = p1.crossover_with(&p2, &mut rng);
                    let _ = tx_mut.send(child);
                }
            });

            // Mutation Thread
            thread::spawn(move || {
                let mut rng = StdRng::from_entropy();
                while let Ok(mut ind) = rx_mut.recv() {
                    if rng.gen::<f64>() < PROB_MUTATION {
                        ind.mutate(&mut rng);
                    }
                    let _ = tx_fit.send(ind);
                }
            });

            // Fitness Thread
            thread::spawn(move || {
                while let Ok(mut ind) = rx_fit.recv() {
                    ind.measure_fitness(&values_clone, &weights_clone);
                    let _ = tx_res_clone.send(ind);
                }
            });

            crossover_senders.push(tx_cross);
        }

        drop(tx_res);

        for generation in 0..N_GENERATIONS {
            // Step 1 - Calculate Fitness for Gen 0 locally
            if generation == 0 {
                for ind in &mut self.population {
                    ind.measure_fitness(&self.values, &self.weights);
                }
            }

            // Step 2 - Print the best individual so far
            let best = self.best_of_population();
            if !verbose && generation != 0 {
                print!("\x1b[1A");
                print!("\x1b[2K");
            }
            println!("Progress {}/{}  |  {}", generation, N_GENERATIONS - 1, best.fitness);

            // Step 3 & 4 - Find parents to mate (cross-over) and Mutate
            let mut new_population = Vec::with_capacity(POP_SIZE);
            new_population.push(best.clone());

            let num_children_needed = POP_SIZE - 1;
            let mut rng = thread_rng();

            for i in 0..num_children_needed {
                let p1 = self.tournament(&mut rng);
                let p2 = self.tournament(&mut rng);

                let _ = crossover_senders[i % num_workers].send((p1, p2));
            }

            for _ in 0..num_children_needed {
                let child = rx_res.recv().unwrap();
                new_population.push(child);
            }

            self.population = new_population;
        }
    }

    fn tournament(&self, rng: &mut ThreadRng) -> Individual {
        let mut best = &self.population[rng.gen_range(0..self.population.len())];
        for _ in 0..TOURNAMENT_SIZE {
            let other = &self.population[rng.gen_range(0..self.population.len())];
            if other.fitness > best.fitness {
                best = other;
            }
        }
        best.clone()
    }

    fn best_of_population(&self) -> Individual {
        self.population
            .iter()
            .max_by_key(|ind| ind.fitness)
            .unwrap()
            .clone()
    }
}