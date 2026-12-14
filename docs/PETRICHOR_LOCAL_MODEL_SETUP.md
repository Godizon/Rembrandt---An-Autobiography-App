# Petrichor local model setup (8 GB RAM)

## Decision

Use **Qwen3 1.7B INT4 in LiteRT-LM** as the recommended balanced model for the 8 GB Redmi Note 14 Pro+ 5G configuration.

- Artifact: `Qwen3-1.7B_dynamic_wi4b32_afp32.litertlm`
- Download: `https://huggingface.co/litert-community/Qwen3-1.7B/resolve/main/Qwen3-1.7B_dynamic_wi4b32_afp32.litertlm`
- Approximate download size: 977 MB
- Runtime: existing `litertlm-android:0.18.0`
- Backend preference: GPU with CPU fallback (already supported by `LocalLlmManager`)
- License: Apache-2.0 (upstream model card)

The artifact is explicitly published for LiteRT-LM, so it avoids introducing a second inference runtime or attempting to load a GGUF file through LiteRT-LM. The upstream model card documents the INT4 artifact as compatible with LiteRT-LM 0.18.0 and reports on-device measurements on Pixel 8a and Galaxy S26. Those benchmarks are not a performance guarantee for the Redmi device.

## Fallbacks

1. **Qwen3 0.6B** remains the low-memory fallback already in the model picker.
2. **Gemma 4 E2B** remains available as a larger experimental option, but is not the first choice on an 8 GB phone because runtime memory, KV cache, Android, and Rembrandt all share physical RAM.
3. If Qwen3 1.7B fails to initialize, use the model picker to unload it and load Qwen3 0.6B. The app's existing GPU-to-CPU fallback remains enabled by default.

## Integration boundaries

- The app downloads and imports only `.litertlm` artifacts through its existing model manager.
- GGUF/Q4_K_M files are not interchangeable with LiteRT-LM artifacts. Switching to llama.cpp would require a separate runtime integration, lifecycle management, memory budgeting, and model-specific tests; it is intentionally not part of this setup.
- The model answers using the compact personal context built by Petrichor. The app continues to own database access, reminders, notification handling, and permission checks.
- Model-generated text or tool-call-like output must not directly execute app operations. Route actions through Kotlin intent parsing, validation, and confirmation. This model addition does not by itself complete native tool-call execution.
- Keep the context compact. Longer contexts increase KV-cache memory and latency; the model artifact's documented context is 4,096 tokens.

## Device validation checklist

Before treating this as production-verified on the Redmi:

1. Download the model on Wi-Fi and confirm the downloaded file is complete.
2. Load with GPU + CPU fallback and verify the active model/backend label.
3. Run short chat, a multi-turn follow-up, and a query that uses recent personal context.
4. Repeat with other apps open and observe Android memory pressure, thermal throttling, and app restarts.
5. If GPU initialization fails, retry CPU-only; if memory pressure remains, unload and use Qwen3 0.6B.
6. Verify a longer session and screen-off/background transitions; do not assume a benchmark from another phone predicts this device's result.

No device benchmark or Android build result is claimed by this change.
