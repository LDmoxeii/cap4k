# Repository pull-request delivery

## Purpose

The repository has one pull-request entry point: `scripts/create-pr.ps1`. This contract applies to the current Native SDK and to direct repository PR creation. The former Compat automatic-finish adapter is retired; its implementation evidence remains in the archived Comet changes.

## Authorization and delivery

- Create a pull request only after the user explicitly selects PR delivery for the current change.
- The current Native SDK performs Git delivery directly according to the confirmed scope; this project does not configure a `native.finish.pull_request` provider.
- Route pull-request creation through `scripts/create-pr.ps1`; do not invoke `gh pr create` directly.
- Do not create or retain the retired `cap4k.native-pr-authoring.v1` artifact or the former `scripts/comet-finish-pr.ps1` adapter.

## Repository PR entry

`scripts/create-pr.ps1` is the single repository entry for pull requests. It MUST:

- enforce `master` as the base and a same-repository short-lived head;
- discover the tracked pull-request template case-insensitively;
- validate the proposed title and body against the tracked template and current capability facts before remote mutation;
- create a pull request only after validation succeeds;
- verify the resulting pull request and body after creation.

`scripts/validate-pr-body.ps1` owns the body structure and capability-evidence checks. Deterministic CI remains the required merge gate; external AI review is advisory only.

## Retired compatibility behavior

The removed `native.finish.pull_request` repository-command provider implemented Comet's legacy Compat automatic-finish protocol. It is not used by the current Native SDK and is not part of this repository's current PR delivery contract. Its detailed input/output schema, snapshot binding, retry protocol, and verification fixtures are retained only in `docs/comet/archive/**` as historical evidence.
