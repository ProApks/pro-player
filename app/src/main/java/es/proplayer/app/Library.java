package es.proplayer.app;

import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Environment;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;
import android.provider.MediaStore;
import android.provider.OpenableColumns;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Busca vídeos y música en el aparato, lista carpetas y saca las miniaturas. */
final class Library {

    static final Set<String> VIDEO = new HashSet<>(Arrays.asList((
            "3g2 3gp 3gp2 3gpp amv asf avi bik divx drc dv evo f4v flv gvi gxf h264 h265 hevc iso ivf m1v m2t m2ts m2v m4v mjpg "
            + "mkv mov mp2v mp4 mp4v mpe mpeg mpeg1 mpeg2 mpeg4 mpg mpv mpv2 mts mtv mxf nsv nut nuv ogm ogv ogx "
            + "ps rec rm rmvb rpl tod tp trp ts tts vob vro webm wm wmv wtv xesc y4m").split(" ")));
    static final Set<String> AUDIO = new HashSet<>(Arrays.asList((
            "3ga a52 aa3 aac ac3 adt adts aif aifc aiff alac amr aob ape au awb caf dff dsf dts eac3 flac it kar m4a m4b m4p "
            + "mid midi mka mlp mod mp1 mp2 mp3 mpa mpc mpga oga oma opus qcp ra s3m snd spx tak thd tta voc vqf w64 wav wma wv xa xm").split(" ")));
    private static final Set<String> LISTS = new HashSet<>(Arrays.asList("m3u", "m3u8", "pls", "xspf", "asx", "b4s", "cue"));

    private Library() { }

    static String ext(String s) {
        int q = s.startsWith("/") ? -1 : s.indexOf('?');
        if (q > 0) s = s.substring(0, q);
        int d = s.lastIndexOf('.');
        return d < 0 || d < s.lastIndexOf('/') ? "" : s.substring(d + 1).toLowerCase(Locale.ROOT);
    }

    static String kindOf(String s) {
        String e = ext(s);
        return VIDEO.contains(e) ? "v" : AUDIO.contains(e) ? "a" : "u";
    }

    static String nameOf(String s) {
        String n = s;
        if (!s.startsWith("/")) { String l = Uri.parse(s).getLastPathSegment(); if (l != null) n = l; }
        n = n.substring(n.lastIndexOf('/') + 1);
        int d = n.lastIndexOf('.');
        return n.isEmpty() ? s : d > 0 ? n.substring(0, d) : n;
    }

    private static String str(Cursor c, int i) {
        String s = i < 0 ? null : c.getString(i);
        return s == null || s.equals("<unknown>") ? "" : s;
    }

