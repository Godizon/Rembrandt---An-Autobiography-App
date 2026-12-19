# Petrichor on-device runtime benchmark

## Reference device

Initial reference target: Redmi Note 14 Pro+ 5G, 8 GB RAM. Record the exact reported SoC, Android build, available storage, battery state and device temperature at the start of every run. Do not assume a GPU or NPU backend is available merely because the chipset family supports it.

## Runtime candidates

- LiteRT-LM: current production baseline; keep it working during evaluation.
- llama.cpp: test GGUF on Android with CPU first, then supported Adreno acceleration paths (Vulkan/OpenCL) as separate configurations.
- ExecuTorch: test XNNPACK CPU and Vulkan independently; treat QNN as unverified until the exact Redmi firmware/backend combination initializes successfully.
- MLC LLM: optional follow-up if the first three candidates leave a clear GPU gap.

A runtime/backend pair is a separate benchmark configuration. Never compare a GPU run on one runtime with a CPU run on another and call it a runtime win.

## Model matrix

Use identical model families/weights where formats and quantization permit. Record the exact Hugging Face repository, revision, file, quantization, tokenizer and license. Start with 1–2B and 3–4B 4-bit models; use 7–8B only as a stress experiment. Equal bit-width does not imply equal quality or memory use.

## Workload suite

Keep a versioned, deterministic set of synthetic and consented examples covering:

1. Conversation context and reply suggestion.
2. Commitment/task extraction with evidence quotes.
3. Date/time interpretation and timezone boundaries.
4. Smart Inbox classification.
5. Memory retrieval relevance using a fixed local corpus.
6. Planning grounded in retrieved facts.
7. Financial explanation from precomputed deterministic totals.
8. Invalid JSON, prompt injection in quoted content and contradictory evidence.

Score task quality separately from speed. Track precision, recall, schema-valid rate, unsupported-claim rate and retrieval relevance. Blind-score generated text with the same rubric across configurations.

## Measurements

For every cold and warm run record model initialization time and success/failure, time to first token, generated tokens/second, total latency, peak process PSS/RSS, available-memory delta, battery/thermal state, actual backend, fallback events, crash/ANR outcome, model file size, context length and token counts.

Run at least three repetitions per configuration after one warm-up. Repeat a sustained workload to expose thermal throttling. Test with normal background apps open, not only on a clean device.

## Selection gates

1. Correctness and schema/evidence validation must meet the existing quality bar.
2. No crashes, ANRs, or unacceptable memory pressure in normal-device use.
3. Compare median and worst-case latency, not only best-case throughput.
4. Prefer a stable CPU fallback over an accelerator that intermittently fails.
5. Change production runtime only after a measured, repeatable win.

## Implementation boundary

InferenceRuntime is the runtime adapter contract. Petrichor remains responsible for retrieval, task profiles, deterministic calculations, output validation and user confirmation. Runtime adapters must not access Room repositories or execute actions. AndroidDeviceProfile records the device facts needed to interpret runs.


## Current Android integration status

- LiteRT-LM adapter uses the pinned app dependency (0.18.0) and supports GPU-first with CPU fallback.
- llama.cpp is integrated through JNI and a pinned upstream source revision (b13491). The default Android build packages a disabled native stub so ordinary builds do not fetch/build the large C++ engine. Enable the native backend with `./gradlew assembleDebug -PwithLlamaCpp=true`. This configuration is CPU-only; Vulkan is deliberately not advertised until an Android Vulkan build is added and verified.
- ExecuTorch uses the Android LLM runner API from `org.pytorch:executorch-android:1.5.0`, with a matching exported `.pte` model and `tokenizer.model`. Its Android LLM Java API is experimental and currently uses XNNPACK/CPU.
- Open **More → Inference Lab** to import a model, run the fixed prompt and record load time, first emitted chunk, generation duration, approximate output tokens/second and process/available-RAM deltas.
- The current llama.cpp bridge returns a completed response as one chunk, so its first-chunk time is not comparable to token-level TTFT from streaming runtimes. Token throughput is an estimate from output characters, not tokenizer counts. Compare quality by reviewing the saved output, not by the speed score alone.

No runtime performance result is pre-filled or inferred. Results must be collected on the target Android device.
