# 📄 Smart Summary

**An Android app that turns a camera photo of any text into a searchable, summarizable knowledge base — OCR, on-device translation, and retrieval-augmented semantic search, built with the modern Android AI stack.**

Point the camera at a document, sign, or screenshot. Smart Summary extracts the text with **ML Kit OCR**, detects and translates the language on-device, embeds it for **semantic search**, and stores it locally in **Room** so you can later ask natural-language questions and get the most relevant captures back.

<p align="center">
  <img src="docs/screenshot.png" alt="Smart Summary screenshot" width="280"/>
  <br/>
  <em>Add a real screenshot or demo GIF at <code>docs/screenshot.png</code> to make this pop.</em>
</p>

---

## ✨ Highlights

- **On-device OCR** — ML Kit Text Recognition with confidence filtering and EXIF rotation handling.
- **On-device language detection + translation** — ML Kit identifies the language and translates non-English text to English, with model caching and WiFi-preferred downloads.
- **Retrieval-augmented semantic search (RAG)** — text is embedded and stored in Room; a cosine-similarity search returns the most relevant past captures through a chat-style Compose UI.
- **Clean, modern architecture** — Hilt DI, Kotlin Coroutines, `StateFlow`-driven UI state, and a `Flow`-based streaming summarization pipeline.
- **Privacy-first direction** — the capture → OCR → translation path runs entirely on-device; the on-device Gemini Nano summarization path is wired for AICore-capable devices.

---

## 🧩 How it works

```
Camera (CameraX)
      │  capture
      ▼
   Bitmap  ──►  OcrHelper ──► ML Kit Text Recognition (on-device)
                                   │ extracted text
                                   ▼
                       TranslationHelper ──► ML Kit Language ID + Translate (on-device)
                                   │ translated text + language
                                   ▼
                        SummaryViewModel  (orchestrates via StateFlow)
                                   │
          ┌────────────────────────┼─────────────────────────┐
          ▼                        ▼                          ▼
   summarize()            saveSummary()                 findSimilar()
  (Gemini Nano /        Gemini Embedding ──► Room      Gemini Embedding ──►
   API pipeline)        (store vector + meta)          cosine similarity ──► top 3
```

---

## 🛠️ Tech stack

| Area | Technology | Version |
|------|-----------|---------|
| Language | **Kotlin** | 2.0.21 |
| UI | **Jetpack Compose** (BOM 2024.02.00), Material 3 | — |
| DI | **Hilt** (Dagger) | 2.51.1 |
| Database | **Room** | 2.6.1 |
| Camera | **CameraX** | 1.3.1 |
| OCR | **ML Kit** Text Recognition | 16.0.1 |
| Translation | **ML Kit** Translate | 17.0.3 |
| Language ID | **ML Kit** Language Identification | 17.0.6 |
| On-device GenAI | **ML Kit GenAI Summarization**, **Gemini Nano / AICore** | 1.0.0-beta1 |
| Embeddings | **Gemini Embedding** (`gemini-embedding-001`) | — |
| Async | Kotlin Coroutines | 1.7.3 |
| Build | Gradle (Kotlin DSL), AGP | 8.13.2 |
| Min / Compile SDK | Android 8.0 (API 26) / API 36 | — |

---

## 🧱 Architecture

- **MVVM** with a repository layer (`SummaryRepository`) holding the core pipeline logic.
- **Hilt** (`AppModule`) provides `OcrHelper` and `TranslationHelper` as singletons.
- **StateFlow** drives reactive UI state (`Idle → Loading → Streaming → Success / Error`).
- **Coroutines** on `Dispatchers.IO` for all OCR, translation, embedding and DB work.
- **Flow-based streaming** summarization with sealed `SummaryChunk` types (`Started`, `Token`, `Complete`, `Error`).
- **Room** stores each capture with its embedding, detected language and category.

```
app/src/main/java/com/example/smartsummaryapp/
├── MainActivity.kt          # OCR pipeline entry
├── CameraManager.kt         # CameraX capture
├── OcrHelper.kt             # ML Kit OCR
├── TranslationHelper.kt     # Language ID + translation
├── RagScreen.kt             # Compose RAG chat UI
├── SummaryViewModel.kt      # StateFlow-driven VM
├── repo/SummaryRepository.kt# Core pipeline
├── db/ · entity/ · di/ · model/ · vm/
```

---

## 🚧 Project status

This is an **active, in-progress project** built to explore the on-device Android AI stack. Here's an honest status so there are no surprises:

| Feature | Status |
|---------|--------|
| On-device OCR (ML Kit) | ✅ Working |
| Language detection + translation (ML Kit) | ✅ Working |
| Camera capture (CameraX) | ✅ Working |
| Gemini Embedding + Room persistence | ✅ Working |
| Semantic search (cosine similarity) | ✅ Working |
| Compose RAG chat UI | ✅ Working |
| On-device Gemini Nano summarization (AICore) | 🚧 In progress — AICore detection in place, SDK call being integrated |
| API summarization path | 🚧 In progress — currently returns a mock summary while the live call is finalized |

> The capture, OCR, translation, embedding and semantic-search pipeline works end-to-end. The **summarization step is still being wired up** — the on-device AICore call and the live API call are the active work items (see roadmap).

---

## 🚀 Getting started

```bash
git clone https://github.com/sandeepsankla/SmartSummaryApp.git
cd SmartSummaryApp
```

1. Open in **Android Studio** (latest stable, JDK 11+, Android SDK API 36).
2. Let Gradle sync finish.
3. Add your keys to `local.properties` (git-ignored) and expose them via `BuildConfig` — **never hardcode keys in source**:
   ```properties
   GEMINI_API_KEY=your_key_here
   ```
4. Build & run on a device (API 26+):
   ```bash
   ./gradlew installDebug
   ```

On-device Gemini Nano summarization needs an **AICore-capable device** with the Android AICore app installed; on other devices OCR, translation and semantic search still work.

---

## 🗺️ Roadmap

- [ ] Finish on-device Gemini Nano summarization via the AICore SDK
- [ ] Enable the live summarization API path (replace the mock response)
- [ ] Move all keys to `BuildConfig` / `local.properties`
- [ ] Add Devanagari (Hindi) OCR support
- [ ] Proper Room migrations (replace destructive fallback)
- [ ] Unit and instrumented tests

---

## 👤 Author

**Sandeep Sankla** — Senior Android Engineer (10+ years) building on-device AI and production mobile apps.

[Portfolio](https://sandeep-portfolio-d3478.web.app) · [LinkedIn](https://www.linkedin.com/in/sandeep-sankla) · [GitHub](https://github.com/sandeepsankla) · [Medium](https://medium.com/@sandeep.jan19)

---

<p align="center"><em>Built with Kotlin, Jetpack Compose, ML Kit, Room and Hilt — exploring private, on-device AI on Android.</em></p>
