# Warung Helper — Tools Otomatisasi Warung Life Simulator

Companion app Android untuk **Warung Life Simulator**. Tracker side activity, decision helper warung, auto-tap macro via Accessibility, dan OCR training via ML Kit.

APK: `warung-helper.apk` (~42 MB)
Package: `com.warunglife.helper`
Min Android: 7.0 (SDK 24) · Target: Android 14 (SDK 34)

---

## 1. Fitur

### 1.1 Companion Tracker (WebView UI)
- **🏠 Home** — alert waktu (Mustika Naga, kerja malam, Jumat special), prioritas sekarang, estimasi pendapatan harian
- **🤖 Otomatis** — OCR training, macro position editor, permission manager
- **🏪 Warung** — decision helper:
  - Hutang: pilih tipe pelanggan + nominal → rekomendasi aman/tidak (trust level per NPC)
  - Pembayaran: toggle QRIS → risiko uang palsu
  - Kejadian: palak preman, borongan, arisan, mati listrik, rombongan, gajian (dengan rekomendasi)
  - Risiko malam: pencurian, tikus, uang palsu
- **🎣 Mancing** — energy tracker (−5% per lempar), countdown Mustika Naga (18:00–20:00), tabel 13 ikan
- **🌳 Kebun** — timer per pohon (jambu 2d, mangga 4d, kelapa 4d, alpukat 5d)
- **💼 Kerja** — checklist 6 pagi + 3 malam + 3 Jumat special (1x / 1.25x / 1.5x upah)
- **🛵 Ojol** — order tracker normal / hujan (+25%), auto-reset harian

### 1.2 Android Native
- **AutoTapService** — `AccessibilityService` untuk dispatch gesture tap
- **OverlayService** — floating button "WH" + panel macro, pakai `SYSTEM_ALERT_WINDOW`
- **ScreenCaptureService** — `MediaProjection` untuk screenshot layar
- **OcrEngine** — ML Kit `text-recognition:16.0.0` (Latin, offline, pre-trained)
- **TrainingStore** — SharedPreferences, simpan template {label, keywords, action, note}

---

## 2. Install & Setup

### 2.1 Install APK
1. Transfer `warung-helper.apk` ke HP (USB / cloud / link)
2. Settings → Security → "Install from unknown sources" ON
3. Tap APK → Install

### 2.2 Aktifkan 3 Izin
Buka app → tab **🤖 Otomatis**:

**a) Overlay (Display over other apps)**
- Tap "Izin Overlay"
- Settings → Apps → Warung Helper → "Display over other apps" ON

**b) Accessibility (Auto-tap)**
- Tap "Buka Accessibility"
- Settings → Accessibility → Downloaded apps → "Warung Auto-Tap" → ON
- Google akan warn karena bukan dari Play Store → "Allow anyway"

**c) Screen Capture (OCR)**
- Diminta otomatis saat pertama tap "📸 Tangkap & OCR"
- System dialog "Record screen" → "Start now"

### 2.3 Enable Pointer Location (satu kali, untuk setup koordinat)
- Settings → About phone → tap "Build Number" 7x → Developer Options unlocked
- Developer Options → "Pointer Location" ON
- Pertama kali setup, koordinat X/Y tombol game akan tampil di atas layar

---

## 3. Alur Pakai

### 3.1 Setup Posisi Tap (satu kali per device)
Posisi tap berbeda tiap device/resolusi. Setup `9 posisi macro`:

| Macro ID | Buat apa |
|----------|----------|
| `fish_cast` | Tombol "Lempar" di scene mancing |
| `fish_tarik` | Tombol "Tarik" (tangkap ikan) |
| `tree1` | Pohon jambu di scene kebun |
| `tree2` | Pohon mangga |
| `tree3` | Pohon kelapa |
| `tree4` | Pohon alpukat |
| `serve` | Tombol "Layani" di scene warung |
| `yes` | Tombol konfirmasi YA generik |
| `no` | Tombol TIDAK generik |

Cara isi:
1. Buka game → navigasi ke scene macronya (contoh: scene mancing)
2. Sentuh tombol target → lihat X,Y di pojok atas (Pointer Location)
3. Catat angka
4. Balik ke Warung Helper → tab 🤖 → scroll "Set Posisi Tap"
5. Isi X & Y → tap "💾 Simpan"
6. Tap "🎯 Test" → akan dispatch 1 tap sekarang (test langsung)

