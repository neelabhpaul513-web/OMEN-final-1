# OMEN AI provider setup (prototype)

## Providers added
- Gemini (`AIza...`) — default recommendation; Gemini 2.5 Flash
- OpenAI (`sk-...`) — GPT-4.1 mini
- Anthropic Claude (`sk-ant-...`) — Claude Sonnet
- Groq (`gsk_...`) — existing Groq model discovery and legacy tool flow

Select a provider in Settings, paste its API key, then choose **Save and connect provider**. The app performs a small test request.

## Important release/security limitation
This Android-only project does **not** include a deployed backend or API credentials. No provider key is bundled in the APK and no key can be auto-provisioned to every install from this source archive. The current prototype stores the entered key in app preferences on the device. This is acceptable only for personal testing; do not distribute a public APK with a shared secret embedded in it or ask users to share private keys.

For the requested zero-setup public release, deploy a backend proxy (for example, a small HTTPS service on Cloud Run, Fly.io, or your own server), store provider keys as server-side secrets, and have the Android app call that proxy. Add authentication, per-user quotas, rate limiting, abuse controls, and key rotation. Then configure the app's proxy base URL before building the release APK. The backend and its provider credentials must be supplied/owned by the app publisher; this repository cannot create or host those credentials by itself.

## Current provider limitations
The new provider adapter handles ordinary text chat. Existing Groq-specific features such as tool-driven device actions, Groq web research, and Groq vision/image analysis continue to use the Groq API path and are not automatically portable to every provider yet. Image generation remains on the existing image service.
