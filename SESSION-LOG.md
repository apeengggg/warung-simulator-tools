# Warung Helper — Session Log & Resume Notes

**Last update:** 2026-12-27
**Repo:** https://github.com/apeengggg/warung-simulator-tools
**Target game:** Warung Life Simulator (Godot APK, package `com.neopawstudio.warunglife`)
**Device under test:** Redmi Note 14 Pro 5G (HyperOS, 1220×2712)
**ADB device ID:** `LNL7DEI7VKV4ZDLN`

---

## 1. Apa yang sudah ada

### 1.1 Repository
- `D:/roe/warung-life-simulator/` — root project
- Git repo pushed to GitHub (3 commits: web helper → Android native → docs)
- `.gitignore` excludes APK binaries, Gradle caches, keystores
- Release **belum dibuat** (token user terekspos di chat, user harus revoke + buat release via web UI manual, template deskripsi sudah disiapkan di chat history)

### 1.2 File penting
```
D:/roe/warung-life-simulator/
├── warung-helper.apk          ← APK final V5 (42MB, Gradle + ML Kit + Recorder)
├── helper.html                ← WebView UI source (8 tabs)
├── WARUNG-HELPER.md           ← user-facing docs
├── SESSION-LOG.md             ← dokumen ini (resume notes)
├── logs/session1/
│   ├── rec1.mp4               ← test recording 180s awal
│   └── touch1.log             ← kosong (getevent background tidak flush, perlu fix)
└── apk-build/                 ← Gradle project
    ├── build.gradle
    ├── settings.gradle
    ├── gradle.properties
    └── app/
        ├── build.gradle       ← deps: appcompat, mlkit:text-recognition:16.0.0
        │                        kotlin-stdlib forced 1.8.22 to resolve conflict
        └── src/main/
            ├── AndroidManifest.xml
            ├── assets/index.html (copy of ../../helper.html at build time)
            ├── java/com/warunglife/helper/
            │   ├── MainActivity.java      ← WebView + JS bridge
            │   ├── AutoTapService.java    ← AccessibilityService (tap/hold/swipe)
            │   ├── OverlayService.java    ← floating WH button + macro panel
            │   ├── ScreenCaptureService.java ← MediaProjection + OCR scanner
            │   ├── OcrEngine.java         ← ML Kit wrapper
            │   ├── TrainingStore.java     ← OCR template storage
            │   ├── AutoFishLoop.java      ← auto-mancing state machine
            │   └── RecorderService.java   ← in-app screen recorder (unlimited chunked)
            └── res/
                ├── values/{strings,styles}.xml
                └── xml/accessibility_service.xml
```

### 1.3 Tools dipakai
- Gradle 8.7: `C:/Users/webde/gradle/gradle-8.7/bin/gradle.bat`
- JDK 17: `C:/Program Files/Microsoft/jdk-17.0.15.6-hotspot/`
- Android SDK 34: `C:/Users/webde/AppData/Local/Android/Sdk/`
- ADB: `C:/Users/webde/AppData/Local/Android/Sdk/platform-tools/adb.exe`

---

## 2. Status HP sekarang

### 2.1 App terinstall
- Package: `com.warunglife.helper`
- Signed: debug keystore (auto-generated)
- Min SDK: 24, Target: 34

### 2.2 Permissions aktif (via adb)
```bash
# Overlay
adb shell appops set com.warunglife.helper SYSTEM_ALERT_WINDOW allow

# Accessibility
adb shell settings put secure enabled_accessibility_services com.warunglife.helper/com.warunglife.helper.AutoTapService
adb shell settings put secure accessibility_enabled 1

# Pointer location (for coord capture)
adb shell settings put system pointer_location 1
```

### 2.3 Services terdaftar
| Service | Fungsi | Status |
|---|---|---|
| `AutoTapService` | AccessibilityService untuk dispatch gesture (tap/hold/swipe) | Bound, canPerformGestures=true |
| `OverlayService` | Floating WH button + panel | Dapat dipanggil dari JS `Android.startOverlay()` |
| `ScreenCaptureService` | MediaProjection capture + OCR scanner | Butuh izin per sesi |
| `RecorderService` | In-app screen recorder → MP4 chunk (10min each) | Butuh izin per sesi |

### 2.4 SharedPreferences (saved via run-as)
File: `/data/data/com.warunglife.helper/shared_prefs/warung_helper.xml`

Current values:
```xml
fish_cast_x = 1400.0  (center of fishing area X)
fish_cast_y = 850.0   (center of fishing area Y)
```

Untuk restore cepat pakai:
```bash
adb shell "run-as com.warunglife.helper sh -c \"cat > /data/data/com.warunglife.helper/shared_prefs/warung_helper.xml\"" <<< "$XML"
```

---

## 3. Yang sudah diverifikasi WORKS

1. ✅ **APK install** via adb (perlu uninstall dulu kalo ada versi lama, karena signature beda)
2. ✅ **Accessibility auto-tap** via `AccessibilityService.dispatchGesture()`
3. ✅ **Hold-cast fishing** — terbukti di game:
   - Hold 2000ms → pelet ke zona Tengah
   - Hold 4000ms → pelet ke zona Jauh (untuk Mustika Naga)
