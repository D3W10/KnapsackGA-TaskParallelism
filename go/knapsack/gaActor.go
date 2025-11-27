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

type CrossoverActor struct {
	Rng       *rand.Rand
	NextStage *ActorRef
}

func (a *CrossoverActor) Receive(message interface{}) {
	if parents, ok := message.(struct{ P1, P2 Individual }); ok {
		child := parents.P1.CrossoverWith(parents.P2, a.Rng)
		a.NextStage.Tell(child)
	}
}

type MutationActor struct {
	Rng       *rand.Rand
	NextStage *ActorRef
}

func (a *MutationActor) Receive(message interface{}) {
	if ind, ok := message.(Individual); ok {
		if a.Rng.Float64() < ProbMutation {
			ind.Mutate(a.Rng)
		}
		a.NextStage.Tell(ind)
	}
}

type FitnessActor struct {
	Values  [GeneSize]int
	Weights [GeneSize]int
	ReplyTo chan Individual
}

func (a *FitnessActor) Receive(message interface{}) {
	if ind, ok := message.(Individual); ok {
		ind.MeasureFitness(&a.Values, &a.Weights)
		a.ReplyTo <- ind
	}
}

func (ga *KnapsackGAActor) Run(verbose bool, values, weights *[GeneSize]int) {
	ga.Values = *values
	ga.Weights = *weights

	numWorkers := runtime.NumCPU()
	system := NewActorSystem()

	resultQueue := make(chan Individual, PopSize)
	crossoverActors := make([]*ActorRef, numWorkers)

	for i := range numWorkers {
		source := rand.NewSource(time.Now().UnixNano() + int64(i))
		workerRng := rand.New(source)

		fitnessActor := system.ActorOf(&FitnessActor{
			Values:  *values,
			Weights: *weights,
			ReplyTo: resultQueue,
		})

		mutationActor := system.ActorOf(&MutationActor{
			Rng:       workerRng,
			NextStage: fitnessActor,
		})

		crossoverActor := system.ActorOf(&CrossoverActor{
			Rng:       workerRng,
			NextStage: mutationActor,
		})

		crossoverActors[i] = crossoverActor
	}

	for generation := range NGenerations {
		// Step 1 - Calculate Fitness for Gen 0 locally
		if generation == 0 {
			for i := range ga.Population {
				ga.Population[i].MeasureFitness(values, weights)
			}
		}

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

		for i := range numChildrenNeeded {
			p1 := ga.tournament()
			p2 := ga.tournament()

			crossoverActors[i%numWorkers].Tell(struct{ P1, P2 Individual }{p1, p2})
		}

		for range numChildrenNeeded {
			child := <-resultQueue
			nextGen = append(nextGen, child)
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
