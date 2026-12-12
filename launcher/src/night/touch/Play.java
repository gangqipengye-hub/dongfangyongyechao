package night.touch;

import android.app.NativeActivity;
import android.os.Build;
import android.os.Bundle;
import android.view.Display;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.window.OnBackInvokedDispatcher;
import com.zun.th08.BackBridge;

public final class Play extends NativeActivity {
    @Override public void onCreate(Bundle savedState) {
        super.onCreate(savedState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, BackBridge::dispatch);
        }
    }

    @Override public void onWindowFocusChanged(boolean active) {
        super.onWindowFocusChanged(active);
        if (!active) return;
        Window w = getWindow();
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController bars = w.getInsetsController();
            if (bars != null) {
                bars.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                bars.hide(WindowInsets.Type.systemBars());
            }
        } else {
            w.getDecorView().setSystemUiVisibility(0x1706);
        }
        Display panel = getWindowManager().getDefaultDisplay();
        Display.Mode now = panel.getMode();
        for (Display.Mode candidate : panel.getSupportedModes()) {
            if (candidate.getPhysicalWidth() == now.getPhysicalWidth()
                    && candidate.getPhysicalHeight() == now.getPhysicalHeight()
                    && Math.abs(candidate.getRefreshRate() - 120f) < 1f) {
                WindowManager.LayoutParams attr = w.getAttributes();
                attr.preferredRefreshRate = candidate.getRefreshRate();
                attr.preferredDisplayModeId = candidate.getModeId();
                w.setAttributes(attr);
                break;
            }
        }
    }
}