4. ✅ **Overlay floating button** "WH" muncul di atas game
5. ✅ **ScreenCaptureService** via MediaProjection → Bitmap grabbing
6. ✅ **Pointer Location** menunjukkan koordinat tap di top strip
7. ✅ **Recorder in-app** (`RecorderService`) rekam MP4 chunked per 10min

---

## 4. Yang BELUM selesai / in-progress

### 4.1 AutoFishLoop
File: `AutoFishLoop.java`
State: Complete tapi belum ditest end-to-end dengan game real.

Pending test:
- [ ] Deteksi titik hitam (ikan) → cast X dinamis (BLACK_MAX + GOLD_MIN detection)
- [ ] Deteksi yellow "!" indicator bite → auto-tap tarik
- [ ] Deteksi tension bar (hijau/kuning/merah) → ulur-tarik otomatis
- [ ] Mapping dot Y position → hold duration (mapYtoHoldMs)

**Parameter yang masih tebakan** (perlu di-tune dari video recording):
- `Y_MIN_R/G, Y_MAX_B` — threshold warna kuning untuk "!"
- `BLACK_MAX_R/G/B` — threshold hitam untuk ikan biasa
- `GOLD_MIN_R/G, GOLD_MAX_B` — threshold emas untuk ikan dewa
- `T_RED/GREEN/YELLOW` — threshold tension bar
- Tension bar scan area (`y 0.03-0.25, x 0.20-0.80` = guess, perlu konfirmasi)

### 4.2 Recording → analysis pipeline
File: `RecorderService.java` sudah bisa rekam.
Output: `/sdcard/warung-rec/{yyyy-MM-dd}/{activity}/{HHmmss}_N.mp4`

**Belum dibangun:**
- [ ] Script analisa video (Python ffmpeg + OCR) di PC
- [ ] Extract touch coordinates dari Pointer Location debug strip (OCR per frame)
- [ ] Correlate dengan state visual → generate heuristik parameter
- [ ] Auto-update `AutoFishLoop.java` / `AutoHarvest.java` / dll berdasarkan hasil

### 4.3 Automation per aktivitas
Activity grid di helper.html sudah include 40+ tombol:
- Warung: jaga_warung, hutang, palak, borongan, arisan, uang_palsu, tutup_warung
- Side: mancing, petik_jambu/mangga/kelapa/alpukat
- Kerja: 12 jobs (abah/ujang/sunlight/rinso/molto/wipol/asep/fadil/giska/rengginang/naskotak/sembako)
- Ojol: normal, hujan
- Belanja: toserba, pasar, online, jual_hasil_alam
- Keuangan: neobank, dana, dana_paylater
- HP Apps: wasap, misi, tas, harga, peta, buku_hutang
- Lain: upgrade_warung, event_cerita, minigame_lain, other

**Automation yang baru dibangun:** hanya `AutoFishLoop` (mancing).

**Belum dibangun (tapi activity tag sudah ada untuk logging):**
- AutoHarvest (petik buah 4 pohon)
- AutoOjol (ambil order → tap tujuan)
- AutoKerja (tap tombol kerja berulang)
- AutoWarung (serve customer, handle hutang/payment decision)
- AutoBelanja (optimal pricing comparison)

---

## 5. Keputusan desain / konstrain

1. **Godot OpenGL render** → AccessibilityService TIDAK bisa baca text/UI tree. Harus pakai MediaProjection + CV/OCR.
2. **AccessibilityService latency ~50-100ms** → mini-game 0.2s window (Mustika Naga) berisiko telat. 0.5s+ feasible.
3. **MediaProjection permission** harus di-grant ulang tiap kali service di-stop (tidak persist).
4. **MIUI/HyperOS install block** — solusi: uninstall + install (bukan upgrade).
5. **Deep learning on-device** tidak feasible (no GPU, no training infra). Pakai imitation learning via heuristic extraction dari rekaman.
6. **User manual-only:** jalan-jalan (navigation) + NPC interaction (dialog).

---

## 6. Build & deploy workflow

### 6.1 Build
```bash
export JAVA_HOME="/c/Program Files/Microsoft/jdk-17.0.15.6-hotspot"
export ANDROID_HOME="C:/Users/webde/AppData/Local/Android/Sdk"
cd D:/roe/warung-life-simulator/apk-build
cp "D:/roe/warung-life-simulator/helper.html" "app/src/main/assets/index.html"
"C:/Users/webde/gradle/gradle-8.7/bin/gradle.bat" --no-daemon assembleDebug
cp "app/build/outputs/apk/debug/app-debug.apk" "D:/roe/warung-life-simulator/warung-helper.apk"
```

### 6.2 Install
```bash
ADB="C:/Users/webde/AppData/Local/Android/Sdk/platform-tools/adb.exe"
# Uninstall first (MIUI blocks upgrades with cert mismatch)
"$ADB" uninstall com.warunglife.helper
"$ADB" install "D:/roe/warung-life-simulator/warung-helper.apk"
```

