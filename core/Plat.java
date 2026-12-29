package com.steeloutpost.core;
public interface Plat {
    int CLICK = 0, SHOT = 1, ROCKET = 2, BOOM = 3, BUILT = 4, WIN = 5, LOSE = 6, ERROR = 7;
    default String renderer() { return ""; }
    int load(String key, int def); void save(String key, int v);
    void sound(int id, float vol); String device(); void rename(); void multicast(boolean on); void exit();
}
