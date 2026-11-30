# Contributing

Thanks for taking the time to improve mini-rotina.

## Before you start

Keep the product simple, native, and friendly to children. Follow AGENTS.md. Preserve gentle feedback and the free-play flow; document Windows and Android features separately.

For substantial changes, open an issue describing the problem and proposed behavior before implementation. Small documentation corrections can go directly into a pull request.

## A useful issue or pull request

Include:

- The concrete problem and expected behavior.
- Steps to reproduce, or the documentation section that needs correction.
- The files or component affected.
- Validation performed and any remaining limitations.

Keep changes focused. Preserve existing work and avoid unrelated refactors.

## Validation

1. State whether the change affects Windows, Android, or both.
2. Open an activity, pause the countdown, and resume it.
3. Complete a routine and confirm the local reward is recorded once.
4. Complete free play and confirm its gentle feedback and reward behavior.
5. Reopen the app and check saved settings or rewards for the affected platform.
6. On Android, check rotation, leaving the activity, and returning to it; document timer resets or cancellation.
7. For Windows scheduling changes, test a scheduled alarm with the application running.

Report OS, SDK, device or emulator, and the tested commit. Do not infer cross-platform parity from one successful test.

## Working with AI assistants

Provide the task, relevant files, expected behavior, and a clear acceptance check. Verify generated changes against the source. Report only tests and external actions that actually ran; separate proposed improvements from implemented behavior.

Do not include secrets, private project material, or personal user data in prompts, logs, examples, or screenshots. Use minimal redacted reproductions for reports.

## Licensing

Do not add or change a license, claim ownership of third-party assets, or alter dependency notices as part of an unrelated contribution. Licensing decisions remain with the project author.

## Communication

Issues and pull requests are welcome in English or Portuguese. Clear examples and reproducible steps matter more than polished wording.
