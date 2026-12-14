# Petrichor local model setup (8 GB RAM)

## Selected primary model

Use **Qwen3.5 4B Mixed INT4** as Petrichor's primary local model, using the existing LiteRT-LM runtime.

- Model: `litert-community/Qwen3.5-4B`
- Artifact: `Qwen3.5-4B_mixed_int4.litertlm`
- Download: `https://huggingface.co/litert-community/Qwen3.5-4B/resolve/main/Qwen3.5-4B_mixed_int4.litertlm`
- Approximate size: 2.75 GB
- Runtime: existing `litertlm-android:0.18.0`
- Runtime compatibility: upstream LiteRT model card lists the mixed INT4 artifact for LiteRT-LM 0.15.0–0.18.x; this avoids a runtime dependency upgrade for the first integration.
- Backend: try GPU first with the app's existing CPU fallback.
- License: Apache-2.0.

This is the selected model at the user's explicit direction. It is a text-decoder artifact: the upstream model card says the vision tower and MTP heads are omitted, so this integration does not provide image understanding even though the original Qwen3.5 family is multimodal.

## 8 GB device memory warning

The artifact itself is about 2.75 GB. A published Galaxy S26 GPU run for this artifact reports a peak around 3.8–4.1 GB and cold GPU initialization around 73–86 seconds. That is a different device and does not establish the Redmi's memory use or speed. An 8 GB phone shares RAM between Android, Rembrandt, other apps, model weights, runtime buffers, and conversation state. Treat the 4B model as memory-intensive; it may be killed, fail to initialize, or cause app switching pressure on this device.

Keep **Qwen3 0.6B** as the low-memory fallback already in the model picker. If the 4B model fails to load or the phone becomes unstable, unload it and select Qwen3 0.6B. Do not automatically keep both models resident.

## Runtime and artifact compatibility

- Use the LiteRT-LM `.litertlm` artifact above with the app's current LiteRT-LM 0.18.0 dependency.
- Do not download the similarly named GGUF Q4_K_M file into the current model manager; it is a different format and cannot be loaded by LiteRT-LM.
- The model card lists newer GPU-composite files for LiteRT-LM 0.19.x and 0.20.x. Those are not selected here because the app currently depends on 0.18.0.
- The current model package is text-only. Vision input would require a separate vision-capable artifact and app-side multimodal input integration.

## Device validation checklist

1. Download on Wi-Fi and confirm the complete artifact is stored.
2. Load with GPU + CPU fallback and note initialization time and active backend.
3. Test a short prompt, a multi-turn conversation, and retrieval using personal context.
4. Test with other apps open; watch for memory pressure, app restarts, thermal throttling, and slowdowns.
5. If GPU initialization fails, allow the manager's CPU fallback to run. If memory pressure persists, unload Qwen3.5 and use Qwen3 0.6B.
6. Test a longer conversation and background/foreground transitions before making this the always-loaded model.

No build, Redmi-device benchmark, or runtime success is claimed by this repository change.
