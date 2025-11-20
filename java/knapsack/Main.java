package knapsack;

import java.io.FileWriter;
import java.io.IOException;

public class Main {
    private static final int TOTAL_RUNS = 30;
    private static final int WARMUP_RUNS = 5;
    private static boolean verbose = false;

    public static void main(String[] args) {
        boolean benchmark = false;
        String implementation = "sequential";

        if (args.length > 0) {
            for (String arg : args) {
                if (arg.equals("-v"))
                    verbose = true;
                else if (arg.equals("-b"))
                    benchmark = true;
                else if (arg.equals("-actor"))
                    implementation = "actor";
            }
        }

        if (benchmark)
            benchmarkAndExportCSV();
        else {
            if (implementation.equals("actor")) {
                System.out.println("\n\n\n===  Actor Model  ===\n");
                long ms = System.currentTimeMillis();
                new KnapsackGAActor().run(verbose);
                System.out.println("Time taken: " + (System.currentTimeMillis() - ms) + "ms");
            } else {
                System.out.println("\n\n\n===  Sequential (Java)  ===\n");
                long ms = System.currentTimeMillis();
                new KnapsackGA().run(verbose);
                System.out.println("Time taken: " + (System.currentTimeMillis() - ms) + "ms");
            }
        }
    }

    public static void benchmarkAndExportCSV() {
        String[] headers = { "Actor", "Streams", "CompletableFuture", "Spinlock", "ForkJoin", "Sequential" };
        long[][] results = new long[TOTAL_RUNS][headers.length];

        for (int i = 0; i < TOTAL_RUNS + WARMUP_RUNS; i++) {
            long[] times = new long[headers.length];

            if (i != 0)
                carriageReturn(3);
            System.out.println("[" + (i + 1) + "/" + (TOTAL_RUNS + WARMUP_RUNS) + "]" + (i < WARMUP_RUNS ? "\tWARMUP" : ""));
            
            System.out.println("[1/" + headers.length + "]\t" + headers[0]);
            long msActor = System.currentTimeMillis();
            new KnapsackGAActor().run(verbose);
            times[0] = System.currentTimeMillis() - msActor;

            System.out.println("[6/" + headers.length + "]\t" + headers[5]);
            long ms = System.currentTimeMillis();
            new KnapsackGA().run(verbose);
            times[5] = System.currentTimeMillis() - ms;

            if (i >= WARMUP_RUNS)
                results[i - WARMUP_RUNS] = times;
        }

        try (FileWriter writer = new FileWriter("results.csv")) {
            for (int j = 0; j < headers.length; j++) {
                writer.append(headers[j]);
                if (j < headers.length - 1)
                    writer.append(",");
            }
            writer.append("\n");

            for (long[] row : results) {
                for (int j = 0; j < row.length; j++) {
                    writer.append(String.valueOf(row[j]));
                    if (j < row.length - 1)
                        writer.append(",");
                }
                writer.append("\n");
            }

            System.out.println("Benchmark results saved to results.csv");
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private static void carriageReturn(int amount) {
        if (!verbose) {
            for (int i = 0; i < amount; i++) {
                System.out.print("\033[1A");
                System.out.print("\033[2K");
            }
        }
    }
}