<p align="center">
  <img src="docs/pocketfl_banner.jpg" alt="PocketFL Studio — Mobile DAW for Android" width="100%" />
</p>

<h1 align="center">PocketFL Studio v2</h1>

<p align="center">
  <b>Нативная мобильная DAW для Android по референсу FL Studio</b><br/>
  Kotlin + Jetpack Compose + собственный низколатентный C++20 аудиодвижок (AAudio) с модульной системой плагинов
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-3DDC84?logo=android&logoColor=white" />
  <img src="https://img.shields.io/badge/Audio%20Engine-C%2B%2B20%20AAudio-FF7A1A" />
  <img src="https://img.shields.io/badge/UI-Jetpack%20Compose-38BDF8?logo=jetpackcompose&logoColor=white" />
  <img src="https://img.shields.io/badge/Formats-WAV%20%7C%20SF2%20%7C%20MID%20%7C%20FLP-A855F7" />
</p>

---

## Возможности (v2 Pro)

### Студийное рабочее пространство в стиле FL Studio
- **Transport Bar**: Play/Pause, Stop, переключатель **PAT / SONG**, **REC (микрофон)**, LED-часы `BAR:BEAT:STEP`, настройка **BPM** драгом и **Tap Tempo**, встроенный **Metronome**, живой **Осциллограф + 32-полосный FFT-спектроанализатор**, индикатор CPU и Master Peak Meter.
- **Channel Rack (Step Sequencer)**: 16/32-шаговый секвенсор с фирменной группировкой долей 4+4, маршрутизация на 16 каналов микшера, ручки Pan/Volume, режим **VEL** (редактирование velocity по шагам), **Swing** и раскрываемая панель **AUTO** для рисования кривых автоматизации.
- **Piano Roll**: вертикальная клавиатура с предпрослушкой, 2D-сетка с квантизацией `1/4`, `1/8`, `1/16`, `1/32`, зум (`Z-` / `Z+`), подписи нот внутри блоков, Ghost Notes других каналов, режимы Draw/Erase, нижняя дорожка Velocity и импорт `.mid` / `.flp`.
- **Playlist**: 10-дорожечная аранжировка паттернов по тактам с синхронизированным воспроизведением в режиме `SONG`.
- **Mixer (Master + 16 Insert Tracks)**: вертикальные фэйдеры, стерео-индикаторы пиков, Pan, Stereo Width, Mute/Solo и **8 FX-слотов** на каждой дорожке (добавление, bypass, смена порядка в цепи, удаление).
- **Сенсорная клавиатура и 8 Drum Pads**: сворачиваемая нижняя панель с переключением `KEYS` / `PADS` и сдвигом октав для живой игры во время настройки синтов.

### Запись с микрофона и импорт файлов
- **Запись с микрофона (48 kHz PCM WAV)**: кнопка **REC** в верхней панели с живым VU-метром входа; после остановки аудио автоматически нормализуется, сохраняется в папку проекта, создаётся вокальный канал с волноформой и готовой цепочкой **Vocal FX (Parametric EQ 2 + Compressor + Fruity Reverb)** на Insert 6.
- **Поддержка `.wav`**: загрузка пользовательских сэмплов (PCM 8/16/24/32-bit и IEEE Float32) в **Drum Sampler**.
- **Поддержка `.sf2` (SoundFont 2)**: собственный C++ парсер формата RIFF `sfbk` с выбором пресетов, зонами клавиш/velocity и зацикливанием сэмплов.
- **Импорт `.mid` (Standard MIDI) и `.flp` (FL Studio)**: импорт нот и темпа напрямую в Piano Roll выбранного канала.
- **Сохранение проектов (`.pfl`) и оффлайн-экспорт `.wav`**: проекты сохраняются в JSON вместе с импортированными сэмплами; экспорт рендерит 16-bit 48 kHz Stereo WAV в `Music/PocketFL/` через тот же DSP-конвейер, что и живой звук.

### Встроенные плагины и студийные пресеты

| Категория | Плагины |
|---|---|
| **Инструменты (5)** | **3xOsc** (PolyBLEP 3-osc + SVF), **FM Sytrus** (multi-op FM + feedback), **SuperSub Synth** (5-voice Supersaw + Sub + LFO), **Drum Sampler** (7 встроенных 808/909 + `.wav`), **SoundFont2 Player** (`.sf2`) |
| **Эффекты микшера (6)** | **Parametric EQ 2** (5 полос + живой FFT-спектр за кривой), **Fruity Reverb**, **Stereo/Ping-Pong Delay** (BPM Sync), **Compressor** (Soft-Knee), **Fast Dist** (Soft/Hard/Wavefold/Bitcrush), **Stereo Chorus** |
| **Пресеты** | Встроенные 1-tap пресеты в редакторах плагинов (`Warm Sub Bass`, `Trap Pluck`, `DX E-Piano`, `Glass Bell`, `Future Supersaw`, `Vocal Presence`, `808 Punch`, `Vocal Plate`, `Lo-Fi Crush` и др.) |

---

## Архитектура

