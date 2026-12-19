/*
 * Copyright Elasticsearch B.V. and/or licensed to Elasticsearch B.V. under one
 * or more contributor license agreements. Licensed under the "Elastic License
 * 2.0", the "GNU Affero General Public License v3.0 only", and the "Server Side
 * Public License v 1"; you may not use this file except in compliance with, at
 * your election, the "Elastic License 2.0", the "GNU Affero General Public
 * License v3.0 only", or the "Server Side Public License, v 1".
 */

package org.elasticsearch.index;

import org.elasticsearch.benchmark.internal.BenchmarkLogging;
import org.elasticsearch.common.settings.Settings;
import org.elasticsearch.common.util.concurrent.EsRejectedExecutionException;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.TearDown;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import jdk.jfr.Recording;
import java.util.concurrent.TimeUnit;
import jdk.jfr.EventType;
import java.io.IOException;

/** Compare single-threaded pressure accounting in separate JVMs for each recording and implementation. */
@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
public class PressureJfrBenchmark {
    static { BenchmarkLogging.configure(); }
    @Param({"baseline_none","current_none","guard_none","baseline_off","current_off","guard_off","current_on","guard_on"})
    public String variant;
    private BaselinePressure original;
    private IndexingPressure patched;
    private GuardedPressure guarded;
    private boolean baseline;
    private boolean guard;
    private Recording recording;
    private static final String EVENT = "org.elasticsearch.IndexingPressureRejection";

    @Setup
    public void setup() throws IOException {
        var settings = Settings.builder().put(IndexingPressure.MAX_COORDINATING_BYTES.getKey(), "10KB")
            .put(IndexingPressure.MAX_PRIMARY_BYTES.getKey(), "12KB").put(IndexingPressure.MAX_REPLICA_BYTES.getKey(), "15KB").build();
        original = new BaselinePressure(settings);
        patched = new IndexingPressure(settings);
        guarded = new GuardedPressure(settings);
        baseline = variant.startsWith("baseline");
        guard = variant.startsWith("guard");
        if (variant.endsWith("_none") == false) {
            recording = new Recording();
            recording.setMaxSize(33554432L);
            if (variant.endsWith("_on")) recording.enable(EVENT);
            recording.start();
        }
        if (reject() == null) throw new AssertionError();
        if (baseline == false && EventType.getEventType(IndexingPressureRejectionEvent.class).isEnabled() != variant.endsWith("_on")) {
            throw new AssertionError(variant);
        }
    }
    @Benchmark
    public void accept() {
        if (baseline) original.markCoordinatingOperationStarted(1,1024,false).close();
        else if (guard) guarded.markCoordinatingOperationStarted(1,1024,false).close();
        else patched.markCoordinatingOperationStarted(1,1024,false).close();
    }
    @Benchmark
    public EsRejectedExecutionException reject() {
        try {
            if (baseline) original.markCoordinatingOperationStarted(1,11264,false).close();
            else if (guard) guarded.markCoordinatingOperationStarted(1,11264,false).close();
            else patched.markCoordinatingOperationStarted(1,11264,false).close();
            return null;
        } catch (EsRejectedExecutionException expected) { return expected; }
    }
    @TearDown
    public void close() { if (recording != null) recording.close(); }
}
