package ua.kpi.comsys.vthreads;

import java.util.List;
import java.util.concurrent.Executors;

public final class ThreadPoolScoringEngine extends ExecutorScoringEngine {
    public ThreadPoolScoringEngine() {
        this(SimulatedAgencies.create());
    }

    public ThreadPoolScoringEngine(List<ScoringAgency> agencies) {
        super(agencies, Executors.newFixedThreadPool(100));
    }
}
