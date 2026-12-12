# Keel

[![CI](https://github.com/LDmoxeii/keel/actions/workflows/ci.yml/badge.svg)](https://github.com/LDmoxeii/keel/actions/workflows/ci.yml)
[![Maven Central](https://img.shields.io/maven-central/v/io.github.ldmoxeii/keel-runtime-core)](https://central.sonatype.com/artifact/io.github.ldmoxeii/keel-runtime-core)
[![GitHub Release](https://img.shields.io/github/v/release/LDmoxeii/keel)](https://github.com/LDmoxeii/keel/releases)
[![GitHub license](https://img.shields.io/badge/license-MIT-blue.svg)](https://github.com/LDmoxeii/keel/blob/master/LICENSE)
[![Ask DeepWiki](https://deepwiki.com/badge.svg)](https://deepwiki.com/LDmoxeii/keel)

[中文文档](README.md)

Keel is a simplified DDD tactical framework designed for AI-assisted implementation and human review.

## Mainline

`Aggregate Root -> Entity -> Command / Query -> Domain Event -> Orchestration Surfaces`

## How to Start

Create a new project with [`keel new`](docs/public/commands/new.md), or follow the reading path below.

1. Read the default happy path in this README.
2. Continue with [Public Documentation (Chinese)](docs/public/index.md).
3. Read [Concepts (Chinese)](docs/public/concepts/index.md) and [Architecture (Chinese)](docs/public/architecture/index.md) before treating advanced concepts or runtime surfaces as default promises.

## What Keel Is

- an aggregate-centered DDD tactical framework
- command/query driven by default
- domain-event aware
- designed for AI-assisted implementation and human review
- keeps design, runtime, and generation layers visible without collapsing the framework into code generation

## What Keel Is Not

- not a generic code generator platform
- not a JPA-centric framework first and foremost
- not an external event-integration platform first and foremost
- not a frontend code generation framework
- not a framework that places every DDD pattern on the front page equally

## Default Happy Path

- single-command single-aggregate-root mutation
- aggregate root as the write-facing surface
- domain mutation converges into command handling
- domain events are registered and released by aggregate roots
- multiple handlers do not have guaranteed execution order
- `cli` is an anti-corruption boundary rather than the truth source of the process

## Documentation Map

- [Public Documentation (Chinese)](docs/public/index.md)
- [Concepts (Chinese)](docs/public/concepts/index.md)
- [Architecture (Chinese)](docs/public/architecture/index.md)
- [Authoring Guide Overview (Chinese)](docs/public/authoring/index.md)
