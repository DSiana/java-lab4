package ua.kpi.comsys.vthreads;

import java.util.List;
import java.util.concurrent.Executors;

public final class VirtualThreadScoringEngine extends ExecutorScoringEngine {
    public VirtualThreadScoringEngine() {
        this(SimulatedAgencies.create());
    }

    public VirtualThreadScoringEngine(List<ScoringAgency> agencies) {
        super(agencies, Executors.newVirtualThreadPerTaskExecutor());
    }
}
