# Contributing

Contributions are welcome. Please open an issue to discuss substantial changes before submitting a pull request.

## Commit messages

Use a conventional commit type followed by a short message. Capitalize the message after the colon.

```text
feat: Capitalize and scoed message
```

Common types include `feat`, `fix`, `perf` ,`docs`, `refactor`, `test`, and `chore`.

## Kotlin lint

If a pull request modifies any `.kt` or `.kts` file, run `ktlint --relative` from the repository root before opening the pull request.

Fix any reported issues or use `ktlint --format` to auto fix and run the command again. The pull request workflow runs this check as well.

## GitHub metadata

Do not modify files under `.github/`. This includes GitHub Actions workflows and issue templates. Pull requests that change these files will be closed automatically.
