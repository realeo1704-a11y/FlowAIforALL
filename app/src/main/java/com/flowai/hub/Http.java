package com.flowai.hub;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.Map;

/** Tiny blocking HTTP helper (runs on worker threads only). */
public final class Http {

    public static final class Response {
        public final int code;
        public final String body;
        public final String contentType;

        Response(int code, String body, String contentType) {
            this.code = code;
            this.body = body == null ? "" : body;
            this.contentType = contentType == null ? "" : contentType;
        }

        public boolean ok() {
            return code >= 200 && code < 300;
        }
    }

    private Http() {
    }

    public static Response get(String url, Map<String, String> headers, int timeoutMs) throws Exception {
        return request("GET", url, headers, null, null, timeoutMs);
    }

    public static Response postJson(String url, Map<String, String> headers, String json, int timeoutMs) throws Exception {
        return request("POST", url, headers, json, "application/json; charset=utf-8", timeoutMs);
    }

    public static Response postForm(String url, Map<String, String> headers, Map<String, String> form, int timeoutMs) throws Exception {
        StringBuilder sb = new StringBuilder();
        Iterator<Map.Entry<String, String>> it = form.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, String> e = it.next();
            if (sb.length() > 0) sb.append('&');
            sb.append(URLEncoder.encode(e.getKey(), "UTF-8"));
            sb.append('=');
            sb.append(URLEncoder.encode(e.getValue() == null ? "" : e.getValue(), "UTF-8"));
        }
        return request("POST", url, headers, sb.toString(), "application/x-www-form-urlencoded; charset=utf-8", timeoutMs);
    }

    private static Response request(String method, String url, Map<String, String> headers, String body,
                                    String contentType, int timeoutMs) throws Exception {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setRequestMethod(method);
            connection.setConnectTimeout(Math.min(timeoutMs, 30000));
            connection.setReadTimeout(timeoutMs);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("Accept", "application/json, */*");
            connection.setRequestProperty("User-Agent", "FlowAIForAll/1.0 (Android)");
            if (headers != null) {
                for (Map.Entry<String, String> e : headers.entrySet()) {
                    connection.setRequestProperty(e.getKey(), e.getValue());
                }
            }
            if (body != null) {
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", contentType);
                byte[] payload = body.getBytes(StandardCharsets.UTF_8);
                connection.setFixedLengthStreamingMode(payload.length);
                OutputStream out = connection.getOutputStream();
                out.write(payload);
                out.flush();
                out.close();
            }
            int code = connection.getResponseCode();
            InputStream stream = code >= 400 ? connection.getErrorStream() : connection.getInputStream();
            String text = readFully(stream);
            return new Response(code, text, connection.getContentType());
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    public static byte[] download(String url, Map<String, String> headers, int timeoutMs) throws Exception {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setConnectTimeout(30000);
            connection.setReadTimeout(timeoutMs);
            connection.setInstanceFollowRedirects(true);
            connection.setRequestProperty("User-Agent", "FlowAIForAll/1.0 (Android)");
            if (headers != null) {
                for (Map.Entry<String, String> e : headers.entrySet()) {
                    connection.setRequestProperty(e.getKey(), e.getValue());
                }
            }
            int code = connection.getResponseCode();
            if (code < 200 || code >= 300) {
                throw new IllegalStateException("Download HTTP " + code);
            }
            return readBytes(connection.getInputStream());
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static String readFully(InputStream stream) throws Exception {
        if (stream == null) return "";
        byte[] bytes = readBytes(stream);
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private static byte[] readBytes(InputStream stream) throws Exception {
        if (stream == null) return new byte[0];
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[16384];
        int read;
        while ((read = stream.read(buffer)) != -1) {
            out.write(buffer, 0, read);
        }
        stream.close();
        return out.toByteArray();
    }

    public static String humanError(Response response) {
        String body = response.body == null ? "" : response.body.trim();
        if (body.length() > 260) body = body.substring(0, 260) + "...";
        if (response.code == 401 || response.code == 403) {
            return "Chiave non valida o senza permessi (HTTP " + response.code + ")";
        }
        return "HTTP " + response.code + (body.isEmpty() ? "" : ": " + body);
    }
}
