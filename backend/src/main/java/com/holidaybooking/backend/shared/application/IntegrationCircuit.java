package com.holidaybooking.backend.shared.application;

import io.micrometer.core.instrument.MeterRegistry;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.concurrent.ConcurrentHashMap;

/** Per-channel circuit: five failures open for 30 seconds; exactly one half-open probe. */
@Component
public class IntegrationCircuit {
    private static final class State {
        int failures;
        long openUntil;
        boolean probing;
        long generation;
    }

    public record Permit(String channel, long generation) {}

    private final ConcurrentHashMap<String, State> states = new ConcurrentHashMap<>();
    private final Clock clock;
    private final MeterRegistry metrics;

    public IntegrationCircuit(Clock clock, MeterRegistry metrics) {
        this.clock = clock;
        this.metrics = metrics;
    }

    public void duration(String channel, long nanos) {
        metrics.timer("holiday.integration.duration", "channel", channel)
                .record(nanos, java.util.concurrent.TimeUnit.NANOSECONDS);
    }

    public Permit tryAcquire(String channel) {
        State state = states.computeIfAbsent(channel, key -> new State());
        synchronized (state) {
            if (state.failures < 5) return new Permit(channel, state.generation);
            if (clock.millis() < state.openUntil || state.probing) {
                metrics.counter(
                                "holiday.integration.calls",
                                "channel",
                                channel,
                                "outcome",
                                "circuit_open")
                        .increment();
                return null;
            }
            state.probing = true;
            return new Permit(channel, state.generation);
        }
    }

    public void complete(Permit permit, boolean healthy) {
        State state = states.get(permit.channel());
        synchronized (state) {
            // A delayed result from before the circuit opened must never complete its probe.
            if (permit.generation() == state.generation) {
                state.probing = false;
                if (healthy) {
                    state.failures = 0;
                    state.openUntil = 0;
                } else if (++state.failures >= 5) {
                    state.openUntil = clock.millis() + 30_000;
                    state.generation++;
                }
            }
        }
        metrics.counter(
                        "holiday.integration.calls",
                        "channel",
                        permit.channel(),
                        "outcome",
                        healthy ? "accepted" : "failure")
                .increment();
    }
}
