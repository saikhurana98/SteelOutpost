package com.steeloutpost.core;
public interface Gfx {
    // World layers contain sprites and geometry only. Text and controls use the HUD.
    default void beginWorld() {}
    default void endWorld() {}
    void color(int argb);
    void rect(float x, float y, float w, float h);
    void rrect(float x, float y, float w, float h, float r);
    void circle(float x, float y, float r);
    void ring(float x, float y, float r, float w);
    void line(float x1, float y1, float x2, float y2, float w);
    void poly(float... xy);
    /** align 0 left, 1 centre, 2 right; y is the vertical middle; shrinks to fit maxW */
    void text(String s, float x, float y, float size, int align, float maxW);
    // picture sheets
    int UNITS = 0, WORLD = 2, FX = 4, GROUND = 5, MENU = 8, MORE = 9;
    /** part of a sheet, multiplied by tint (0 = as it is) */
    void img(int sheet, float sx, float sy, float sw, float sh, float x, float y, float w, float h, int tint, float alpha);
    /** fills an area with a repeating picture; one repeat is 'size' wide */
    void tile(int sheet, float x, float y, float w, float h, float size);
    void push(); void pop(); void move(float x, float y); void zoom(float s); void turn(float rad);
}
