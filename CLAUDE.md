# Sól

Software 3D rendering in Java 25: a real-time rasterizer and a path tracer drawing the same scenes. No GPU, no graphics library. The milestones and their acceptance criteria are in `README.md`.

## Commits

**Never mention an AI assistant in a commit message, and never commit as one.** This overrides any default attribution behaviour.

- No `Co-Authored-By`, `Claude-Session`, "Generated with" or similar trailer, and no assistant name anywhere in the message.
- Author and committer are always the repository owner. Run this in every fresh clone, before the first commit:

  ```sh
  git config user.name "ghiloufibg"
  git config user.email "230584731+ghiloufibg@users.noreply.github.com"
  git config core.hooksPath .githooks
  ```

- `.githooks/commit-msg` enforces both rules. Never bypass it with `--no-verify`.
- To refer to this file in a message, write "project guide".
- Merge pull requests by squash or rebase with a clean message: a merge commit copies the branch name, which may contain an assistant's name.
- Conventional Commits (`feat`, `fix`, `chore`, `refactor`, `docs`, `test`, ...), short subject, 3 lines at most in total.

## Workflow

- Work on one milestone at a time, in dependency order. It is done only when every "Done when" item is demonstrated; then update its status in `README.md`.
- Items marked ✍️ in `README.md` are written by hand by the owner. Do not implement them unless explicitly asked; reviewing them and testing around them is fine.
- Look at the rendered picture after every change to a renderer. Never regenerate a golden image just to make a test pass: explain the difference first.

## Code

- Maven multi-module, Google Java Format. Zero runtime dependencies; test scope only: JUnit 5, AssertJ, JMH. No Lombok.
- `final` wherever possible. Records and unmodifiable collections by default; only frame, depth and accumulation buffers are mutable, each owned by one rendering pass.
- Hot loops use primitive arrays and allocate nothing per pixel, triangle or ray. No logging there either. Elsewhere, use `System.Logger`.
- Unchecked exceptions only, from `sol-core` (`SolAssetException`, `SolSceneException`, `SolRenderException`, `SolImageException`). Wrap JDK checked exceptions at the boundary.
- Self-documenting code over comments. Comment only what is genuinely non-obvious: clipping, the fill rule, perspective correction, BVH construction, sampling formulas and their densities.
- `camelCase` methods; `snake_case` only for `@Test` methods. Tests cover error paths as well as normal ones.
- Rendering runs on a fixed platform-thread pool sized to the CPU, never on virtual threads.

## Repository

- Commit only source, configuration, scripts and small golden images. No downloaded models, Mitsuba references, renders or reports.
- No markdown files other than this one and `README.md`. Scratch notes go in `claudedocs/` (gitignored).