### 6.3 Re-grant permissions (after reinstall)
```bash
"$ADB" shell appops set com.warunglife.helper SYSTEM_ALERT_WINDOW allow
"$ADB" shell settings put secure enabled_accessibility_services com.warunglife.helper/com.warunglife.helper.AutoTapService
"$ADB" shell settings put secure accessibility_enabled 1
```

---

## 7. Recording & analysis workflow

### 7.1 User flow (per aktivitas)
1. User buka Warung Helper → tab 📼 Rekam
2. Tap tombol aktivitas (misal "Mancing") — izin "Record screen" → Allow
3. Tombol jadi merah 🔴 = rekaman jalan
4. User switch ke game, main normal 1-5 siklus
5. User balik helper → tap "Stop Rekam" atau tap aktivitas lain (auto-switch)

### 7.2 File output
```
/sdcard/warung-rec/
└── 2026-12-27/
    ├── mancing/
    │   ├── 143052_0.mp4  (chunk 0)
    │   └── 143052_1.mp4  (chunk 1, after 10 min)
    ├── petik_jambu/
    │   └── 145520_0.mp4
    ├── ojol_normal/
    │   └── 155012_0.mp4
    └── ...
```

### 7.3 Pull rekaman ke PC (akhir minggu)
```bash
ADB="C:/Users/webde/AppData/Local/Android/Sdk/platform-tools/adb.exe"
MSYS_NO_PATHCONV=1 "$ADB" pull /sdcard/warung-rec/ D:/roe/warung-life-simulator/logs/
```

### 7.4 Analysis (TODO di sesi berikutnya)
Butuh Python script yang:
1. ffmpeg extract frames setiap 100ms
2. OCR top strip frame untuk extract Pointer Location (X, Y, timestamp)
3. Build touch timeline per video
4. Group taps by proximity → identify patterns
5. Sample pixel colors at known regions (tension bar area, "!" location) → tune thresholds
6. Export JSON config → update AutoFishLoop constants

---

## 8. Known issues

### 8.1 `getevent` background logging tidak ter-flush
Attempted: `nohup getevent -lt /dev/input/event3 > /sdcard/warung-rec/touch1.log &`
Result: file kosong meski proses jalan.
Fix idea: gunakan `script -c` atau redirect via adb side (not device-side).

### 8.2 Install block MIUI
Fix: uninstall dulu sebelum install baru.

### 8.3 Floating WH button position reset after reinstall
SharedPreferences lost on uninstall. Fix: save+restore via run-as script.

### 8.4 Game state (umpan/jam) terpakai saat testing
Game jalan real-time, bukan pause. User workaround: pause game saat setup.

---

## 9. Resume plan untuk sesi berikutnya

### Priority 1 — Tune automation dari rekaman
1. User kirim folder `/sdcard/warung-rec/` yang sudah terisi beberapa aktivitas
2. Build Python analysis script
3. Extract parameter per aktivitas
4. Update AutoFishLoop + bangun AutoHarvest/AutoOjol/dll

### Priority 2 — Fix getevent capture
Alternative: pakai scrcpy di PC yang bisa record touch events bersamaan dengan screen.
Atau: implement AccessibilityService event listener untuk `TYPE_TOUCH_INTERACTION_START/END` (tapi butuh `canRequestTouchExplorationMode` yang degrades UX).

### Priority 3 — Bangun automation per aktivitas
Setelah parameter tuned:
- `AutoHarvest` — tap 4 pohon berurutan, detect pohon siap panen
- `AutoOjol` — ambil order dari list, tap "Terima" + navigate
- `AutoKerja` — tap tombol kerja berulang dengan delay
- `AutoWarung` — scan customer order (OCR) → tap item → tap total → kasih kembalian; auto-decline hutang untuk pelajar/anak, auto-accept untuk Pak RT
- `AutoBelanja` — compare harga 3 tempat (toserba/pasar/online) → pilih termurah

### Priority 4 — Deliver
- Create GitHub release (user harus revoke token lama dulu + buat token baru, atau manual via web UI)
- Update WARUNG-HELPER.md dengan parameter tuned
- Commit + push to GitHub

---

## 10. Catatan penting yang tidak boleh lupa

- **User:** Redmi Note 14 Pro 5G, pakai HyperOS, email darrian.jovan@gmail.com, GitHub: apeengggg
- **Repo:** https://github.com/apeengggg/warung-simulator-tools (sudah push 3 commit)
- **APK size:** 42MB (ML Kit bundle berat, bisa reduce dengan dynamic download tapi lebih kompleks)
- **User pasang Pointer Location** → aktif di top strip saat rekam, bisa di-OCR untuk extract touch events
- **Jangan install software baru di PC user tanpa izin eksplisit** (winget install ditolak sebelumnya untuk gh CLI)
- **Jangan update git config global** (ada rule), gunakan global existing identity
- **Token GitHub yang user share** (`ghp_***REDACTED***`) HARUS user revoke — sudah terekspos di chat, tidak boleh dipakai ulang
