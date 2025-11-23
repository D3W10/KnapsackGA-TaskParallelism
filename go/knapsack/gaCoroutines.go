package knapsack

import (
	"fmt"
	"math/rand"
	"runtime"
	"sync"
	"time"
)

type KnapsackGACoroutines struct {
	Population []Individual
	Rngs       []*rand.Rand
}

func NewKnapsackGACoroutines() *KnapsackGACoroutines {
	numWorkers := runtime.NumCPU()
	rngs := make([]*rand.Rand, numWorkers)
	for i := range numWorkers {
		source := rand.NewSource(time.Now().UnixNano() + int64(i))
		rngs[i] = rand.New(source)
	}

	population := make([]Individual, PopSize)
	for i := range PopSize {
		population[i] = CreateRandomIndividual(rngs[0])
	}

	return &KnapsackGACoroutines{
		Population: population,
		Rngs:       rngs,
	}
}

func (ga *KnapsackGACoroutines) Run(verbose bool, values, weights *[GeneSize]int) {
	numWorkers := runtime.NumCPU()

	for generation := range NGenerations {
		var wg sync.WaitGroup
		chunkSize := PopSize / numWorkers

		// Step 1 - Calculate Fitness
		wg.Add(numWorkers)
		for i := range numWorkers {
			start := i * chunkSize
			end := start + chunkSize
			if i == numWorkers-1 {
				end = PopSize
			}
			go func(start, end int) {
				defer wg.Done()
				for j := start; j < end; j++ {
					ga.Population[j].MeasureFitness(values, weights)
				}
			}(start, end)
		}
		wg.Wait()

		// Step 2 - Print the best individual so far
		bestCandidates := make([]Individual, numWorkers)
		wg.Add(numWorkers)
		for i := range numWorkers {
			start := i * chunkSize
			end := start + chunkSize
			if i == numWorkers-1 {
				end = PopSize
			}
			go func(workerID, start, end int) {
				defer wg.Done()
				localBest := ga.Population[start]
				for j := start + 1; j < end; j++ {
					if ga.Population[j].Fitness > localBest.Fitness {
						localBest = ga.Population[j]
					}
				}
				bestCandidates[workerID] = localBest
			}(i, start, end)
		}
		wg.Wait()

		best := bestCandidates[0]
		for _, candidate := range bestCandidates[1:] {
			if candidate.Fitness > best.Fitness {
				best = candidate
			}
		}

		if !verbose && generation != 0 {
			fmt.Print("\x1b[1A")
			fmt.Print("\x1b[2K")
		}
		fmt.Printf("Progress %d/%d  |  %d\n", generation, NGenerations-1, best.Fitness)

		// Step 3 & 4 - Find parents to mate (cross-over) & Mutation
		newPopulation := make([]Individual, PopSize)
		newPopulation[0] = best

		wg.Add(numWorkers)
		for i := range numWorkers {
			start := 1 + (i * (PopSize - 1) / numWorkers)
			end := 1 + ((i + 1) * (PopSize - 1) / numWorkers)

			go func(workerID, start, end int) {
				defer wg.Done()
				rng := ga.Rngs[workerID]
				for j := start; j < end; j++ {
					parent1 := ga.tournament(rng)
					parent2 := ga.tournament(rng)

					child := parent1.CrossoverWith(parent2, rng)

					if rng.Float64() < ProbMutation {
						child.Mutate(rng)
					}
					newPopulation[j] = child
				}
			}(i, start, end)
		}
		wg.Wait()

		ga.Population = newPopulation
	}
}

func (ga *KnapsackGACoroutines) tournament(rng *rand.Rand) Individual {
	best := ga.Population[rng.Intn(PopSize)]
	for range TournamentSize {
		other := ga.Population[rng.Intn(PopSize)]
		if other.Fitness > best.Fitness {
			best = other
		}
	}
	return best
}
