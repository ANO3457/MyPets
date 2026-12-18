package com.mayk.sinek;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.Semaphore;

/** Sparse-input, whole-graph approximate leaky integrate-and-fire controller. */
public final class NeuralBrain {
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "sinek-neural-simulation");
        thread.setDaemon(true);
        return thread;
    });
    private static final int STEPS_PER_UPDATE = 4;
    private static final int MAX_EDGE_VISITS = 2_000_000;
    private static final Semaphore SLOTS = new Semaphore(8);

    private final NeuralGraph graph;
    private final float[] voltage;
    private float[] current;
    private float[] next;
    private final AtomicBoolean busy = new AtomicBoolean();
    private volatile MotorOutput output = new MotorOutput(0, 0, 0, 0, false);
    private int sensorySample;

    public record MotorOutput(int leftFlight, int rightFlight, int escape,
                              int totalSpikes, boolean budgetReached) { }

    public NeuralBrain(NeuralGraph graph) {
        this.graph = graph;
        this.voltage = new float[graph.neuronCount()];
        this.current = new float[graph.neuronCount()];
        this.next = new float[graph.neuronCount()];
    }

    public MotorOutput output() { return output; }

    public void submit(float leftVision, float rightVision, float fruitSmell, float fruitTaste) {
        submit(leftVision, rightVision, fruitSmell, fruitTaste, 0.0F);
    }

    public void submit(float leftVision, float rightVision, float fruitSmell, float fruitTaste,
                       float rewardSignal) {
        if (!busy.compareAndSet(false, true)) return;
        if (!SLOTS.tryAcquire()) {
            busy.set(false);
            return;
        }
        WORKER.execute(() -> {
            try {
                output = update(leftVision, rightVision, fruitSmell, fruitTaste, rewardSignal);
            } catch (RuntimeException exception) {
                Sinek.LOGGER.error("MaleCNS simulation failed", exception);
            } finally {
                busy.set(false);
                SLOTS.release();
            }
        });
    }

    private MotorOutput update(float leftVision, float rightVision, float fruitSmell, float fruitTaste,
                               float rewardSignal) {
        stimulate(NeuralGraph.VISUAL_LEFT, leftVision, 96);
        stimulate(NeuralGraph.VISUAL_RIGHT, rightVision, 96);
        stimulate(NeuralGraph.OLFACTORY, fruitSmell, 96);
        stimulate(NeuralGraph.GUSTATORY, fruitTaste, 48);
        // Bounded game reward modulates excitatory gain; the connectome weights stay fixed.
        float rewardGain = 1.0F + 0.2F * Math.max(0.0F, Math.min(1.0F, rewardSignal));
        sensorySample++;

        int left = 0;
        int right = 0;
        int escape = 0;
        int spikes = 0;
        boolean budgetReached = false;
        for (int step = 0; step < STEPS_PER_UPDATE; step++) {
            int edgeVisits = 0;
            for (int neuron = 0; neuron < voltage.length; neuron++) {
                float potential = Math.max(-2.0F, voltage[neuron] * 0.85F + current[neuron]);
                current[neuron] = 0.0F;
                if (potential < 1.0F) {
                    voltage[neuron] = potential;
                    continue;
                }
                voltage[neuron] = 0.0F;
                spikes++;
                int tag = graph.outputTag(neuron);
                if ((tag & 1) != 0) left++;
                if ((tag & 2) != 0) right++;
                if ((tag & 12) != 0) escape++;

                // These transmitter signs are a model assumption; receptor types are not in this table.
                int transmitter = graph.neurotransmitter(neuron);
                float sign = transmitter == 1 ? 1.0F
                    : (transmitter == 2 || transmitter == 3 || transmitter == 4 ? -1.0F : 0.0F);
                if (sign == 0.0F) continue;
                int end = graph.lastEdge(neuron);
                for (int edge = graph.firstEdge(neuron); edge < end; edge++) {
                    if (++edgeVisits > MAX_EDGE_VISITS) {
                        budgetReached = true;
                        break;
                    }
                    next[graph.target(edge)] += sign * (sign > 0 ? rewardGain : 1.0F)
                        * Math.min(graph.weight(edge), 200) * 0.005F;
                }
                if (budgetReached) break;
            }
            if (budgetReached) break;
            float[] swap = current;
            current = next;
            next = swap;
        }
        if (budgetReached) {
            // Do not carry a half-computed wave into the next update.
            java.util.Arrays.fill(current, 0.0F);
            java.util.Arrays.fill(next, 0.0F);
        }
        return new MotorOutput(left, right, escape, spikes, budgetReached);
    }

    private void stimulate(int channel, float strength, int maxCells) {
        if (strength <= 0.0F) return;
        int[] cells = graph.channel(channel);
        if (cells.length == 0) return;
        int samples = Math.min(maxCells, cells.length);
        int start = sensorySample % cells.length;
        for (int i = 0; i < samples; i++) {
            int index = cells[(start + i * cells.length / samples) % cells.length];
            current[index] += strength * 1.25F;
        }
    }
}
