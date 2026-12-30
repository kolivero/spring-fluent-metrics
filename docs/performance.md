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
| Held counter `increment()` | 4.48 ns | 4.50 ns | 0 B → 0 B |
| Timer `record(Duration)` | 17.86 ns | 18.04 ns | 0 B → 0 B |
| Summary `record(amount)` | 17.83 ns | 17.98 ns | 0 B → 0 B |
| Timer `time(Supplier)` | 38.93 ns | 40.43 ns | 0 B → 0 B |
| Counter, fixed tags, resolved per call | 12.30 ns | 21.35 ns | 144 B → 208 B |
| Counter, one dynamic tag, resolved per call | 15.91 ns | 27.01 ns | 144 B → 240 B |
| Trace, both with the `outcome` tag | 325.06 ns (±17) | 336.58 ns (±30) | 1852 B → 2004 B |
| No-op instance, per call | n/a | 19.32 ns | 224 B |

Diagnostics for the per-call path (counter creation only):

| Step | Time | Allocation |
|---|---|---|
| Fluent counter, no tags | 5.81 ns | 56 B |
| Fluent counter, fixed tags | 8.73 ns | 128 B |
| Raw `Tags.of(...)` | 3.90 ns | 72 B |

## Decision

- **Held instruments have no measurable overhead.** Once an instrument is held in a field, or injected with `@Metric`, recording is within noise of raw Micrometer and allocates nothing.
- **Resolving an instrument on every call has a cost:** about 9 to 11 ns and 64 to 96 B more than the raw equivalent. It comes from the bounded name memo lookup and the small immutable wrapper objects. Name validation stays on this path on purpose.
- **A no-op instance still allocates per call,** because it keeps no meters and so builds a throwaway one each time.
- **Hot paths:** hold the instrument in a field, or inject it with `@Metric`, rather than calling `metrics.counter(...)` on every request.
- **Traces** are dominated by the Observation API itself. The fluent layer adds about 4% time, within the run-to-run error. Trace allocation varies between runs, so treat the difference in the table as indicative.
- **The `outcome` tag is not free.** It is one extra tag on the timer, so Micrometer builds a larger meter id on every stop. When the tag was added, a raw trace measured about 242 ns and 1460 B without it and about 350 ns and 1980 B with it. That cost comes from Micrometer, not the library, and is the price of splitting successes from failures. The shared constant `KeyValue`s keep the library's own share at zero allocation.
