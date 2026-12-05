package com.flowai.hub;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.TextUtils;
import android.text.method.PasswordTransformationMethod;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Native "Aggiungi la tua AI" screen injected inside Flow.
 * Providers: ChatGPT (OpenAI), Claude (Anthropic), DeepAI.
 */
public class AiSettingsActivity extends Activity {

    private static final int BG = 0xFF131314;
    private static final int CARD = 0xFF1F1F1F;
    private static final int CARD_2 = 0xFF282A2C;
    private static final int STROKE = 0xFF3C4043;
    private static final int TEXT = 0xFFE8EAED;
    private static final int MUTED = 0xFF9AA0A6;
    private static final int ACCENT = 0xFF1A73E8;
    private static final int CYAN = 0xFF8AB4F8;
    private static final int OK = 0xFF81C995;
    private static final int ERR = 0xFFF28B82;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Map<String, TextView> providerChips = new HashMap<>();

    private AiStore store;
    private String provider = AiStore.OPENAI;
    private String mode = AiProviders.KIND_VIDEO;
    private String selectedModel = "";
    private List<String> models = new ArrayList<>();
    private boolean busy;

    private EditText keyInput;
    private EditText promptInput;
    private TextView statusView;
    private TextView resultStatus;
    private TextView modelValue;
    private TextView detectBtn;
    private TextView generateBtn;
    private TextView openVideoBtn;
    private TextView resultCaption;
    private TextView textResult;
    private TextView modeVideo;
    private TextView modeImage;
    private TextView modeText;
    private ImageView imageResult;
    private LinearLayout resultCard;
    private Uri lastMediaUri;
    private Typeface sans;
    private Typeface sansMedium;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        store = new AiStore(this);
        provider = store.selectedProvider();

        try {
            sans = Typeface.createFromAsset(getAssets(),
                    "whisk_prod.assets/GoogleSans-Regular.nohints.ttf");
            sansMedium = Typeface.createFromAsset(getAssets(),
                    "whisk_prod.assets/GoogleSans-Medium.nohints.ttf");
        } catch (Throwable ignored) {
            sans = Typeface.SANS_SERIF;
            sansMedium = Typeface.create(sans, Typeface.BOLD);
        }

