package es.proplayer.app;

import android.Manifest;
import android.app.Activity;
import android.app.PictureInPictureParams;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Color;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Rational;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;
import org.videolan.libvlc.util.VLCVideoLayout;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** La pantalla: el vídeo (VLC) debajo y la interfaz (página web transparente) encima. */
public class MainActivity extends Activity implements Player.Listener {

    private static final int PERM = 1, PICK = 2, PICK_SUB = 3;

    private Player p;
    private WebView web;
    private VLCVideoLayout video;
    private boolean pageReady, started, wantVideo, attached, inPip;
    private long pipClosedAt;
    private String pending;                       // órdenes que llegan antes de que cargue la página
    private final ExecutorService pool = Executors.newFixedThreadPool(3);

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        p = Player.get(this);
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(lp);
        }
        setVolumeControlStream(AudioManager.STREAM_MUSIC);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        video = new VLCVideoLayout(this);
        root.addView(video, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        web = new WebView(this);
        web.setBackgroundColor(Color.TRANSPARENT);
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        s.setTextZoom(100);
        web.setWebChromeClient(new WebChromeClient());
        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView v, String url) {
                pageReady = true;
                onQueue();
                onState();
                if (pending != null) { js(pending); pending = null; }
            }

            /** La página nunca sale de la app: tiene acceso a los archivos. */
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { return true; }

            @Override
            public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if (!"pp.local".equals(u.getHost())) return null;
                try {
                    String f = u.getQueryParameter("u");
                    File t = f == null ? null : Library.thumbFile(MainActivity.this, f, "v".equals(u.getQueryParameter("k")));
                    if (t != null) return new WebResourceResponse("image/jpeg", null, new FileInputStream(t));
                } catch (Exception ignored) { }
                return new WebResourceResponse("text/plain", "utf-8", 404, "No", null, new ByteArrayInputStream(new byte[0]));
            }
        });
        web.addJavascriptInterface(new Bridge(), "Android");
        root.addView(web, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);
        web.loadUrl("file:///android_asset/index.html");
        p.add(this);
        if (b == null) handle(getIntent());
    }

    @Override
    protected void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); handle(i); }

    private void handle(Intent i) {
        if (i == null) return;
        if ("player".equals(i.getAction())) { later("PP.showPlayer()"); return; }
        if (!Intent.ACTION_VIEW.equals(i.getAction()) || i.getData() == null) return;
        if ((i.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return;
        final Uri u = i.getData();
        final String mime = i.getType();
        pool.execute(() -> {
            Player.Item it = Library.fromUri(this, u, mime);
            runOnUiThread(() -> { List<Player.Item> l = new ArrayList<>(); l.add(it); p.play(l, 0, -1); later("PP.showPlayer()"); });
        });
    }

    private void later(String code) { if (pageReady) js(code); else pending = code; }

    private void js(String code) {
        if (!pageReady || web == null) return;
        runOnUiThread(() -> { if (web != null) web.evaluateJavascript(code, null); });
    }

    private void toast(String t) { runOnUiThread(() -> Toast.makeText(this, t, Toast.LENGTH_LONG).show()); }

    // ================= el reproductor avisa =================

    @Override public void onState() { if (started || inPip) js("PP.state(" + p.json() + ")"); applyVideo(); }
    @Override public void onQueue() { js("PP.queue(" + p.queueJson() + ")"); }
    @Override public void onError(String m) { js("PP.error(" + JSONObject.quote(m) + ")"); }

    /** El vídeo solo se dibuja cuando se está viendo: así no gasta batería ni calienta la pantalla del coche. */
    private void applyVideo() {
        boolean on = wantVideo && (started || inPip) && p.item() != null;
        if (on != attached) {
            attached = on;
            if (on) p.attach(video); else p.detach();
        }
        if (on && p.playing) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    // ================= vida de la pantalla =================

    @Override
    protected void onStart() {
        super.onStart();
        started = true;
        onState();
        js("PP.visible && PP.visible()");
    }

    @Override
    protected void onStop() {
        super.onStop();
        started = false;
        boolean closedPip = inPip || SystemClock.elapsedRealtime() - pipClosedAt < 1000;
        if (wantVideo && p.playing && p.hasVideo && (closedPip || leaveMode().equals("pause"))) p.pause();
        applyVideo();
    }

    @Override
    protected void onDestroy() {
        p.remove(this);
        if (attached) p.detach();
        pageReady = false;
        web.destroy();
        web = null;
        pool.shutdown();
        super.onDestroy();
    }

    private String leaveMode() { return p.prefs.getString("leave", "pip"); }

    private boolean pipOk() {
        return Build.VERSION.SDK_INT >= 26 && getPackageManager().hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE);
    }

    private boolean enterPip() {
        if (!pipOk() || !attached) return false;
        try {
            int w = p.vw > 0 ? p.vw : 16, h = p.vh > 0 ? p.vh : 9;
            double r = w / (double) h;                        // Android solo admite entre 1:2,39 y 2,39:1
            Rational a = r > 2.35 ? new Rational(235, 100) : r < 0.43 ? new Rational(43, 100) : new Rational(w, h);
            return enterPictureInPictureMode(new PictureInPictureParams.Builder().setAspectRatio(a).build());
        } catch (Exception e) { return false; }
    }

    @Override
    protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        if (wantVideo && p.playing && p.hasVideo && leaveMode().equals("pip")) enterPip();
    }

    @Override
    public void onPictureInPictureModeChanged(boolean in, Configuration c) {
        super.onPictureInPictureModeChanged(in, c);
        inPip = in;
        web.setVisibility(in ? View.INVISIBLE : View.VISIBLE);
        if (!in) {
            pipClosedAt = SystemClock.elapsedRealtime();
            if (!started) { p.pause(); applyVideo(); }
        }
    }

    @Override
    public void onWindowFocusChanged(boolean f) { super.onWindowFocusChanged(f); if (f) immersive(); }

    @SuppressWarnings("deprecation")
    private void immersive() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_FULLSCREEN);
    }

    @Override
    public void onBackPressed() {
        if (!pageReady) { moveTaskToBack(true); return; }
        web.evaluateJavascript("PP.back()", r -> { if (!"true".equals(r)) moveTaskToBack(true); });
    }

    // ================= permisos y selector de archivos =================

    private String[] perms() {
        if (Build.VERSION.SDK_INT >= 33) return new String[]{Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_AUDIO, Manifest.permission.POST_NOTIFICATIONS};
        return new String[]{Manifest.permission.READ_EXTERNAL_STORAGE};
    }

    private boolean has(String q) { return checkSelfPermission(q) == PackageManager.PERMISSION_GRANTED; }

    private boolean canRead() {
        if (allFiles()) return true;
        if (Build.VERSION.SDK_INT >= 33) return has(Manifest.permission.READ_MEDIA_VIDEO) || has(Manifest.permission.READ_MEDIA_AUDIO);
        return has(Manifest.permission.READ_EXTERNAL_STORAGE);
    }

    private boolean allFiles() {
        return Build.VERSION.SDK_INT >= 30 ? Environment.isExternalStorageManager() : has(Manifest.permission.READ_EXTERNAL_STORAGE);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] ps, int[] rs) {
        if (code != PERM) return;
        if (!canRead() && ps.length > 0 && !shouldShowRequestPermissionRationale(ps[0])) {
            toast("Activa «Archivos», «Vídeos» o «Música» en Permisos");
            open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
        }
        js("PP.reload()");
    }

    private boolean open(Intent i) { try { startActivity(i); return true; } catch (Exception e) { return false; } }

    @Override
    protected void onActivityResult(int req, int res, Intent d) {
        super.onActivityResult(req, res, d);
        if (res != RESULT_OK || d == null) return;
        final List<Uri> us = new ArrayList<>();
        ClipData cd = d.getClipData();
        if (cd != null) for (int i = 0; i < cd.getItemCount(); i++) us.add(cd.getItemAt(i).getUri());
        else if (d.getData() != null) us.add(d.getData());
        if (us.isEmpty()) return;
        if (req == PICK) pool.execute(() -> {
            List<Player.Item> l = new ArrayList<>();
            for (Uri u : us) {
                try { getContentResolver().takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch (Exception ignored) { }
                l.add(Library.fromUri(this, u, null));
            }
            java.util.Collections.sort(l, (a, b) -> Library.natural(a.title, b.title));
            runOnUiThread(() -> { p.play(l, 0, -1); js("PP.showPlayer()"); });
        });
        if (req == PICK_SUB) pool.execute(() -> {       // VLC necesita un archivo de verdad: se copia a la caché
            try (InputStream in = getContentResolver().openInputStream(us.get(0))) {
                Player.Item it = Library.fromUri(this, us.get(0), null);
                String full = nameWithExt(us.get(0), it.title);
                File f = new File(getCacheDir(), "sub_" + System.currentTimeMillis() + full);
                try (FileOutputStream out = new FileOutputStream(f)) {
                    byte[] b = new byte[16384];
                    int n;
                    long tot = 0;
                    while ((n = in.read(b)) > 0) { out.write(b, 0, n); if ((tot += n) > 20000000) throw new Exception("no parece un archivo de subtítulos"); }
                }
                runOnUiThread(() -> toast(p.addSub(Uri.fromFile(f)) ? "Subtítulos añadidos" : "No se han podido añadir los subtítulos"));
            } catch (Exception e) { toast("No se han podido abrir los subtítulos: " + e.getMessage()); }
        });
    }

    private String nameWithExt(Uri u, String fallback) {
        String n = null;
        try (android.database.Cursor q = getContentResolver().query(u, new String[]{"_display_name"}, null, null, null)) {
            if (q != null && q.moveToFirst()) n = q.getString(0);
        } catch (Exception ignored) { }
        String e = Library.ext("/" + (n == null ? fallback : n));
        return e.matches("[a-z0-9]{2,4}") ? "." + e : ".srt";
    }

    // ================= lo que puede pedir la página =================

    private final class Bridge {

        private void ui(Runnable r) { runOnUiThread(r); }

        private List<Player.Item> items(String json) {
            List<Player.Item> l = new ArrayList<>();
            try { JSONArray a = new JSONArray(json); for (int i = 0; i < a.length(); i++) l.add(Player.Item.from(a.getJSONObject(i))); } catch (Exception ignored) { }
            return l;
        }

        // Biblioteca
        @JavascriptInterface public String access() {
            try { return new JSONObject().put("read", canRead()).put("all", allFiles()).put("sdk", Build.VERSION.SDK_INT).put("pip", pipOk()).toString(); } catch (Exception e) { return "{}"; }
        }
        @JavascriptInterface public void askRead() { ui(() -> requestPermissions(perms(), PERM)); }
        @JavascriptInterface public void askAll() {
            ui(() -> {
                if (Build.VERSION.SDK_INT < 30) { requestPermissions(perms(), PERM); return; }
                if (!open(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + getPackageName()))))
                    open(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
            });
        }
        @JavascriptInterface public void library() { pool.execute(() -> js("PP.library(" + Library.all(MainActivity.this) + ")")); }
        @JavascriptInterface public void roots() { pool.execute(() -> js("PP.roots(" + Library.roots(MainActivity.this) + ")")); }
        @JavascriptInterface public void list(String path) { pool.execute(() -> js("PP.folder(" + Library.list(path) + ")")); }
        @JavascriptInterface public String resume() { return p.prefs.getString("pos", "{}"); }
        @JavascriptInterface public void forget(String u) { ui(() -> p.forget(u)); }
        @JavascriptInterface public void pick() { picker(PICK, true); }
        @JavascriptInterface public void pickSub() { picker(PICK_SUB, false); }

        private void picker(int code, boolean many) {
            ui(() -> {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                        .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, many);
                try { startActivityForResult(i, code); } catch (Exception e) {
                    try { startActivityForResult(i.setAction(Intent.ACTION_GET_CONTENT), code); } catch (Exception e2) { toast("Este aparato no tiene selector de archivos"); }
                }
            });
        }

        // Reproducción
        @JavascriptInterface public void play(String json, int i, double from) { List<Player.Item> l = items(json); ui(() -> p.play(l, i, (long) from)); }
        @JavascriptInterface public void enqueue(String json, boolean next) { List<Player.Item> l = items(json); ui(() -> p.enqueue(l, next)); }
        @JavascriptInterface public void toggle() { ui(p::toggle); }
        @JavascriptInterface public void next() { ui(p::next); }
        @JavascriptInterface public void prev() { ui(p::prev); }
        @JavascriptInterface public void stop() { ui(p::stop); }
        @JavascriptInterface public void jump(int i) { ui(() -> p.jump(i)); }
        @JavascriptInterface public void removeAt(int i) { ui(() -> p.removeAt(i)); }
        @JavascriptInterface public void seek(double ms) { ui(() -> p.seek((long) ms)); }
        @JavascriptInterface public void rate(double r) { ui(() -> p.setRate((float) r)); }
        @JavascriptInterface public void repeat(int r) { ui(() -> p.setRepeat(r)); }
        @JavascriptInterface public void shuffle(boolean b) { ui(() -> p.setShuffle(b)); }
        @JavascriptInterface public void sleep(int m) { ui(() -> p.sleep(m)); }

        // Pistas y sonido
        @JavascriptInterface public void info() { ui(() -> js("PP.info(" + p.info() + ")")); }
        @JavascriptInterface public void audioTrack(int id) { ui(() -> p.audioTrack(id)); }
        @JavascriptInterface public void subTrack(int id) { ui(() -> p.subTrack(id)); }
        @JavascriptInterface public void audioDelay(int ms) { ui(() -> p.audioDelay(ms)); }
        @JavascriptInterface public void subDelay(int ms) { ui(() -> p.subDelay(ms)); }
        @JavascriptInterface public void eqPresets() { ui(() -> js("PP.eqPresets(" + p.eqPresets() + ")")); }
        @JavascriptInterface public String eq() { return p.prefs.getString("eq", "{}"); }
        @JavascriptInterface public void setEq(String json) { ui(() -> p.setEq(json)); }
        @JavascriptInterface public void boost(int v) { ui(() -> p.setBoost(v)); }

        // Imagen
        @JavascriptInterface public void video(boolean on) { ui(() -> { wantVideo = on; applyVideo(); }); }
        @JavascriptInterface public void scale(String s) { ui(() -> p.setScale(s)); }
        @JavascriptInterface public void pip() { ui(() -> { if (!enterPip()) toast("La ventanita no está disponible en este aparato"); }); }
        @JavascriptInterface public void orient(String o) {
            ui(() -> setRequestedOrientation("land".equals(o) ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    : "port".equals(o) ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT : ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED));
        }
        @JavascriptInterface public void bright(double v) {
            ui(() -> { WindowManager.LayoutParams lp = getWindow().getAttributes(); lp.screenBrightness = v < 0 ? -1f : (float) Math.max(0.01, Math.min(1, v)); getWindow().setAttributes(lp); });
        }
        @JavascriptInterface public String vol() {
            AudioManager a = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
            return a.getStreamVolume(AudioManager.STREAM_MUSIC) + "," + a.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        }
        @JavascriptInterface public void setVol(int v) {
            try { ((AudioManager) getSystemService(Context.AUDIO_SERVICE)).setStreamVolume(AudioManager.STREAM_MUSIC, v, 0); } catch (Exception ignored) { }
        }

        // Ajustes
        @JavascriptInterface public String prefs() {
            try {
                return new JSONObject().put("leave", leaveMode()).put("hw", p.prefs.getBoolean("hw", true)).put("subSize", p.prefs.getInt("subSize", 16))
                        .put("boost", p.prefs.getInt("boost", 100)).put("version", Updater.installedName(MainActivity.this)).toString();
            } catch (Exception e) { return "{}"; }
        }
        @JavascriptInterface public void setLeave(String v) { p.prefs.edit().putString("leave", v).apply(); }
        @JavascriptInterface public void setHw(boolean v) { p.prefs.edit().putBoolean("hw", v).apply(); ui(p::rebuild); }
        @JavascriptInterface public void setSubSize(int v) { p.prefs.edit().putInt("subSize", v).apply(); ui(p::rebuild); }

        // Actualizaciones
        @JavascriptInterface public void checkUpdate(boolean manual) {
            pool.execute(() -> {
                Updater.Info i = Updater.latest();
                if (i != null && i.code > Updater.installedCode(MainActivity.this))
                    js("PP.update(" + JSONObject.quote(i.name) + "," + JSONObject.quote(i.notes) + ")");
                else if (manual) toast(i == null ? "No se ha podido comprobar. ¿Hay internet?" : "Ya tienes la última versión");
            });
        }
        @JavascriptInterface public void doUpdate() {
            ui(() -> {
                if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
                    toast("Activa «Permitir de esta fuente» y vuelve a pulsar Actualizar");
                    open(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName())));
                    js("PP.updateDone()");
                    return;
                }
                pool.execute(() -> {
                    String err = Updater.downloadAndInstall(MainActivity.this);
                    if (err != null) toast(err);
                    js("PP.updateDone()");
                });
            });
        }
    }
}
