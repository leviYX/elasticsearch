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
import java.nio.file.Path;
import java.io.IOException;

/** Compare single-threaded pressure accounting with a recording running in every fork. */
@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
public class PressureJfrBenchmark {
    static { BenchmarkLogging.configure(); }
    @Param({"baseline","disabled","enabled"})
    public String variant;
    private BaselinePressure original;
    private IndexingPressure patched;
    private boolean baseline;
    private Recording recording;
    private static final String EVENT = "org.elasticsearch.IndexingPressureRejection";

    @Setup
    public void setup() throws IOException {
        var settings = Settings.builder().put(IndexingPressure.MAX_COORDINATING_BYTES.getKey(), "10KB")
            .put(IndexingPressure.MAX_PRIMARY_BYTES.getKey(), "12KB").put(IndexingPressure.MAX_REPLICA_BYTES.getKey(), "15KB").build();
        original = new BaselinePressure(settings);
        patched = new IndexingPressure(settings);
        baseline = variant.equals("baseline");
        if (variant.equals("enabled")) {
            try (var sample = new Recording()) {
                sample.enable(EVENT);
                sample.start();
                try (var first = patched.markCoordinatingOperationStarted(1,1024,false);
                     var second = patched.markReplicaOperationStarted(1,2048,false)) {
                    try { patched.markCoordinatingOperationStarted(1,8192,false); } catch (EsRejectedExecutionException expected) {}
                    try { patched.markPrimaryOperationStarted(1,10240,false); } catch (EsRejectedExecutionException expected) {}
                    try { patched.markReplicaOperationStarted(1,14336,false); } catch (EsRejectedExecutionException expected) {}
                }
                sample.stop();
                sample.dump(Path.of("/tmp/bench/pressure170743.jfr"));
            }
        }
        recording = new Recording();
        recording.setMaxSize(33554432L);
        if (variant.equals("enabled")) recording.enable(EVENT);
        recording.start();
        if (reject() == null) throw new AssertionError();
    }
    @Benchmark
    public void accept() {
        if (baseline) original.markCoordinatingOperationStarted(1,1024,false).close();
        else patched.markCoordinatingOperationStarted(1,1024,false).close();
    }
    @Benchmark
    public EsRejectedExecutionException reject() {
        try {
            if (baseline) original.markCoordinatingOperationStarted(1,11264,false).close();
            else patched.markCoordinatingOperationStarted(1,11264,false).close();
            return null;
        } catch (EsRejectedExecutionException expected) { return expected; }
    }
    @TearDown
    public void close() { recording.close(); }
}
