# Architecture and implementation rules

## Initial target
Samsung Galaxy A55, 8 GB RAM, 128 GB storage. Keep model selection configurable and benchmark on-device rather than assuming GPU/runtime compatibility.

## Process and lifecycle
- The Activity owns all inference sessions.
- Check foreground state before starting a task.
- Cancel active inference and downloads from onStop().
- Do not use background services, WorkManager, scheduled jobs, alarms, or boot receivers for AI work.
- Persist completed messages/results before stopping. Treat process death as normal and recover from local storage.

## Data ownership
Each conversation has a stable UUID. Chat-owned generated assets live at generated/<chat-id>/. Deleting a conversation removes only its transcript and its own generated directory. Shared model files live in models/ and are never removed by chat deletion.

## Runtime integration gates
Before integrating a runtime, measure peak memory, allocation failures, latency, temperature/throttling, battery impact, and cancellation responsiveness when Activity stops. Do not load chat and diffusion models simultaneously by default on an 8 GB device.

## Privacy and permissions
The initial manifest requests no network or broad storage permissions. Future model downloads must be explicit, use HTTPS, validate files, and expose their source and size. Keep app data in Android private internal storage by default.