### 3.2 OCR Training
Supaya app bisa recognize dialog game dan trigger aksi:

1. Buka game, tunggu sampai dialog yang mau ditraining muncul (misal pelanggan pesan "kopi susu")
2. Balik ke Warung Helper → tab 🤖 → "📸 Tangkap & OCR Sekarang"
3. Izin Record Screen pertama kali → Allow
4. Hasil OCR muncul:
   - Teks lengkap (seluruh layar)
   - Blok-blok teks sebagai chip → **tap chip untuk pakai sebagai keyword**
5. Isi form "Simpan sebagai Template":
   - **Label**: nama template, contoh `pesanan_kopi_susu`
   - **Kata kunci**: kata khas dari OCR, pisah koma, contoh `kopi susu, Rp5.000`
   - **Aksi**: pilih dari dropdown (notif / lempar pancing / panen / layani)
   - **Catatan**: opsional
6. Tap "💾 Simpan Template"
7. Template muncul di list bawah

**Keterbatasan OCR**: Warung Life Simulator dibuat dengan Godot (OpenGL render). Kalau game render teks dengan SDF/MSDF font atau glyph langsung di GPU, ML Kit mungkin tidak bisa baca. Hasil tergantung device. Test dulu di step 2–4 — kalau teks keluar di hasil OCR, lanjut; kalau kosong, OCR tidak feasible untuk game ini.

### 3.3 Aktifkan Auto-Scanner (full otomatis)
Setelah punya minimal 1 template:
1. Tab 🤖 → "Auto-Scanner (Background)"
2. Pilih Interval (default 3 detik — balance antara responsif & battery)
3. Tap "▶️ Mulai Scan"
4. Buka game → biarkan berjalan
5. Saat OCR cocok dengan template, aksinya auto-trigger:
   - Template action `toast:*` → notifikasi
   - Template action `macro:fish_cast` → auto-tap posisi lempar pancing
   - Template action `macro:harvest_trees` → auto-tap 4 pohon berurutan
   - Template action `macro:serve` → auto-tap tombol layani
6. Stop: tap "⏹ Stop Scan" di app, atau matikan dari notifikasi

**Catatan**: scanner butuh izin Screen Capture (akan diminta sekali per sesi). Kalau matikan HP atau force-stop app, perlu grant ulang.

### 3.4 Floating Overlay Macro
1. Tab 🤖 → "▶️ Mulai Overlay"
2. Tombol "WH" biru ngambang muncul (bisa drag)
3. Buka game → tap tombol "WH" → panel muncul:
   - 🎣 Lempar Pancing 20x (1 tap tiap 4 detik — safe untuk mancing biasa)
   - 🌳 Panen 4 Pohon (tap tree1-4 berurutan, delay 1.5 detik)
   - 🏪 Layani Pelanggan (tap serve 10x)
4. Panel auto-tutup setelah tap aksi
5. Stop overlay dari panel atau notifikasi

---

## 4. Decision Helper (Warung Tab)

### 4.1 Buku Hutang
Pilih tipe pelanggan + nominal → rekomendasi:

| Pelanggan | Trust | Max Rp |
|-----------|-------|--------|
| Pak RT, Mba Giska | Sangat Dipercaya | 50.000 |
| Ibu rumah tangga | Dipercaya | 25.000 |
| Nenek | Dipercaya | 20.000 |
| Kantoran | Cukup | 20.000 |
| Santri | Cukup | 10.000 |
| Tukang, Petani, Ojek | Hati-hati | 10.000 |
| Pelajar, Siswi | Berisiko | 0 (tolak) |
| Anak kecil | Tidak boleh | 0 |

### 4.2 Pembayaran
Berdasarkan toggle QRIS + hari ke-X:
- Hari < 8: belum ada uang palsu
- Hari ≥ 8 tanpa QRIS: risiko 5%
- Hari ≥ 8 dengan QRIS: risiko 1,5%

### 4.3 Kejadian Warung (data dari game)

| Kejadian | Peluang | Rekomendasi |
|----------|---------|-------------|
| Preman palak | 10% (CCTV: 3,5%) | Day 1–3 Rp10k, 4–5 Rp15k, 6+ Rp20k. Tolak hanya kalau ada CCTV |
| Borongan | 13% | ✅ Terima, +2 reputasi |
| Arisan | 8% | ✅ Terima, +1 rep + 50% tip Rp5-15k |
| Mati listrik | 10,6% | Genset counter 100% |
| Rombongan | 13% | Stock: air mineral, sachet, kopi susu, teh botol |
| Gajian | tgl 25–3 | Stock: beras, telur, minyak, lpg, gula |

