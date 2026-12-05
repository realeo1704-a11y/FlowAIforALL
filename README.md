# Flow AI for ALL

Mod Android **non ufficiale** di Flow (l'app di generazione immagini/video di Google, ex Whisk) che aggiunge un modulo AI personale: scegli **ChatGPT**, **Claude** o **DeepAI**, incolla la tua API key, l'app rileva i modelli disponibili e genera **immagini, video o testo con il tuo modello**, mostrandolo sotto il risultato e salvandolo nella descrizione del file in Galleria.

> Nessuna pubblicità aggiunta. Nessun account nostro. Nessun server nostro.

**Download APK:** [FlowAIForALL-1.633.1](https://github.com/realeo1704-a11y/FlowAIforALL/releases/tag/v1.633.1) · Android 10+ · arm64-v8a

![Home di Flow con il link Impostazioni AI](docs/flow-footer.png)

## Cosa aggiunge

- **Link discreto "Impostazioni AI"** in fondo alla home, scritto con **Google Sans** e senza sfondo: niente pulsante flottante né chip "AI".
- **Scorciatoia "Aggiungi la tua AI"**: pressione lunga sull'icona dell'app (o `am start -a com.flowai.hub.OPEN_SETTINGS`).
- **Tre provider**: ChatGPT (OpenAI), Claude (Anthropic), DeepAI.
- **Rilevamento automatico dei modelli** con la tua chiave (niente liste hardcoded: l'app interroga l'API).
- **Test di generazione** in base a ciò che il provider supporta: Immagine, Video, Testo. È un fallback separato: Flow non accetta provider esterni nel suo selettore.
- Il **modello compare sotto il risultato** e viene scritto nella descrizione del file salvato (`Pictures/FlowAI`, `Movies/FlowAI`).
- **Chiavi cifrate** con Android Keystore (AES-256-GCM), solo sul dispositivo.
- Interfaccia in italiano con **Google Sans**, colori scuri di Flow e blu Google: nessun tema viola separato, nessun banner e nessun popup pubblicitario.

| | |
|---|---|
| ![Schermata AI](docs/flow-ai.png) | ![Provider DeepAI](docs/flow-provider.png) |

## Requisiti

- Android **10 (API 29)** o superiore.
- Dispositivo **arm64-v8a** (la maggior parte dei telefoni dal 2017 in poi). L'APK non contiene librerie x86/x86_64.
- Circa 38 MB liberi e permesso di installare da origini sconosciute.
- Una API key di almeno uno dei provider.

## Installazione

1. Scarica `FlowAIForALL-1.633.1-universal.apk` dalla sezione **Releases**.
2. Se hai già installato **Flow** ufficiale, **disinstallalo**: questo APK ha la stessa `package` (`com.google.android.apps.labs.whisk`) ma una firma diversa, quindi Android rifiuta l'aggiornamento. La disinstallazione cancella i dati locali dell'app ufficiale, non i tuoi progetti lato server.
3. Apri l'APK e consenti l'installazione da questa fonte.
4. Apri l'app: vedrai la home di Flow con il link **Impostazioni AI** in basso. In alternativa tieni premuta l'icona e scegli **Aggiungi la tua AI**.

> L'APK è firmato solo con schema **v3** (Android 10+): è corretto per il `minSdk` 29 e non va installato su Android 9 o precedenti.

## Primo utilizzo

1. Tocca **Impostazioni AI** in basso (o la scorciatoia).
2. Scegli il provider: **ChatGPT**, **Claude** o **DeepAI**.
3. Incolla la API key e tocca **Rileva modelli**.
4. Scegli il modello dal riquadro **Modello**.
5. Scrivi il prompt, scegli **Video / Immagine / Testo** e tocca **Genera**.
6. Il risultato appare nella card con **provider e modello sotto**; usa **Salva in Galleria** o **Apri** per conservarlo. La descrizione del file contiene `Flow AI · provider · modello`.

### Chi genera cosa

| Provider | Immagine | Video | Testo |
|---|---|---|---|
| **ChatGPT** (OpenAI) | `gpt-image-1`, `dall-e-*` | non supportato: OpenAI non espone un'API video pubblica | `gpt-4o*`, `o*` |
| **Claude** (Anthropic) | non supportato | non supportato | `claude-*` |
| **DeepAI** | `text2img`, editing, upscale, restauro... | `text2video` | non supportato |

Se scegli Video con ChatGPT o Claude l'app te lo dice in italiano e ti suggerisce DeepAI, invece di fallire in silenzio. I modelli video/immagine disponibili dipendono dal tuo account e dal provider: il rilevamento mostra quelli che la tua chiave espone davvero.

## Dove finiscono le chiavi

- Solo in `SharedPreferences` cifrate con una chiave **AES-256-GCM** generata nell'**Android Keystore** (alias `flowai_master_key_v1`), non esportabile.
- Le chiamate vanno **direttamente** dal telefono a `api.openai.com`, `api.anthropic.com`, `api.deepai.org`: nessun proxy, nessun server nostro, nessuna telemetria aggiunta.
- **MOSTRA / NASCONTI** cambia solo la visualizzazione del campo: la chiave resta cifrata.
- Disinstallando l'app le chiavi spariscono (il Keystore rende inutilizzabili i dati cifrati).

## Google login: la verità

Questo APK è **ri-firmato** con una chiave nostra. Google OAuth lega il client Android alla coppia `package + impronta SHA-1` del certificato: con una firma diversa il login Google fallisce lato server. Non è un bug del mod e non si aggira modificando l'APK.

**MicroG**: su dispositivi o ROM senza Google Play Services, MicroG può fornire le API di base e far funzionare parte del flusso, ma **non può cambiare il certificato con cui l'app si presenta a Google**: il controllo della firma resta lato Google. Su ROM con signature spoofing MicroG aiuta con i servizi locali, non con l'accettazione OAuth di questa build. Provare è lecito; promettere che funzioni no.

Conseguenza pratica: la home di Flow si apre e il modulo AI funziona, ma le funzioni che richiedono l'account Google (generazione Flow, progetti cloud) non saranno disponibili in questa build. Se ti serve Flow completo con account Google, usa l'app ufficiale: questo progetto serve ad aggiungere **la tua AI** senza ads e senza account.

## Perché i modelli non compaiono dentro Flow

La richiesta era: aprire le Impostazioni di Flow, trovare una voce AI, e nel selettore modelli vedere i miei modelli sotto Nano Banana. Non è stato possibile, e non per mancanza di tentativi:

- Flow è **Flutter AOT**: Impostazioni e selettore modelli sono codice Dart compilato in `libwhisk_prod_android_library_flutter_artifacts.so`, non XML/smali come YouTube. Non esiste una riga `Preference` da aggiungere.
- La creazione di Flow passa dal **backend Google** e richiede il login. I modelli disponibili (Nano Banana, Veo, Imagen) sono decisi dal server, non dall'app.
- L'APK è rifirmato: Google OAuth lega il client alla firma originale; MicroG non cambia la firma lato server. Senza login, Impostazioni e Crea non si aprono.
- Anche un overlay sopra il Flow ufficiale potrebbe disegnare una voce, ma non può far generare a Flow con ChatGPT/Claude/DeepAI: quel selettore chiama il backend Google.

Quindi il modulo AI resta **separato** dalla creazione di Flow: configura i provider, rileva i modelli e permette di provarli. Un'eventuale app companion può aggiungere una scorciatoia, non cambiare il backend di Flow.

## Privacy

- Nessun analytics o crash reporter aggiunto dal mod.
- L'app originale mantiene i suoi componenti e i suoi SDK: il mod non ne introduce di nuovi oltre a `org.json` della piattaforma Android.
- Prompt e file generati passano solo tra te e il provider scelto.

## Test

Testato su emulatore **Android 14** (immagine Google APIs x86_64 con traduzione ARM64): avvio dell'app, link **Impostazioni AI** in basso, schermata AI con Google Sans, cambio provider, dialogo guida, rilevamento modelli (risposta 401 con chiave finta), scorciatoia tramite alias. Non è stato possibile testare su un telefono fisico arm64: se trovi un problema, apri una issue con `adb logcat`.

## Build da sorgente

### Prerequisiti

- Windows 10/11 con PowerShell 5.1+ (gli script sono PowerShell).
- **JDK 17** (va bene quello di Android Studio: `jbr`).
- **Android SDK** con `build-tools;35.0.0` e `platforms;android-35`.
- **Python 3.10+**.
- `apktool.jar` 2.11.1 e `APKEditor.jar` 1.4.4: li scarica `scripts/fetch-tools.ps1`.
- L'**APKM originale di Flow 1.633.0** (non incluso per copyright): mettilo in `input/flow.apkm`.

### Comandi

```powershell
.\scripts\fetch-tools.ps1
.\scripts\build.ps1 -Apkm .\input\flow.apkm
```

> Se PowerShell blocca gli script (execution policy), usa:
> `powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\build.ps1 -Apkm .\input\flow.apkm`.

Lo script esegue: estrazione split → merge universale con APKEditor → decode con apktool → patch di manifest e risorse → compilazione Java (`javac --release 8`) → dex con d8 → build APK → iniezione di `classes5.dex` e degli asset Flutter → zipalign → firma → verifica. L'APK finale finisce in `dist/`.

Variabili opzionali: `JAVA_HOME`, `ANDROID_HOME`/`ANDROID_SDK_ROOT`, `PYTHON`, `FLOWAI_KS_PASS`. Se non sono impostate, lo script cerca Android Studio JBR e `%LOCALAPPDATA%\Android\Sdk`.

### Firma

`keystore/flowai.jks`, alias `flowai`, password `flowai2026`. È incluso per continuità degli aggiornamenti: se pubblichi una tua build, **cambia keystore e password** in `scripts/build.ps1` (o passa `-Keystore`/`-KsPass`). Non usare questa chiave per altro.

### Struttura

```
app/src/main/java/com/flowai/hub/   modulo AI (Activity, provider, HTTP, storage, salvataggio)
app/src/main/res/                   risorse della schermata AI e della scorciatoia
app/src/stubs/                      stub di compilazione per la MainActivity originale
scripts/patch_decoded.py            patch di AndroidManifest.xml e risorse
scripts/inject.py                   ripristino asset Flutter + classes5.dex
scripts/build.ps1                   pipeline completa
scripts/fetch-tools.ps1             download di apktool e APKEditor
keystore/flowai.jks                 chiave di firma della release
docs/                               screenshot
```

### Come funziona l'iniezione

- Il manifest originale viene modificato: la `MainActivity` diventa `com.flowai.hub.FlowMainActivity`; un `activity-alias` con il nome originale `com.google.android.apps.labs.whisk.MainActivity` resta per gli intent interni e le notifiche.
- Vengono aggiunti `com.flowai.hub.AiSettingsActivity` (non esportata) e il meta-data delle scorciatoie statiche.
- Il codice Java è compilato con `--release 8`, dexato con d8 e aggiunto come `classes5.dex`: l'app è multidex nativa (minSdk 29).
- `FlowMainActivity` estende la MainActivity originale e in `onPostResume` monta un piccolo link testuale sul `DecorView`; `onCreate` è `final` nella classe originale, quindi niente override.
- Gli asset Flutter vengono ripristinati perché apktool li salta con `--no-assets`.

## Disclaimer legale

Progetto amatoriale, **non affiliato** a Google, OpenAI, Anthropic o DeepAI. "Flow", "Google Flow", "ChatGPT", "Claude" e "DeepAI" sono marchi dei rispettivi proprietari. L'APK contiene codice di Flow distribuito da Google: usalo solo per **uso personale**, non ridistribuirlo come app ufficiale né a fini commerciali. Rispetta i termini di servizio dei provider: le API key sono tue e le spese di utilizzo sono tue. Nessuna garanzia: se qualcosa si rompe, hai la sorgente per sistemarlo.

## Licenza

Il codice aggiunto da questo progetto è distribuito con licenza **MIT** (vedi `LICENSE`). Il contenuto dell'APK include componenti di terze parti con le proprie licenze (vedi `NOTICE.md`).
