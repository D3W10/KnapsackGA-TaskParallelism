use crate::actormodel::{Actor, ActorRef, ActorSystem};
use crate::knapsack::individual::Individual;
use rand::prelude::*;
use rand::rngs::StdRng;
use std::any::Any;
use std::sync::{Arc, Mutex};
use std::sync::mpsc::{self, Sender};

const N_GENERATIONS: i32 = 500;
const POP_SIZE: usize = 100000;
const PROB_MUTATION: f64 = 0.5;
const TOURNAMENT_SIZE: usize = 3;

struct FitnessTask {
    start: usize,
    end: usize,
    population: Arc<Vec<Mutex<Individual>>>,
    values: Arc<Vec<i32>>,
    weights: Arc<Vec<i32>>,
    latch: Sender<()>,
}

struct ReproductionTask {
    start: usize,
    end: usize,
    old_population: Arc<Vec<Mutex<Individual>>>,
    new_population: Arc<Vec<Mutex<Individual>>>,
    latch: Sender<()>,
}

struct Worker {
    rng: StdRng,
}

impl Worker {
    fn new() -> Self {
        Self { rng: StdRng::from_entropy() }
    }

    fn tournament(&mut self, population: &Vec<Mutex<Individual>>) -> Individual {
        let mut best_fitness = -1;
        let mut best_individual = None;

        for _ in 0..TOURNAMENT_SIZE {
            let idx = self.rng.gen_range(0..POP_SIZE);
            let individual = population[idx].lock().unwrap();
            if best_individual.is_none() || individual.fitness > best_fitness {
                best_fitness = individual.fitness;
                best_individual = Some(individual.clone());
            }
        }
        best_individual.unwrap()
    }
}

impl Actor for Worker {
    fn receive(&mut self, message: Box<dyn Any + Send>) {
        if let Some(task) = message.downcast_ref::<FitnessTask>() {
            for i in task.start..task.end {
                let mut individual = task.population[i].lock().unwrap();
                individual.measure_fitness(&task.values, &task.weights);
            }
            let _ = task.latch.send(());
        } else if let Some(task) = message.downcast_ref::<ReproductionTask>() {
            for i in task.start..task.end {
                let parent1 = self.tournament(&task.old_population);
                let parent2 = self.tournament(&task.old_population);

                let mut child = parent1.crossover_with(&parent2, &mut self.rng);

                if self.rng.gen::<f64>() < PROB_MUTATION {
                    child.mutate(&mut self.rng);
                }

                let mut new_slot = task.new_population[i].lock().unwrap();
                *new_slot = child;
            }
            let _ = task.latch.send(());
        }
    }
}

pub struct KnapsackGAActor {
    population: Arc<Vec<Mutex<Individual>>>,
    values: Arc<Vec<i32>>,
    weights: Arc<Vec<i32>>,
}

impl KnapsackGAActor {
    pub fn new(values: &[i32], weights: &[i32]) -> Self {
        let mut rng = thread_rng();
        let population: Vec<Mutex<Individual>> = (0..POP_SIZE)
            .map(|_| Mutex::new(Individual::new_random(&mut rng)))
            .collect();

        Self {
            population: Arc::new(population),
            values: Arc::new(values.to_vec()),
            weights: Arc::new(weights.to_vec()),
        }
    }

    pub fn run(&mut self, verbose: bool) {
        let num_workers = std::thread::available_parallelism().unwrap().get();
        let system = ActorSystem::new();
        let mut workers: Vec<ActorRef> = Vec::new();

        for _ in 0..num_workers {
            let worker = Worker::new();
            workers.push(system.actor_of(Box::new(worker)));
        }

        for generation in 0..N_GENERATIONS {
            // Step 1 - Calculate Fitness
            let (tx, rx) = mpsc::channel();
            let chunk_size = POP_SIZE / num_workers;

            for i in 0..num_workers {
                let start = i * chunk_size;
                let end = if i == num_workers - 1 { POP_SIZE } else { (i + 1) * chunk_size };
                
                workers[i].tell(FitnessTask {
                    start,
                    end,
                    population: self.population.clone(),
                    values: self.values.clone(),
                    weights: self.weights.clone(),
                    latch: tx.clone(),
                });
            }
            // Drop our sender so rx will close when all workers are done? 
            // No, workers send one message each. We expect num_workers messages.
            // But tx is cloned. We need to drop the local tx?
            // Actually, we can just loop num_workers times.
            drop(tx); // Important to drop local sender if we were iterating rx
            
            for _ in 0..num_workers {
                rx.recv().unwrap();
            }

            // Step 2 - Print best
            let best = self.best_of_population();
            if !verbose && generation != 0 {
                print!("\x1b[1A");
                print!("\x1b[2K");
            }
            println!("Progress {}/{}  |  {}", generation, N_GENERATIONS - 1, best.fitness);

            // Step 3 & 4 - Reproduction
            // We need a new population.
            // In Rust, we can't easily swap the Arc<Vec> if other threads hold it?
            // But we waited for all workers to finish. So they don't hold it anymore (messages are processed).
            // However, we need to allocate a new population vector.
            
            // Optimization: We can reuse memory if we had two buffers (double buffering).
            // But for now, let's allocate new.
            // Wait, allocating 100,000 mutexes is expensive.
            // But Java does `new Individual[POP_SIZE]`.
            
            // We need to initialize the new population with dummy data so we can lock and write to it?
            // Or we can use `Option<Individual>` inside Mutex?
            // Or just clone the best individual to fill it initially?
            
            // Let's create a new vector of Mutexes.
            // We need to initialize them.
            // We can just put the best individual in slot 0, and dummies in others?
            // The workers will overwrite them.
            
            let mut new_pop_vec = Vec::with_capacity(POP_SIZE);
            // Slot 0 is best
            new_pop_vec.push(Mutex::new(best.clone()));
            // Rest are dummies (we can just clone best or random, doesn't matter, will be overwritten)
            // Actually, creating 100k mutexes is slow.
            // But let's stick to the plan.
            
            // To avoid cloning 100k times, maybe we can use `MaybeUninit`? No, safe Rust.
            // We'll just clone the best one.
            for _ in 1..POP_SIZE {
                new_pop_vec.push(Mutex::new(best.clone()));
            }
            
            let new_population = Arc::new(new_pop_vec);
            
            let (tx, rx) = mpsc::channel();
            let total_to_process = POP_SIZE - 1;
            let reproduction_chunk_size = total_to_process / num_workers;
            
            for i in 0..num_workers {
                let start = 1 + i * reproduction_chunk_size;
                let end = if i == num_workers - 1 { POP_SIZE } else { 1 + (i + 1) * reproduction_chunk_size };
                
                if start < POP_SIZE {
                    workers[i].tell(ReproductionTask {
                        start,
                        end,
                        old_population: self.population.clone(),
                        new_population: new_population.clone(),
                        latch: tx.clone(),
                    });
                } else {
                    let _ = tx.send(());
                }
            }
            drop(tx);
            for _ in 0..num_workers {
                rx.recv().unwrap();
            }
            
            self.population = new_population;
        }
    }

    fn best_of_population(&self) -> Individual {
        let mut best_fitness = -1;
        let mut best_individual = None;

        for i in 0..POP_SIZE {
            let individual = self.population[i].lock().unwrap();
            if best_individual.is_none() || individual.fitness > best_fitness {
                best_fitness = individual.fitness;
                best_individual = Some(individual.clone());
            }
        }
        best_individual.unwrap()
    }
}
