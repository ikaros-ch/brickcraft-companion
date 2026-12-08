# Brickcraft Companion App Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A standalone Android app that identifies LEGO parts, sets and minifigs from a photo, searches by number, and keeps a collection of models with part lists. Export is the last task.

**Architecture:** Single-module Kotlin + Jetpack Compose app. Two thin HTTP clients (Brickognize for photos, Rebrickable for numbers) sit behind interfaces; a Room database stores the collection; Compose screens talk to simple ViewModels. Unit tests run on the JVM with MockWebServer and in-memory fakes.

**Tech Stack:** Kotlin, Jetpack Compose, CameraX, OkHttp + kotlinx.serialization, Room, Coil, JUnit4, MockWebServer. JDK from `C:\Program Files\Android\Android Studio\jbr`; Android SDK at `C:\Users\stemp\AppData\Local\Android\Sdk` (build-tools 34-36 present).

**Spec:** `docs/superpowers/specs/2026-12-08-brickcraft-companion-app-design.md`

## Global Constraints

- App name: `Brickcraft Companion App`; package `app.brickcraft.companion`; repo `ikaros-ch/brickcraft-companion-app` (private).
- Brickcraft is never modified.
- Brickognize: `POST https://api.brickognize.com/predict/{parts|sets|figs}/`, multipart field `query_image`; response `items[]` with `id`, `name`, `img_url`, `score`, `type`. No key.
- Rebrickable: base `https://rebrickable.com/api/v3/lego/`, header `Authorization: key <KEY>`; key read from uncommitted `local.properties` as `REBRICKABLE_KEY`, exposed via `BuildConfig.REBRICKABLE_KEY`.
- The user always confirms a match; no auto-add.
- All user-facing text in English.
- No offline recognition, accounts, backend or sync.

## Review Focus

- Photo taken with no network: show "No connection", keep the photo, offer retry and manual search.
- Brickognize returns zero items: show "No match" and a manual search shortcut.
- Missing `REBRICKABLE_KEY`: number search shows "Add REBRICKABLE_KEY to local.properties" instead of crashing.
- Set number entered without `-1` suffix (`75192`): normalised to `75192-1`.
- Set parts list over one page (Rebrickable paginates, 100 per page): all pages fetched, spare parts excluded.
- Same part added twice to a model: quantity increases, no duplicate row.

---

### Task 1: Project scaffold

**Files:**
- Create: Gradle project in repo root (`settings.gradle.kts`, `build.gradle.kts`, `app/build.gradle.kts`, `gradle/libs.versions.toml`), `app/src/main/AndroidManifest.xml` (INTERNET + CAMERA permissions), `MainActivity.kt` showing a placeholder screen, `.gitignore` (includes `local.properties`, `build/`), `README.md`.

**Interfaces:**
- Produces: `BuildConfig.REBRICKABLE_KEY: String` (empty string when unset); empty `BottomNav` with tabs Scan, Search, Collection.

- [ ] **Step 1:** Create the project with Compose, `minSdk 26`, `targetSdk 35`, `buildConfig = true`, and the dependency list above. Use the Gradle wrapper.
- [ ] **Step 2:** Build with `JAVA_HOME` set to the Android Studio JBR. Run `./gradlew assembleDebug` and expect BUILD SUCCESSFUL.
- [ ] **Step 3:** Commit `feat: project scaffold`, push.

### Task 2: Brickognize client

**Files:**
- Create: `app/src/main/java/app/brickcraft/companion/net/BrickognizeClient.kt`
- Test: `app/src/test/java/app/brickcraft/companion/net/BrickognizeClientTest.kt`

**Interfaces:**
- Produces: `enum class ScanKind { PART, SET, FIG }`; `data class Match(val id: String, val name: String, val imageUrl: String, val score: Double)`; `class BrickognizeClient(baseUrl: String = "https://api.brickognize.com", http: OkHttpClient = OkHttpClient())` with `suspend fun identify(jpeg: ByteArray, kind: ScanKind): List<Match>`; throws `NoConnectionException` on `IOException`.

- [ ] **Step 1:** Write tests with MockWebServer: `identify_parses_items_sorted_by_score` (canned JSON with 3 items, assert order and fields), `identify_posts_multipart_query_image_to_kind_path` (assert path `/predict/parts/` and part name `query_image`), `identify_returns_empty_list_when_no_items`, `identify_throws_NoConnection_when_server_down`.
- [ ] **Step 2:** Run `./gradlew testDebugUnitTest --tests "*BrickognizeClientTest"`; expect FAIL (class missing).
- [ ] **Step 3:** Implement `identify` with OkHttp multipart and kotlinx.serialization (`ignoreUnknownKeys = true`), sorting by score descending.
- [ ] **Step 4:** Re-run; expect all 4 PASS. Commit `feat: Brickognize client`.

### Task 3: Rebrickable client

**Files:**
- Create: `.../net/RebrickableClient.kt`
- Test: `.../net/RebrickableClientTest.kt`

**Interfaces:**
- Produces: `data class PartInfo(val partNum: String, val name: String, val imageUrl: String?)`; `data class SetInfo(val setNum: String, val name: String, val year: Int, val imageUrl: String?)`; `data class PartLine(val partNum: String, val name: String, val colorName: String, val quantity: Int, val imageUrl: String?)`; `class RebrickableClient(key: String, baseUrl: String = "https://rebrickable.com/api/v3/lego", http: OkHttpClient = OkHttpClient())` with `suspend fun part(partNum: String): PartInfo?`, `suspend fun set(setNum: String): SetInfo?`, `suspend fun setParts(setNum: String): List<PartLine>`; `fun normalizeSetNum(raw: String): String` (adds `-1` when no dash). Missing key throws `MissingKeyException`.

