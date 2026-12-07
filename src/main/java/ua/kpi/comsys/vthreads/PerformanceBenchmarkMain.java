package ua.kpi.comsys.vthreads;

import java.lang.management.ManagementFactory;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.*;

public final class PerformanceBenchmarkMain {
    public static void main(String[] args) throws Exception {
        int warmup = args.length == 0 ? 1000 : Integer.parseInt(args[0]);
        int requests = args.length < 2 ? 10000 : Integer.parseInt(args[1]);
        if (warmup < 0 || requests <= 0) {
            throw new IllegalArgumentException("warmup >= 0 and requests > 0 required");
        }
        String mode = args.length < 3 ? "all" : args[2];
        if (!List.of("all", "pool", "future", "virtual").contains(mode)) {
            throw new IllegalArgumentException("Mode must be all, pool, future or virtual");
        }
        System.out.printf("Java=%s; CPUs=%d; warmup=%d; requests=%d%n",
                System.getProperty("java.version"), Runtime.getRuntime().availableProcessors(),
                warmup, requests);
        for (String name : List.of("pool", "future", "virtual")) {
            if (!mode.equals("all") && !mode.equals(name)) {
                continue;
            }
            FinancialScoringEngine engine = switch (name) {
                case "pool" -> new ThreadPoolScoringEngine();
                case "future" -> new CompletableFutureScoringEngine();
                default -> new VirtualThreadScoringEngine();
            };
            try (AutoCloseable resource = (AutoCloseable) engine) {
                System.out.println(name + ": warming up...");
                run(engine, warmup);
                var threads = ManagementFactory.getThreadMXBean();
                threads.resetPeakThreadCount();
                System.out.println(name + ": measuring...");
                long start = System.nanoTime();
                long[] latency = run(engine, requests);
                double seconds = (System.nanoTime() - start) / 1e9;
                long heap = Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory();
                Arrays.sort(latency);
                System.out.printf(Locale.ROOT,
                        "%s: total=%.3f s, throughput=%.2f ops/s, p50=%.3f ms, p95=%.3f ms, p99=%.3f ms, peakPlatformThreads=%d, heapAfter=%.2f MiB%n",
                        name, seconds, requests / seconds, percentile(latency, .50),
                        percentile(latency, .95), percentile(latency, .99),
                        threads.getPeakThreadCount(), heap / (1024.0 * 1024));
            }
        }
    }

    private static long[] run(FinancialScoringEngine engine, int count) throws Exception {
        long[] latency = new long[count];
        List<Future<?>> tasks = new ArrayList<>();
        // Shared client load generator. Each service owns a separate executor for bureau calls.
        try (var clients = Executors.newVirtualThreadPerTaskExecutor()) {
            try {
                for (int i = 0; i < count; i++) {
                    int index = i;
                    var request = new CreditRequest(String.format(Locale.ROOT, "%010d", i),
                            new BigDecimal("50000"), 24);
                    long submitted = System.nanoTime();
                    tasks.add(clients.submit(() -> {
                        engine.evaluateRequest(request);
                        latency[index] = System.nanoTime() - submitted;
                    }));
                }
                for (Future<?> task : tasks) {
                    task.get();
                }
            } finally {
                tasks.forEach(task -> task.cancel(true));
            }
        }
        return latency;
    }

    private static double percentile(long[] sorted, double fraction) {
        return sorted[(int) Math.ceil(sorted.length * fraction) - 1] / 1e6;
    }
}