### 4.4 Risiko Malam
- Pencurian: 8% (CCTV → 2%)
- Tikus: 7% (Neo kucing di Tetangga Akrab → 1,4%)
- Uang palsu: 5% (QRIS → 1,5%)

---

## 5. Data Game yang Di-embed

Diekstrak dari APK `warung-life-simulator-2-0.apk`:

### 5.1 Ikan (13 jenis, mg_mancing.gd)
```
wader    500   51%   0.8s window
mujair  1500   27%   0.75s
nila    2000  13.5%  0.7s
lele    2100   5.5%  0.6s
gabus   3500   2.2%  0.5s
baung   7000   0.8%  0.42s
sepat    700    4%   0.78s
betok   1200    3%   0.75s
tawes   2500   1.5%  0.68s
belut   4000   0.6%  0.55s
gurame  7500   0.3%  0.45s
dewa    100rb  0.6% (legendaris, 0.3s)
mustika 250rb  0.3% (legendaris, 0.2s, 18-20:00, max 1/hari)
```
- Energi per lempar: 5%
- Jam mancing: 05:00–22:00
- Avg per lempar: Rp1.885
- Cap jual harian (Bu Ida): Rp300.000

### 5.2 Pohon (4 jenis)
```
jambu    8 buah/panen  2 hari tumbuh
mangga   5 buah       4 hari
kelapa   5 buah       4 hari
alpukat  4 buah       5 hari
```
- Energi: 0 (gratis)
- Jam petik: 06:00–18:00

### 5.3 Kerja Sampingan
- **Pagi** (dirotasi tiap hari): bantu Abah panen, angkut material Ujang, cuci piring/baju/pel masjid — Rp15-25k/job
- **Malam** 19:00–21:30: antar Kang Asep, bersih masjid, packing Mba Giska — Rp20-35k/job
- **Jumat special**:
  - Goreng Rengginang 10–12 (upah 1x)
  - Nasi Kotak Haji Doni 13–16 (**1.25x**)
  - Bagi Sembako Pak RT 16–17 (**1.5x** — terbaik)

### 5.4 Ojol (OjekKampung)
- Buka 18:00 setelah warung tutup, sampai 21:30
- Fare normal: Rp25-55rb + tip Rp0-10rb
- Hujan: +25% fare

### 5.5 Upgrade Penting
| ID | Harga | Efek untuk helper |
|----|-------|-------------------|
| qris | 1.455.000 | Uang palsu risk 5% → 1,5% |
| cctv | 2.490.000 | Palak preman 10% → 2,5-3,5%, pencurian 8% → 2% |
| genset | 2.075.000 | Mati listrik tidak berefek |

---

## 6. Struktur Project

```
D:/roe/warung-life-simulator/
├── warung-helper.apk          ← APK final (install ini)
├── helper.html                ← source UI (WebView content)
├── WARUNG-HELPER.md           ← dokumen ini
└── apk-build/
    ├── build.gradle
    ├── settings.gradle
    ├── gradle.properties
    └── app/
        ├── build.gradle       ← deps: appcompat, mlkit:text-recognition
        └── src/main/
            ├── AndroidManifest.xml
            ├── assets/
            │   └── index.html ← di-copy dari ../../helper.html
            ├── java/com/warunglife/helper/
            │   ├── MainActivity.java      ← WebView host + JS bridge
            │   ├── AutoTapService.java    ← AccessibilityService
            │   ├── OverlayService.java    ← floating button
            │   ├── ScreenCaptureService.java ← MediaProjection
            │   ├── OcrEngine.java         ← ML Kit wrapper
            │   └── TrainingStore.java     ← template storage
            └── res/
                ├── values/strings.xml, styles.xml
                └── xml/accessibility_service.xml
```

---

## 7. Build dari Source

**Prasyarat:**
- Android SDK 34 di `C:/Users/webde/AppData/Local/Android/Sdk`
- JDK 17 di `C:/Program Files/Microsoft/jdk-17.0.15.6-hotspot/`
- Gradle 8.7 di `C:/Users/webde/gradle/gradle-8.7/`

