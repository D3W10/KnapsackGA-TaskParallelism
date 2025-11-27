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

struct CrossoverActor {
    rng: StdRng,
    next_stage: ActorRef,
}

impl CrossoverActor {
    fn new(next_stage: ActorRef) -> Self {
        Self {
            rng: StdRng::from_entropy(),
            next_stage,
        }
    }
}

impl Actor for CrossoverActor {
    fn receive(&mut self, message: Box<dyn Any + Send>) {
        if let Some(parents) = message.downcast_ref::<(Individual, Individual)>() {
            let child = parents.0.crossover_with(&parents.1, &mut self.rng);
            self.next_stage.tell(child);
        }
    }
}

struct MutationActor {
    rng: StdRng,
    next_stage: ActorRef,
}

impl MutationActor {
    fn new(next_stage: ActorRef) -> Self {
        Self {
            rng: StdRng::from_entropy(),
            next_stage,
        }
    }
}

impl Actor for MutationActor {
    fn receive(&mut self, message: Box<dyn Any + Send>) {
        if let Some(mut ind) = message.downcast_ref::<Individual>().cloned() {
            if self.rng.gen::<f64>() < PROB_MUTATION {
                ind.mutate(&mut self.rng);
            }
            self.next_stage.tell(ind);
        }
    }
}

struct FitnessActor {
    values: Vec<i32>,
    weights: Vec<i32>,
    reply_to: Sender<Individual>,
}

impl FitnessActor {
    fn new(values: Vec<i32>, weights: Vec<i32>, reply_to: Sender<Individual>) -> Self {
        Self {
            values,
            weights,
            reply_to,
        }
    }
}

impl Actor for FitnessActor {
    fn receive(&mut self, message: Box<dyn Any + Send>) {
        if let Some(mut ind) = message.downcast_ref::<Individual>().cloned() {
            ind.measure_fitness(&self.values, &self.weights);
            let _ = self.reply_to.send(ind);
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
        
        let (tx, rx) = mpsc::channel();
        let mut crossover_actors: Vec<ActorRef> = Vec::new();

        for _ in 0..num_workers {
            let fitness_actor = system.actor_of(Box::new(FitnessActor::new(
                self.values.clone(),
                self.weights.clone(),
                tx.clone(),
            )));

            let mutation_actor = system.actor_of(Box::new(MutationActor::new(fitness_actor)));

            let crossover_actor = system.actor_of(Box::new(CrossoverActor::new(mutation_actor)));
            
            crossover_actors.push(crossover_actor);
        }
        
        drop(tx);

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

                crossover_actors[i % num_workers].tell((p1, p2));
            }

            for _ in 0..num_children_needed {
                let child = rx.recv().unwrap();
                new_population.push(child);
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
