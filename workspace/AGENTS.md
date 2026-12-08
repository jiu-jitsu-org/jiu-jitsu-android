# AGENTS GUIDE

This file is the project-wide rulebook for coding agents and contributors. Keep it short and operational. Durable product, architecture, decision, contract, development, and operations knowledge belongs in [`docs/`](app/docs/index.md).

## Start Here

Before changing code:

1. Run `git status --short --branch`.
2. Read [the documentation map](app/docs/index.md).
3. Read the documents relevant to the task:
   - [Product](app/docs/product/index.md)
   - [Architecture](app/docs/architecture/index.md)
   - [Module boundaries](app/docs/architecture/module-boundaries.md)
   - [Development](app/docs/development/index.md)
   - [Adaptive Compose UI](core/ui/docs/development/adaptive-ui.md) for UI work
   - [Definition of done](app/docs/development/definition-of-done.md)
   - [Active workstreams](app/docs/workstreams/index.md)
4. For shared changes, follow the [coordination and handoff guide](app/docs/development/collaboration.md). Read each affected module’s AGENTS.md.
5. Inspect the implementation and tests that own the behavior.

The actual Gradle root is this `workspace/` directory. Use [the Gradle settings](settings.gradle.kts) for the module list and included build.

## Non-Negotiable Working Rules

- Preserve unrelated user changes. Never revert, overwrite, or reformat them for convenience.
- Keep changes within the requested scope. Do not turn a feature task into an unrequested architecture rewrite.
- Keep the multi-module structure. Do not move feature code into `:app` or merge modules for convenience.
- Do not add feature-to-feature implementation dependencies.
- Add dependencies through `gradle/libs.versions.toml`; use convention plugins only for genuinely shared configuration.
- Prefer constructor injection and explicit interfaces over service locators, static modules, and mutable globals.
- Keep user-facing text in resources.
- Never print, commit, or document secrets from `local.properties`, Firebase files, signing files, or environment variables.
- Run focused verification in proportion to risk and report commands, results, and limitations.

## Artifact and Verification Policy

- Do not create `workspace/outputs/` or copy/rename APKs or AABs into that directory. Use the standard
  module build output locations under `app/build/outputs/`.
- Screenshot-based verification is canceled by the user (2026-09-08). Do not add, run, or update
  screenshot tests, reference images, screenshot captures, or image-comparison reviews unless the
  user explicitly requests them again. This is not a completion requirement.
- Continue focused compilation, unit tests, architecture checks, and relevant non-screenshot
  interaction checks. Existing screenshot fixtures in other modules are inactive historical assets.

## Architecture Guardrails

Maintain NIA Architecture (Now in Android) for future features and refactoring. See [ADR 0001](app/docs/architecture/decisions/0001-adopt-nia-style-architecture.md).

- `:core:domain -> :core:data` is allowed.
- Repository contracts remain the public API of `:core:data`.
- Domain and features may use repository contracts and stable app models.
- DTOs, entities, API services, DataStore implementations, Hilt/network modules, repository implementations, and presentation state must not cross the data boundary.
- `:core:ui` must not gain new dependencies on `:core:data`.
- Feature-specific `UiState` belongs in the feature; the small shared async state contract lives in `:core:ui`.
- UseCases are for reusable composition, validation, transformation, or meaningful business operations; do not add pass-through UseCases.
- ViewModels may call repositories directly for simple reads, writes, toggles, and events.
- New shared app models belong in the framework-independent `:core:model`.
- Existing boundary violations are migration targets and must not be used as precedent.

New upper-layer code must not import:

```text
kr.bjj_oss.data.api.*
kr.bjj_oss.data.model.dto.*
kr.bjj_oss.data.datastore.*
kr.bjj_oss.data.module.*
kr.bjj_oss.data.session.*
kr.bjj_oss.data.repository.impl.*
kr.bjj_oss.data.model.singleton.*
```

Detailed responsibilities and exceptions are defined in [Module boundaries](app/docs/architecture/module-boundaries.md) and the active [NIA migration](app/docs/workstreams/nia-architecture-migration.md).

## Documentation Rules

Update the owning module’s `docs/` in the same change when product behavior, architecture, dependencies, API/storage contracts, verification, release procedures, or workstream status changes.

- Add a new ADR for a new durable architecture decision.
- Do not rewrite accepted ADR history; supersede it with a later ADR.
- Link to canonical source instead of copying full DTOs, Gradle files, or implementation code.
- If code and documentation disagree, investigate and update the stale side.

## Completion

Use [the project definition of done](app/docs/development/definition-of-done.md). At minimum:

- The requested behavior is complete.
- Relevant code compiles and focused tests pass.
- No forbidden dependency or public-type leak was added.
- Applicable documentation is current.
- Remaining blockers and risks are stated explicitly.

Run `bash scripts/check-architecture.sh` whenever module imports or Gradle dependencies change.

## Shared WebView

Modules also include `:core:webview` and `:feature:web`. Read [WebView development](core/webview/docs/development/webview.md) for web work. Keep runtime independent of data and feature implementations.

For `OPEN_SUBVIEW` and native top-bar work, also read the
[subview implementation direction](feature/web/docs/workstreams/web-subview-native-chrome.md).
The user authorized implementation on 2026-09-07 and explicitly reserved tests and work review
for themselves for this change. Preserve the existing parent WebView stack and runtime reuse;
native subview chrome belongs to `:feature:web`, system-bar appearance to `:app`.
Record implementation and verification status separately; do not claim unperformed verification.
