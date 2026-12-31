package com.steeloutpost.game;

import android.app.Activity;
import android.content.*;
import android.graphics.*;
import android.media.*;
import android.net.wifi.WifiManager;
import android.os.*;
import android.view.*;
import com.steeloutpost.core.*;
import in.makesomething.steeloutpost.R;

public class MainActivity extends Activity implements Plat {
    private GameUpdates updates;
    Game game; GameView view; SoundPool pool; final int[] snd = new int[8]; WifiManager.MulticastLock lock; SharedPreferences prefs;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("game", MODE_PRIVATE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        pool = new SoundPool.Builder().setMaxStreams(8).setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build();
        int[] r = {R.raw.click, R.raw.shot, R.raw.rocket, R.raw.boom, R.raw.built, R.raw.win, R.raw.lose, R.raw.error};
        for (int i = 0; i < r.length; i++) snd[i] = pool.load(this, r[i], 1);
        Net.factory = RoomNet::new;
        game = new Game(this); view = new GameView(this, game); view.pen.assets = getAssets(); setContentView(view); full();
        updates = new GameUpdates(this); updates.check();
    }
    // Keep immersive mode on supported Android 6–10 devices.
    @SuppressWarnings("deprecation")
    void full() { view.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY); }
    @Override public void onWindowFocusChanged(boolean f) { super.onWindowFocusChanged(f); if (f) full(); }
    @Override protected void onResume() { super.onResume(); view.start(); updates.onResume(); }
    @Override protected void onPause() { view.stop(); game.sleep(); super.onPause(); }
    @Override protected void onDestroy() { pool.release(); multicast(false); super.onDestroy(); }
    // The Activity back callback is required on API levels below 33.
    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() { if (!game.back()) super.onBackPressed(); }

    public int load(String k, int d) { return prefs.getInt(k, d); }
    public void save(String k, int v) { prefs.edit().putInt(k, v).apply(); }
    public void sound(int id, float v) { pool.play(snd[id], v, v, 1, 0, 1); }
    public String device() { return prefs.getString("playerName", "Player"); }
    public void rename() {
        final android.widget.EditText field = new android.widget.EditText(this);
        field.setSingleLine(true);
        field.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(14)});
        field.setText(device());
        field.selectAll();
        new android.app.AlertDialog.Builder(this).setTitle("Device name in game").setView(field)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface dialog, int which) {
                    String n = Setup.clean(field.getText().toString());
                    prefs.edit().putString("playerName", n.isEmpty() ? "Player" : n).apply();
                }
            }).show();
    }
    public void multicast(boolean on) {
        try {
            if (lock == null) { lock = ((WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE)).createMulticastLock("steeloutpost"); lock.setReferenceCounted(false); }
            if (on) lock.acquire(); else if (lock.isHeld()) lock.release();
        } catch (RuntimeException e) { /* typing the address still works */ }
    }
    public void exit() { finishAndRemoveTask(); }
    public String renderer() { return view.hardware ? "HWUI" : "Software"; }

    static class GameView extends View {
        final Game game; final Pen pen = new Pen(); boolean run; long last; float scale = 1;
        GameView(Context c, Game g) { super(c); game = g; setFocusable(true); }
        void start() { run = true; last = 0; invalidate(); }
        void stop() { run = false; }
        boolean hardware;
        @Override protected void onDraw(Canvas c) {
            hardware = c.isHardwareAccelerated();
            if (getHeight() == 0) return;
            long n = System.nanoTime(); float dt = last == 0 ? 0 : (n - last) / 1e9f; last = n;
            if (run) game.update(dt);
            scale = Math.min(getHeight() / 720f, getWidth() / 1100f); // very square screens: keep buttons usable
            pen.c = c; c.drawColor(0xFF1B221C); c.save(); c.translate(0, (getHeight() - 720 * scale) / 2); c.scale(scale, scale);
            c.clipRect(0, 0, getWidth() / scale, 720);
            game.draw(pen, getWidth() / scale); c.restore();
            if (run) postInvalidateOnAnimation();
        }
        float vx(float x) { return x / scale; } float vy(float y) { return (y - (getHeight() - 720 * scale) / 2) / scale; }
        @Override public boolean onTouchEvent(MotionEvent e) {
            int a = e.getActionMasked(), i = e.getActionIndex();
            if (a == MotionEvent.ACTION_DOWN || a == MotionEvent.ACTION_POINTER_DOWN) game.touch(0, e.getPointerId(i), vx(e.getX(i)), vy(e.getY(i)));
            else if (a == MotionEvent.ACTION_MOVE) for (int k = 0; k < e.getPointerCount(); k++) game.touch(1, e.getPointerId(k), vx(e.getX(k)), vy(e.getY(k)));
            else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_POINTER_UP) game.touch(2, e.getPointerId(i), vx(e.getX(i)), vy(e.getY(i)));
            else if (a == MotionEvent.ACTION_CANCEL) game.touch(3, 0, 0, 0);
            return true;
        }
    }
    static class Pen implements Gfx {
        Canvas c; final Paint f = new Paint(Paint.ANTI_ALIAS_FLAG), s = new Paint(Paint.ANTI_ALIAS_FLAG), t = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG); final Path p = new Path(); final RectF q = new RectF();
        android.content.res.AssetManager assets; final Paint im = new Paint(Paint.FILTER_BITMAP_FLAG), sh = new Paint(Paint.FILTER_BITMAP_FLAG); final Rect src = new Rect(); final Matrix mt = new Matrix();
        static final String[] FILES = {"units", "units_t", "world", "world_t", "fx", "ground0", "ground1", "ground2", "menu", "units2", "units2_t"}; final Bitmap[] sheets = new Bitmap[11]; final BitmapShader[] shaders = new BitmapShader[11];
        final android.util.SparseArray<ColorFilter> filters = new android.util.SparseArray<ColorFilter>(); int lastTint;
        Bitmap sheet(int i) {
            if (sheets[i] == null) try {
                java.io.InputStream in = assets.open(FILES[i] + ".webp"); BitmapFactory.Options o = new BitmapFactory.Options(); o.inScaled = false; sheets[i] = BitmapFactory.decodeStream(in, null, o); in.close(); if (i < 4 || i > 8) sheets[i].setHasMipMap(true);
            } catch (java.io.IOException e) { throw new RuntimeException(e); }
            return sheets[i];
        }
        public void img(int k, float sx, float sy, float sw, float sq, float x, float y, float w, float h, int tint, float alpha) {
            if (w <= 0 || h <= 0 || sw < 1 || sq < 1) return;
            if (tint != lastTint) { lastTint = tint; ColorFilter q = null; if (tint != 0) { q = filters.get(tint); if (q == null) { q = new LightingColorFilter(tint & 0xFFFFFF, 0); filters.put(tint, q); } } im.setColorFilter(q); }
            im.setAlpha((int) (255 * Math.max(0, Math.min(1, alpha)))); src.set((int) sx, (int) sy, (int) (sx + sw + .5f), (int) (sy + sq + .5f)); q.set(x, y, x + w, y + h); c.drawBitmap(sheet(k), src, q, im);
        }
        public void tile(int k, float x, float y, float w, float h, float size) {
            if (w <= 0 || h <= 0) return; Bitmap b = sheet(k); if (shaders[k] == null) shaders[k] = new BitmapShader(b, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
            mt.setScale(size / b.getWidth(), size / b.getHeight()); shaders[k].setLocalMatrix(mt); sh.setShader(shaders[k]); c.drawRect(x, y, x + w, y + h, sh);
        }
        Pen() { s.setStyle(Paint.Style.STROKE); s.setStrokeCap(Paint.Cap.ROUND); t.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD)); }
        public void color(int a) { f.setColor(a); s.setColor(a); t.setColor(a); }
        public void rect(float x, float y, float w, float h) { c.drawRect(x, y, x + w, y + h, f); }
        public void rrect(float x, float y, float w, float h, float r) { q.set(x, y, x + w, y + h); c.drawRoundRect(q, r, r, f); }
        public void circle(float x, float y, float r) { c.drawCircle(x, y, r, f); }
        public void ring(float x, float y, float r, float w) { s.setStrokeWidth(w); c.drawCircle(x, y, r, s); }
        public void line(float a, float b, float d, float e, float w) { s.setStrokeWidth(w); c.drawLine(a, b, d, e, s); }
        public void poly(float... v) { p.rewind(); p.moveTo(v[0], v[1]); for (int i = 2; i < v.length; i += 2) p.lineTo(v[i], v[i + 1]); p.close(); c.drawPath(p, f); }
        public void text(String a, float x, float y, float z, int al, float m) {
            if (a.isEmpty()) return; t.setTextSize(z); float w = t.measureText(a); if (w > m) { z *= m / w; t.setTextSize(z); w = m; }
            c.drawText(a, x - (al == 1 ? w / 2 : al == 2 ? w : 0), y + z * .36f, t);
        }
        public void push() { c.save(); } public void pop() { c.restore(); } public void move(float x, float y) { c.translate(x, y); } public void zoom(float k) { c.scale(k, k); } public void turn(float r) { c.rotate((float) Math.toDegrees(r)); }
    }
}
