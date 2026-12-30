# AGENTS.md

Guidance for AI agents writing Java in this repository. Read the surrounding code before adding to it: existing patterns win over general preferences, and the rules below describe how new code is written, not a mandate to reformat what already exists.

## Code style

- **No comments in code. Ever.** No inline comments, no explanatory comments, no TODO markers. Javadoc on public API is the single exception (see below). If code needs a comment to be understood, restructure or rename until it does not.
- **`{` always goes on its own line** — classes, methods, control flow, everything. Where older files use same-line braces, do not mass-reformat them, but all new code follows the standard, and new files use it throughout.
- **Method arguments always stay on one line** with the method declaration or call. Never wrap an argument list across lines, no matter how long the signature gets.
- Blank line between logical steps inside methods.
- No dead code, no commented-out code, no unused imports or parameters left behind after a change.

## Naming and structure

- Names say what a thing is or does, in full words. No abbreviations beyond universally understood ones (`id`, `max`, `min`, `io`).
- Base classes are `Abstract`-prefixed. When a family of types shares a base, every member extends it — even a member that adds nothing — so the hierarchy stays uniform.
- Packages are organized by domain, not by layer. Each family of related types gets its own subpackage with a plural name. Always re-verify class locations from disk before referencing them; never assume paths from earlier in a session.
- Validation helpers are `private static requireX(...)` methods that check one condition and return their argument, so they compose inline: `this.count = requireNonNegative(count)`.
- Unchecked or unsafe variants of checked operations carry the `Unchecked` suffix: `getUnchecked`, `sizeUnchecked`. The name is the warning label.
- One public type per file; helper types are private or package-private nested classes unless they are reused elsewhere.

## API conventions

- Constructors form a delegation chain: the convenience overloads with fewer parameters delegate to the one fully specified constructor, and only that constructor does the work.
- Validate every argument at the public boundary and nowhere else. Internal code trusts values that already passed a public check.
- Exception contract: `IllegalStateException` for operations on an object that is closed or otherwise not in a valid state, `NoSuchElementException("<Type> is empty")` for removes and peeks on empty containers, `IndexOutOfBoundsException` with `name=value` detail pairs, `IllegalArgumentException` with messages naming the offending parameter ("count cannot be negative").
- Boolean-returning mutators report whether the call changed anything. `put` is upsert. A lookup that can miss either returns `null` (reference results), throws `NoSuchElementException` (primitive results), or offers a `getOrDefault` alternative — pick one per type and apply it uniformly.
- Generic type parameters must never introduce boxing on a hot path. If a type parameter exists only as declaration metadata, it does not appear in method signatures.
- Prefer `final` fields and immutable value types. Expose mutability only where the design requires it.

## Checks and invariants

Every public operation validates its inputs and state exactly once, on entry. Everything after that point relies on the check already made; do not re-check the same condition deeper in the call. Where an unchecked or faster path is taken, the bound must be provable from a prior check, a mask, or a structural invariant. Never remove a check without stating the proof; never add a redundant one to a hot path. Where an object can outlive the thing it refers to, its checks are semantics, not overhead — keep them.

## Javadoc standard (public API only)

Applies to public classes and public methods.

- **Class doc**: a single-line noun phrase stating what it is and the one or two facts that matter. No feature lists.
- **Trivial accessors**: a bare `@return` tag only — no summary sentence restating it.
- **Real methods and constructors**: one-line summary, then `@param` for every parameter, `@return` when non-void, `@throws` for every exception the call can actually produce — including `IllegalStateException if closed` on anything that can be closed.
- **`close()`**: note that it is safe to call more than once.
- Never: `{@link}` cross-references, "This method..." preambles, restating parameter names in prose, HTML tags, or documenting the obvious.
- Doc blocks go above annotations, never between an annotation and its declaration: `/** ... */` then `@Override`/`@FunctionalInterface` then the signature.
- Tone: short, plain, direct. If a sentence can be deleted without losing information, delete it.

## Workflow

- **Commits and pushes are done manually by the owner, never by the agent.** Work stops at planned checkpoints with a suggested commit message; the next phase begins only after the owner confirms the push.
- Plans are broken into checkpoints, each independently compiled and verified before pausing.
- Verification is differential where a reference exists: randomized inputs compared per-operation against a JDK class or a known-good implementation, plus edge cases (empty, single element, boundaries, invalid-state exceptions). Throwaway test programs live in the session scratchpad and are deleted after passing; committed tests go in the project's test source set.
- Performance claims require a before/after benchmark on a saved baseline, reported honestly — including regressions and results that are within noise.
- Bugs found outside the current task's scope get fixed, not worked around.