        Window window = getWindow();
        window.setStatusBarColor(BG);
        window.setNavigationBarColor(BG);
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);

        setContentView(buildRoot());
        applyInsets();
        selectProvider(provider, false);
        setMode(AiProviders.KIND_VIDEO, false);
    }

    // ------------------------------------------------------------------- UI

    private View buildRoot() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        scroll.setFillViewport(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(24), dp(20), dp(40));
        scroll.addView(root, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Native-style toolbar: same font and flat background as Flow's settings.
        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setOrientation(LinearLayout.HORIZONTAL);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);

        TextView back = text("\u2190", 24, TEXT, false);
        back.setContentDescription("Indietro");
        back.setPadding(dp(2), dp(2), dp(14), dp(2));
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        toolbar.addView(back);

        TextView title = text("Aggiungi la tua AI", 22, TEXT, true);
        toolbar.addView(title, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(toolbar);

        TextView subtitle = text("ChatGPT, Claude o DeepAI. Le chiavi restano sul telefono, cifrate con Android Keystore.",
                13, MUTED, false);
        subtitle.setPadding(dp(2), dp(8), 0, 0);
        subtitle.setLineSpacing(dp(2), 1f);
        root.addView(subtitle);

        // Provider
        root.addView(sectionLabel("PROVIDER"), lpTop(22));
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (final String p : AiStore.providers()) {
            TextView chip = text(AiStore.label(p), 14, MUTED, true);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(6), dp(13), dp(6), dp(13));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            params.setMargins(dp(4), 0, dp(4), 0);
            chip.setLayoutParams(params);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    selectProvider(p, true);
                }
            });
            providerChips.put(p, chip);
            row.addView(chip);
        }
        root.addView(row, lpTop(10));

        // Key
        root.addView(sectionLabel("API KEY"), lpTop(22));
        TextView keyHelp = text("Incolla qui la chiave API", 12, MUTED, false);
        keyHelp.setPadding(0, dp(6), 0, 0);
        root.addView(keyHelp);

        LinearLayout keyBox = new LinearLayout(this);
        keyBox.setOrientation(LinearLayout.HORIZONTAL);
        keyBox.setGravity(Gravity.CENTER_VERTICAL);
        keyBox.setBackground(rounded(CARD, 16, 1, STROKE));
        keyBox.setPadding(dp(14), dp(2), dp(8), dp(2));

        keyInput = new EditText(this);
        keyInput.setSingleLine(true);
        keyInput.setTextColor(TEXT);
        keyInput.setHintTextColor(0xFF80868B);
        keyInput.setTextSize(14);
        keyInput.setTypeface(sans);
        keyInput.setBackground(null);
        keyInput.setPadding(0, dp(12), 0, dp(12));
        keyInput.setInputType(InputType.TYPE_CLASS_TEXT);
        keyInput.setTransformationMethod(PasswordTransformationMethod.getInstance());
        keyInput.setTypeface(sans);
        keyBox.addView(keyInput, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final TextView reveal = text("MOSTRA", 10, CYAN, true);
        reveal.setLetterSpacing(0.1f);
        reveal.setPadding(dp(10), dp(12), dp(8), dp(12));
        reveal.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (keyInput.getTransformationMethod() instanceof PasswordTransformationMethod) {
                    keyInput.setTransformationMethod(null);
                    reveal.setText("NASCONDI");
                } else {
                    keyInput.setTransformationMethod(PasswordTransformationMethod.getInstance());
                    reveal.setText("MOSTRA");
                }
                keyInput.setTypeface(sans);
                keyInput.setSelection(keyInput.getText().length());
            }
        });
        keyBox.addView(reveal);
        root.addView(keyBox, lpTop(10));

        detectBtn = pill("Rileva modelli", ACCENT, Color.WHITE, true);
        detectBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                detectModels();
            }
        });
        root.addView(detectBtn, lpTop(12));

        TextView help = text("Come ottengo la chiave?  ›", 12, CYAN, true);
        help.setPadding(dp(2), dp(12), 0, dp(2));
        help.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showKeyHelp();
            }
        });
        root.addView(help);

        statusView = text("", 12, MUTED, false);
        statusView.setPadding(dp(2), dp(6), dp(2), dp(2));
        statusView.setLineSpacing(dp(2), 1f);
        root.addView(statusView);

        // Model selector
        root.addView(sectionLabel("MODELLO"), lpTop(20));
        LinearLayout modelBox = new LinearLayout(this);
        modelBox.setOrientation(LinearLayout.HORIZONTAL);
        modelBox.setGravity(Gravity.CENTER_VERTICAL);
        modelBox.setBackground(rounded(CARD, 16, 1, STROKE));
        modelBox.setPadding(dp(16), dp(14), dp(16), dp(14));

        LinearLayout modelTexts = new LinearLayout(this);
        modelTexts.setOrientation(LinearLayout.VERTICAL);
        modelValue = text("Nessun modello rilevato", 15, TEXT, true);
        modelTexts.addView(modelValue);
        TextView modelHint = text("Tocca per cambiare modello", 11, MUTED, false);
        modelHint.setPadding(0, dp(3), 0, 0);
        modelTexts.addView(modelHint);
        modelBox.addView(modelTexts, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView chevron = text("⌄", 22, MUTED, true);
        modelBox.addView(chevron);
        modelBox.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openModelDialog();
            }
        });
        root.addView(modelBox, lpTop(10));

        // Generate
        root.addView(sectionLabel("GENERA CON IL TUO MODELLO"), lpTop(28));

        promptInput = new EditText(this);
        promptInput.setHint("Descrivi il video o l'immagine che vuoi creare…");
        promptInput.setHintTextColor(0xFF80868B);
        promptInput.setTextColor(TEXT);
        promptInput.setTextSize(14);
        promptInput.setTypeface(sans);
        promptInput.setGravity(Gravity.TOP | Gravity.START);
        promptInput.setMinLines(3);
        promptInput.setMaxLines(8);
        promptInput.setPadding(dp(14), dp(14), dp(14), dp(14));
        promptInput.setBackground(rounded(CARD, 16, 1, STROKE));
        root.addView(promptInput, lpTop(10));

        LinearLayout modeRow = new LinearLayout(this);
        modeRow.setOrientation(LinearLayout.HORIZONTAL);
        modeVideo = modeChip("Video", AiProviders.KIND_VIDEO);
        modeImage = modeChip("Immagine", AiProviders.KIND_IMAGE);
        modeText = modeChip("Testo", AiProviders.KIND_TEXT);
        modeRow.addView(modeVideo, modeLp());
        modeRow.addView(modeImage, modeLp());
        modeRow.addView(modeText, modeLp());
        root.addView(modeRow, lpTop(12));

        generateBtn = pill("Genera", ACCENT, Color.WHITE, true);
        generateBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                generate();
            }
        });
        root.addView(generateBtn, lpTop(14));

        resultStatus = text("", 12, MUTED, false);
        resultStatus.setPadding(dp(2), dp(8), dp(2), dp(2));
        root.addView(resultStatus);

        // Result card
        resultCard = new LinearLayout(this);
        resultCard.setOrientation(LinearLayout.VERTICAL);
        resultCard.setBackground(rounded(CARD, 18, 1, STROKE));
        resultCard.setPadding(dp(14), dp(14), dp(14), dp(14));
        resultCard.setVisibility(View.GONE);

        resultCaption = text("", 13, TEXT, true);
        resultCaption.setLineSpacing(dp(3), 1f);
        resultCard.addView(resultCaption);

        imageResult = new ImageView(this);
        imageResult.setAdjustViewBounds(true);
        imageResult.setScaleType(ImageView.ScaleType.FIT_CENTER);
        imageResult.setPadding(0, dp(12), 0, 0);
        imageResult.setVisibility(View.GONE);
        resultCard.addView(imageResult);

        textResult = text("", 14, TEXT, false);
        textResult.setLineSpacing(dp(3), 1f);
        textResult.setPadding(0, dp(12), 0, 0);
        textResult.setVisibility(View.GONE);
        textResult.setTextIsSelectable(true);
        resultCard.addView(textResult);

        openVideoBtn = pill("Apri il video", CARD_2, TEXT, false);
        openVideoBtn.setVisibility(View.GONE);
        openVideoBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openLastVideo();
            }
        });
        resultCard.addView(openVideoBtn, lpTop(12));

        root.addView(resultCard, lpTop(14));

        // Chip toggle
        root.addView(sectionLabel("INTEGRAZIONE"), lpTop(30));
        Switch chipSwitch = new Switch(this);
        chipSwitch.setText("Mostra il pulsante AI sopra l'app Flow");
        chipSwitch.setTextColor(TEXT);
        chipSwitch.setTextSize(14);
        chipSwitch.setChecked(!store.chipHidden());
        chipSwitch.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(android.widget.CompoundButton buttonView, boolean isChecked) {
                store.setChipHidden(!isChecked);
                toast(isChecked ? "Pulsante AI attivo" : "Pulsante AI nascosto (usa la scorciatoia dell'icona)");
            }
        });
        root.addView(chipSwitch, lpTop(4));

        TextView footer = text("Flow AI for ALL è un progetto amatoriale non affiliato a Google, OpenAI, Anthropic o DeepAI. "
                + "Il modello usato viene scritto nella descrizione del file salvato in Galleria.\n\n"
                + "Le chiavi sono salvate solo su questo dispositivo e non vengono inviate a nessun server nostro.",
                11, MUTED, false);
        footer.setPadding(0, dp(18), 0, 0);
        footer.setLineSpacing(dp(2), 1f);
        root.addView(footer);

        return scroll;
    }

    private TextView modeChip(final String label, final String value) {
        TextView chip = text(label, 13, MUTED, true);
        chip.setGravity(Gravity.CENTER);
        chip.setPadding(dp(10), dp(11), dp(10), dp(11));
        chip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setMode(value, true);
            }
        });
        return chip;
    }

    private LinearLayout.LayoutParams modeLp() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        params.setMargins(dp(4), 0, dp(4), 0);
        return params;
    }

    private void setMode(String value, boolean announce) {
        mode = value;
        modeVideo.setBackground(AiProviders.KIND_VIDEO.equals(value)
                ? rounded(0xFF1A73E8, 14, 1, ACCENT) : rounded(CARD, 14, 1, STROKE));
        modeImage.setBackground(AiProviders.KIND_IMAGE.equals(value)
                ? rounded(0xFF1A73E8, 14, 1, ACCENT) : rounded(CARD, 14, 1, STROKE));
        modeText.setBackground(AiProviders.KIND_TEXT.equals(value)
                ? rounded(0xFF1A73E8, 14, 1, ACCENT) : rounded(CARD, 14, 1, STROKE));
        modeVideo.setTextColor(AiProviders.KIND_VIDEO.equals(value) ? TEXT : MUTED);
        modeImage.setTextColor(AiProviders.KIND_IMAGE.equals(value) ? TEXT : MUTED);
        modeText.setTextColor(AiProviders.KIND_TEXT.equals(value) ? TEXT : MUTED);
        if (announce) {
            String suffix = AiProviders.KIND_VIDEO.equals(value)
                    ? " (DeepAI text2video è l'unico dei tre che genera video via API)"
                    : (AiProviders.KIND_IMAGE.equals(value) ? " (ChatGPT o DeepAI)" : " (ChatGPT o Claude)");
            status("Modalità " + value + suffix, MUTED);
        }
    }

    private void selectProvider(final String p, boolean announce) {
        provider = p;
        store.setSelectedProvider(p);
        for (Map.Entry<String, TextView> entry : providerChips.entrySet()) {
            boolean active = entry.getKey().equals(p);
            TextView chip = entry.getValue();
            chip.setBackground(active
                    ? rounded(ACCENT, 14) : rounded(CARD, 14, 1, STROKE));
            chip.setTextColor(active ? Color.WHITE : MUTED);
        }
        String key = store.apiKey(p);
        keyInput.setText(key);
        keyInput.setHint(null);
        models = AiProviders.parseCached(store.modelsCache(p));
        selectedModel = store.model(p);
        if (!models.isEmpty() && (TextUtils.isEmpty(selectedModel) || !models.contains(selectedModel))) {
            selectedModel = models.get(0);
        }
        updateModelUi();
        if (announce) {
            status("Provider: " + AiStore.label(p) + " · chiave "
                    + (TextUtils.isEmpty(key) ? "non impostata" : "salvata") + ".", MUTED);
        }
    }

    private void updateModelUi() {
        if (TextUtils.isEmpty(selectedModel)) {
            modelValue.setText("Nessun modello rilevato");
            modelValue.setTextColor(MUTED);
        } else {
            modelValue.setText(selectedModel);
            modelValue.setTextColor(TEXT);
        }
    }

    private void openModelDialog() {
        if (models.isEmpty()) {
            toast("Prima tocca «Rileva modelli»");
            return;
        }
        final String[] items = models.toArray(new String[0]);
        int checked = models.indexOf(selectedModel);
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Modello " + AiStore.label(provider));
        builder.setSingleChoiceItems(items, checked, new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                selectedModel = items[which];
                store.setModel(provider, selectedModel);
                updateModelUi();
                dialog.dismiss();
            }
        });
        builder.setNegativeButton("Chiudi", null);
        builder.show();
    }

    private void showKeyHelp() {
        String url;
        String text;
        if (AiStore.OPENAI.equals(provider)) {
            url = "https://platform.openai.com/api-keys";
            text = "1. Entra su platform.openai.com con il tuo account.\n2. Apri API keys → Create new secret key.\n3. Copia la chiave (inizia con sk-).\n\nServe credito/limiti attivi sul progetto OpenAI.";
        } else if (AiStore.ANTHROPIC.equals(provider)) {
            url = "https://console.anthropic.com/settings/keys";
            text = "1. Entra su console.anthropic.com.\n2. Settings → API Keys → Create Key.\n3. Copia la chiave (inizia con sk-ant-).";
        } else {
            url = "https://deepai.org/dashboard/profile";
            text = "1. Entra su deepai.org.\n2. Dashboard → Profile → API Key.\n3. Copia la chiave.\n\nDeepAI offre l'endpoint text2video usato per i video.";
        }
        final String finalUrl = url;
        new AlertDialog.Builder(this)
                .setTitle("API key " + AiStore.label(provider))
                .setMessage(text)
                .setPositiveButton("Apri sito", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        try {
                            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(finalUrl)));
                        } catch (Throwable t) {
                            toast("Nessun browser disponibile");
                        }
                    }
                })
                .setNegativeButton("Chiudi", null)
                .show();
    }

    // ------------------------------------------------------------- detection

    private void detectModels() {
        final String key = keyInput.getText().toString().trim();
        if (TextUtils.isEmpty(key)) {
            status("Incolla prima la tua API key.", ERR);
            return;
        }
        if (busy) return;
        busy = true;
        detectBtn.setEnabled(false);
        detectBtn.setAlpha(0.6f);
        status("Rilevo i modelli di " + AiStore.label(provider) + "…", MUTED);
        final String p = provider;
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    final List<String> found = AiProviders.models(p, key);
                    ui.post(new Runnable() {
                        @Override
                        public void run() {
                            models = found;
                            store.setApiKey(p, key);
                            store.setModelsCache(p, AiProviders.toJson(found));
                            if (TextUtils.isEmpty(selectedModel) || !found.contains(selectedModel)) {
                                selectedModel = found.get(0);
                            }
                            store.setModel(p, selectedModel);
                            updateModelUi();
                            status("Trovati " + found.size() + " modelli per " + AiStore.label(p) + ".", OK);
                            busy = false;
                            detectBtn.setEnabled(true);
                            detectBtn.setAlpha(1f);
                        }
                    });
                } catch (final Throwable error) {
                    ui.post(new Runnable() {
                        @Override
                        public void run() {
                            status(errorText(error), ERR);
                            busy = false;
                            detectBtn.setEnabled(true);
                            detectBtn.setAlpha(1f);
                        }
                    });
                }
            }
        }, "flowai-detect").start();
    }

    // ------------------------------------------------------------ generation

    private void generate() {
        final String key = keyInput.getText().toString().trim();
        final String prompt = promptInput.getText().toString().trim();
        if (TextUtils.isEmpty(key)) {
            status("Inserisci la API key del provider.", ERR);
            return;
        }
        if (TextUtils.isEmpty(prompt)) {
            status("Scrivi un prompt.", ERR);
            return;
        }
        if (TextUtils.isEmpty(selectedModel)) {
            status("Tocca «Rileva modelli» e scegli un modello.", ERR);
            return;
        }
        if (busy) return;
        busy = true;
        generateBtn.setEnabled(false);
        generateBtn.setAlpha(0.6f);
        resultStatus.setText("Generazione " + mode + " con " + AiStore.label(provider) + " · " + selectedModel + "…");
        resultStatus.setTextColor(MUTED);
        final String p = provider;
        final String m = selectedModel;
        final String md = mode;

        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    final AiProviders.Result result = AiProviders.generate(p, key, m, prompt, md);
                    ui.post(new Runnable() {
                        @Override
                        public void run() {
                            onGenerated(result, md);
                        }
                    });
                } catch (final Throwable error) {
                    ui.post(new Runnable() {
                        @Override
                        public void run() {
                            resultStatus.setText(errorText(error));
                            resultStatus.setTextColor(ERR);
                            busy = false;
                            generateBtn.setEnabled(true);
                            generateBtn.setAlpha(1f);
                        }
                    });
                }
            }
        }, "flowai-generate").start();
    }

    private void onGenerated(AiProviders.Result result, String kind) {
        try {
            String description = "Flow AI · " + AiStore.label(result.provider) + " · " + result.model;
            if (AiProviders.KIND_IMAGE.equals(kind)) {
                try {
                    lastMediaUri = MediaSaver.saveImage(this, result.data, description);
                } catch (Throwable ignored) {
                    lastMediaUri = null;
                }
                Bitmap bitmap = BitmapFactory.decodeByteArray(result.data, 0, result.data.length);
                if (bitmap != null) {
                    imageResult.setImageBitmap(bitmap);
                    imageResult.setVisibility(View.VISIBLE);
                }
                textResult.setVisibility(View.GONE);
                openVideoBtn.setVisibility(View.GONE);
                resultCaption.setText("Modello: " + AiStore.label(result.provider) + " · " + result.model
                        + "\nSalvato in Galleria · Pictures/FlowAI");
                resultStatus.setText("Immagine generata.");
                resultStatus.setTextColor(OK);
            } else if (AiProviders.KIND_VIDEO.equals(kind)) {
                try {
                    lastMediaUri = MediaSaver.saveVideo(this, result.data, description);
                } catch (Throwable ignored) {
                    lastMediaUri = null;
                }
                imageResult.setVisibility(View.GONE);
                textResult.setVisibility(View.GONE);
                openVideoBtn.setVisibility(lastMediaUri != null ? View.VISIBLE : View.GONE);
                resultCaption.setText("Modello: " + AiStore.label(result.provider) + " · " + result.model
                        + "\nVideo salvato in Galleria · Movies/FlowAI");
                resultStatus.setText("Video generato.");
                resultStatus.setTextColor(OK);
            } else {
                imageResult.setVisibility(View.GONE);
                openVideoBtn.setVisibility(View.GONE);
                textResult.setText(result.text);
                textResult.setVisibility(View.VISIBLE);
                resultCaption.setText("Modello: " + AiStore.label(result.provider) + " · " + result.model);
                resultStatus.setText("Risposta generata.");
                resultStatus.setTextColor(OK);
            }
            store.setLastResult(resultCaption.getText().toString());
            showResultCard();
        } catch (Throwable error) {
            resultStatus.setText(errorText(error));
            resultStatus.setTextColor(ERR);
        } finally {
            busy = false;
            generateBtn.setEnabled(true);
            generateBtn.setAlpha(1f);
        }
    }

    private void showResultCard() {
        if (resultCard != null) resultCard.setVisibility(View.VISIBLE);
    }

    private void openLastVideo() {
        if (lastMediaUri == null) {
            toast("Video non trovato nella Galleria");
            return;
        }
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(lastMediaUri, "video/mp4");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(intent, "Apri video"));
        } catch (Throwable t) {
            toast("Nessuna app video disponibile");
        }
    }

    // --------------------------------------------------------------- helpers

    private void applyInsets() {
        final View content = findViewById(android.R.id.content);
        content.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View view, WindowInsets insets) {
                if (Build.VERSION.SDK_INT >= 30) {
                    Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
                    Insets ime = insets.getInsets(WindowInsets.Type.ime());
                    view.setPadding(bars.left, bars.top, bars.right, Math.max(bars.bottom, ime.bottom));
                } else {
                    view.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                            insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
                }
                return insets;
            }
        });
        content.post(new Runnable() {
            @Override
            public void run() {
                content.requestApplyInsets();
            }
        });
    }

    private TextView sectionLabel(String value) {
        TextView label = text(value, 10, 0xFF9AA0A6, true);
        label.setLetterSpacing(0.16f);
        return label;
    }

    private LinearLayout.LayoutParams lpTop(int topMargin) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(topMargin);
        return params;
    }

    private TextView text(String value, float sp, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        view.setTextColor(color);
        view.setTypeface(bold ? sansMedium : sans);
        return view;
    }

    private TextView pill(String label, int fill, int textColor, boolean fullWidth) {
        TextView view = text(label, 14, textColor, true);
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(18), dp(14), dp(18), dp(14));
        view.setBackground(rounded(fill, 14));
        return view;
    }

    private GradientDrawable rounded(int fill, int radiusDp) {
        return rounded(fill, radiusDp, 0, fill);
    }

    private GradientDrawable rounded(int fill, int radiusDp, int strokeWidthDp, int strokeColor) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill);
        drawable.setCornerRadius(dp(radiusDp));
        if (strokeWidthDp > 0) drawable.setStroke(dp(strokeWidthDp), strokeColor);
        return drawable;
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void status(String message, int color) {
        statusView.setText(message);
        statusView.setTextColor(color);
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private static String errorText(Throwable error) {
        String message = error.getMessage();
        if (TextUtils.isEmpty(message)) message = error.getClass().getSimpleName();
        return message;
    }
}
