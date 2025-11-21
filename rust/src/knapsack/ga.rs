use crate::knapsack::individual::Individual;
use rand::prelude::*;
use rand::rngs::StdRng;

const N_GENERATIONS: usize = 500;
const POP_SIZE: usize = 100000;
const PROB_MUTATION: f64 = 0.5;
const TOURNAMENT_SIZE: usize = 3;

pub struct KnapsackGA {
    population: Vec<Individual>,
    rng: StdRng,
}

impl KnapsackGA {
    pub fn new() -> Self {
        let mut rng = StdRng::from_entropy();
        let mut population = Vec::with_capacity(POP_SIZE);
        for _ in 0..POP_SIZE {
            population.push(Individual::new_random(&mut rng));
        }
        KnapsackGA { population, rng }
    }

    pub fn run(&mut self, verbose: bool, values: &[i32], weights: &[i32]) {
        for generation in 0..N_GENERATIONS {
            // Step 1 - Calculate Fitness
            for ind in &mut self.population {
                ind.measure_fitness(values, weights);
            }

            // Step 2 - Print the best individual so far
            let best = self.best_of_population();
            if !verbose && generation != 0 {
                print!("\x1b[1A");
                print!("\x1b[2K");
            }
            println!("Progress {}/{}  |  {}", generation, N_GENERATIONS - 1, best.fitness);

            // Step 3 - Find parents to mate (cross-over)
            let mut new_population = Vec::with_capacity(POP_SIZE);
            new_population.push(best.clone());

            for _ in 1..POP_SIZE {
                let parent1 = Self::tournament(&self.population, &mut self.rng);
                let parent2 = Self::tournament(&self.population, &mut self.rng);
                
                new_population.push(parent1.crossover_with(parent2, &mut self.rng));
            }

            // Step 4 - Mutate
            for i in 1..POP_SIZE {
                if self.rng.gen::<f64>() < PROB_MUTATION {
                    new_population[i].mutate(&mut self.rng);
                }
            }
            
            self.population = new_population;
        }
    }

    fn tournament<'a>(population: &'a [Individual], rng: &mut StdRng) -> &'a Individual {
        let mut best = &population[rng.gen_range(0..POP_SIZE)];
        for _ in 0..TOURNAMENT_SIZE {
            let other = &population[rng.gen_range(0..POP_SIZE)];
            if other.fitness > best.fitness {
                best = other;
            }
        }
        best
    }

    fn best_of_population(&self) -> &Individual {
        self.population
            .iter()
            .max_by_key(|ind| ind.fitness)
            .unwrap()
    }
}