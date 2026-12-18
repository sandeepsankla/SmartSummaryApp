# SmartSummaryApp

An Android application that combines on-device OCR, ML Kit translation, and retrieval-augmented semantic search to extract, understand, and query text from camera-captured images.

## ⚠️ Implementation Status

This project is under active development. Below is an honest breakdown of what is implemented versus what is placeholder or mock code.

| Feature | Status | Details |
|---------|--------|---------|
| On-device OCR (ML Kit) | ✅ Implemented | Latin script text recognition with confidence filtering |
| Language detection | ✅ Implemented | ML Kit Language Identification, on-device |
| Translation to English | ✅ Implemented | ML Kit Translate, on-device models |
| Camera capture | ✅ Implemented | CameraX integration with FileProvider |
| Gemini Nano on-device summarization | ⚠️ Placeholder | AICore support is detected, but actual summarization falls back to API; AICore SDK integration code is commented out |
| Anthropic API summarization | ⚠️ Mock active | A mock-response block in `SummaryRepository.kt` emits a hardcoded summary and returns before the live API request executes |
| Gemini Embedding API | ✅ Implemented | Calls `gemini-embedding-001` for text embeddings |
| Room persistence | ✅ Implemented | Stores summaries with embedding JSON, category, and language |
| Semantic search (cosine similarity) | ✅ Implemented | Category-filtered similarity search with keyword-based categorization |
| Jetpack Compose UI (RAG screen) | ✅ Implemented | Chat-style search interface with Material 3 |
| Hilt dependency injection | ✅ Implemented | AppModule provides singleton helpers |

> **Do not assume live AI summarization works end-to-end.** The on-device (Gemini Nano) path is a placeholder that delegates to the API, and the API path contains a mock-response block that returns a hardcoded summary before making any network call.

## Key Capabilities

### 📷 Camera & OCR
- **CameraX** (`camera-core`, `camera-camera2`, `camera-lifecycle`, `camera-view` v1.3.1) for image capture
- **ML Kit Text Recognition** (v16.0.1, Latin script, bundled — no internet needed) via `OcrHelper`
- Confidence-based line filtering (threshold: 0.5) and short-line noise removal
- **FileProvider** configured for safe content URI sharing (Android 7.0+)
- EXIF rotation handling via `exifinterface`

### 🌐 Language Detection & Translation
- **ML Kit Language Identification** (v17.0.6) — on-device, confidence threshold 0.6
- **ML Kit Translate** (v17.0.3) — translates detected non-English text to English
- Translator instance caching for memory efficiency
- WiFi-preferred model download with fallback to cellular
- BCP-47 to ML Kit language code mapping for 50+ languages

### 🧠 Summarization (In Progress)
The `SummaryRepository` implements a `Flow`-based streaming pipeline with sealed `SummaryChunk` types (`Started`, `Token`, `Complete`, `Error`):

- **On-device path (Gemini Nano):** Checks for AICore system feature (`android.hardware.type.aicore`). When available, the `summarizeOnDevice()` method currently logs a message and delegates to the API path. The actual AICore SDK call is commented out pending SDK stability.
- **API path (Anthropic):** The `summarizeViaApi()` method contains code to call the Anthropic Messages API via `HttpURLConnection`. However, a **mock-response block** is present in the source that emits a hardcoded bullet-point summary and returns (`return@flow`) before the live HTTP request executes.

### 🔍 Semantic Search (RAG)
- **Gemini Embedding API** (`gemini-embedding-001`) — generates text embeddings via REST API with `SEMANTIC_SIMILARITY` task type
- **Room database** stores embeddings as JSON-serialized `List.Float` with category and language metadata
- **Keyword-based category detection** classifies text into `transport`, `food`, `weather`, or `general`
- **Cosine similarity** search filters by category first (with fallback to all records), returns top 3 matches
- **Jetpack Compose** `RagScreen` provides a chat-style UI with Material 3 components

## Architecture & Data Flow

```
Camera (CameraX)
    │
    ▼
 Bitmap
    │
    ▼
OcrHelper ──► ML Kit Text Recognition (on-device)
    │
    ▼ extracted text
TranslationHelper ──► ML Kit Language ID + Translate (on-device)
    │
    ▼ translated text + language code
SummaryViewModel ──► orchestrates pipeline via StateFlow
    │
    ▼ summarize() call
SummaryRepository
    ├── summarizeOnDevice() ──► AICore check → placeholder → API fallback
    ├── summarizeViaApi() ──► Anthropic Messages API (mock block active)
    ├── saveSummary() ──► Gemini Embedding → Room DB insert
    └── findSimilar() ──► Gemini Embedding → cosine similarity → top 3
```

**Architecture components:**
- **Hilt DI** (`AppModule`) provides `OcrHelper` and `TranslationHelper` as singletons
- **StateFlow** for reactive UI state (`SummaryUiState`: Idle, Loading, Streaming, Success, Error)
- **Coroutines** (`Dispatchers.IO`) for all background work
- **Room** with `fallbackToDestructiveMigration()` (development mode)

## Technology Stack

