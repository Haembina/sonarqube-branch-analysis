<div align="center">

<img src="/icons/icon.png" alt="" width="48">

# Guide

Installing the plugin, configuring decoration, and upgrading from the Community
Branch Plugin.

[README](/README.md) · [Architecture](/docs/architecture.md) ·
[Contributing](/docs/contributing.md) · **Guide** ·
[Security](/docs/security.md) · [Testing](/docs/testing.md)

</div>

---

Docker and Kubernetes installs are in the [README](../README.md).

## Install

Take the jar and `sonarqube-webapp.zip` from one release. A jar and a webapp
from different releases load, the branch pages can then fail at runtime, and a
banner names both releases to every signed-in user.

1. Copy the jar into `extensions/plugins/`.
2. In `conf/sonar.properties`, set
   `sonar.web.javaAdditionalOpts=-javaagent:./extensions/plugins/haembina-branch-analysis-${version}.jar=web`.
3. In the same file, set
   `sonar.ce.javaAdditionalOpts=-javaagent:./extensions/plugins/haembina-branch-analysis-${version}.jar=ce`.
4. Replace the contents of SonarQube's `web` directory with the webapp zip's.
5. Start SonarQube and accept the third-party plugin warning.

Without either `javaagent` line, SonarQube stops at startup, and `logs/web.log`
or `logs/ce.log` names the line to add.

Each release supports only the Community Build that `sonarqubeVersion` in
`build.gradle` names. A newer build may load the plugin and break a page.

## Configuration

