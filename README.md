# inference4j showcase

Interactive demos of [inference4j](https://github.com/inference4j/inference4j) — Java AI inference powered by ONNX Runtime, structured as a multi-framework Gradle project sharing one pure-Java core and web UI across **Spring Boot**, **Quarkus**, and **Micronaut**.

![inference4j showcase](docs/showcase.png)

## Modules

| Module | Purpose |
|--------|---------|
| `showcase-core` | Pure-Java services, `LoadedModelCache`, `InferenceTimer`, `Accelerators`, `ChinookDatabase`, `GenaiGateway` SPI, shared `META-INF/resources/` web UI, and `ShowcaseContractTestSuite` (`testFixtures`) |
| `showcase-genai` | `OnnxGenaiGateway` backed by `inference4j-genai` (`onnxruntime-genai`), omitted automatically under Quarkus and Micronaut `-Pnative` |
| `showcase-boot` | Spring Boot 4.1.1 adapter (`/inference4j/` dashboard, `/actuator/health`, `/actuator/models`) |
| `showcase-quarkus` | Quarkus 3.40.2.1 LTS adapter (`/q/inference4j/` dashboard, `/q/health/ready`, JVM + `-Pnative` profile) |
| `showcase-micronaut` | Micronaut 4.10.28 adapter (`/inference4j/` dashboard, `/health`, `/models`, JVM + `-Pnative` profile) |
| `inference4j-rag/rag-core` | Pure-Java LangChain4j RAG services, shared `META-INF/resources/` UI, media fixtures, and `RagContractTestSuite` |
| `inference4j-rag/rag-boot` | Spring Boot 4.1.1 RAG app (port 8081) |
| `inference4j-rag/rag-quarkus` | Quarkus 3.40.2.1 RAG app (port 8081) |
| `inference4j-rag/rag-micronaut` | Micronaut 4.10.28 RAG app (port 8081) |

## Prerequisites

- Java 17+
- Gradle 9.3+

## Running

### Showcase (http://localhost:8080)

```bash
# Spring Boot
./gradlew bootRun

# Quarkus dev mode
./gradlew quarkusDev

# Micronaut
./gradlew micronautRun
```

### RAG examples (http://localhost:8081)

```bash
./gradlew ragBootRun
./gradlew ragQuarkusDev
./gradlew ragMicronautRun
```

### Quarkus native profile (`-Pnative`)

Omits `:showcase-genai` (returning HTTP `501` for `onnxruntime-genai` routes) and enables `quarkus-awt` for the remaining 24 Vision/NLP/Audio pages. Verified with Docker Mandrel (`started in 0.017s`, `10.75 MiB` idle RSS on `ubi9/ubi-minimal:9.9`, including ONNX Runtime JNI, Chinook H2, health check, static UI, and DTO reflection):

```bash
./gradlew :showcase-quarkus:quarkusBuild \
  -Pnative \
  -Dquarkus.native.enabled=true \
  -Dquarkus.package.jar.enabled=false \
  -Dquarkus.native.container-build=true

docker build -f showcase-quarkus/src/main/docker/Dockerfile.native \
  -t inference4j-showcase-quarkus:native showcase-quarkus
```

### Micronaut native profile (`-Pnative`)

Omits `:showcase-genai` (returning HTTP `501` for `onnxruntime-genai` routes) and compiles a Mandrel JDK 25 native image with automatic Linux AWT/Java2D/ImageIO/HarfBuzz metadata. Requires `inference4j >= 0.16.1`:

```bash
./gradlew :showcase-micronaut:installDist -Pnative

docker build -f showcase-micronaut/src/main/docker/Dockerfile.native \
  -t inference4j-showcase-micronaut:native showcase-micronaut
```

### Verification

```bash
./gradlew check
```

### Testing local snapshots

Dependencies resolve released Maven Central artifacts (`io.github.inference4j:*:0.16.1` and `io.quarkiverse.inference4j:*:1.0.0`) by default (`mavenLocal()` only resolves `-SNAPSHOT` versions). To test unreleased snapshots published to `~/.m2`:

```bash
# Non-Quarkus modules (core, Spring Boot, Micronaut)
./gradlew :showcase-boot:check :showcase-micronaut:check -Pinference4jVersion=0.17.0-SNAPSHOT

# Quarkus modules require a matching local quarkus-inference4j-bom snapshot (enforcedPlatform pins inference4j)
./gradlew check -Pinference4jVersion=0.17.0-SNAPSHOT -PquarkusInference4jVersion=999-SNAPSHOT
```

## Notes

- ONNX Runtime requires `--enable-native-access=ALL-UNNAMED` (configured automatically by Gradle tasks).
- Models download from Hugging Face on first use and are cached locally.
- SSE `token` events use normalized JSON payloads (`{"text":"..."}`) parsed by the shared `/js/sse.js` reader across all frameworks.