| Category | Library | Version |
|----------|---------|---------|
| Language | Kotlin | 2.0.21 |
| Build | Gradle (Kotlin DSL), AGP | 8.13.2 |
| Annotation processing | KSP | 2.0.21-1.0.28 |
| DI | Hilt (Dagger) | 2.51.1 |
| Database | Room | 2.6.1 |
| Camera | CameraX | 1.3.1 |
| OCR | ML Kit Text Recognition | 16.0.1 |
| Translation | ML Kit Translate | 17.0.3 |
| Language ID | ML Kit Language ID | 17.0.6 |
| Summarization SDK | ML Kit GenAI Summarization | 1.0.0-beta1 |
| UI | Jetpack Compose (BOM 2024.02.00), Material 3 | — |
| JSON | Gson | 2.10.1 |
| Coroutines | kotlinx-coroutines-android | 1.7.3 |
| Image rotation | EXIFInterface | 1.3.7 |
| Compile SDK | Android | 36 |
| Min SDK | Android | 26 (Android 8.0) |
| Java compatibility | JDK | 11 |

## Project Structure

```
SmartSummaryApp/
├── app/
│   ├── src/main/
│   │   ├── java/com/example/smartsummaryapp/
│   │   │   ├── CameraFragment.kt        # CameraX fragment
│   │   │   ├── CameraManager.kt         # Camera lifecycle & capture
│   │   │   ├── MainActivity.kt          # Main activity (OCR pipeline)
│   │   │   ├── OcrHelper.kt             # ML Kit OCR wrapper
│   │   │   ├── RAGActivity.kt           # Compose activity for RAG
│   │   │   ├── RagScreen.kt             # Compose RAG chat UI
│   │   │   ├── SmartSummaryApp.kt       # Application class
│   │   │   ├── SummaryViewModel.kt      # Hilt ViewModel
│   │   │   ├── TranslationHelper.kt     # Language ID + translation
│   │   │   ├── db/
│   │   │   │   └── DataBase.kt          # Room database definition
│   │   │   ├── di/
│   │   │   │   └── AppModule.kt         # Hilt DI module
│   │   │   ├── entity/
│   │   │   │   ├── Converters.kt        # Room TypeConverters
│   │   │   │   ├── Dao.kt               # Room DAO
│   │   │   │   └── SummaryEntity.kt     # Room entity
│   │   │   ├── model/                   # Data models & state
│   │   │   ├── repo/
│   │   │   │   └── SummaryRepository.kt # Core business logic
│   │   │   └── vm/                      # Additional ViewModels
│   │   ├── res/                         # Android resources
│   │   └── AndroidManifest.xml
│   ├── build.gradle.kts
│   └── proguard-rules.pro
├── gradle/
│   └── libs.versions.toml              # Version catalog
├── build.gradle.kts                     # Root build config
├── settings.gradle.kts
├── gradle.properties
├── gradlew / gradlew.bat
└── README.md
```

## Setup & Build

### Prerequisites
- Android Studio (latest stable)
- JDK 11+
- Android SDK with API 36
- Device or emulator running Android 8.0 (API 26) or above

### Steps

1. **Clone the repository**
   ```bash
   git clone https://github.com/sandeepsankla/SmartSummaryApp.git
   cd SmartSummaryApp
   ```

2. **Open in Android Studio** and let Gradle sync complete.

3. **Configure API keys** (see [API Configuration](#api-configuration--security) below).

4. **Build and run:**
   ```bash
   ./gradlew assembleDebug    # Debug APK
   ./gradlew installDebug     # Install on device
   ```

## API Configuration & Security

> ⚠️ **Never commit real API keys.** The source currently contains a hardcoded placeholder key for the Anthropic API. Do not replace it with a real key in source files.

### Recommended setup

1. Remove or replace the hardcoded key in `SummaryRepository.kt` with a `BuildConfig` reference.
2. Add keys to `local.properties` (already in `.gitignore`):
   ```properties
   ANTHROPIC_API_KEY=your_key_here
   GEMINI_API_KEY=your_key_here
   ```
3. Expose via `build.gradle.kts`:
   ```kotlin
   buildConfigField("String", "ANTHROPIC_API_KEY",
       "\"${project.findProperty("ANTHROPIC_API_KEY")}\"")
   ```
4. Reference as `BuildConfig.ANTHROPIC_API_KEY` in code.

### Required keys
| Service | Purpose |
|---------|---------|
| Anthropic API | Text summarization (API path) |
| Google Gemini Embedding | Text embedding generation for semantic search |

## Limitations & Roadmap

### Current limitations
1. **Summarization is not functional end-to-end** — the on-device path is a placeholder and the API path has an active mock-response block.
2. **Hardcoded API key placeholder** — must be replaced with secure configuration before any real API calls.
3. **OCR is Latin-only** — Devanagari (Hindi) support is commented out in `OcrHelper.kt` and the dependency is not included.
4. **Category detection is keyword-based** — not ML-powered; may misclassify text outside predefined categories.
5. **No database migration strategy** — uses `fallbackToDestructiveMigration()`, appropriate for development only.
6. **Compose compiler extension version** (1.5.8) may lag behind the latest Compose BOM.

### Planned improvements
- [ ] Complete Gemini Nano on-device summarization via AICore SDK
- [ ] Remove mock-response block and enable live Anthropic API summarization
- [ ] Move API keys to `BuildConfig` / `local.properties`
- [ ] Add Devanagari OCR support
- [ ] Add ML Kit GenAI summarization as primary on-device path
- [ ] Implement proper Room database migrations
- [ ] Add unit and instrumented tests

## Contributing

This is a personal/learning project. Contributions, issues, and feature requests are welcome. Please open an issue first to discuss what you would like to change.

---

*Built with Kotlin, Jetpack Compose, ML Kit, Room, and Hilt.*
