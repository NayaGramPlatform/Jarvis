# Agent Tool Registry — Test Plan

This document defines the behavior that must be covered before the registry is considered tested. It is a test specification, not evidence that tests have run.

## Test fixture

Use a fake `JarvisAgentTool` with:
- a stable ID such as `test.echo`;
- a validator that accepts only a required non-blank `message` argument;
- an execution counter and a configurable result or exception.

Use a fake `UserConfirmation` that records the call and can return either approval or rejection.

## Required cases

| Case | Setup / action | Expected result |
|---|---|---|
| Duplicate IDs | Construct registry with two tools sharing one ID | Constructor rejects configuration |
| Blank ID | Construct registry with a blank tool ID | Constructor rejects configuration |
| Whitespace-padded ID | Construct registry with an ID containing leading/trailing whitespace | Constructor rejects configuration |
| Blank description | Construct registry with a blank tool description | Constructor rejects configuration |
| Frozen tool policy | Tool returns a changing spec from a custom getter after registration | Registry continues using the original registered ID and confirmation policy |
| Unknown tool | Execute a call whose ID is not registered | `Rejected`; no tool executes |
| Invalid arguments | Execute a registered tool with missing/blank message | `Rejected`; confirmation and execution are not called |
| Confirmation denied | Valid call; confirmation returns false | `Rejected`; execution is not called |
| Confirmation approved | Valid call; confirmation returns true | Tool executes once and its result is returned |
| Confirmation bypass for safe tool | Valid strictly read-only, local, non-consequential tool explicitly has `requiresUserConfirmation = false` | Confirmation is not called; tool executes once |
| Consequential tool policy | Review a tool that changes data, contacts another person, shares information, or affects an external service | It must declare `requiresUserConfirmation = true`; bypass is not permitted |
| Argument snapshot | Mutate the caller's original mutable map after the call is submitted/suspended at confirmation | Validation, confirmation, and execution observe the same snapshotted values |
| Immutable argument snapshot | Attempt to cast the arguments map to a mutable map and change it from validation or confirmation | Mutation is rejected; execution receives the original validated values |
| Cancellation | Confirmation or execution throws `CancellationException` | Cancellation propagates; it is not converted to a generic failure |
| Validation exception | Validator throws an ordinary exception | Generic `Failure` returned; confirmation and execution are not called |
| Confirmation exception | Confirmation provider throws an ordinary exception | Generic `Failure` returned; tool execution is not called |
| Execution exception | Tool throws an ordinary exception | Generic `Failure` returned; exception details are not exposed |
| Available tools | Query `availableTools()` | Only registered tool specifications are returned |

## Safety invariants

1. A model-proposed tool ID is never sufficient authorization to execute an action.
2. Unknown IDs and invalid arguments fail closed.
3. Confirmation is required by default.
4. Only explicitly registered tool implementations can execute.
5. Validation, confirmation, and execution exceptions must fail closed without leaking internal details into user-facing messages.
6. Coroutine cancellation must remain observable by the caller.
7. Tool IDs, descriptions, and confirmation requirements are snapshotted at registration and cannot drift during execution.
8. Android actions must be implemented as narrowly scoped tools and request only the permissions they need.

## Integration gate

Before adding Android-specific tool implementations:
- restore the complete Android source tree;
- identify the actual Kotlin, Gradle, and Android Gradle Plugin versions;
- confirm the existing test framework and coroutine dependencies;
- place executable tests in the project's established test source set;
- run the tests and record the actual command and result.

Do not mark these cases complete until executable tests pass in the restored project.


## One-shot approval gate cases

The approval gate must also be tested independently with an injected clock and deterministic ID generator.

| Case | Setup / action | Expected result |
|---|---|---|
| Exact approval | Stage a tool call, approve from trusted UI, consume the same call | One approved action is returned |
| No approval | Stage then consume without calling the trusted UI approval method | Rejected; no approved action |
| Argument tampering | Approve, then consume with a changed argument | Rejected and approval consumed |
| Tool substitution | Approve one tool, then consume another tool ID | Rejected and approval consumed |
| Replay | Consume a valid approval, then consume it again | Second consume rejected |
| Expiry | Advance injected clock to or beyond expiry before approval/consume | Rejected |
| Cancellation | Cancel pending approval before consume | Rejected |
| New request replaces old | Stage a second request while one is pending | Previous approval cannot be used |
| Invalid lifetime | Construct with zero or greater-than-maximum lifetime | Constructor rejects configuration |
| Invalid ID | ID generator returns blank or colliding ID | Stage rejects configuration |
| Snapshot isolation | Mutate caller map after staging and attempt to mutate returned approved arguments | Stored and returned values remain immutable |
| Overflow safety | Inject a clock value that would overflow when TTL is added | Stage fails closed rather than creating an invalid expiry |

These are required test cases, not evidence of executed tests. The gate and Compose dialog remain standalone until wired into the restored Android application flow.
