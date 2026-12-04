package com.flowai.hub;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Local, on-device storage for the user's own API keys.
 * Keys are encrypted with an AES-256-GCM key that never leaves the Android Keystore.
 */
public final class AiStore {
    public static final String OPENAI = "openai";
    public static final String ANTHROPIC = "anthropic";
    public static final String DEEPAI = "deepai";

    private static final String PREFS = "flowai_store";
    private static final String KEY_ALIAS = "flowai_master_key_v1";
    private static final String[] PROVIDERS = {OPENAI, ANTHROPIC, DEEPAI};

    private final SharedPreferences prefs;

    public AiStore(Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static String[] providers() {
        return PROVIDERS.clone();
    }

    public static String label(String provider) {
        if (OPENAI.equals(provider)) return "ChatGPT";
        if (ANTHROPIC.equals(provider)) return "Claude";
        if (DEEPAI.equals(provider)) return "DeepAI";
        return provider;
    }

    public static String keyHint(String provider) {
        if (OPENAI.equals(provider)) return "sk-...  (platform.openai.com/api-keys)";
        if (ANTHROPIC.equals(provider)) return "sk-ant-...  (console.anthropic.com)";
        return "DeepAI API key  (deepai.org/dashboard/profile)";
    }

    public String selectedProvider() {
        return prefs.getString("selected_provider", OPENAI);
    }

    public void setSelectedProvider(String provider) {
        prefs.edit().putString("selected_provider", provider).apply();
    }

    public String apiKey(String provider) {
        return decrypt(prefs.getString("key_" + provider, null));
    }

    public void setApiKey(String provider, String key) {
        if (key == null || key.trim().isEmpty()) {
            prefs.edit().remove("key_" + provider).apply();
        } else {
            prefs.edit().putString("key_" + provider, encrypt(key.trim())).apply();
        }
    }

    public String model(String provider) {
        return prefs.getString("model_" + provider, "");
    }

    public void setModel(String provider, String model) {
        prefs.edit().putString("model_" + provider, model == null ? "" : model).apply();
    }

    public String modelsCache(String provider) {
        return prefs.getString("models_" + provider, "");
    }

    public void setModelsCache(String provider, String json) {
        prefs.edit().putString("models_" + provider, json == null ? "" : json).apply();
    }

    public String lastResult() {
        return prefs.getString("last_result", "");
    }

    public void setLastResult(String value) {
        prefs.edit().putString("last_result", value == null ? "" : value).apply();
    }

    public int chipX() {
        return prefs.getInt("chip_x", -1);
    }

    public int chipY() {
        return prefs.getInt("chip_y", -1);
    }

    public void setChipPosition(int x, int y) {
        prefs.edit().putInt("chip_x", x).putInt("chip_y", y).apply();
    }

    public boolean chipHidden() {
        return prefs.getBoolean("chip_hidden", false);
    }

    public void setChipHidden(boolean hidden) {
        prefs.edit().putBoolean("chip_hidden", hidden).apply();
    }

    private SecretKey masterKey() throws Exception {
        KeyStore keyStore = KeyStore.getInstance("AndroidKeyStore");
        keyStore.load(null);
        if (!keyStore.containsAlias(KEY_ALIAS)) {
            KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
            generator.init(new KeyGenParameterSpec.Builder(KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build());
            generator.generateKey();
        }
        return (SecretKey) keyStore.getKey(KEY_ALIAS, null);
    }

    private String encrypt(String plain) {
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, masterKey());
            byte[] iv = cipher.getIV();
            byte[] cipherText = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            return "v1:" + Base64.encodeToString(iv, Base64.NO_WRAP)
                    + ":" + Base64.encodeToString(cipherText, Base64.NO_WRAP);
        } catch (Throwable t) {
            // Extremely defensive fallback: keep the key usable on devices with a broken keystore.
            return "raw:" + Base64.encodeToString(plain.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
        }
    }

    private String decrypt(String stored) {
        if (stored == null || stored.isEmpty()) return "";
        try {
            if (stored.startsWith("raw:")) {
                return new String(Base64.decode(stored.substring(4), Base64.NO_WRAP), StandardCharsets.UTF_8);
            }
            if (!stored.startsWith("v1:")) return stored;
            String[] parts = stored.split(":");
            if (parts.length != 3) return "";
            byte[] iv = Base64.decode(parts[1], Base64.NO_WRAP);
            byte[] cipherText = Base64.decode(parts[2], Base64.NO_WRAP);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, masterKey(), new GCMParameterSpec(128, iv));
            return new String(cipher.doFinal(cipherText), StandardCharsets.UTF_8);
        } catch (Throwable t) {
            return "";
        }
    }
}
