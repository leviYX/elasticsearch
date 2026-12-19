# JFR rejection event allocation experiment

Run from the benchmarks directory on macOS or Linux with JAVA_HOME set and a JDK that includes JFR.

```sh
mkdir -p /tmp/bench
../gradlew run --args "org.elasticsearch.index.PressureJfrBenchmark -wi 3 -i 5 -w 500ms -r 500ms -f 3 -t 1 -prof gc -foe true -rf json -rff /tmp/bench/pressure-gc.json" --max-workers=4 --console=plain 2>&1 | tee /tmp/bench/pressure-gc.log | tail -12
```

Each variant runs in separate JVM forks. The baseline is a renamed copy of the parent IndexingPressure. Current uses the PR code. Guard adds a lazy, cached EventType.isEnabled() check before calling the same emit method.

The none variants start no recording. The off variants start a recording with the event disabled by default. The on variants enable the event explicitly. Setup exercises a rejection and checks the event state in both patched variants. The accepted method admits and releases 1 KiB. The rejected method catches the exception for an 11 KiB reservation at a 10 KiB coordinating limit.

Allocation-scores are in [allocation-scores.json](allocation-scores.json). Each array contains three forks with five measurements each. On JDK 27.0.1.1, accepted operations used about 16 B/op and rejected operations about 256 B/op across all variants. No consistent benefit from the extra guard was evident. These are warm single-threaded measurements. They exclude first use and do not measure JFR native buffer consumption, recording volume or cluster throughput.

The earlier [timing-only experiment](https://github.com/leviYX/elasticsearch/tree/517813da413dc747448bee6398bb57542a7b9f1a/jfr-170743) includes the original harness, recording image and scores.