- [ ] **Step 1:** Write tests: `normalizeSetNum_adds_suffix` (`"75192"` becomes `"75192-1"`, `"75192-2"` unchanged), `part_sends_key_header_and_parses`, `part_returns_null_on_404`, `setParts_follows_next_pages_and_drops_spares` (two pages, one spare), `missing_key_throws`.
- [ ] **Step 2:** Run the tests; expect FAIL.
- [ ] **Step 3:** Implement. Follow the `next` URL in paged responses until null; skip `is_spare == true`.
- [ ] **Step 4:** Re-run; expect PASS. Commit `feat: Rebrickable client`.

### Task 4: Collection store

**Files:**
- Create: `.../data/AppDatabase.kt` (Room entities `ModelEntity(id, name, setNum?, createdAt)` and `ModelPartEntity(modelId, partNum, name, colorName, quantity, imageUrl)`; DAO), `.../data/CollectionRepository.kt`.
- Test: `app/src/test/.../data/CollectionRepositoryTest.kt` (Robolectric in-memory Room).

**Interfaces:**
- Consumes: `PartLine` (Task 3).
- Produces: `class CollectionRepository(dao)` with `suspend fun createModel(name: String, setNum: String? = null): Long`, `suspend fun addPart(modelId: Long, line: PartLine)` (merges quantity when partNum and colorName already exist), `suspend fun addAll(modelId: Long, lines: List<PartLine>)`, `fun models(): Flow<List<ModelSummary>>`, `fun parts(modelId: Long): Flow<List<PartLine>>`, `suspend fun removePart(...)`, `suspend fun deleteModel(id: Long)`.

- [ ] **Step 1:** Write tests: `addPart_twice_merges_quantity`, `different_color_is_separate_row`, `deleteModel_removes_its_parts`, `models_flow_reports_part_count`.
- [ ] **Step 2:** Run; expect FAIL. **Step 3:** Implement. **Step 4:** Run; expect PASS. Commit `feat: collection store`.

### Task 5: Scan and Search screens

**Files:**
- Create: `.../ui/ScanScreen.kt` (CameraX preview, kind chips Part/Set/Minifig, capture button, results list with image, name, id, score), `.../ui/SearchScreen.kt` (text field, auto-detects part vs set), `.../ui/ResultActions.kt` ("Add to model" dialog: pick or create model, colour text field, quantity).
- Test: `.../ui/SearchViewModelTest.kt`.

**Interfaces:**
- Consumes: `BrickognizeClient`, `RebrickableClient`, `CollectionRepository`.
- Produces: `class SearchViewModel` with `fun search(query: String)` and `state: StateFlow<SearchState>` where `SearchState` is `Idle | Loading | Part(PartInfo) | Set(SetInfo, List<PartLine>) | NotFound | NoKey | NoConnection`.

- [ ] **Step 1:** Write `SearchViewModelTest` with fake clients: `numeric_5_digit_with_letters_or_short_goes_to_part`, `query_with_dash_or_5plus_digits_goes_to_set` (rule: contains `-` or is 5-7 digits means set; anything else means part), `blank_key_gives_NoKey`, `404_gives_NotFound`.
- [ ] **Step 2:** Run; expect FAIL. **Step 3:** Implement the ViewModel and the screens; on a Brickognize `NoConnectionException` show "No connection" with retry and keep the photo. **Step 4:** Run tests; expect PASS.
- [ ] **Step 5:** `assembleDebug`, install the APK on the phone, and photograph a real brick and a set box. Expect a plausible top match and "Add to model" saves it. Commit `feat: scan and search`.

### Task 6: Collection screen

**Files:**
- Create: `.../ui/CollectionScreen.kt` (models list with part counts, model detail with parts list, quantity +/-, delete).

**Interfaces:**
- Consumes: `CollectionRepository`.

- [ ] **Step 1:** Implement. "Add set as model" on a set result calls `createModel(name, setNum)` then `addAll(setParts)`.
- [ ] **Step 2:** Manual check on the phone: add set `75192`, open it, change a quantity, delete it. Expect each change to persist after restarting the app. Commit `feat: collection screen`.

**Standalone app is complete here.**

### Task 7: Export (last, low priority)

**Files:**
- Create: `.../export/Exporter.kt`, `README.md` section "Export format".
- Test: `.../export/ExporterTest.kt`.

**Interfaces:**
- Produces: `object Exporter { fun json(models: List<ModelWithParts>): String; fun csv(model: ModelWithParts): String; fun wantedListXml(model: ModelWithParts): String }`. JSON shape: `{"version":1,"models":[{"name","setNum","parts":[{"partNum","name","color","quantity"}]}]}`. Shared through the Android share sheet.

- [ ] **Step 1:** Write tests: `json_roundtrips_fields`, `csv_has_header_and_one_row_per_part`, `wantedList_xml_has_ITEMID_and_MINQTY`. **Step 2:** Run, expect FAIL. **Step 3:** Implement and add the Export button and share intent on the collection screen. **Step 4:** Run, expect PASS. Commit `feat: export`.

---

## Self-review notes

- Spec coverage: scan with confirm (T5), number search (T3, T5), collection (T4, T6), export last (T7). Offline, sync and Brickcraft changes are excluded.
- The Review Focus items map to tests in T2 (no connection, empty result), T3 (suffix, pagination), T4 (merge) and T5 (missing key).
- Colours are free text in v1; the Rebrickable-to-BrickLink colour mapping is left to the export task if Brickcraft needs it.
