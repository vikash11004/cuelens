# CueLens

The product specification is `docs/PRD.md`. If that path is absent, read [the full PRD](docs/prd.md.md), which is currently stored with a double extension.

## PRODUCT PRINCIPLES

- Recording quality, reliability, privacy, and user experience are the highest priorities.
- Android is the primary platform. Preserve architectural boundaries that make future native iOS development possible.
- The application must be offline-first.
- Do not introduce mandatory accounts, cloud infrastructure, paid APIs, advertisements, watermarks, or subscriptions.
- Never use screen recording to capture camera footage.
- Teleprompter overlays, status bars, navigation bars, and application controls must never appear in exported footage.
- Support portrait and landscape as equally important operating modes.
- Never claim support for a camera feature without validating actual device capabilities.
- Preserve original recordings and avoid unnecessary re-encoding.
- Local recording must remain independent of remote connectivity, preview streaming, and AI processing.

## ENGINEERING RULES

- Use Kotlin and Jetpack Compose.
- Use appropriate native Android camera and media APIs.
- Prefer stable, maintained, compatible dependencies.
- Verify dependency versions and API compatibility before implementation.
- Use modular architecture, clear responsibilities, dependency injection, coroutines, and reactive state management.
- Avoid unnecessary abstractions and premature complexity.
- Never implement fake functionality, placeholder business logic, simulated camera capabilities, or non-functional buttons.
- Never silently suppress errors.
- Do not hardcode credentials, secrets, device addresses, or unsupported hardware assumptions.
- Follow Android lifecycle, permission, scoped storage, and background execution requirements.
- Preserve existing working functionality during every phase.
- Do not rewrite unrelated modules without a justified technical reason.
- Do not remove existing requirements to simplify implementation.
- Document limitations instead of pretending unsupported functionality works.

## DEVELOPMENT WORKFLOW

### Before implementing each phase

1. Read AGENTS.md and docs/PRD.md.
2. Inspect the existing repository.
3. Review previous phase documentation and unresolved issues.
4. Identify dependencies, risks, and architectural implications.
5. Create a concise implementation plan.

### During implementation

1. Implement actual working functionality.
2. Add appropriate automated tests.
3. Handle errors and lifecycle events.
4. Maintain compatibility with completed phases.
5. Keep code maintainable and production-oriented.

### After implementation

1. Run available build, lint, and test commands.
2. Fix failures introduced by the current phase.
3. Clearly distinguish executed tests from tests requiring physical hardware.
4. Update docs/IMPLEMENTATION_STATUS.md.
5. Update docs/ARCHITECTURE.md.
6. Update docs/KNOWN_LIMITATIONS.md.
7. Update docs/DEVICE_TEST_MATRIX.md where relevant.
8. Create a phase-specific completion report.
9. Provide manual testing instructions.
10. Stop after completing the requested phase.

## Phase boundaries and verification

Never claim a feature is complete solely because the code compiles.

Do not proceed to the next phase automatically.

If a requirement is technically impossible on a particular device, implement capability detection, a graceful fallback, and clear user-facing explanations.

Prioritize correctness over speed and evidence over assumptions.
