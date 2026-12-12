# Ad Performance Aggregator (FV-SEC001)

High-throughput Java 25 CLI that aggregates ~1 GB advertising performance CSV datasets (`26.8M+` rows) by `campaign_id` and outputs `top10_ctr.csv` and `top10_cpa.csv`.

Built for the [FV-SEC001 Software Engineer Challenge](docs/CHALLENGE.md) with zero runtime dependencies, combining 1BRC/HFT-inspired parsing techniques (`MemorySegment` mmap, SWAR byte scanning, work-stealing chunks, thread-local flat hash tables, fixed-point arithmetic) with an independent `simple` reference engine verified via differential testing.

---

## Requirements & Setup

### Option 1: Local JDK 25 + Maven

- **Java 25 LTS** (e.g., Eclipse Temurin `25.x-tem` via [SDKMAN](https://sdkman.io/))
- **Maven 3.9+**

```bash
# Install JDK 25 & Maven with SDKMAN (Linux / WSL / macOS)
sdk install java 25.0.5.1-tem
sdk install maven

# Build & run all unit/differential/end-to-end tests
mvn -q package
```

This produces `target/ad-aggregator.jar` with `vn.flinters.adagg.Main` configured as `Main-Class`. No extra JVM flags are required.

### Option 2: Docker

```bash
docker build -t ad-aggregator .
```

### Dataset

Unzip the provided dataset (on WSL/Windows, unzip onto a native Linux path rather than `/mnt/*` for realistic disk/page-cache performance):

```bash
mkdir -p ~/data
unzip -o ad_data.csv.zip -d ~/data
```

---

## Usage

```bash
java -jar target/ad-aggregator.jar --input <csv> --output <dir> [--threads N] [--engine fast|simple]
```

**Options:**
- `--input <csv>`: Path to input CSV file (required).
- `--output <dir>`: Output directory for `top10_ctr.csv` and `top10_cpa.csv` (created automatically if missing; required).
- `--threads N`: Worker thread count for `fast` engine (default: `Runtime.getRuntime().availableProcessors()`).
- `--engine fast|simple`: Aggregation engine (`fast` by default). Automatically falls back to `simple` with a warning on `stderr` if the CSV header has columns in non-canonical order.

**Docker run example:**

```bash
docker run --rm -v ~/data:/data -v "$PWD/results":/out \
  ad-aggregator --input /data/ad_data.csv --output /out
```

**Exit codes:**
- `0`: Success.
- `1`: Runtime I/O error or `long` arithmetic overflow (`Math.addExact`).
- `2`: Invalid CLI arguments, missing/unreadable/directory input path, or invalid CSV header.

**Output artifacts in this repository:**
- [`results/top10_ctr.csv`](results/top10_ctr.csv)
- [`results/top10_cpa.csv`](results/top10_cpa.csv)

---

## Libraries Used

- **Runtime:** None (Java 25 standard library only: `java.lang.foreign.MemorySegment`, `FileChannel`, `BigDecimal`, `Thread.ofPlatform()`). No `sun.misc.Unsafe`, no `jdk.incubator.vector`.
- **Test:** JUnit Jupiter `5.11.4` (`org.junit.jupiter:junit-jupiter`).

---

## Architecture

Two engines implement `Aggregator` ([`Aggregator.java`](src/main/java/vn/flinters/adagg/engine/Aggregator.java)):

| Component | Purpose / Technique | Rationale |
|---|---|---|
| [`FastAggregator`](src/main/java/vn/flinters/adagg/engine/fast/FastAggregator.java) | `FileChannel.map` + `Arena.ofShared()` | Zero-copy `MemorySegment` mmap supporting files > 2 GB without `sun.misc.Unsafe` warnings. |
| [`ChunkPlanner`](src/main/java/vn/flinters/adagg/engine/fast/ChunkPlanner.java) | 4 MiB newline-aligned chunks + `AtomicInteger` work-stealing | Workers pull chunks dynamically so faster threads absorb skew without lock contention. |
| [`Swar`](src/main/java/vn/flinters/adagg/engine/fast/Swar.java) | 8-byte `JAVA_LONG_UNALIGNED` (LE) delimiter search | Locates `,` and `\n` 8 bytes at a time using exact has-zero-byte bit-twiddling (`(x - 0x01...) & ~x & 0x80...`). |
| [`RowParser`](src/main/java/vn/flinters/adagg/engine/fast/RowParser.java) | Single-pass forward byte parser + fixed-point micros | Parses ID, SWAR-validated `YYYY-MM-DD`, integers, and `spend` (`long` micro-USD, `USD × 10⁶`) in one pass over `MemorySegment`, falling back to full validation only on malformed/EOF-edge lines. |
| [`CampaignTable`](src/main/java/vn/flinters/adagg/engine/fast/CampaignTable.java) | Thread-local open-addressing hash table (SoA + short-key `long`) | Struct-of-arrays (`long[]` totals + packed `long[] shortKeys` for `1–8` byte IDs) fits 50 campaigns in L1 cache; `String` keys are materialized once per campaign at merge time. |
| [`SimpleAggregator`](src/main/java/vn/flinters/adagg/engine/simple/SimpleAggregator.java) | `BufferedReader` + `BigDecimal` + `HashMap` | Independent reference oracle supporting arbitrary column order, verified identical to `fast` across 54 parameterized `DifferentialTest` cases. |
| [`Fractions`](src/main/java/vn/flinters/adagg/report/Fractions.java) | 128-bit cross-multiplication (`Math.multiplyHigh`) | Compares CTR and CPA ratios without `double` precision loss or rounding distortion. |

---

## Benchmarks

Measured with [`scripts/bench.sh`](scripts/bench.sh) — full raw output in [`benchmarks/2026-12-12-bench.log`](benchmarks/2026-12-12-bench.log).

- **Machine:** Intel Core i5-8250U @ 1.60 GHz (4 logical CPUs), 5.8 GiB RAM, WSL2 Linux (`6.18.58.1`), Temurin `25.0.5.1+2-LTS`
- **Dataset:** `ad_data.csv` on Linux filesystem (`~/data/ad_data.csv`, `1,043,304,870` bytes / `995 MiB`, `26,843,544` rows, `50` campaigns, `0` rejected, warm OS page cache)

| Mode | Runs | Median `elapsed_ms` | Median `wall_ms` | Peak RSS (`/usr/bin/time -v`) | `rss_anon_mb` (JVM/Heap) |
|---|---:|---:|---:|---:|---:|
| `fast` (4 threads, default) | 5 | **1,873 ms** (best: 1,779 ms) | **2,041 ms** | 1,049.7–1,054.3 MiB | 33.1–37.7 MiB |
| `fast` with `-Xmx64m` | 1 | **2,156 ms** | **2,265 ms** | 1,053.5 MiB | 36.6 MiB |
| `fast` + JDK 25 AOT cache (optional) | 5 | **1,339 ms** (best: 1,016 ms) | **1,436 ms** | 1,064.0 MiB (training) | 51.7 MiB |
| `simple` (1 thread, reference) | 1 | **12,667 ms** | **12,785 ms** | 194.3 MiB (`198,980 KB`) | 164.8 MiB |

*(Reference: a single-threaded Python scan of the same file took ~312s including decompression.)*

### Understanding Peak RSS vs Heap with `mmap`

When `fast` maps the 995 MiB CSV file via `FileChannel.map`, Linux accounts the accessed page-cache pages of the mapped file (`RssFile`) in the process's **Peak RSS** (`VmHWM` ≈ `1,054 MiB`). Those file-backed pages are clean OS page-cache pages that the kernel can evict or reclaim at any time—not JVM heap allocations.

Two measurements confirm that actual process memory is tiny and independent of file size:
1. **`rss_anon_mb` is only ~33–38 MiB** (compared to `164.8 MiB` anonymous memory in `simple`), because `fast` allocates no per-row strings or `BigDecimal` objects and stores only 50 campaign slots per thread. *(Note: `RunSummary` prints `rss_file_mb ≈ 25 MiB` because `MemoryStats.readCurrent()` executes after `Arena.ofShared().close()` unmaps the file, while `peak_rss_mb` reflects `VmHWM` during the map.)*
2. **Running with `-Xmx64m` succeeds cleanly in `2,156 ms`**, proving heap usage stays well under 64 MiB on a 1 GB file.

### Optional Tuning (Chunk Size & JDK 25 AOT Cache)

- **Chunk size sweep** (pre-optimization baseline, 5 runs each, `elapsed_ms`): `1 MiB` median `3,011 ms`, `4 MiB` median `3,063 ms`, `16 MiB` median `3,124 ms`. Since `1 MiB` was within `<2%` of `4 MiB` (below our 10% change threshold), `4 MiB` remains the default.
- **JDK 25 AOT cache (optional):** Eliminates JIT warmup for short ~1–2s CLI runs (`1,873 ms` → `1,339 ms` median, `1,016 ms` best):
  ```bash
  java -XX:AOTCacheOutput=app.aot -jar target/ad-aggregator.jar --input ~/data/ad_data.csv --output /tmp/out
  java -XX:AOTCache=app.aot -jar target/ad-aggregator.jar --input ~/data/ad_data.csv --output results/
  ```

---

## Non-Obvious Design Decisions

- **Row validation & error precedence:** Both engines enforce identical rules. Blank lines (including `\r\n`-only lines) are ignored rather than counted as malformed. Trailing `\r` before `\n` is stripped, and a final line without `\n` is valid. Field count (`!= 6` commas/fields → `WRONG_FIELD_COUNT`) is checked first before column-level rules (`INVALID_CAMPAIGN_ID` 1–64 UTF-8 bytes, `INVALID_DATE` `DDDD-DD-DD` with month `01–12` and day `01–31`, `INVALID_IMPRESSIONS`/`CLICKS`/`CONVERSIONS` 1–15 ASCII digits, `INVALID_SPEND` `D{1,12}` or `D{1,12}.D{1,6}`). Up to 5 earliest malformed rows (by line or byte offset) are reported to `stderr`.
- **Exact ranking & tie-breaking:** In `ad_data.csv`, all top-10 CTR campaigns round to `0.0275`. Ranking compares exact unrounded fractions `clicks / impressions` (CTR descending) and `spendMicros / conversions` (CPA ascending) via 128-bit cross-multiplication (`Math.multiplyHigh`), breaking exact ties by `campaign_id` ascending (`String.compareTo`).
- **Rounding & zero denominators:** Output values use `BigDecimal` with `RoundingMode.HALF_UP` (`total_spend` 2 decimals, `CTR` 4 decimals, `CPA` 2 decimals). Campaigns with `total_impressions == 0` are excluded from `top10_ctr.csv` (and emit an empty `CTR` field if present in `top10_cpa.csv`); campaigns with `total_conversions == 0` are excluded from `top10_cpa.csv` and emit an empty `CPA` field in `top10_ctr.csv`.
- **Fixed-point money (`long spendMicros`):** `spend` is accumulated as micro-USD (`USD × 10⁶`) using `Math.addExact` to prevent floating-point drift and detect overflow (exiting with code `1`).
- **Header handling:** UTF-8 BOM (`EF BB BF`) and surrounding whitespace on header column names are handled automatically so Excel-exported CSVs work out of the box.

---

## Additional Files

- Original challenge brief: [`docs/CHALLENGE.md`](docs/CHALLENGE.md)
- AI coding prompts: [`PROMPTS.md`](PROMPTS.md)
- Benchmark logs: [`benchmarks/2026-12-12-bench.log`](benchmarks/2026-12-12-bench.log)
