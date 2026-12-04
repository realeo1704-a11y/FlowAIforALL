package com.flowai.hub;

import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Talks to the three provider APIs the user asked for:
 * ChatGPT (OpenAI), Claude (Anthropic) and DeepAI.
 */
public final class AiProviders {

    public static final String KIND_VIDEO = "video";
    public static final String KIND_IMAGE = "image";
    public static final String KIND_TEXT = "text";

    private static final String OPENAI_BASE = "https://api.openai.com/v1";
    private static final String ANTHROPIC_BASE = "https://api.anthropic.com/v1";
    private static final String DEEPAI_BASE = "https://api.deepai.org/api";

    public static final class Result {
        public final String provider;
        public final String model;
        public final String kind;
        public final String text;
        public final byte[] data;
        public final String sourceUrl;

        Result(String provider, String model, String kind, String text, byte[] data, String sourceUrl) {
            this.provider = provider;
            this.model = model;
            this.kind = kind;
            this.text = text;
            this.data = data;
            this.sourceUrl = sourceUrl;
        }
    }

    private AiProviders() {
    }

    public static String displayModel(String provider, String model) {
        if (TextUtils.isEmpty(model)) return "modello predefinito";
        return model;
    }

    // ------------------------------------------------------------------ models

    public static List<String> models(String provider, String key) throws Exception {
        if (AiStore.OPENAI.equals(provider)) return openAiModels(key);
        if (AiStore.ANTHROPIC.equals(provider)) return anthropicModels(key);
        return deepAiModels(key);
    }

    private static List<String> openAiModels(String key) throws Exception {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Authorization", "Bearer " + key);
        Http.Response response = Http.get(OPENAI_BASE + "/models", headers, 30000);
        if (!response.ok()) throw new IllegalStateException(Http.humanError(response));

        JSONObject root = new JSONObject(response.body);
        JSONArray data = root.optJSONArray("data");
        Set<String> ids = new LinkedHashSet<>();
        if (data != null) {
            for (int i = 0; i < data.length(); i++) {
                JSONObject item = data.optJSONObject(i);
                if (item == null) continue;
                String id = item.optString("id", "");
                if (isOpenAiCreativeModel(id)) ids.add(id);
            }
        }
        List<String> list = new ArrayList<>(ids);
        Collections.sort(list, new Comparator<String>() {
            @Override
            public int compare(String a, String b) {
                return score(b) - score(a) != 0 ? score(b) - score(a) : a.compareToIgnoreCase(b);
            }

            private int score(String id) {
                int s = 0;
                if (id.contains("video") || id.contains("sora")) s += 30;
                if (id.contains("image") || id.contains("dall-e")) s += 20;
                if (id.startsWith("gpt-5")) s += 10;
                if (id.startsWith("gpt-4")) s += 8;
                if (id.startsWith("o")) s += 4;
                return s;
            }
        });
        if (list.isEmpty()) throw new IllegalStateException("La chiave funziona ma non espone modelli creativi.");
        return list;
    }

    private static boolean isOpenAiCreativeModel(String id) {
        if (TextUtils.isEmpty(id)) return false;
        String lower = id.toLowerCase();
        if (lower.contains("embedding") || lower.contains("moderation") || lower.contains("whisper")
                || lower.contains("tts") || lower.contains("transcribe") || lower.contains("audio")
                || lower.contains("realtime") || lower.contains("davinci") || lower.contains("babbage")) {
            return false;
        }
        return lower.startsWith("gpt") || lower.startsWith("chatgpt") || lower.startsWith("dall-e")
                || lower.startsWith("o1") || lower.startsWith("o2") || lower.startsWith("o3")
                || lower.startsWith("o4") || lower.startsWith("o5") || lower.contains("sora");
    }

    private static List<String> anthropicModels(String key) throws Exception {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("x-api-key", key);
        headers.put("anthropic-version", "2023-06-01");
        Http.Response response = Http.get(ANTHROPIC_BASE + "/models?limit=100", headers, 30000);
        if (!response.ok()) throw new IllegalStateException(Http.humanError(response));

        JSONObject root = new JSONObject(response.body);
        JSONArray data = root.optJSONArray("data");
        Set<String> ids = new LinkedHashSet<>();
        if (data != null) {
            for (int i = 0; i < data.length(); i++) {
                JSONObject item = data.optJSONObject(i);
                if (item == null) continue;
                String id = item.optString("id", "");
                if (id.toLowerCase().contains("claude")) ids.add(id);
            }
        }
        List<String> list = new ArrayList<>(ids);
        Collections.sort(list, Collections.reverseOrder());
        if (list.isEmpty()) throw new IllegalStateException("La chiave funziona ma non espone modelli Claude.");
        return list;
    }

