package knapsack

import (
	"fmt"
	"math/rand"
	"time"
)

const (
	NGenerations   = 500
	PopSize        = 100000
	ProbMutation   = 0.5
	TournamentSize = 3
)

type KnapsackGA struct {
	Population []Individual
	Rng        *rand.Rand
}

func NewKnapsackGA() *KnapsackGA {
	source := rand.NewSource(time.Now().UnixNano())
	rng := rand.New(source)

	population := make([]Individual, PopSize)
	for i := range PopSize {
		population[i] = CreateRandomIndividual(rng)
	}

	return &KnapsackGA{
		Population: population,
		Rng:        rng,
	}
}

func (ga *KnapsackGA) Run(verbose bool, values, weights *[GeneSize]int) {
	for generation := range NGenerations {
		// Step 1 - Calculate Fitness
		for i := range ga.Population {
			ga.Population[i].MeasureFitness(values, weights)
		}

		// Step 2 - Print the best individual so far
		best := ga.bestOfPopulation()
		if !verbose && generation != 0 {
			fmt.Print("\x1b[1A")
			fmt.Print("\x1b[2K")
		}
		fmt.Printf("Progress %d/%d  |  %d\n", generation, NGenerations-1, best.Fitness)

		// Step 3 - Find parents to mate (cross-over)
		newPopulation := make([]Individual, 0, PopSize)
		newPopulation = append(newPopulation, best)

		for i := 1; i < PopSize; i++ {
			parent1 := ga.tournament()
			parent2 := ga.tournament()

			newPopulation = append(newPopulation, parent1.CrossoverWith(parent2, ga.Rng))
		}

		// Step 4 - Mutate
		for i := 1; i < PopSize; i++ {
			if ga.Rng.Float64() < ProbMutation {
				newPopulation[i].Mutate(ga.Rng)
			}
		}

		ga.Population = newPopulation
	}
}

func (ga *KnapsackGA) tournament() Individual {
	best := ga.Population[ga.Rng.Intn(PopSize)]
	for range TournamentSize {
		other := ga.Population[ga.Rng.Intn(PopSize)]
		if other.Fitness > best.Fitness {
			best = other
		}
	}
	return best
}

func (ga *KnapsackGA) bestOfPopulation() Individual {
	best := ga.Population[0]
	for _, other := range ga.Population {
		if other.Fitness > best.Fitness {
			best = other
		}
	}
	return best
}