**Build command (Git Bash / WSL):**
```bash
export JAVA_HOME="/c/Program Files/Microsoft/jdk-17.0.15.6-hotspot"
export ANDROID_HOME="C:/Users/webde/AppData/Local/Android/Sdk"
cd D:/roe/warung-life-simulator/apk-build
cp ../helper.html app/src/main/assets/index.html
"C:/Users/webde/gradle/gradle-8.7/bin/gradle.bat" --no-daemon assembleDebug
cp app/build/outputs/apk/debug/app-debug.apk ../warung-helper.apk
```

Build pertama kali ~1.5 menit (download deps dari Maven). Build berikutnya ~15-20 detik.

---

## 8. Permissions yang Diminta (& Alasan)

| Permission | Untuk apa |
|------------|-----------|
| `INTERNET` | ML Kit model init (sebenarnya offline, tapi standar) |
| `SYSTEM_ALERT_WINDOW` | Floating button "WH" |
| `FOREGROUND_SERVICE` | Overlay + capture service keep-alive |
| `FOREGROUND_SERVICE_MEDIA_PROJECTION` | Screen capture foreground |
| `FOREGROUND_SERVICE_SPECIAL_USE` | Overlay foreground (Android 14+) |
| `POST_NOTIFICATIONS` | Foreground service notification (Android 13+) |
| `BIND_ACCESSIBILITY_SERVICE` | Dispatch gesture tap ke game |

Tidak ada permission: location, camera, mic, contacts, storage external.

---

## 9. Keterbatasan & Catatan Jujur

### 9.1 OCR terhadap Godot game
Godot render teks via OpenGL (bisa SDF font atau glyph langsung GPU). AccessibilityService Android **TIDAK bisa** baca view tree Godot (bukan Android View). ML Kit butuh teks di-rasterize di framebuffer. Hasil OCR tergantung device:
- Device yang expose GPU buffer via MediaProjection apa adanya: **OCR bisa jalan**
- Device yang kompresi/encode screen frame: **hasil tidak terbaca**

Test dulu di step 3.2. Kalau OCR tidak keluar, tetap bisa pakai macro tap manual (user set koordinat).

### 9.2 Auto-tap dengan Mini-game Refleks
AccessibilityService latency ~50-100ms. Untuk mini-game **Mustika Naga window 0.2 detik**, auto-tap **mungkin terlambat**. Untuk window 0.5-0.8 detik (ikan biasa), harusnya bisa.

### 9.3 Auto-Scanner (V4)
Scanner background sekarang jalan:
- Capture + OCR + match tiap 2/3/5/10 detik (pilihan)
- Cooldown 5 detik per label (template yang sama tidak retrigger dalam 5s)
- Trigger aksi: `toast:<msg>` (notifikasi), `macro:<id>` (tap sesuai posisi tersimpan), `tap:X,Y` (tap langsung)
- Kontrol di tab 🤖 Otomatis → "Auto-Scanner (Background)"
- Battery drain ~15-25%/jam saat aktif (tergantung interval)

### 9.4 Posisi Macro Manual
Belum ada "coordinate picker" (tap di layar untuk capture posisi). User harus pakai Pointer Location dari Developer Options. Bisa ditambahkan nanti sebagai feature.

---

## 10. Perubahan Riwayat (tanggal)

- **2026-12-26**: V1 – WebView + decision helper (home, warung, mancing, kebun, kerja, ojol)
- **2026-12-26**: V2 – tambah AutoTapService (accessibility) + OverlayService (floating button) + 3 macro statis
- **2026-12-26**: V3 – Gradle project + ML Kit OCR + MediaProjection + Training UI (template store) + macro position editor
- **2026-12-26**: V4 – Auto-Scanner background (3s/scan default), cooldown 5s per label, 3 action types (toast/macro/tap)

---

## 11. Kontak / Sumber Game

- Game asli: `warung-life-simulator-2-0.apk` (Godot 4.x)
- Data game di-ekstrak dari `assets/data/*.json`:
  - `barang.json` (37 item)
  - `tugas.json` (10 level warung)
  - `upgrade.json` (12 upgrade)
  - `hasil_alam.json` (ikan + pohon)
  - `event.json` (cerita)
  - `kejadian.json` (random event)
  - `pelanggan.json` (12 tipe pelanggan)

Semua recipe/harga/peluang di helper 1:1 dengan JSON game saat build (tanggal 8 Des 2026 balance update).
