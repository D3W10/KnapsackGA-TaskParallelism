package knapsack;

import java.io.FileWriter;
import java.io.IOException;
import java.util.Arrays;
import java.util.stream.Collectors;

public class Main {
    private static final int TOTAL_RUNS = 30;
    private static final int WARMUP_RUNS = 5;

    public static void main(String[] args) {
        boolean verbose = false;
        boolean actorModel = false;
        boolean akkaActorModel = false;
        boolean benchmark = false;

        if (args.length > 0) {
            for (String arg : args) {
                if (arg.equals("-v"))
                    verbose = true;
                else if (arg.equals("-a"))
                    actorModel = true;
                else if (arg.equals("-l"))
                    akkaActorModel = true;
                else if (arg.equals("-b"))
                    benchmark = true;
            }
        }

        if (!benchmark) {
            long ms = 0;
            if (!actorModel && !akkaActorModel) {
                System.out.println("\n===  Sequential (Java)  ===\n");
                ms = System.currentTimeMillis();
                new KnapsackGA().run(verbose);
            } else if (actorModel) {
                System.out.println("\n===  Actor Model (Java)  ===\n");
                ms = System.currentTimeMillis();
                new KnapsackGAActor().run(verbose);
            } else if (akkaActorModel) {
                System.out.println("\n===  Akka Actor Model (Java)  ===\n");
                ms = System.currentTimeMillis();
                new KnapsackGAAkka().run(verbose);
            }

            System.out.println("Time taken: " + (System.currentTimeMillis() - ms) + "ms");
        }
        else
            benchmarkJava(verbose);
    }

    public static void benchmarkJava(boolean verbose) {
        final String[] methods = { "Sequential", "Actor Model", "Akka Actor Model" };

        try (FileWriter writer = new FileWriter("resultsJava.csv")) {
            writer.append("Sequential (Java),Actor Model (Java),Akka Actor Model (Java)\n");
            for (int i = 0; i < TOTAL_RUNS + WARMUP_RUNS; i++) {
                long[] times = new long[methods.length];

                if (i != 0 && !verbose)
                    carriageReturn(4);
                System.out.println("[" + (i + 1) + "/" + (TOTAL_RUNS + WARMUP_RUNS) + "]" + (i < WARMUP_RUNS ? "\tWARMUP" : ""));

                System.out.println("[1/" + methods.length + "]\t" + methods[0]);
                long ms = System.currentTimeMillis();
                new KnapsackGAActor().run(verbose);
                times[0] = System.currentTimeMillis() - ms;

                carriageReturn(2);
                System.out.println("[2/" + methods.length + "]\t" + methods[1]);
                ms = System.currentTimeMillis();
                new KnapsackGA().run(verbose);
                times[1] = System.currentTimeMillis() - ms;

                carriageReturn(2);
                System.out.println("[3/" + methods.length + "]\t" + methods[2]);
                ms = System.currentTimeMillis();
                new KnapsackGAAkka().run(verbose);
                times[2] = System.currentTimeMillis() - ms;

                if (i >= WARMUP_RUNS) {
                    writer.append(Arrays.stream(times).mapToObj(Long::toString).collect(Collectors.joining(",")));

                    if (i != TOTAL_RUNS + WARMUP_RUNS - 1)
                        writer.append("\n");
                }
            }
        }
        catch (IOException e) {
            System.out.println("An error has occurred");
        }
    }

    private static void carriageReturn(int amount) {
        for (int i = 0; i < amount; i++) {
            System.out.print("\033[1A");
            System.out.print("\033[2K");
        }
    }
}