```mermaid
flowchart TB
    UI["Kotlin + Jetpack Compose UI\n(Channel Rack, Piano Roll, Playlist, Mixer, EQ2 Spectrum, Automation, Mic REC)"]
    VM["DawViewModel + ProjectRepository (.pfl JSON + MediaStore WAV + MicRecorder + MIDI/FLP)"]
    JNI["JNI Bridge (Lock-Free SPSC Queue + Atomic Snapshots + 30Hz Telemetry/FFT)"]
    CPP["C++20 Real-Time Audio Engine (libpocketfl_engine.so)\nAAudioEngine | SequencerEngine (96 PPQ + Automation) | MixerEngine (17ch x 8 FX) | PluginRegistry"]

    UI --> VM --> JNI --> CPP
```

- **Zero-Allocation Real-Time Audio Thread**: внутри `AAudioStream_dataCallback` отсутствуют аллокации и блокирующие мьютексы. Обмен идёт через lock-free `SpscRingBuffer` и атомарную подмену снэпшотов паттернов.
- **Модульная архитектура `PluginRegistry` + C-ABI (`pocketfl_plugin_abi.h`)**: все инструменты и FX-модули реализуют единые интерфейсы `IInstrumentPlugin` / `IEffectPlugin`.

---

## Инструкция по установке и использованию

### Вариант 1: Установка готового APK на телефон
1. Скачайте `app-debug.apk` из релизов (или соберите локально по инструкции ниже).
2. Перенесите `.apk` на Android-смартфон (Android 8.0 / API 26 и выше) и откройте его для установки (разрешите установку из неизвестных источников).
3. Либо установите через USB (ADB):
   ```bash
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```

### Как начать работу в приложении
1. **Запуск демо-бита**: при первом запуске уже загружен проект **Midnight Trap 128** — нажмите **Play** в верхней панели.
2. **Channel Rack**:
   - Нажимайте на шаги 16/32 секвенсора, чтобы менять ритм.
   - Нажмите на название канала (например, `3xOsc Bass`), чтобы открыть **Plugin Editor**, переключить студийный пресет или покрутить ручки (двойной тап по ручке сбрасывает её в default).
   - Нажмите **AUTO** в панели Channel Rack, чтобы нарисовать кривую автоматизации фильтра, громкости или панорамы.
   - Нажмите **+ Plugin**, чтобы добавить синт, ударный сэмплер или **SoundFont2 Player**.
3. **Загрузка `.wav` и `.sf2`**:
   - В редакторе **Drum Sampler** нажмите **Import .WAV**.
   - В редакторе **SoundFont2 Player** нажмите **Import .SF2** и выберите нужный пресет из списка банка.
4. **Запись с микрофона**:
   - Нажмите красную кнопку **REC** в верхней панели (при первом нажатии выдайте разрешение на микрофон), запишите голос или инструмент и нажмите **REC** повторно — дорожка автоматически появится в проекте с вокальной обработкой (EQ + Comp + Reverb).
5. **Piano Roll и импорт `.mid` / `.flp`**:
   - Перейдите на вкладку **Piano Roll** — рисуйте ноты, меняйте сетку (`1/4`..`1/32`), масштабируйте (`Z-` / `Z+`) или нажмите **MID/FLP** для импорта мелодии.
6. **Mixer и Parametric EQ 2**:
   - На вкладке **Mixer** выберите дорожку (`Master` или `Insert 1..16`), добавляйте до 8 эффектов справа, тапните по **Parametric EQ 2** и перетаскивайте 5 цветных точек прямо поверх живого FFT-спектра.
7. **Сохранение и экспорт трека**:
   - Нажмите кнопку меню **`☰`** слева вверху → **Save .pfl** для сохранения проекта или **Export PAT / SONG .WAV** — готовый трек появится в папке телефона `Music/PocketFL/`.

---

## Сборка из исходников

### Требования
- **JDK 17**
- **Android SDK** (`compileSdk 35`, `build-tools 35.0.0`)
- **Android NDK** (`28.2.13676358`) и **CMake** (`3.22.1`)

### Команды сборки и тестов
```bash
# 1. Клонировать репозиторий
git clone https://github.com/NortasNet/PocketFL.git
cd PocketFL

# 2. Запустить Kotlin JVM юнит-тесты и собрать APK (arm64-v8a, armeabi-v7a, x86_64)
./gradlew testDebugUnitTest assembleDebug
# На Windows PowerShell:
.\gradlew.bat testDebugUnitTest assembleDebug
```

Готовый APK появится по пути:
`app/build/outputs/apk/debug/app-debug.apk`

### Запуск нативных C++ DSP-тестов (хост)
```bash
cmake -S app/src/main/cpp -B build_dsp_tests -DCMAKE_BUILD_TYPE=Release
cmake --build build_dsp_tests --target pocketfl_dsp_tests
./build_dsp_tests/pocketfl_dsp_tests
```

---

## Промо-материалы (Canva)
Редактируемая презентация / промо-обложка **PocketFL Studio** в Canva: [Открыть в Canva](https://canva.link/8wlfknn2mwtvq9y)

---

## Лицензия
Проект создан как открытый референс мобильной DAW для Android (MIT License).
