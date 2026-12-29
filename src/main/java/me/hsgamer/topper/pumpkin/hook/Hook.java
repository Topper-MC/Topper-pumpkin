package me.hsgamer.topper.pumpkin.hook;

import java.util.ArrayList;

public interface Hook {
    default void load() {
    }

    default void disable() {
    }

    default ArrayList<String> dependencies() {
        return new ArrayList<>();
    }
}
