package com.zun.th08;

// JNI contract of the game engine. Registration finishes after the native event loop starts.
public final class BackBridge {
    public static native void nativeBack();

    public static void dispatch() {
        try {
            nativeBack();
        } catch (UnsatisfiedLinkError stillStarting) {
            // NativeActivity is still initializing.
        }
    }
}
