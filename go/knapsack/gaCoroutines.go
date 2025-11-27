package knapsack

import (
	"fmt"
	"math/rand"
	"runtime"
	"time"
)

type KnapsackGACoroutines struct {
	Population []Individual
	Rngs       []*rand.Rand
	MainRng    *rand.Rand
}

func NewKnapsackGACoroutines() *KnapsackGACoroutines {
	numWorkers := runtime.NumCPU()
	rngs := make([]*rand.Rand, numWorkers)
	for i := range numWorkers {
		source := rand.NewSource(time.Now().UnixNano() + int64(i))
		rngs[i] = rand.New(source)
	}

	mainSource := rand.NewSource(time.Now().UnixNano() + int64(numWorkers))
	mainRng := rand.New(mainSource)

	population := make([]Individual, PopSize)
	for i := range PopSize {
		population[i] = CreateRandomIndividual(mainRng)
	}

	return &KnapsackGACoroutines{
		Population: population,
		Rngs:       rngs,
		MainRng:    mainRng,
	}
}

func (ga *KnapsackGACoroutines) Run(verbose bool, values, weights *[GeneSize]int) {
	numWorkers := runtime.NumCPU()
	crossoverChan := make(chan struct{ P1, P2 Individual }, PopSize)
	mutationChan := make(chan Individual, PopSize)
	fitnessChan := make(chan Individual, PopSize)
	resultChan := make(chan Individual, PopSize)

	for i := range numWorkers {
		go func(r *rand.Rand) {
			for pair := range crossoverChan {
				child := pair.P1.CrossoverWith(pair.P2, r)
				mutationChan <- child
			}
		}(ga.Rngs[i])

		go func(r *rand.Rand) {
			for ind := range mutationChan {
				if r.Float64() < ProbMutation {
					ind.Mutate(r)
				}
				fitnessChan <- ind
			}
		}(ga.Rngs[i])

		go func(vals, wts *[GeneSize]int) {
			for ind := range fitnessChan {
				ind.MeasureFitness(vals, wts)
				resultChan <- ind
			}
		}(values, weights)
	}

	for generation := range NGenerations {
		// Step 1 - Calculate Fitness for Gen 0 locally
		if generation == 0 {
			for i := range ga.Population {
				ga.Population[i].MeasureFitness(values, weights)
			}
		}

		// Step 2 - Print best
		best := ga.Population[0]
		for _, ind := range ga.Population {
			if ind.Fitness > best.Fitness {
				best = ind
			}
		}

		if !verbose && generation != 0 {
			fmt.Print("\x1b[1A")
			fmt.Print("\x1b[2K")
		}
		fmt.Printf("Progress %d/%d  |  %d\n", generation, NGenerations-1, best.Fitness)

		// Step 3 & 4 - Find parents to mate (cross-over) & Mutate
		nextGen := make([]Individual, 0, PopSize)
		nextGen = append(nextGen, best)

		numChildrenNeeded := PopSize - 1

		for range numChildrenNeeded {
			p1 := ga.tournament(ga.MainRng)
			p2 := ga.tournament(ga.MainRng)
			crossoverChan <- struct{ P1, P2 Individual }{p1, p2}
		}

		for range numChildrenNeeded {
			child := <-resultChan
			nextGen = append(nextGen, child)
		}

		ga.Population = nextGen
	}

	close(crossoverChan)
	close(mutationChan)
	close(fitnessChan)
	close(resultChan)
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
