# Indexing pressure rejection experiment

The baseline copies the parent version of IndexingPressure under a different class name. All three variants start a recording. Only the enabled variant activates the custom event. The sample recording is separate from the timed methods. The image shows jfr print output with the thread line omitted.

Run from benchmarks on macOS or Linux.

```sh
mkdir -p /tmp/bench
../gradlew run --args "org.elasticsearch.index.PressureJfrBenchmark -wi 3 -i 5 -w 500ms -r 500ms -f 3 -t 1 -rf json -rff /tmp/bench/pressure170743.json" --max-workers=4 --console=plain 2>&1 | tee /tmp/bench/pressure170743.log | tail -22
jfr print --events org.elasticsearch.IndexingPressureRejection /tmp/bench/pressure170743.jfr
```
