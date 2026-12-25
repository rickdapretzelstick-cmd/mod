# Fast tests: rerun gametests in under 10 seconds

## The problem
`./gradlew build` takes about 80 s for the server gametests alone:
- about 6 s of Gradle overhead;
- about 15 s booting Minecraft and loading the test world;
- about 32 s running all 268 tests;
- the rest is compiling and checks.

Fixing one Miwa timing number and checking it costs a minute or more each time. That is too slow to iterate on.

## Goal
After a one-time warm-up, a change plus a rerun of the tests it affects comes back in **under 10 seconds**,
compile included. The full suite should also get as close to that as the tests allow. The normal
`./gradlew build` stays the bar for pushing; this tool only shortens the loop before it.

## Design: a warm test server (`testd`)
1. **Keep the game test server alive.**
   - A mixin on `GameTestServer` is active only when `-Djjk.testd.port=<port>` is set, so normal builds are
     untouched.
   - In that mode the server doesn't halt when its tests finish. It waits for the next request.
   - It starts with nothing selected, so the warm-up is only the boot.
   - **Interface:** a localhost socket that takes one line per request: `run <selector>`. `<selector>` is the
     vanilla test-selector syntax (`jjk-test:miwa_*`, `*:*`).
   - **Server side:** it builds the batches exactly as vanilla does (`GameTestBatchFactory.divideIntoBatches`,
     skipping manual-only tests) and runs them on the server thread with a fresh `MultipleTestTracker`.
   - **Reply:** one line per failed test (`FAIL <id> <message>`), then
     `DONE <total> <failed> <ms>`.
   - Each run uses a new random grid position, like vanilla does, so runs don't share blocks.
   - The game test server already runs ticks back to back (it never sleeps between ticks), so tests run as fast as
     the CPU allows.
2. **Swap code into the running server (HotSwap).**
   - The warm server starts with a JDWP agent on localhost.
   - After compiling, a small JDI tool (`tools/testd/HotSwap.java`, run as a single-file Java program) finds every
     `.class` under `build/classes/java/{main,gametest}` that changed since the last swap. It redefines those the
     JVM has loaded. Classes not loaded yet are read fresh from disk anyway, because the dev classpath points
     straight at those folders.
   - **Restart when needed:** HotSwap only changes method bodies. Adding a field or method, or a new lambda, is
     refused. The tool then says so and restarts the server automatically (about 20 s, still faster than a build).
   - Resource changes (JSON clips, structures) also restart.
3. **Compile fast.**
   - Use the Gradle daemon with only `compileJava compileGametestJava`. No resources, remapping or checks.
   - Incremental compilation keeps a one-file change to a few seconds. If that turns out too slow, compile with
     `javac` directly against the classpath Gradle wrote out.
4. **One command, `tools/testd/testd`:**
   - `testd start`: boots the warm server in the background, logging to `build/testd/server.log`.
   - `testd run <selector>`: compiles, HotSwaps (or restarts), runs the tests and prints the results with timings.
     The exit code is 0 when everything passed.
   - `testd stop`.
   - `testd loop <selector> N`: reruns the same tests N times to shake out flaky ones. Fresh positions and fresh
     randomness each time. This is the tool for the "flaky Yuta domain" item.
   - **Shorthand:** a bare class name such as `testd run MiwaGameTests` expands to that class's test prefix
     (`jjk-test:miwa_game_tests_*`).
5. **Make the suite itself faster.**
   - Measure which batches dominate the 32 s, using per-batch timings from the warm server.
   - Shorten the slow ones without weakening what they assert (oversized waits, needlessly long `maxTicks`
     ceilings, heavy setups).
   - Never skip, disable or loosen a test to get speed.

## Rules
- The mixin and daemon live in the gametest source set only. They never ship in the mod jar.
- Off by default: with no `jjk.testd.port`, the server behaves exactly as before. CI and `./gradlew build` are unchanged.
- Never commit a swapped `fabric.mod.json`. The daemon needs no list changes, because it uses the registered tests.
- Report honestly: the tool prints wall time per stage (compile, swap, tests) so the 10-second claim can be checked
  every time.

## Done when
- `testd run MiwaGameTests` after a one-line change in a Miwa ability finishes in under 10 s, compile included.
- `testd loop <flaky test> 20` runs and shows the pass rate.
- `./gradlew build` is still green and unchanged in behaviour.

## Result (measured)
- `tools/testd/testd run MiwaGameTests` with no change: 3.6 s. After a one-line change in a test file: 5.7 s. After a
  one-line change in mod code: 3.5–5 s (javac of the changed file, hot-swap, run).
- Full suite on one warm server: 31–35 s, about the same as the tests inside a normal build, without the Gradle and boot
  overhead. Across 4 servers (`run all`): 26.5 s. On a 4-core machine, 4 servers fight over CPU, so 4× servers only
  gives about 1.3×.
- Profiling found that clearing test areas spent about a third of the server thread waking neighbours of blocks that
  never changed. `StructureClearMixin` now skips that only for unchanged blocks. It is on in normal builds too, which
  are still green.
- The rest of the full-run cost is the sequential tick count (about 7,900 ticks) and world generation for each test
  grid. Reusing a pre-generated test area per server is the next step if the full suite needs to get faster.
- The tool already found flaky tests: the Miwa crosscut and rush tests, plus a few domain and world-restoration tests
  that fail only when certain other tests share their batch.