    private static List<String> deepAiModels(String key) throws Exception {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("api-key", key);
        Http.Response response = Http.get(DEEPAI_BASE + "/models", headers, 30000);
        if (response.code == 401 || response.code == 403) {
            throw new IllegalStateException("Chiave DeepAI non valida (HTTP " + response.code + ")");
        }
        if (response.ok()) {
            List<String> parsed = parseFlexibleModelList(response.body);
            if (!parsed.isEmpty()) return parsed;
        }
        // DeepAI does not always expose /api/models; a curated catalogue keeps the feature usable.
        return deepAiCatalogue();
    }

    private static List<String> parseFlexibleModelList(String body) {
        Set<String> ids = new LinkedHashSet<>();
        try {
            String trimmed = body.trim();
            JSONArray array = trimmed.startsWith("[") ? new JSONArray(trimmed) : null;
            if (array != null) {
                collectModelArray(array, ids);
            } else {
                JSONObject root = new JSONObject(trimmed);
                String[] keys = {"models", "data", "results", "api"};
                for (String key : keys) {
                    JSONArray candidate = root.optJSONArray(key);
                    if (candidate != null) collectModelArray(candidate, ids);
                }
                JSONObject map = root.optJSONObject("models");
                if (map != null) {
                    for (java.util.Iterator<String> it = map.keys(); it.hasNext(); ) {
                        ids.add(it.next());
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return new ArrayList<>(ids);
    }

    private static void collectModelArray(JSONArray array, Set<String> out) {
        for (int i = 0; i < array.length(); i++) {
            Object value = array.opt(i);
            if (value instanceof String) {
                out.add((String) value);
            } else if (value instanceof JSONObject) {
                JSONObject item = (JSONObject) value;
                String id = firstNonEmpty(item, "id", "model", "name", "model_name", "endpoint", "slug", "title");
                if (!TextUtils.isEmpty(id)) out.add(id);
            }
        }
    }

    private static String firstNonEmpty(JSONObject object, String... keys) {
        for (String key : keys) {
            String value = object.optString(key, "");
            if (!TextUtils.isEmpty(value)) return value;
        }
        return "";
    }

    public static List<String> deepAiCatalogue() {
        List<String> list = new ArrayList<>();
        list.add("text2video");
        list.add("text2img");
        list.add("image-editing");
        list.add("image-colorizer");
        list.add("super-resolution");
        list.add("background-remover");
        list.add("toonify");
        list.add("neural-style");
        return list;
    }

    public static List<String> parseCached(String json) {
        List<String> out = new ArrayList<>();
        if (TextUtils.isEmpty(json)) return out;
        try {
            JSONArray array = new JSONArray(json);
            for (int i = 0; i < array.length(); i++) {
                String value = array.optString(i, "");
                if (!TextUtils.isEmpty(value)) out.add(value);
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    public static String toJson(List<String> models) {
        JSONArray array = new JSONArray();
        for (String model : models) array.put(model);
        return array.toString();
    }

    // -------------------------------------------------------------- generation

    public static String defaultModel(String provider, String kind) {
        if (AiStore.OPENAI.equals(provider)) {
            if (KIND_IMAGE.equals(kind)) return "gpt-image-1";
            return "gpt-4o-mini";
        }
        if (AiStore.ANTHROPIC.equals(provider)) return "claude-sonnet-4-20250514";
        if (KIND_VIDEO.equals(kind)) return "text2video";
        if (KIND_IMAGE.equals(kind)) return "text2img";
        return "text2video";
    }

    public static Result generate(String provider, String key, String model, String prompt, String kind) throws Exception {
        if (TextUtils.isEmpty(key)) throw new IllegalStateException("Inserisci prima la tua API key.");
        if (TextUtils.isEmpty(prompt)) throw new IllegalStateException("Scrivi un prompt.");
        if (AiStore.OPENAI.equals(provider)) return openAiGenerate(key, model, prompt, kind);
        if (AiStore.ANTHROPIC.equals(provider)) return anthropicGenerate(key, model, prompt, kind);
        return deepAiGenerate(key, model, prompt, kind);
    }

    private static Result openAiGenerate(String key, String model, String prompt, String kind) throws Exception {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Authorization", "Bearer " + key);
        headers.put("Content-Type", "application/json");

        if (KIND_IMAGE.equals(kind)) {
            String imageModel = (model == null || model.isEmpty()) ? "gpt-image-1" : model;
            JSONObject body = new JSONObject();
            body.put("model", imageModel);
            body.put("prompt", prompt);
            body.put("n", 1);
            body.put("size", "1024x1024");
            Http.Response response = Http.postJson(OPENAI_BASE + "/images/generations", headers, body.toString(), 180000);
            if (!response.ok()) throw new IllegalStateException(Http.humanError(response));
            JSONObject root = new JSONObject(response.body);
            JSONArray data = root.optJSONArray("data");
            JSONObject first = data != null ? data.optJSONObject(0) : null;
            if (first == null) throw new IllegalStateException("Risposta senza immagine.");
            String b64 = first.optString("b64_json", "");
            if (!TextUtils.isEmpty(b64)) {
                byte[] bytes = android.util.Base64.decode(b64, android.util.Base64.DEFAULT);
                return new Result(AiStore.OPENAI, imageModel, KIND_IMAGE, null, bytes, null);
            }
            String url = first.optString("url", "");
            if (!TextUtils.isEmpty(url)) {
                return new Result(AiStore.OPENAI, imageModel, KIND_IMAGE, null, Http.download(url, null, 120000), url);
            }
            throw new IllegalStateException("Risposta senza immagine.");
        }

        if (KIND_VIDEO.equals(kind)) {
            throw new IllegalStateException("OpenAI non espone un'API video pubblica. Scegli DeepAI per i video.");
        }

        String chatModel = (model == null || model.isEmpty()) ? "gpt-4o-mini" : model;
        JSONObject body = new JSONObject();
        body.put("model", chatModel);
        JSONArray messages = new JSONArray();
        JSONObject message = new JSONObject();
        message.put("role", "user");
        message.put("content", prompt);
        messages.put(message);
        body.put("messages", messages);
        Http.Response response = Http.postJson(OPENAI_BASE + "/chat/completions", headers, body.toString(), 120000);
        if (!response.ok()) throw new IllegalStateException(Http.humanError(response));
        JSONObject root = new JSONObject(response.body);
        JSONArray choices = root.optJSONArray("choices");
        JSONObject choice = choices != null ? choices.optJSONObject(0) : null;
        JSONObject reply = choice != null ? choice.optJSONObject("message") : null;
        String text = reply != null ? reply.optString("content", "") : "";
        if (TextUtils.isEmpty(text)) throw new IllegalStateException("Risposta vuota dal modello.");
        return new Result(AiStore.OPENAI, chatModel, KIND_TEXT, text, null, null);
    }

    private static Result anthropicGenerate(String key, String model, String prompt, String kind) throws Exception {
        if (!KIND_TEXT.equals(kind)) {
            throw new IllegalStateException("Claude genera testo: per immagini/video usa ChatGPT o DeepAI.");
        }
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("x-api-key", key);
        headers.put("anthropic-version", "2023-06-01");
        headers.put("Content-Type", "application/json");

        String chatModel = (model == null || model.isEmpty()) ? "claude-sonnet-4-20250514" : model;
        JSONObject body = new JSONObject();
        body.put("model", chatModel);
        body.put("max_tokens", 1200);
        JSONArray messages = new JSONArray();
        JSONObject message = new JSONObject();
        message.put("role", "user");
        message.put("content", prompt);
        messages.put(message);
        body.put("messages", messages);

        Http.Response response = Http.postJson(ANTHROPIC_BASE + "/messages", headers, body.toString(), 120000);
        if (!response.ok()) throw new IllegalStateException(Http.humanError(response));
        JSONObject root = new JSONObject(response.body);
        JSONArray content = root.optJSONArray("content");
        StringBuilder sb = new StringBuilder();
        if (content != null) {
            for (int i = 0; i < content.length(); i++) {
                JSONObject block = content.optJSONObject(i);
                if (block != null && "text".equals(block.optString("type", ""))) {
                    if (sb.length() > 0) sb.append('\n');
                    sb.append(block.optString("text", ""));
                }
            }
        }
        if (sb.length() == 0) throw new IllegalStateException("Risposta vuota dal modello.");
        return new Result(AiStore.ANTHROPIC, chatModel, KIND_TEXT, sb.toString(), null, null);
    }

    private static Result deepAiGenerate(String key, String model, String prompt, String kind) throws Exception {
        if (KIND_TEXT.equals(kind)) {
            throw new IllegalStateException("DeepAI: scegli Video o Immagine (il testo usa ChatGPT/Claude).");
        }
        String endpoint = TextUtils.isEmpty(model) ? (KIND_VIDEO.equals(kind) ? "text2video" : "text2img") : model;
        if (KIND_VIDEO.equals(kind) && !endpoint.toLowerCase().contains("video")) {
            endpoint = "text2video";
        }
        if (KIND_IMAGE.equals(kind) && endpoint.toLowerCase().contains("video")) {
            endpoint = "text2img";
        }

        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("api-key", key);
        Map<String, String> form = new LinkedHashMap<>();
        form.put("text", prompt);

        int timeout = KIND_VIDEO.equals(kind) ? 300000 : 180000;
        Http.Response response = Http.postForm(DEEPAI_BASE + "/" + endpoint, headers, form, timeout);
        if (!response.ok()) throw new IllegalStateException(Http.humanError(response));

        JSONObject root = new JSONObject(response.body);
        String url = root.optString("output_url", "");
        if (TextUtils.isEmpty(url)) url = root.optString("url", "");
        if (TextUtils.isEmpty(url)) {
            JSONObject output = root.optJSONObject("output");
            if (output != null) url = output.optString("url", "");
        }
        if (TextUtils.isEmpty(url)) throw new IllegalStateException("DeepAI non ha restituito un file.");
        byte[] bytes = Http.download(url, null, 180000);
        return new Result(AiStore.DEEPAI, endpoint, kind, null, bytes, url);
    }
}
