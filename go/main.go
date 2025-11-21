package main

import (
	"fmt"
	"knapsack_ga/knapsack"
	"math/rand"
	"os"
	"time"
)

func main() {
	verbose := false
	coroutines := false
	for _, arg := range os.Args {
		if arg == "-v" {
			verbose = true
		} else if arg == "-c" {
			coroutines = true
		}
	}

	r := rand.New(rand.NewSource(1))
	var values, weights [knapsack.GeneSize]int
	for i := 0; i < knapsack.GeneSize; i++ {
		values[i] = r.Intn(100)
		weights[i] = r.Intn(100)
	}

	if !coroutines {
		fmt.Println("\n\n\n===  Sequential (Go)  ===\n")
		start := time.Now()

		ga := knapsack.NewKnapsackGA()
		ga.Run(verbose, &values, &weights)

		elapsed := time.Since(start)
		fmt.Printf("Time taken: %dms\n", elapsed.Milliseconds())
	} else {
		fmt.Println("\n\n\n===  Coroutines (Go)  ===\n")
		start := time.Now()

		ga := knapsack.NewKnapsackGACoroutines()
		ga.Run(verbose, &values, &weights)

		elapsed := time.Since(start)
		fmt.Printf("Time taken: %dms\n", elapsed.Milliseconds())
	}
}
