use rand::Rng;

pub const GENE_SIZE: usize = 1000;
pub const WEIGHT_LIMIT: i32 = 300;

#[derive(Clone)]
pub struct Individual {
    pub selected_items: Vec<bool>,
    pub fitness: i32,
}

impl Individual {
    pub fn new_random<R: Rng + ?Sized>(rng: &mut R) -> Self {
        let selected_items: Vec<bool> = (0..GENE_SIZE).map(|_| rng.gen()).collect();
        Individual {
            selected_items,
            fitness: 0,
        }
    }

    pub fn measure_fitness(&mut self, values: &[i32], weights: &[i32]) {
        let mut total_weight = 0;
        let mut total_value = 0;

        for i in 0..GENE_SIZE {
            if self.selected_items[i] {
                total_value += values[i];
                total_weight += weights[i];
            }
        }

        if total_weight > WEIGHT_LIMIT {
            self.fitness = -(total_weight - WEIGHT_LIMIT);
        } else {
            self.fitness = total_value;
        }
    }

    pub fn crossover_with<R: Rng + ?Sized>(&self, mate: &Individual, rng: &mut R) -> Individual {
        let crossover_point = rng.gen_range(0..GENE_SIZE);
        let mut child_items = Vec::with_capacity(GENE_SIZE);

        for i in 0..GENE_SIZE {
            if i < crossover_point {
                child_items.push(self.selected_items[i]);
            } else {
                child_items.push(mate.selected_items[i]);
            }
        }

        Individual {
            selected_items: child_items,
            fitness: 0,
        }
    }

    pub fn mutate<R: Rng + ?Sized>(&mut self, rng: &mut R) {
        let mutation_point = rng.gen_range(0..GENE_SIZE);
        self.selected_items[mutation_point] = !self.selected_items[mutation_point];
    }
}