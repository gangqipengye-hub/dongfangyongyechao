package com.zun.th08;

import android.app.Activity;
import android.graphics.Rect;
import android.os.Build;
import java.util.ArrayList;

// Called by the game when its touch zones change.
public final class GestureExclusion {
    public static void set(Activity game, int[] points) {
        if (Build.VERSION.SDK_INT < 29) return;
        ArrayList<Rect> zones = new ArrayList<>();
        for (int i = 0; i + 3 < points.length; i += 4) {
            zones.add(new Rect(points[i], points[i+1], points[i+2], points[i+3]));
        }
        game.runOnUiThread(() -> {
            if (!game.isDestroyed()) game.getWindow().getDecorView().setSystemGestureExclusionRects(zones);
        });
    }
}
