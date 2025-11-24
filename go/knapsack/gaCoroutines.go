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
}

type FitnessTask struct {
	Individuals []Individual
}

type FitnessResult struct {
	Individuals []Individual
}

type ReproductionTask struct {
	Parents []struct{ P1, P2 Individual }
}

type ReproductionResult struct {
	Children []Individual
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

	fitnessTasks := make(chan FitnessTask, numWorkers)
	fitnessResults := make(chan FitnessResult, numWorkers)

	reproductionTasks := make(chan ReproductionTask, numWorkers)
	reproductionResults := make(chan ReproductionResult, numWorkers)

	localValues := *values
	localWeights := *weights

	for i := range numWorkers {
		go func(id int, vals [GeneSize]int, wts [GeneSize]int, r *rand.Rand) {
			for {
				select {
				case task := <-fitnessTasks:
					processed := make([]Individual, len(task.Individuals))
					copy(processed, task.Individuals)
					for j := range processed {
						processed[j].MeasureFitness(&vals, &wts)
					}
					fitnessResults <- FitnessResult{Individuals: processed}

				case task := <-reproductionTasks:
					children := make([]Individual, 0, len(task.Parents))
					for _, pair := range task.Parents {
						child := pair.P1.CrossoverWith(pair.P2, r)
						if r.Float64() < ProbMutation {
							child.Mutate(r)
						}
						children = append(children, child)
					}
					reproductionResults <- ReproductionResult{Children: children}
				}
			}
		}(i, localValues, localWeights, ga.Rngs[i])
	}

	for generation := range NGenerations {
		// Step 1 - Calculate Fitness
		chunkSize := (len(ga.Population) + numWorkers - 1) / numWorkers
		numChunks := 0
		for i := 0; i < len(ga.Population); i += chunkSize {
			end := min(i+chunkSize, len(ga.Population))
			chunk := make([]Individual, end-i)
			copy(chunk, ga.Population[i:end])

			fitnessTasks <- FitnessTask{
				Individuals: chunk,
			}
			numChunks++
		}

		newPop := make([]Individual, 0, PopSize)
		for i := 0; i < numChunks; i++ {
			result := <-fitnessResults
			newPop = append(newPop, result.Individuals...)
		}
		ga.Population = newPop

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

		// Step 3 & 4 - Find parents to mate (cross-over) & Mutation
		nextGen := make([]Individual, 0, PopSize)
		nextGen = append(nextGen, best)

		numChildrenNeeded := PopSize - 1
		parents := make([]struct{ P1, P2 Individual }, numChildrenNeeded)

		masterRng := ga.Rngs[0]

		for i := range numChildrenNeeded {
			p1 := ga.tournament(masterRng)
			p2 := ga.tournament(masterRng)
			parents[i] = struct{ P1, P2 Individual }{p1, p2}
		}

		pairChunkSize := (len(parents) + numWorkers - 1) / numWorkers
		numPairChunks := 0

		for i := 0; i < len(parents); i += pairChunkSize {
			end := min(i+pairChunkSize, len(parents))

			chunk := make([]struct{ P1, P2 Individual }, end-i)
			copy(chunk, parents[i:end])

			reproductionTasks <- ReproductionTask{Parents: chunk}
			numPairChunks++
		}

		for i := 0; i < numPairChunks; i++ {
			result := <-reproductionResults
			nextGen = append(nextGen, result.Children...)
		}

		ga.Population = nextGen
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
