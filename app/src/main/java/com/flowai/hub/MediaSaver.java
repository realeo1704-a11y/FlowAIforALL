package com.flowai.hub;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.provider.MediaStore;

import java.io.OutputStream;

/** Saves generated media into the public Gallery, tagged with the model that made it. */
public final class MediaSaver {

    private MediaSaver() {
    }

    public static Uri saveImage(Context context, byte[] bytes, String description) throws Exception {
        String extension = ".jpg";
        String mime = "image/jpeg";
        if (bytes.length > 12 && (bytes[0] & 0xFF) == 0x89 && bytes[1] == 0x50) {
            extension = ".png";
            mime = "image/png";
        } else if (bytes.length > 12 && bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P') {
            extension = ".webp";
            mime = "image/webp";
        } else if (bytes.length > 6 && bytes[0] == 'G' && bytes[1] == 'I' && bytes[2] == 'F') {
            extension = ".gif";
            mime = "image/gif";
        }
        return save(context, bytes, "Pictures/FlowAI", mime, extension, description, true);
    }

    public static Uri saveVideo(Context context, byte[] bytes, String description) throws Exception {
        return save(context, bytes, "Movies/FlowAI", "video/mp4", ".mp4", description, false);
    }

    private static Uri save(Context context, byte[] bytes, String relativePath, String mime,
                            String extension, String description, boolean image) throws Exception {
        ContentResolver resolver = context.getContentResolver();
        String name = "FlowAI_" + new java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US)
                .format(new java.util.Date());

        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, name + extension);
        values.put(MediaStore.MediaColumns.MIME_TYPE, mime);
        values.put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath);
        values.put("description", description);
        values.put(MediaStore.MediaColumns.IS_PENDING, 1);

        Uri collection = image
                ? MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                : MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
        Uri uri;
        try {
            uri = resolver.insert(collection, values);
        } catch (Throwable unsupportedDescription) {
            // Android 10 does not accept the description column on every OEM build.
            values.remove("description");
            uri = resolver.insert(collection, values);
        }
        if (uri == null) throw new IllegalStateException("Impossibile creare il file nella Galleria.");

        OutputStream stream = resolver.openOutputStream(uri);
        if (stream == null) throw new IllegalStateException("Impossibile scrivere nella Galleria.");
        try {
            stream.write(bytes);
            stream.flush();
        } finally {
            stream.close();
        }

        ContentValues done = new ContentValues();
        done.put(MediaStore.MediaColumns.IS_PENDING, 0);
        resolver.update(uri, done, null, null);
        return uri;
    }
}
