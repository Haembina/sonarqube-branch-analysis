<div align="center">

<img src="/icons/icon.png" alt="" width="48">

# Testing

Each suite, what it proves and cannot reach, and what CI runs.

[README](/README.md) · [Architecture](/docs/architecture.md) ·
[Contributing](/docs/contributing.md) · [Guide](/docs/guide.md) ·
[Security](/docs/security.md) · **Testing**

</div>

---

## Suites

| | Suite | Runs | Proves | Cannot reach |
| --- | --- | --- | --- | --- |
| <img src="/icons/readme/code.svg" width="18" alt="">&nbsp;&nbsp;&nbsp;&nbsp;&nbsp; | Java suite | `./gradlew build` | The agent, extensions and ALM clients under JUnit 5, failing under the JaCoCo floor in build.gradle | A real SonarQube: the agent names the classes it rewrites by string |
| <img src="/icons/readme/device-desktop.svg" width="18" alt="">&nbsp;&nbsp;&nbsp;&nbsp;&nbsp; | Branch page suite | `npm run test:addons` | Each branch page component under Jest and Testing Library, failing under jest.config.cjs's floor | Types, which npm run typecheck:addons checks, and the webapp around the pages |
| <img src="/icons/readme/checklist.svg" width="18" alt="">&nbsp;&nbsp;&nbsp;&nbsp;&nbsp; | Integration test | `bash scripts/integration-test.sh <jar> <webapp dir>` | SonarQube in Docker loads the jar and webapp and runs a main, branch and pull request analysis | Decoration on a real ALM |
| <img src="/icons/readme/accessible.svg" width="18" alt="">&nbsp;&nbsp;&nbsp;&nbsp;&nbsp; | End-to-end suite | `bash scripts/integration-test.sh <jar> <webapp dir> npm run test:e2e` | The branch pages and dialogs in Chromium, by mouse and by keyboard, audited for accessibility on every page and dialog | Browsers other than Chromium, and screen readers |
| <img src="/icons/readme/box.svg" width="18" alt="">&nbsp;&nbsp;&nbsp;&nbsp;&nbsp; | Shell scripts | `./docker/test-branch-analysis-entrypoint.sh` | The entrypoint's upgrade handling; test-push-release-image.sh, test-check-release-image.sh and sonarqube-webapp-addons/test-setup.sh hold the release push and image check to a recording docker, and the addon copy | A real registry |
| <img src="/icons/readme/database.svg" width="18" alt="">&nbsp;&nbsp;&nbsp;&nbsp;&nbsp; | PostgreSQL upgrade | `./docker/test-upgrade-postgres.sh` | Docker Compose copies a PostgreSQL 16 volume into 19, the data and password read back, and the database refuses to start before the copy | A SonarQube schema, since the copy is pg_dumpall's and reads no table |
| <img src="/icons/readme/bug.svg" width="18" alt="">&nbsp;&nbsp;&nbsp;&nbsp;&nbsp; | Mutation runs | `./gradlew pitest` | Whether the Java assertions notice a changed line; npm run mutation does the same for the branch pages, and .github/mutation for the shell scripts | A threshold: equivalent mutants make one noise |

## What CI runs

```mermaid
%%{init: {"flowchart": {"wrappingWidth": 600}}}%%
flowchart TD
  s0["Java build and suite"]
  s1["Webapp build and branch page suite"]
  s2["Dockerfile lint and image builds"]
  s3["Integration and end-to-end suites"]
  s4["Linters, coverage floors, audit and scan"]
  s5["Release on a tag"]
  s1 --> s3
  s3 --> s4
  s4 --> s5
```

## Run it

```bash
npm run gate
```

Runs what CI runs, in its order. One suite: its command from the table.
