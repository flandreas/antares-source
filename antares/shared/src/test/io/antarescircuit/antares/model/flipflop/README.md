The flip-flop behavior tests use Antares TestCase scripts against a single built-in
component wrapped in an in-memory circuit by `FlipFlopTestCircuit`. Each test shows
its component configuration and a literal table of physical signal levels.

Shared test infrastructure lives in `model.flipflop`, SR tests in
`model.flipflop.sr`, and D tests in `model.flipflop.d`. The JVM persistence tests
use the same D package in the JVM test source set.

Each `run` block starts a fresh simulation and retains state between its rows.
`^0` and `^1` apply an input after the ordinary inputs settle; they do not generate
a pulse. Every row checks both Q and !Q. Active-low port names are quoted, and
their table entries remain physical levels: zero asserts an active-low input.

The SR suite replaces `AbstractSRFlipFlopTest` and its four subclasses:

| Test class | Coverage |
| --- | --- |
| `SRFlipFlopNoTriggerTest` | Initialization, immediate set/reset, and hold; active-high and active-low S/R |
| `SRFlipFlopEdgeTriggerTest` | Set/reset only on the active edge; asynchronous preset/clear and release; both polarities of S, R, PRE, and CLR |
| `SRFlipFlopLevelTriggerTest` | Set/reset while enabled and hold while disabled; asynchronous overrides and release; both polarities of S, R, PRE, and CLR |
| `SRFlipFlopMasterSlaveTest` | Sampling and publication for all eight S/R/clock polarity combinations, set priority for both input polarities, pending-state cancellation by preset/clear for both polarities, restart, and initialization |

Every script begins by checking initialization. Restart and initialization tests
also specify physical `inputStartValues` so that the clock is already high at
startup. This lets the first falling edge reveal an incorrectly retained sample,
without an intervening rising edge overwriting it.
The wrapper propagates startup data before the clock so that initialization
protection is tested with an asserted set input already present.

Two direct execution regressions remain in `sr/SRFlipFlopExecutionTest.kt`:
queued input/clock snapshots before calculation and clearing pending state when
master/slave mode changes. Settled script rows cannot queue two clock edges before
calculation or change a component property during a simulation. These tests are
standalone and do not use the removed inheritance hierarchy.

`DFlipFlopTest` contains only the D-specific state-selection cases: asserted data
sets Q and deasserted data resets Q, for both data polarities in edge and level
modes. Shared clock polarity, master/slave timing, asynchronous preset/clear,
initialization, and restart are covered by the SR suite and are not repeated here.
This replaces the original direct D behavior test and the shared-behavior checks
formerly in `AbstractFlipFlopTest`.

`d/DFlipFlopExecutionTest.kt` checks that D's state selection uses the sampled data
when the live D input changes before calculation. The SR snapshot test exercises
SR's separate state-selection implementation. D-only port naming, required-trigger
configuration, and persistence rules remain in `DFlipFlopConfigurationTest` and
the JVM `DFlipFlopStoreTest`; those are not circuit signal scenarios.

Run the script suite and focused model regressions with:

```sh
./gradlew :antares:jvmTest --tests 'io.antarescircuit.antares.model.flipflop.*'
```
