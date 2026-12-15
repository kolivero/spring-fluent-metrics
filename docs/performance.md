# Performance

Measured with JMH (`-prof gc`, 2 forks, 3 warmup + 5 measurement iterations of 1 s each).

- Machine: Apple M4
- JDK: Temurin 21.0.13.1
- Micrometer: 1.15.12 (Spring Boot 3.5.16 BOM)

Reproduce with the command in [CONTRIBUTING.md](../CONTRIBUTING.md).
Numbers are indicative; compare raw against fluent on your own hardware.

## Results

| Scenario | Raw Micrometer | Fluent | Allocation (raw → fluent) |
|---|---|---|---|
| Held counter `increment()` | 4.41 ns | 4.52 ns | 0 B → 0 B |
| Timer `record(Duration)` | 17.99 ns | 18.26 ns | 0 B → 0 B |
| Summary `record(amount)` | 18.04 ns | 18.18 ns | 0 B → 0 B |
| Timer `time(Supplier)` | 40.29 ns | 41.92 ns | 0 B → 0 B |
| Counter, fixed tags, resolved per call | 12.28 ns | 18.25 ns | 144 B → 176 B |
| Counter, one dynamic tag, resolved per call | 15.99 ns | 20.44 ns | 144 B → 176 B |
| Trace, both with the `outcome` tag | 349.59 ns | 369.76 ns (±71) | 1980 B → 1948 B |
| No-op instance, per call | n/a | 16.60 ns | 176 B |

Diagnostics for the per-call path (counter creation only):

| Step | Time | Allocation |
|---|---|---|
| Fluent counter, no tags | 4.97 ns | 56 B |
| Fluent counter, fixed tags | 8.16 ns | 128 B |
| Raw `Tags.of(...)` | 3.99 ns | 72 B |

## Decision

- **Held instruments have no measurable overhead.** Once an instrument is held in a field, or injected with `@Metric`, recording is within noise of raw Micrometer and allocates nothing.
- **Resolving an instrument on every call costs a small, accepted overhead:** about 5 to 6 ns and 32 B more than the raw equivalent. It comes from the bounded name memo lookup and the small immutable wrapper objects. Name validation stays on this path on purpose.
- **Hot paths:** hold the instrument in a field, or inject it with `@Metric`, rather than calling `metrics.counter(...)` on every request.
- **Traces** are dominated by the Observation API itself. The fluent layer adds about 3% to 6% time (within the run-to-run error) and no extra allocation.
- **The `outcome` tag is not free.** It is one extra tag on the timer, so Micrometer builds a larger meter id on every stop. A raw trace measured about 242 ns and 1460 B without it and about 350 ns and 1980 B with it. That cost comes from Micrometer, not the library, and is the price of splitting successes from failures. The shared constant `KeyValue`s keep the library's own share at zero allocation.
