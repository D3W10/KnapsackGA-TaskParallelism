package main

import (
	"bufio"
	"fmt"
	"knapsack_ga/knapsack"
	"math/rand"
	"os"
	"strconv"
	"time"
)

const (
	TOTAL_RUNS  = 30
	WARMUP_RUNS = 5
)

func main() {
	verbose := false
	coroutines := false
	actorModel := false
	benchmark := false
	for _, arg := range os.Args {
		if arg == "-v" {
			verbose = true
		} else if arg == "-c" {
			coroutines = true
		} else if arg == "-a" {
			actorModel = true
		} else if arg == "-b" {
			benchmark = true
		}
	}

	r := rand.New(rand.NewSource(1))
	var values, weights [knapsack.GeneSize]int
	for i := range knapsack.GeneSize {
		values[i] = r.Intn(100)
		weights[i] = r.Intn(100)
	}

	if !benchmark {
		var start time.Time

		if !coroutines && !actorModel {
			fmt.Println("\n===  Sequential (Go)  ===\n")
			start = time.Now()

			ga := knapsack.NewKnapsackGA()
			ga.Run(verbose, &values, &weights)
		} else if coroutines {
			fmt.Println("\n===  Coroutines (Go)  ===\n")
			start = time.Now()

			ga := knapsack.NewKnapsackGACoroutines()
			ga.Run(verbose, &values, &weights)
		} else if actorModel {
			fmt.Println("\n===  Actor Model (Go)  ===\n")
			start = time.Now()

			ga := knapsack.NewKnapsackGAActor()
			ga.Run(verbose, &values, &weights)
		}

		elapsed := time.Since(start)
		fmt.Printf("Time taken: %dms\n", elapsed.Milliseconds())
	} else {
		benchmarkGo(verbose)
	}
}

func benchmarkGo(verbose bool) {
	methods := [...]string{"Sequential", "Coroutines", "Actor Model"}

	file, err := os.Create("../resultsGo.csv")
	if err != nil {
		fmt.Println("An error has occurred")
		return
	}
	defer file.Close()

	writer := bufio.NewWriter(file)
	defer writer.Flush()

	r := rand.New(rand.NewSource(1))
	var values, weights [knapsack.GeneSize]int
	for i := range knapsack.GeneSize {
		values[i] = r.Intn(100)
		weights[i] = r.Intn(100)
	}

	writer.WriteString("Sequential (Go),Coroutines (Go),Actor Model (Go)\n")

	for i := range TOTAL_RUNS + WARMUP_RUNS {
		var times [3]int64

		if i != 0 && !verbose {
			carriageReturn(3)
		}
		fmt.Printf("[%d/%d]", i+1, TOTAL_RUNS+WARMUP_RUNS)
		if i < WARMUP_RUNS {
			fmt.Print("\tWARMUP")
		}
		fmt.Println()

		fmt.Println("[1/" + strconv.Itoa(len(methods)) + "]\t" + methods[0])
		start := time.Now()
		knapsack.NewKnapsackGA().Run(verbose, &values, &weights)
		times[0] = time.Since(start).Milliseconds()

		carriageReturn(2)
		fmt.Println("[2/" + strconv.Itoa(len(methods)) + "]\t" + methods[1])
		start = time.Now()
		knapsack.NewKnapsackGACoroutines().Run(verbose, &values, &weights)
		times[1] = time.Since(start).Milliseconds()

		carriageReturn(2)
		fmt.Println("[3/" + strconv.Itoa(len(methods)) + "]\t" + methods[2])
		start = time.Now()
		knapsack.NewKnapsackGAActor().Run(verbose, &values, &weights)
		times[2] = time.Since(start).Milliseconds()

		if i >= WARMUP_RUNS {
			line := fmt.Sprintf("%d,%d,%d", times[0], times[1], times[2])

			if i != TOTAL_RUNS+WARMUP_RUNS-1 {
				line = line + "\n"
			}

			if _, err := writer.WriteString(line); err != nil {
				fmt.Println("Write error:", err)
				return
			}
		}
	}
}

func carriageReturn(amount int) {
	for range amount {
		fmt.Print("\033[1A")
		fmt.Print("\033[2K")
	}
}
