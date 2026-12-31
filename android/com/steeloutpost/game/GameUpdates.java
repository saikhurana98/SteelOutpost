package com.steeloutpost.game;

import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.util.Base64;
import android.widget.Toast;
import com.steeloutpost.core.Game;
import java.io.*;
import java.net.*;
import java.security.*;
import java.security.spec.X509EncodedKeySpec;
import java.util.Arrays;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;

/** Sideload channel only. Android retains control of every installation. */
final class GameUpdates {
    private static final String KEY = "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEl+Ww2aFIx7lRHHiN3l46PN+SdlIlZrcTiuMNjQ+zqyriCOPmnvMFmT4Yg02Wc9EC+z3Sr+RO6xqCyGJ+dOjJIQ==";
    private static final String ORIGIN = "https://github.com/saikhurana98/SteelOutpost/releases/";
    private final MainActivity app;

    GameUpdates(MainActivity app) { this.app = app; }

    private static void fetch(String path, OutputStream out, int limit) throws IOException {
        HttpsURLConnection connection = (HttpsURLConnection)new URL(ORIGIN+path).openConnection();
        connection.setConnectTimeout(10000);
        connection.setReadTimeout(30000);
        connection.setUseCaches(false);
        try {
            if (connection.getResponseCode() != 200 || !"https".equals(connection.getURL().getProtocol()))
                throw new IOException("Update unavailable");
            try (InputStream in = connection.getInputStream()) {
                byte[] buffer = new byte[32768];
                for (int n; (n = in.read(buffer)) != -1;) {
                    if ((limit -= n) < 0) throw new IOException("Oversize update");
                    out.write(buffer, 0, n);
                }
            }
        } finally { connection.disconnect(); }
    }

    private static byte[] decode(String value) { return Base64.decode(value, Base64.DEFAULT); }

    void check() {
        new Thread(() -> {
            try {
                String version = download();
                if (version != null) app.runOnUiThread(() -> offer(version));
            } catch (Exception unavailable) { /* Stay playable offline and retry on next launch. */ }
        }, "check-release").start();
    }

    // Compare both packages through the API 23-compatible signature and version fields.
    @SuppressWarnings("deprecation")
    private String download() throws Exception {
        ByteArrayOutputStream json = new ByteArrayOutputStream();
        fetch("latest/download/mobile.json", json, 4096);
        JSONObject envelope = new JSONObject(json.toString("UTF-8"));
        byte[] body = decode(envelope.getString("body"));
        Signature verifier = Signature.getInstance("SHA256withECDSA");
        verifier.initVerify(KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(decode(KEY))));
        verifier.update(body);
        if (!verifier.verify(decode(envelope.getString("signature")))) return null;
        JSONObject release = new JSONObject(new String(body, "UTF-8"));
        String version = release.getString("version");
        int revision = release.getInt("revision");
        PackageManager pm = app.getPackageManager();
        PackageInfo installed = pm.getPackageInfo(app.getPackageName(), PackageManager.GET_SIGNATURES);
        File ready = UpdateProvider.file(app);
        if (release.getInt("format") != 1 || !version.matches("[0-9]+[.][0-9]+[.][0-9]+")) return null;
        if (revision <= installed.versionCode) { ready.delete(); return null; }

        byte[] expected = decode(release.getString("apk"));
        if (!matches(ready, expected)) {
            File temp = File.createTempFile("download-", ".apk", app.getCacheDir());
            try {
                try (FileOutputStream out = new FileOutputStream(temp)) {
                    fetch("download/v"+version+"/SteelOutpost-"+version+".apk", out, 32*1024*1024);
                }
                if (!matches(temp, expected) || !temp.renameTo(ready)) return null;
            } finally { temp.delete(); }
        }
        PackageInfo update = pm.getPackageArchiveInfo(ready.getPath(), PackageManager.GET_SIGNATURES);
        if (update == null || !installed.packageName.equals(update.packageName) ||
            update.versionCode != revision || !version.equals(update.versionName) ||
            installed.signatures == null || !Arrays.equals(installed.signatures, update.signatures)) return null;
        return version;
    }

    private static boolean matches(File file, byte[] expected) throws Exception {
        if (!file.isFile()) return false;
        MessageDigest hash = MessageDigest.getInstance("SHA-256");
        try (InputStream in = new FileInputStream(file)) {
            byte[] buf = new byte[32768];
            for (int n; (n = in.read(buf)) != -1;) hash.update(buf, 0, n);
        }
        return MessageDigest.isEqual(hash.digest(), expected);
    }

    private void offer(String version) {
        if (app.isFinishing() || app.isDestroyed()) return;
        if (app.game.screen != Game.MENU || !app.hasWindowFocus()) {
            app.view.postDelayed(() -> offer(version), 2000);
            return;
        }
        new AlertDialog.Builder(app).setTitle("Steel Outpost "+version+" is ready")
            .setMessage("The update is downloaded. Android will ask you to confirm installation.")
            .setNegativeButton("Later", null).setPositiveButton("Install", (d, w) -> install()).show();
    }

    private boolean awaitingPermission;
    void onResume() {
        if (!awaitingPermission) return;
        awaitingPermission = false;
        if (Build.VERSION.SDK_INT >= 26 && app.getPackageManager().canRequestPackageInstalls()) install();
    }

    private void install() {
        try {
            if (Build.VERSION.SDK_INT >= 26 && !app.getPackageManager().canRequestPackageInstalls()) {
                app.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:"+app.getPackageName())));
                awaitingPermission = true;
                return;
            }
            app.startActivity(new Intent(Intent.ACTION_VIEW)
                .setDataAndType(UpdateProvider.URI, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
        } catch (RuntimeException e) {
            Toast.makeText(app, "Open the GitHub release to install this update.", Toast.LENGTH_LONG).show();
        }
    }
}
