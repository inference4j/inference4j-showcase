# inference4j RAG

Retrieval-augmented generation (RAG) examples built with [LangChain4j](https://docs.langchain4j.dev/), where every
model is an [inference4j](https://github.com/inference4j/inference4j) model running in the same JVM: no external
model server and no API key.

This app lives next to the [inference4j showcase](../README.md) in the same repository, but is a separate Spring
Boot application with its own Gradle build. It is meant to run on your own machine.

## Examples

| Example | Page | Models |
|---------|------|--------|
| Call Recordings RAG | `/rag-calls.html` | Moonshine + Silero VAD, GLiNER PII, nomic-embed-text-v1.5, Phi-4-mini |
| Scanned Documents RAG | `/rag-paperwork.html` | PP-OCRv6, GLiNER PII, DeBERTa-v3 prompt-injection guardrail, nomic-embed-text-v1.5, Phi-4-mini |

### Call Recordings RAG

A customer phoned a bike rental shop three times and now asks the support chat what she was told.

1. `Inference4jAudioDocumentParser` (LangChain4j `DocumentParser`) transcribes each recording with Moonshine, cut
   at pauses by Silero VAD; `mergeSegments(300)` joins neighboring pieces into excerpts that keep their start time.
2. `Inference4jPiiRedactor` (`DocumentTransformer`) replaces names and phone numbers with placeholders before
   anything is stored.
3. `Inference4jEmbeddingModel` (`EmbeddingModel`) embeds the excerpts into an in-memory LangChain4j store.
4. An `AiServices` assistant retrieves the three closest excerpts, and Phi-4-mini behind
   `Inference4jStreamingChatModel` (`StreamingChatModel`) answers from them. Each answer links to the moment in the
   call it is based on.

### Scanned Documents RAG

The same customer asks about the paperwork of her rental: a pickup checklist, a receipt and a damage report.

1. `Inference4jOcrDocumentParser` (`DocumentParser`) reads each scan with PP-OCRv6, one document per form.
2. `Inference4jPiiRedactor` replaces the customer's name, phone, email and ID number with placeholders;
   `keep(...)` leaves the shop's own reference numbers in place.
3. `Inference4jEmbeddingModel` embeds the forms into an in-memory store.
4. The `AiServices` assistant retrieves the two closest forms, runs `Inference4jPromptInjectionGuardrail`
   (`InputGuardrail`) on the message, and Phi-4-mini answers from the forms. A blocked message never reaches the
   chat model.

Each question is answered on its own, without chat history.

## Requirements

- Java 17+
- About 16 GB of RAM: Phi-4-mini alone takes 6 to 9 GB while answering
- About 6 GB of disk for models. The first use of each page downloads them from Hugging Face; Phi-4-mini is 4.6 GB

Every model is limited to 4 CPU threads. Models load on first use and are closed after 10 minutes without use
(`rag.model-cache.idle-timeout`).

## Running

From the repository root, with the root Gradle wrapper:

```bash
./gradlew -p inference4j-rag bootRun
```

Then open http://localhost:8081. The showcase uses port 8080, so both apps can run at the same time; they share
the inference4j model cache on disk. The model cache dashboard at http://localhost:8081/inference4j/ is read-only
in this app.

To build and run the tests:

```bash
./gradlew -p inference4j-rag build
```

### Using a local inference4j build

inference4j is resolved from `main-SNAPSHOT` on [JitPack](https://jitpack.io/#inference4j/inference4j), as in the
showcase. To test a local build instead, run `./gradlew publishToMavenLocal -x test` in inference4j, then:

```bash
./gradlew -p inference4j-rag bootRun -Pinference4jLocal
```

Add `-Pinference4jLocalVersion=x.y.z` to pick a version other than the default.

### Running from an IDE

Import `inference4j-rag/build.gradle` as its own Gradle project. ONNX Runtime needs native access: when running
`Inference4jRagApplication.main()` directly, add this VM option to the run configuration:

```
--enable-native-access=ALL-UNNAMED
```

The pages use the showcase's `style.css`, which the Gradle build copies in from
`../src/main/resources/static/css/style.css`. Let the IDE delegate build and run to Gradle
(**Settings > Build, Execution, Deployment > Build Tools > Gradle > Build and run using: Gradle**) so the
stylesheet and the JVM flag are both picked up.

## Example files

The recordings in `src/main/resources/rag/calls/` and the scans in `src/main/resources/rag/scans/` are synthetic.
They were generated with the scripts in `tools/rag-assets/`:

- `make_calls.py` renders the three phone calls with Kokoro TTS (usage in the file header).
- `ScanGen.java` renders the scanned forms.

## Stack

- Spring Boot 4.1
- [inference4j](https://github.com/inference4j/inference4j) `main-SNAPSHOT` (Spring Boot starter, genai,
  LangChain4j integration)
- LangChain4j 1.23.0
- Vanilla HTML/CSS/JS (no frontend framework)
