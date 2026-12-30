package com.oz_coden.dust.fabric.client;

/** Carried by the extracted sign, so submission never reads a different frame's settings. */
public interface SignShadow {
    boolean dust$shadow();
    void dust$shadow(boolean enabled);
}
