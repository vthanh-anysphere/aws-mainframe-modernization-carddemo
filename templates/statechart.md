# Statechart: <flow name>

Copy to `modernization/statecharts/<flow>.md` and declare it as `statechart` evidence.

For state-heavy financial logic (posting, settlement, batch restart/checkpoint, rounding allocation).
A human reviews this page and the property tests it names; the diagram is generated from the code
where possible (the settlement reference slice: `SettlementMachine.mermaid()`).

Legacy evidence: <program:line of each status MOVE / EVALUATE that changes state>

```mermaid
stateDiagram-v2
    [*] --> PENDING
    PENDING --> AUTHORISED: AUTH (funds held)
    PENDING --> REJECTED: RJCT
    AUTHORISED --> SETTLED: STTL (hold posted)
    AUTHORISED --> REVERSED: RVSL (hold released)
    SETTLED --> REVERSED: RVSL (refund)
    REJECTED --> [*]
    REVERSED --> [*]
```

## Invariants

Each invariant is a jqwik property or a stateful `ActionChain` test; list the test that checks it.

| Invariant | Test |
|---|---|
| Money is conserved: balance + holds + settled - refunds is constant for every event sequence | <SettlementStatefulPropertyTest> |
| No transition out of a terminal state; a rejected event leaves every amount unchanged | <...> |
| Every event gets exactly one reply code, the legacy code for that state | <...> |
| Rounding: the rounded parts of an allocation sum to the rounded total (remainder rule from the source) | <...> |

## Optional: TLA+ model

Worth it when the flow has concurrency, retries or restart (checkpoint/restart, two-phase posting).
Check with TLC (not part of the kit's toolchain) and attach the output as evidence.

```tla
---- MODULE Settlement ----
EXTENDS Integers
CONSTANTS Amount
VARIABLES state, balance, held
Init == state = "PENDING" /\ balance = 100 /\ held = 0
Auth == state = "PENDING" /\ balance >= Amount /\ state' = "AUTHORISED" /\ held' = Amount /\ balance' = balance - Amount
Settle == state = "AUTHORISED" /\ state' = "SETTLED" /\ held' = 0 /\ UNCHANGED balance
Reverse == state = "AUTHORISED" /\ state' = "REVERSED" /\ balance' = balance + held /\ held' = 0
Next == Auth \/ Settle \/ Reverse
Conserved == state \in {"PENDING", "AUTHORISED", "REVERSED"} => balance + held = 100
====
```
