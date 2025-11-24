use crate::actormodel::{Actor, ActorRef, ActorSystem};
use crate::knapsack::individual::Individual;
use rand::prelude::*;
use rand::rngs::StdRng;
use std::any::Any;
use std::sync::mpsc::{self, Sender};

const N_GENERATIONS: i32 = 500;
const POP_SIZE: usize = 100000;
const PROB_MUTATION: f64 = 0.5;
const TOURNAMENT_SIZE: usize = 3;

struct FitnessTask {
    individuals: Vec<Individual>,
    reply_to: Sender<FitnessResult>,
}

struct FitnessResult {
    individuals: Vec<Individual>,
}

struct ReproductionTask {
    parents: Vec<(Individual, Individual)>,
    reply_to: Sender<ReproductionResult>,
}

struct ReproductionResult {
    children: Vec<Individual>,
}

struct Worker {
    rng: StdRng,
    values: Vec<i32>,
    weights: Vec<i32>,
}

impl Worker {
    fn new(values: Vec<i32>, weights: Vec<i32>) -> Self {
        Self {
            rng: StdRng::from_entropy(),
            values,
            weights,
        }
    }
}

impl Actor for Worker {
    fn receive(&mut self, message: Box<dyn Any + Send>) {
        if let Some(task) = message.downcast_ref::<FitnessTask>() {
            let mut processed = task.individuals.clone();
            for individual in &mut processed {
                individual.measure_fitness(&self.values, &self.weights);
            }
            let _ = task.reply_to.send(FitnessResult { individuals: processed });
        } else if let Some(task) = message.downcast_ref::<ReproductionTask>() {
            let mut children = Vec::with_capacity(task.parents.len());
            for (parent1, parent2) in &task.parents {
                let mut child = parent1.crossover_with(parent2, &mut self.rng);
                if self.rng.gen::<f64>() < PROB_MUTATION {
                    child.mutate(&mut self.rng);
                }
                children.push(child);
            }
            let _ = task.reply_to.send(ReproductionResult { children });
        }
    }
}

pub struct KnapsackGAActor {
    population: Vec<Individual>,
    values: Vec<i32>,
    weights: Vec<i32>,
}

impl KnapsackGAActor {
    pub fn new(values: &[i32], weights: &[i32]) -> Self {
        let mut rng = thread_rng();
        let population: Vec<Individual> = (0..POP_SIZE)
            .map(|_| Individual::new_random(&mut rng))
            .collect();

        Self {
            population,
            values: values.to_vec(),
            weights: weights.to_vec(),
        }
    }

    pub fn run(&mut self, verbose: bool) {
        let num_workers = std::thread::available_parallelism().unwrap().get();
        let system = ActorSystem::new();
        let mut workers: Vec<ActorRef> = Vec::new();

        for _ in 0..num_workers {
            let worker = Worker::new(self.values.clone(), self.weights.clone());
            workers.push(system.actor_of(Box::new(worker)));
        }

        for generation in 0..N_GENERATIONS {
            // Step 1 - Calculate Fitness
            let (tx, rx) = mpsc::channel();
            
            let chunk_size = (self.population.len() + num_workers - 1) / num_workers;
            let mut chunks: Vec<Vec<Individual>> = self.population.chunks(chunk_size)
                .map(|chunk| chunk.to_vec())
                .collect();

            self.population.clear();

            let num_chunks = chunks.len();
            for (i, chunk) in chunks.into_iter().enumerate() {
                workers[i % num_workers].tell(FitnessTask {
                    individuals: chunk,
                    reply_to: tx.clone(),
                });
            }
            drop(tx);

            for _ in 0..num_chunks {
                let result = rx.recv().unwrap();
                self.population.extend(result.individuals);
            }

            // Step 2 - Print the best individual so far
            let best = self.best_of_population();
            if !verbose && generation != 0 {
                print!("\x1b[1A");
                print!("\x1b[2K");
            }
            println!("Progress {}/{}  |  {}", generation, N_GENERATIONS - 1, best.fitness);

            // Step 3 & 4 - Find parents to mate (cross-over) and Mutate
            let mut rng = thread_rng();
            let mut parent_pairs = Vec::with_capacity(POP_SIZE);

            let mut new_population = Vec::with_capacity(POP_SIZE);
            new_population.push(best.clone());

            for _ in 0..(POP_SIZE - 1) {
                let p1 = self.tournament(&mut rng);
                let p2 = self.tournament(&mut rng);
                parent_pairs.push((p1, p2));
            }

            let pair_chunk_size = (parent_pairs.len() + num_workers - 1) / num_workers;
            let pair_chunks: Vec<Vec<(Individual, Individual)>> = parent_pairs.chunks(pair_chunk_size)
                .map(|chunk| chunk.to_vec())
                .collect();
            
            let num_pair_chunks = pair_chunks.len();
            let (tx, rx) = mpsc::channel();

            for (i, chunk) in pair_chunks.into_iter().enumerate() {
                workers[i % num_workers].tell(ReproductionTask {
                    parents: chunk,
                    reply_to: tx.clone(),
                });
            }
            drop(tx);

            for _ in 0..num_pair_chunks {
                let result = rx.recv().unwrap();
                new_population.extend(result.children);
            }

            self.population = new_population;
        }
    }

    fn best_of_population(&self) -> Individual {
        self.population.iter().max_by_key(|ind| ind.fitness).unwrap().clone()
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
}