Set
[`sonar.core.serverBaseURL`](https://docs.sonarsource.com/sonarqube-server/instance-administration/server-base-url),
or the links in decorations break. Every setting key of this plugin starts
`com.haembina.branchanalysis.`.

### Decorate a pull request

- Analyse the target branch first.
- CI that the plugin detects needs no branch parameters.
- Otherwise the target branch takes `sonar.branch.name`, and the pull request
  takes the properties below, following
  [SonarQube's guide](https://docs.sonarsource.com/sonarqube-server/discovering/code-analysis/pull-request-analysis#decoration).
- Any `sonar.branch.*` set beside them makes SonarQube analyse a branch and
  decorate nothing.

```properties
sonar.pullrequest.key = 100
sonar.pullrequest.branch = feature/TICKET-123
sonar.pullrequest.base = main
```

A GitHub pull request also needs `sonar.scm.revision`, for example with
[SonarQube Scan](https://github.com/marketplace/actions/official-sonarqube-scan):

```yaml
- name: SonarQube Scan
  uses: sonarsource/sonarqube-scan-action@<action version>
  with:
    args: >
      -Dsonar.scm.revision=${{ github.event.pull_request.head.sha }}
  env:
    SONAR_TOKEN: ${{ secrets.SONAR_TOKEN }}
    SONAR_HOST_URL: ${{ vars.SONAR_HOST_URL }}
```

### Decorate a Gitea or Forgejo pull request

SonarQube has no Gitea binding; the plugin's own settings replace it.
Each analyzed pull request gets a commit status and a summary comment.

1. Under Administration, Configuration, Gitea, set the server URL, such as
   `https://gitea.example.com`, and an access token of the user that posts.
2. Give that token write access to repositories and issues.
3. In the project's settings under Gitea, set the repository as `owner/name`.
4. Leave the project with no DevOps platform binding; a bound project is
   decorated on its binding instead.

The keys are `com.haembina.branchanalysis.gitea.url`,
`com.haembina.branchanalysis.gitea.token.secured` and
`com.haembina.branchanalysis.gitea.repository`.

### New or edited summary comments

Server or project settings under General, Branches and Pull Requests:

- `com.haembina.branchanalysis.pullrequest.summary-comment.mode`: `new`, the
  default, posts a comment per analysis and deletes the previous one; `edit`
  updates the existing one without notifying.
- `com.haembina.branchanalysis.pullrequest.<platform>.summary-comment.mode`:
  overrides it for `github`, `gitlab`, `azure-devops` or `gitea`; `inherit`,
  the default, follows it.

Bitbucket gets a report per commit instead.

### Quieter GitHub decoration

In the same place:

- `com.haembina.branchanalysis.pullrequest.summary-comment.skip-when-clean`:
  posts no summary comment when the gate passes with no new issues; one
  already posted is still updated. Off by default.
- `com.haembina.branchanalysis.pullrequest.github.annotations.enabled`: set it
  to `false` to leave issues off the check run. On by default.
- `com.haembina.branchanalysis.pullrequest.github.inline-comments.enabled`:
  posts each new issue as a review comment on its line, once, and resolves its
  thread when the issue is fixed. Off by default.

### GitLab review notifications

- A merge request's new issues go out as one GitLab review, so one
  notification.
- While the decorating account holds pending drafts there, each issue posts
  alone; give decoration its own GitLab account.

### Decorate branch analyses

With `com.haembina.branchanalysis.branch-decoration.enabled` on, a branch
analysis such as main shows its quality gate on the analyzed commit: a check
run on GitHub, a commit status on GitLab. Off by default; Bitbucket and Azure
DevOps decorate no branches.

### Decoration images

SonarQube serves the images decorations show from this plugin. When the ALM
cannot reach SonarQube, copy `src/main/resources/static` somewhere it can, and
set `Images base URL` under General, Pull Request.

### Branch detection from CI

A scan naming no branch or pull request reads them from the CI it runs in:

- Azure Pipelines, Bitbucket Pipelines, Buildkite, CircleCI, Cirrus CI,
  Codemagic, Drone, GitHub Actions, GitLab CI, Jenkins, TeamCity and
  Woodpecker.
- Forgejo Actions reads as GitHub Actions; its `refs/pull/<n>/head` runs are
  pull requests.
- CircleCI names no target branch, so its pull requests compare against the
  main branch.
- TeamCity's branch and pull request come from the build parameter files
  `TEAMCITY_BUILD_PROPERTIES_FILE` names.

### Switch off branch detection from CI

- With detection on, a CI scan of a pull request lands on that pull request,
  and main stops moving when CI meant to scan main.
- With it off, a scan naming no branch or pull request analyses main.
- Set it under Administration, General, Branches and Pull Requests, or:

```bash
curl -u "$SONAR_ADMIN_TOKEN:" -X POST "$SONAR_HOST_URL/api/settings/set" -d key=com.haembina.branchanalysis.auto-configuration.enabled -d value=false
```

### Delete merged and deleted work

- Administration, Housekeeping, Branches and Pull Requests holds two delays,
  empty by default, checked hourly against the project's forge.
- A pull request goes that many days after it merges or closes.
- A branch goes once its forge no longer has it and it has had no analysis
  for that many days.
- The keys:
  `com.haembina.branchanalysis.housekeeping.pull-request-days-after-close` and
  `com.haembina.branchanalysis.housekeeping.deleted-branch-days`.

## Upgrade

A release's level says what an administrator does:

- **Major**: more than swapping the jar and webapp, such as a renamed setting
  or plugin key, a changed `javaagent` path, or a SonarQube build dropped.
- **Minor**: something new, such as a setting, an ALM, a decoration, or a newer
  SonarQube build.
- **Patch**: a fix, with nothing to change on the server.

### From PostgreSQL 16 under docker-compose.yml

1. `docker compose down`.
2. `docker compose --profile upgrade run --rm db-upgrade`.
3. `docker compose --profile upgrade down`, then `docker compose up`.
4. Once SonarQube shows your projects, remove the `postgresql_data` volume.

### From the Community Branch Plugin

The plugin key, jar name and every setting key changed, so SonarQube reads this
as a different plugin.

1. Note each `com.github.mc1arke.sonarqube.plugin.branch.*` setting on the
   server.
2. Stop SonarQube, delete `sonarqube-community-branch-plugin-*.jar` from
   `extensions/plugins`, and [install](#install) this jar and webapp, with both
   `javaagent` lines naming the new jar.
3. Start SonarQube and set each value again under
   `com.haembina.branchanalysis.*`, same suffix.
4. Scanners passing
   `com.github.mc1arke.sonarqube.plugin.branch.pullrequest.gitlab.pipelineId`
   pass `com.haembina.branchanalysis.pullrequest.gitlab.pipelineId` instead.

## Support

- Open issues on this repository only; SonarSource and its forum close requests
  about this plugin.
- There is no migration path to a commercial edition.
- Migrating data analysed with this plugin is untested, and may lose some or
  all of it.
- SonarQube is a trademark of SonarSource, which neither makes nor supports
  this plugin.
