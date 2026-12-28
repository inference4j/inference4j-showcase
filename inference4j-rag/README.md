# inference4j RAG

Retrieval-augmented generation (RAG) examples built with [LangChain4j](https://docs.langchain4j.dev/), where every model is an [inference4j](https://github.com/inference4j/inference4j) model running in the same JVM: no external model server and no API key.

Now integrated into the root multi-module Gradle build as four modules:

- `rag-core` — pure-Java `RagAssistant`, `RagExample`, shared `META-INF/resources/` UI (reusing `showcase-core`'s `style.css`), synthetic media fixtures under `rag/{calls,scans}/`, and `RagContractTestSuite` (`testFixtures`)
- `rag-boot` — Spring Boot 4.1.1 adapter (http://localhost:8081, dashboard at `/inference4j/`)
- `rag-quarkus` — Quarkus 3.40.2.1 adapter (http://localhost:8081, dashboard at `/q/inference4j/`)
- `rag-micronaut` — Micronaut 4.10.28 adapter (http://localhost:8081, dashboard at `/inference4j/`)

## Examples

| Example | Page | Models |
|---------|------|--------|
| Call Recordings RAG | `/rag-calls.html` | Moonshine + Silero VAD, GLiNER PII, nomic-embed-text-v1.5, Phi-4-mini |
| Scanned Documents RAG | `/rag-paperwork.html` | PP-OCRv6, GLiNER PII, DeBERTa-v3 prompt-injection guardrail, nomic-embed-text-v1.5, Phi-4-mini |

## Requirements

- Java 17+
- About 16 GB of RAM (Phi-4-mini takes 6–9 GB while answering)
- About 6 GB of disk for models downloaded from Hugging Face on first use

Every model is limited to 4 CPU threads. Models load on first use and are evicted after 10 minutes without use (`rag.model-cache.idle-timeout`).

## Running

From the repository root:

```bash
# Spring Boot
./gradlew ragBootRun

# Quarkus dev mode
./gradlew ragQuarkusDev

# Micronaut
./gradlew ragMicronautRun
```

To run the contract tests across all three runtimes:

```bash
./gradlew :inference4j-rag:rag-core:check :inference4j-rag:rag-boot:check :inference4j-rag:rag-quarkus:check :inference4j-rag:rag-micronaut:check
```

## Example files

The recordings in `rag-core/src/main/resources/rag/calls/` and the scans in `rag-core/src/main/resources/rag/scans/` are synthetic, generated with the scripts in `tools/rag-assets/`.