    @SuppressWarnings("deprecation")
    static JSONObject all(Context c) {
        JSONObject o = new JSONObject();
        JSONArray vs = new JSONArray(), as = new JSONArray();
        try (Cursor q = c.getContentResolver().query(MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                new String[]{"_id", "_data", "_display_name", "duration", "_size", "date_modified", "width", "height"}, null, null, "date_modified DESC")) {
            while (q != null && q.moveToNext()) {
                String path = str(q, 1);
                vs.put(new JSONObject().put("u", where(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, q.getLong(0), path))
                        .put("t", nameOf(str(q, 2).isEmpty() ? path : "/" + str(q, 2))).put("s", folder(path)).put("k", "v")
                        .put("d", q.getLong(3)).put("z", q.getLong(4)).put("m", q.getLong(5))
                        .put("w", q.getInt(6)).put("h", q.getInt(7)));
            }
        } catch (Exception e) { put(o, "err", String.valueOf(e.getMessage())); }
        try (Cursor q = c.getContentResolver().query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                new String[]{"_id", "_data", "title", "artist", "album", "duration", "date_modified", "track"},
                "is_ringtone=0 AND is_notification=0 AND is_alarm=0", null, "title COLLATE NOCASE")) {
            while (q != null && q.moveToNext()) {
                String path = str(q, 1);
                as.put(new JSONObject().put("u", where(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, q.getLong(0), path))
                        .put("t", str(q, 2).isEmpty() ? nameOf(path) : str(q, 2)).put("s", str(q, 3)).put("al", str(q, 4)).put("k", "a")
                        .put("d", q.getLong(5)).put("m", q.getLong(6)).put("n", q.getInt(7)).put("f", folder(path)));
            }
        } catch (Exception e) { put(o, "err", String.valueOf(e.getMessage())); }
        put(o, "videos", vs);
        put(o, "audios", as);
        return o;
    }

    private static void put(JSONObject o, String k, Object v) { try { o.put(k, v); } catch (JSONException ignored) { } }

    /** La ruta del archivo si se puede leer (así VLC encuentra también los subtítulos de al lado); si no, su dirección de Android. */
    private static String where(Uri base, long id, String path) {
        return !path.isEmpty() && new File(path).canRead() ? path : ContentUris.withAppendedId(base, id).toString();
    }

    private static String folder(String path) {
        File f = path.isEmpty() ? null : new File(path).getParentFile();
        return f == null ? "" : f.getName();
    }

    /** Memoria interna, tarjetas SD y USB que se pueden leer. */
    static JSONArray roots(Context c) {
        Map<String, String> r = new LinkedHashMap<>();
        r.put(Environment.getExternalStorageDirectory().getPath(), "Memoria interna");
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            StorageManager sm = (StorageManager) c.getSystemService(Context.STORAGE_SERVICE);
            for (StorageVolume v : sm.getStorageVolumes()) {
                File d = v.getDirectory();
                if (d != null && !v.isPrimary()) r.put(d.getPath(), String.valueOf(v.getDescription(c)));
            }
        }
        // Las pantallas de coche montan los USB en sitios distintos según el fabricante
        for (String base : new String[]{"/storage", "/mnt", "/mnt/media_rw", "/mnt/usb"}) {
            File[] l = new File(base).listFiles();
            if (l == null) continue;
            for (File f : l) {
                String n = f.getName().toLowerCase(Locale.ROOT), p = f.getPath();
                boolean usb = n.contains("usb") || n.contains("udisk") || n.contains("sdcard1") || n.contains("extsd") || n.matches("[0-9a-f]{4}-[0-9a-f]{4}");
                if (base.equals("/mnt") && !usb || n.equals("emulated") || n.equals("self") || r.containsKey(p)) continue;
                if (n.matches("[0-9a-f]{4}-[0-9a-f]{4}") && r.containsKey("/storage/" + f.getName())) continue;
                File[] in = f.listFiles();
                if (in != null && in.length > 0) r.put(p, "USB / tarjeta (" + f.getName() + ")");
            }
        }
        JSONArray a = new JSONArray();
        try { for (Map.Entry<String, String> e : r.entrySet()) a.put(new JSONObject().put("p", e.getKey()).put("n", e.getValue())); } catch (JSONException ignored) { }
        return a;
    }

    static JSONObject list(String path) {
        JSONObject o = new JSONObject();
        JSONArray dirs = new JSONArray(), files = new JSONArray();
        put(o, "p", path);
        put(o, "dirs", dirs);
        put(o, "files", files);
        File[] l = new File(path).listFiles();
        if (l == null) { put(o, "denied", true); return o; }
        Arrays.sort(l, (a, b) -> natural(a.getName(), b.getName()));
        try {
            for (File f : l) {
                if (f.getName().startsWith(".")) continue;
                if (f.isDirectory()) { dirs.put(new JSONObject().put("p", f.getPath()).put("n", f.getName())); continue; }
                String k = kindOf(f.getName());
                if (k.equals("u") && !LISTS.contains(ext(f.getName()))) continue;
                files.put(new JSONObject().put("u", f.getPath()).put("t", nameOf(f.getPath())).put("s", ext(f.getName()).toUpperCase(Locale.ROOT)).put("k", k).put("z", f.length()));
            }
        } catch (JSONException ignored) { }
        return o;
    }

    /** «Capítulo 2» antes que «Capítulo 10». */
    static int natural(String a, String b) {
        a = a.toLowerCase(Locale.ROOT);
        b = b.toLowerCase(Locale.ROOT);
        int i = 0, j = 0;
        while (i < a.length() && j < b.length()) {
            char x = a.charAt(i), y = b.charAt(j);
            if (x >= '0' && x <= '9' && y >= '0' && y <= '9') {
                int si = i, sj = j;
                while (i < a.length() && a.charAt(i) >= '0' && a.charAt(i) <= '9') i++;
                while (j < b.length() && b.charAt(j) >= '0' && b.charAt(j) <= '9') j++;
                String m = a.substring(si, i).replaceFirst("^0+(?=.)", ""), n = b.substring(sj, j).replaceFirst("^0+(?=.)", "");
                int c = m.length() != n.length() ? m.length() - n.length() : m.compareTo(n);
                if (c != 0) return c;
            } else {
                if (x != y) return x - y;
                i++;
                j++;
            }
        }
        return (a.length() - i) - (b.length() - j);
    }

    /** Un archivo elegido con el selector de Android o abierto desde otra app. */
    static Player.Item fromUri(Context c, Uri u, String mime) {
        Player.Item i = new Player.Item();
        i.uri = "file".equals(u.getScheme()) && u.getPath() != null ? u.getPath() : u.toString();
        String name = null;
        if ("content".equals(u.getScheme())) {
            if (mime == null) try { mime = c.getContentResolver().getType(u); } catch (Exception ignored) { }
            try (Cursor q = c.getContentResolver().query(u, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
                if (q != null && q.moveToFirst()) name = q.getString(0);
            } catch (Exception ignored) { }
        }
        String file = name == null ? i.uri : "/" + name;
        i.title = nameOf(file);
        i.kind = kindOf(file);
        if (i.kind.equals("u") && mime != null) i.kind = mime.startsWith("video/") ? "v" : mime.startsWith("audio/") && !mime.contains("mpegurl") ? "a" : "u";
        return i;
    }

    // ================= miniaturas =================

    static File thumbFile(Context c, String uri, boolean video) {
        File d = new File(c.getCacheDir(), "mini");
        d.mkdirs();
        File f = new File(d, Integer.toHexString(uri.hashCode()) + "_" + uri.length() + ".jpg");
        if (f.exists()) return f.length() > 0 ? f : null;      // vacío = ya se intentó y no tiene
        Bitmap b = thumb(c, uri, video, 400);
        try (FileOutputStream o = new FileOutputStream(f)) {
            if (b != null) b.compress(Bitmap.CompressFormat.JPEG, 82, o);
        } catch (Exception e) { return null; }
        return b == null ? null : f;
    }

    static Bitmap thumb(Context c, String uri, boolean video, int max) {
        if (!uri.startsWith("/") && !uri.startsWith("content:")) return null;
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
            if (uri.startsWith("/")) r.setDataSource(uri); else r.setDataSource(c, Uri.parse(uri));
            Bitmap b = null;
            byte[] pic = r.getEmbeddedPicture();
            if (pic != null) {
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(pic, 0, pic.length, o);
                o.inSampleSize = Math.max(1, Math.min(o.outWidth, o.outHeight) / max);
                o.inJustDecodeBounds = false;
                b = BitmapFactory.decodeByteArray(pic, 0, pic.length, o);
            }
            if (b == null && video) {
                String d = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
                long at = d == null ? 1000000 : Math.min(Long.parseLong(d) * 100, 60000000L);   // al 10 %, como mucho al minuto
                b = r.getFrameAtTime(at);
            }
            if (b == null) return null;
            float k = max / (float) Math.max(b.getWidth(), b.getHeight());
            return k >= 1 ? b : Bitmap.createScaledBitmap(b, Math.max(1, Math.round(b.getWidth() * k)), Math.max(1, Math.round(b.getHeight() * k)), true);
        } catch (Throwable e) {
            return null;
        } finally {
            try { r.release(); } catch (Exception ignored) { }
        }
    }
}
