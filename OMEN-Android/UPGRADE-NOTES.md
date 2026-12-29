# OMEN multi-provider source – repair notes

This source package includes targeted fixes to the uploaded multi-provider project:

- Replaced Groq-specific missing-key prompts with provider-neutral messaging.
- Reset the active model cache when switching to Gemini.
- Routed non-Groq research requests through the selected provider's chat endpoint instead of calling Groq's API with a foreign key. This fallback clearly reports that live web search is unavailable.
- Applied antique-gold accents to the wordmark and settings card border.

## Important limitations
- API keys are still stored locally in Android SharedPreferences. Do not distribute a publisher's private API keys inside the APK. A production release needs a deployed backend proxy and server-side secrets.
- Photo/vision analysis and some Groq-specific tool workflows may still require Groq. Provider support is not yet feature-parity across every OMEN tool.
- The Android project has not been compiled in this environment; Gradle/Android SDK build validation is still required. Open this folder in Android Studio and run `:app:assembleDebug`.

## Chat appearance and private AI connection update
- The chat now opens with a plain dark background; the animated wave video is no longer enabled by default.
- Settings > Appearance lets the user choose Plain dark, Soft glow, or Animated waves.
- The OMEN face no longer paints its own wave lines, so selecting a clean background stays clean.
- The AI connection screen uses generic wording and does not display provider names, model names, or API URLs in the app UI. Existing saved credentials continue to work.
