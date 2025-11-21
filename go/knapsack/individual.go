package knapsack

import (
	"math/rand"
)

const (
	GeneSize    = 1000
	WeightLimit = 300
)

type Individual struct {
	SelectedItems [GeneSize]bool
	Fitness       int
}

func CreateRandomIndividual(r *rand.Rand) Individual {
	ind := Individual{}
	for i := range GeneSize {
		ind.SelectedItems[i] = r.Intn(2) == 0
	}
	return ind
}

func (ind *Individual) MeasureFitness(values, weights *[GeneSize]int) {
	totalWeight := 0
	totalValue := 0
	for i, selected := range ind.SelectedItems {
		if selected {
			totalValue += values[i]
			totalWeight += weights[i]
		}
	}
	if totalWeight > WeightLimit {
		ind.Fitness = -(totalWeight - WeightLimit)
	} else {
		ind.Fitness = totalValue
	}
}

func (ind *Individual) CrossoverWith(mate Individual, r *rand.Rand) Individual {
	child := Individual{}
	crossoverPoint := r.Intn(GeneSize)
	for i := range GeneSize {
		if i < crossoverPoint {
			child.SelectedItems[i] = ind.SelectedItems[i]
		} else {
			child.SelectedItems[i] = mate.SelectedItems[i]
		}
	}
	return child
}

func (ind *Individual) Mutate(r *rand.Rand) {
	mutationPoint := r.Intn(GeneSize)
	ind.SelectedItems[mutationPoint] = !ind.SelectedItems[mutationPoint]
}
