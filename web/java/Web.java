package com.steeloutpost.core;

import org.teavm.jso.JSBody;
import org.teavm.jso.JSExport;

/** Thin browser bindings. The simulation, UI and input handling stay in Game. */
public final class Web implements Gfx, Plat {
    private static final Web platform = new Web();
    private static Game game;
    public static void main(String[] args) { game = new Game(platform); }

    @JSExport public static void frame(float dt, float width) {
        game.update(dt);
        game.draw(platform, width);
    }
    @JSExport public static void pointer(int action, int id, float x, float y) {
        game.touch(action, id, x, y);
    }
    @JSExport public static boolean showDisplayButton() {
        return game.screen == Game.MENU || game.screen == Game.PLAY && (game.paused || game.over);
    }
    @JSExport public static void back() { game.back(); }
    @JSExport public static void sleep() { game.sleep(); }
    @JSExport public static void wheel(float factor) {
        if (game.live()) game.setZoom(game.z * factor);
    }
    @JSExport public static void teamMenu() { game.screen = Game.MULTI; }
    @JSExport public static void watchMenu() {
        if (game.screen == Game.JOIN) game.back();
        game.watching = true;
        game.ip = "";
        game.search();
    }
    @JSExport public static void listing(String code, String name) {
        if (game.screen != Game.JOIN || game.net == null) return;
        if (code.isEmpty()) game.net.found.clear();
        else game.net.found.put(code, name);
    }
    @JSExport public static void network(int id, int type, byte[] bytes) {
        Net.receive(id, type, bytes);
    }

    @JSBody(script="return globalThis.outpost.name();")
    private static native String playerName();
    @JSBody(script="globalThis.outpost.rename();")
    private static native void editName();
    public String device() { return playerName(); }
    public void rename() { editName(); }
    public void multicast(boolean on) {}
    @JSBody(script="globalThis.outpost.quit();")
    private static native void quit();
    public void exit() { quit(); }
    @JSBody(script="return globalThis.outpost.renderer();")
    private static native String backend();
    public String renderer() { return backend(); }
    @JSBody(script="globalThis.outpost.beginWorld();")
    private static native void beginLayer();
    @JSBody(script="globalThis.outpost.endWorld();")
    private static native void endLayer();
    public void beginWorld() { beginLayer(); }
    public void endWorld() { endLayer(); }
    @JSBody(params = {"argb"}, script = "globalThis.outpost.color(argb);")
    private static native void js_color(int argb);
    public void color(int argb) { js_color(argb); }

    @JSBody(params = {"x", "y", "w", "h"}, script = "globalThis.outpost.rect(x, y, w, h);")
    private static native void js_rect(float x, float y, float w, float h);
    public void rect(float x, float y, float w, float h) { js_rect(x, y, w, h); }

    @JSBody(params = {"x", "y", "w", "h", "r"}, script = "globalThis.outpost.rrect(x, y, w, h, r);")
    private static native void js_rrect(float x, float y, float w, float h, float r);
    public void rrect(float x, float y, float w, float h, float r) { js_rrect(x, y, w, h, r); }

    @JSBody(params = {"x", "y", "r"}, script = "globalThis.outpost.circle(x, y, r);")
    private static native void js_circle(float x, float y, float r);
    public void circle(float x, float y, float r) { js_circle(x, y, r); }

    @JSBody(params = {"x", "y", "r", "w"}, script = "globalThis.outpost.ring(x, y, r, w);")
    private static native void js_ring(float x, float y, float r, float w);
    public void ring(float x, float y, float r, float w) { js_ring(x, y, r, w); }

    @JSBody(params = {"x1", "y1", "x2", "y2", "w"}, script = "globalThis.outpost.line(x1, y1, x2, y2, w);")
    private static native void js_line(float x1, float y1, float x2, float y2, float w);
    public void line(float x1, float y1, float x2, float y2, float w) { js_line(x1, y1, x2, y2, w); }

    @JSBody(params = {"xy"}, script = "globalThis.outpost.poly(xy);")
    private static native void js_poly(float[] xy);
    public void poly(float... xy) { js_poly(xy); }

    @JSBody(params = {"s", "x", "y", "size", "align", "maxW"}, script = "globalThis.outpost.text(s, x, y, size, align, maxW);")
    private static native void js_text(String s, float x, float y, float size, int align, float maxW);
    public void text(String s, float x, float y, float size, int align, float maxW) { js_text(s, x, y, size, align, maxW); }

    @JSBody(params = {"sheet", "sx", "sy", "sw", "sh", "x", "y", "w", "h", "tint", "alpha"}, script = "globalThis.outpost.img(sheet, sx, sy, sw, sh, x, y, w, h, tint, alpha);")
    private static native void js_img(int sheet, float sx, float sy, float sw, float sh, float x, float y, float w, float h, int tint, float alpha);
    public void img(int sheet, float sx, float sy, float sw, float sh, float x, float y, float w, float h, int tint, float alpha) { js_img(sheet, sx, sy, sw, sh, x, y, w, h, tint, alpha); }

    @JSBody(params = {"sheet", "x", "y", "w", "h", "size"}, script = "globalThis.outpost.tile(sheet, x, y, w, h, size);")
    private static native void js_tile(int sheet, float x, float y, float w, float h, float size);
    public void tile(int sheet, float x, float y, float w, float h, float size) { js_tile(sheet, x, y, w, h, size); }

    @JSBody(params = {}, script = "globalThis.outpost.push();")
    private static native void js_push();
    public void push() { js_push(); }

    @JSBody(params = {}, script = "globalThis.outpost.pop();")
    private static native void js_pop();
    public void pop() { js_pop(); }

    @JSBody(params = {"x", "y"}, script = "globalThis.outpost.move(x, y);")
    private static native void js_move(float x, float y);
    public void move(float x, float y) { js_move(x, y); }

    @JSBody(params = {"s"}, script = "globalThis.outpost.zoom(s);")
    private static native void js_zoom(float s);
    public void zoom(float s) { js_zoom(s); }

    @JSBody(params = {"rad"}, script = "globalThis.outpost.turn(rad);")
    private static native void js_turn(float rad);
    public void turn(float rad) { js_turn(rad); }

    @JSBody(params = {"key", "def"}, script = "return globalThis.outpost.load(key, def);")
    private static native int js_load(String key, int def);
    public int load(String key, int def) { return js_load(key, def); }

    @JSBody(params = {"key", "value"}, script = "globalThis.outpost.save(key, value);")
    private static native void js_save(String key, int value);
    public void save(String key, int value) { js_save(key, value); }

    @JSBody(params = {"id", "volume"}, script = "globalThis.outpost.sound(id, volume);")
    private static native void js_sound(int id, float volume);
    public void sound(int id, float volume) { js_sound(id, volume); }

}
