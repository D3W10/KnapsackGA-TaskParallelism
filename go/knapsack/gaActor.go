package knapsack

import (
	"fmt"
	"math/rand"
	"runtime"
	"time"
)

type KnapsackGAActor struct {
	Population []Individual
	Values     [GeneSize]int
	Weights    [GeneSize]int
	Rng        *rand.Rand
}

func NewKnapsackGAActor() *KnapsackGAActor {
	source := rand.NewSource(time.Now().UnixNano())
	rng := rand.New(source)

	population := make([]Individual, PopSize)
	for i := range PopSize {
		population[i] = CreateRandomIndividual(rng)
	}

	return &KnapsackGAActor{
		Population: population,
		Rng:        rng,
	}
}

type ActorFitnessTask struct {
	Individuals []Individual
	ReplyTo     chan ActorFitnessResult
}

type ActorFitnessResult struct {
	Individuals []Individual
}

type ActorReproductionTask struct {
	Parents []struct{ P1, P2 Individual }
	ReplyTo chan ActorReproductionResult
}

type ActorReproductionResult struct {
	Children []Individual
}

type Worker struct {
	Values  [GeneSize]int
	Weights [GeneSize]int
	Rng     *rand.Rand
}

func (w *Worker) Receive(message interface{}) {
	switch msg := message.(type) {
	case ActorFitnessTask:
		processed := make([]Individual, len(msg.Individuals))
		copy(processed, msg.Individuals)
		for i := range processed {
			processed[i].MeasureFitness(&w.Values, &w.Weights)
		}
		msg.ReplyTo <- ActorFitnessResult{Individuals: processed}

	case ActorReproductionTask:
		children := make([]Individual, 0, len(msg.Parents))
		for _, pair := range msg.Parents {
			child := pair.P1.CrossoverWith(pair.P2, w.Rng)
			if w.Rng.Float64() < ProbMutation {
				child.Mutate(w.Rng)
			}
			children = append(children, child)
		}
		msg.ReplyTo <- ActorReproductionResult{Children: children}
	}
}

func (ga *KnapsackGAActor) Run(verbose bool, values, weights *[GeneSize]int) {
	ga.Values = *values
	ga.Weights = *weights

	numWorkers := runtime.NumCPU()
	system := NewActorSystem()
	workers := make([]*ActorRef, numWorkers)

	for i := range numWorkers {
		source := rand.NewSource(time.Now().UnixNano() + int64(i))
		workerRng := rand.New(source)
		workers[i] = system.ActorOf(&Worker{
			Values:  *values,
			Weights: *weights,
			Rng:     workerRng,
		})
	}

	for generation := range NGenerations {
		// Step 1 - Calculate Fitness
		fitnessQueue := make(chan ActorFitnessResult, numWorkers)
		chunkSize := (len(ga.Population) + numWorkers - 1) / numWorkers
		numChunks := 0

		for i := 0; i < len(ga.Population); i += chunkSize {
			end := min(i+chunkSize, len(ga.Population))
			chunk := make([]Individual, end-i)
			copy(chunk, ga.Population[i:end])

			workers[numChunks%numWorkers].Tell(ActorFitnessTask{
				Individuals: chunk,
				ReplyTo:     fitnessQueue,
			})
			numChunks++
		}

		newPop := make([]Individual, 0, PopSize)
		for i := 0; i < numChunks; i++ {
			result := <-fitnessQueue
			newPop = append(newPop, result.Individuals...)
		}
		ga.Population = newPop

		// Step 2 - Print best
		best := ga.bestOfPopulation()
		if !verbose && generation != 0 {
			fmt.Print("\x1b[1A")
			fmt.Print("\x1b[2K")
		}
		fmt.Printf("Progress %d/%d  |  %d\n", generation, NGenerations-1, best.Fitness)

		// Step 3 & 4 - Find parents to mate (cross-over) & Mutate
		nextGen := make([]Individual, 0, PopSize)
		nextGen = append(nextGen, best)

		numChildrenNeeded := PopSize - 1
		parents := make([]struct{ P1, P2 Individual }, numChildrenNeeded)

		for i := range numChildrenNeeded {
			p1 := ga.tournament()
			p2 := ga.tournament()
			parents[i] = struct{ P1, P2 Individual }{p1, p2}
		}

		reproductionQueue := make(chan ActorReproductionResult, numWorkers)
		pairChunkSize := (len(parents) + numWorkers - 1) / numWorkers
		numPairChunks := 0

		for i := 0; i < len(parents); i += pairChunkSize {
			end := min(i+pairChunkSize, len(parents))
			chunk := make([]struct{ P1, P2 Individual }, end-i)
			copy(chunk, parents[i:end])

			workers[numPairChunks%numWorkers].Tell(ActorReproductionTask{
				Parents: chunk,
				ReplyTo: reproductionQueue,
			})
			numPairChunks++
		}

		for i := 0; i < numPairChunks; i++ {
			result := <-reproductionQueue
			nextGen = append(nextGen, result.Children...)
		}

		ga.Population = nextGen
	}
}

func (ga *KnapsackGAActor) tournament() Individual {
	best := ga.Population[ga.Rng.Intn(PopSize)]
	for range TournamentSize {
		other := ga.Population[ga.Rng.Intn(PopSize)]
		if other.Fitness > best.Fitness {
			best = other
		}
	}
	return best
}

func (ga *KnapsackGAActor) bestOfPopulation() Individual {
	best := ga.Population[0]
	for _, other := range ga.Population {
		if other.Fitness > best.Fitness {
			best = other
		}
	}
	return best
}
