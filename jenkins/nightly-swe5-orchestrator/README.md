# SWE5 Nightly Orchestrator (POC)

Dummy/POC Jenkins orchestrator pipeline requested by Pradeep. It chains
three **existing** Jenkins jobs to run SWE5 hardware tests for a given
release branch, with optional TestVector and CCR steps. Intended to live
in the `Nightly/TESTJOB/SWE5` Jenkins folder, alongside the jobs it calls.

## Spec (from Pradeep, verbatim via Teams)

1. Trigger SWE5 test
2. Enable CCR and TestVector, by default disabled
3. If enabled — download the s/w, flash, initiate TV (currently only for
   Primary blade)
4. Based on TV percentage, initiate SWE5 (percentage decided in build with
   parameter); if not given, default execute SWE5
5. After SWE5 completion, run CCR; if CCR initiated from SWE5, no need to
   flash

## Jobs involved

| Job | Path | Role | Key release-dependent params |
|---|---|---|---|
| `MPCI_TEST_VECTOR_CHECK` | `Nightly/TESTJOB/SWE5/MPCI_TEST_VECTOR_CHECK` | Optional pre-check | `SWVERSION`, `SWE6_TESTING_CONFIG` (Primary blade `DrvPriBlade` row only, per spec) |
| `MPCI_SWE5_RELEASE_TEST` | `Nightly/MPCI_SWE5_RELEASE_TEST` | Main SWE5 test | `SWVERSION`, `SWE5_TESTING_CONFIG` (all 5 blades) |
| `CCR_METRICS` | `Nightly/TESTJOB/SWE5/CCR_METRICS` | Optional post-step | `SWVERSION`, `ENABLE_FLASHING` (set `false`) |

Everything else on each job (timeouts, recipients, Conan refs, tb_token,
`THRESHOLD_PASS_PERCENTAGE=50`) is static/default — the orchestrator does
not pass those, so each job keeps its own defaults.

## Files

- `Jenkinsfile.dryrun.groovy` — no downstream jobs are triggered; every
  stage just echoes what it would do (with a `SIMULATE_TV_PASS` param to
  exercise the TestVector gate). Use this first to validate the stage/when
  logic in a real Jenkins instance without touching hardware.
- `Jenkinsfile.groovy` — the real pipeline, calling the three jobs above
  via the `build` step.

Both are meant to be pasted inline as a **Pipeline script** (not SCM) into
a new job inside `Nightly/TESTJOB/SWE5` for this draft stage.

## Resolved

- TestVector stays **Primary blade only** (per written spec, not the live
  job's default config)
- SWE5 stage calls `MPCI_SWE5_RELEASE_TEST` (not `MPCI_SWE5_CHECK`)
- `MPCI_SWE5_RELEASE_TEST`'s parameter list has **no CCR-related
  parameter** — confirmed, and `utils.groovy` in `mpci_cx` has no "CCR"
  references either, so CCR is triggered here as an explicit separate
  stage, not delegated to the SWE5 job

## Still open

1. Haven't checked the actual `Jenkinsfile` in the `mpci_cx` repo (only
   `utils.groovy` so far) — need to confirm `MPCI_SWE5_RELEASE_TEST`
   doesn't already trigger CCR internally in its real pipeline stages
2. `MPCI_SWE5_CHECK` was seen failing on its last nightly build — worth
   checking if still broken, though it's no longer used by this
   orchestrator
3. Whether RTB/envelope/repo values per blade stay fixed across releases —
   currently hardcoded in `SWE5_TESTING_CONFIG` / `SWE6_TESTING_CONFIG`
4. Jenkins permission to trigger these three jobs from this orchestrator —
   untested
5. Confirm the job paths in the table above match the real Jenkins
   instance
