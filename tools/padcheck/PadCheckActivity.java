// SPDX-License-Identifier: LGPL-2.1-or-later
package com.winlator.inputcontrols;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.hardware.input.InputManager;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.winlator.R;
import com.winlator.widget.TouhouTouchView;
import com.winlator.xserver.XKeycode;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.util.ArrayDeque;
import java.util.Locale;

import static com.winlator.xserver.XKeycode.*;

/** Runs the same input classes as the Winlator patch. The output is a local key monitor. */
public final class PadCheckActivity extends Activity implements InputManager.InputDeviceListener {
    private static final int INK = 0xfff2f6fc, MUTED = 0xffa4b4c9, GREEN = 0xff78e0cc;
    private final long origin = SystemClock.uptimeMillis();
    private final ArrayDeque<String> history = new ArrayDeque<>();
    private InputManager manager;
    private TouhouGamepad bridge;
    private TouhouTouchView touch;
    private TextView devices, last;
    private Monitor monitor;
    private ByteBuffer packet;
    private boolean started;
    private int analogDevice = -1;
    private float stickX, stickY;
    private final XKeycode[] keys = {KEY_UP, KEY_LEFT, KEY_DOWN, KEY_RIGHT,
            KEY_Z, KEY_SHIFT_L, KEY_X, KEY_ESC};
    private final String[] labels = {"上", "左", "下", "右", "Z  确认", "Shift  低速", "X  返回", "Esc  暂停"};
    private final boolean[] down = new boolean[keys.length];
    private final int[] hits = new int[keys.length];

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        manager = getSystemService(InputManager.class);
        TouhouMotionFile channel;
        try {
            channel = new TouhouMotionFile(getCacheDir());
            File file = new File(getCacheDir(), ".th08-touch");
            try (RandomAccessFile raw = new RandomAccessFile(file, "r")) {
                packet = raw.getChannel().map(FileChannel.MapMode.READ_ONLY, 0, 24).order(ByteOrder.LITTLE_ENDIAN);
            }
        } catch (IOException failure) {
            Toast.makeText(this, R.string.io_error, Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        bridge = new TouhouGamepad(this, this::change);
        LinearLayout row = new LinearLayout(this);
        row.setBaselineAligned(false);
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(14), dp(4), dp(6), dp(8));
        row.addView(column, new LinearLayout.LayoutParams(0, -1, 7));
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = label(17, INK);
        title.setText(R.string.app_name);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        top.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        top.addView(button(R.string.map, v -> settings()));
        top.addView(button(R.string.copy, v -> copy()));
        column.addView(top, -1, dp(48));
        devices = label(13, GREEN);
        column.addView(devices, -1, dp(24));
        monitor = new Monitor();
        column.addView(monitor, new LinearLayout.LayoutParams(-1, 0, 1));
        last = label(13, MUTED);
        last.setText(R.string.tip);
        column.addView(last, -1, dp(27));
        touch = new TouhouTouchView(this, bridge.input, channel, this::settings);
        monitor.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) ->
                touch.setGameViewportSize(r - l, b - t));
        touch.setOnTouchListener((v, event) -> {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL)
                monitor.post(() -> log("touch " + (action == MotionEvent.ACTION_UP ? "up " : "cancel ") + movement()));
            monitor.postInvalidateOnAnimation();
            return false;
        });
        row.addView(touch, new LinearLayout.LayoutParams(0, -1, 3));
        setContentView(row);
    }

    private void settings() {
        bridge.cancel();
        touch.cancelInput();
        bridge.showSettings(this);
    }

    private int dp(int size) { return Math.round(size * getResources().getDisplayMetrics().density); }

    private TextView label(int sp, int color) {
        TextView text = new TextView(this);
        text.setTextColor(color);
        text.setSingleLine();
        text.setEllipsize(TextUtils.TruncateAt.END);
        text.setTextSize(sp);
        text.setGravity(Gravity.CENTER_VERTICAL);
        return text;
    }

    private Button button(int text, View.OnClickListener listener) {
        Button button = new Button(this, null, android.R.attr.borderlessButtonStyle);
        button.setText(text);
        button.setTextColor(GREEN);
        button.setTextSize(14);
        button.setPadding(dp(10), 0, dp(10), 0);
        button.setMinWidth(dp(70));
        button.setOnClickListener(listener);
        return button;
    }

    private void log(String message) {
        if (history.size() == 120) history.removeFirst();
        history.addLast((SystemClock.uptimeMillis() - origin) + " ms  " + message);
    }

    private void change(XKeycode key, boolean pressed) {
        for (int i = 0; i < keys.length; i++) {
            if (keys[i] != key) continue;
            down[i] = pressed;
            if (pressed) hits[i]++;
            log((pressed ? "+ " : "- ") + key);
            last.setText(labels[i] + (pressed ? "　按下" : "　松开") + "　累计 " + hits[i] + " 次");
            monitor.invalidate();
            break;
        }
    }

    private String movement() {
        return String.format(Locale.ROOT, "触控累计  %+.1f  %+.1f", packet.getFloat(16), packet.getFloat(20));
    }

    private void copy() {
        StringBuilder out = new StringBuilder("TH08 PadCheck 1.0 / Android API ").append(Build.VERSION.SDK_INT);
        out.append("\n").append(movement()).append("\n");
        for (int i = 0; i < keys.length; i++)
            out.append(keys[i]).append(" x").append(hits[i]).append(down[i] ? " held\n" : " up\n");
        for (String line : history) out.append(line).append('\n');
        getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("TH08", out));
        if (Build.VERSION.SDK_INT < 33) Toast.makeText(this, R.string.copied, Toast.LENGTH_SHORT).show();
    }

    private void refresh() {
        int count = 0;
        String name = "";
        for (int id : InputDevice.getDeviceIds()) {
            InputDevice d = InputDevice.getDevice(id);
            if (!ExternalController.isGameController(d)) continue;
            if (count++ == 0) name = d.getName();
        }
        devices.setText(count == 0 ? getString(R.string.no_pad) : getString(R.string.pad_count, count, name));
        devices.setTextColor(count == 0 ? MUTED : GREEN);
        log("controllers " + count);
    }

    @Override public void onInputDeviceAdded(int id) { log("connect #" + id); refresh(); }
    @Override public void onInputDeviceRemoved(int id) {
        log("disconnect #" + id);
        if (analogDevice == id) clearStick();
        refresh();
    }
    @Override public void onInputDeviceChanged(int id) {
        if (analogDevice == id) clearStick();
        refresh();
    }

    private void clearStick() {
        analogDevice = -1;
        stickX = stickY = 0;
        monitor.invalidate();
    }

    @Override protected void onResume() {
        super.onResume();
        if (bridge == null) return;
        bridge.resume();
        manager.registerInputDeviceListener(this, null);
        started = true;
        refresh();
    }

    @Override protected void onPause() {
        if (started) {
            started = false;
            manager.unregisterInputDeviceListener(this);
            bridge.stop();
            touch.cancelInput();
            clearStick();
            log("background");
        }
        super.onPause();
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (!focused && bridge != null) {
            bridge.cancel();
            touch.cancelInput();
            clearStick();
        }
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        if (bridge != null && bridge.key(event, started && hasWindowFocus())) {
            if (event.getRepeatCount() == 0) log("pad #" + event.getDeviceId() + " "
                    + KeyEvent.keyCodeToString(event.getKeyCode()) + (event.getAction() == 0 ? " down" : " up"));
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    @Override public boolean dispatchGenericMotionEvent(MotionEvent e) {
        boolean active = started && hasWindowFocus();
        if (bridge == null || !bridge.motion(e, active)) return super.dispatchGenericMotionEvent(e);
        InputDevice d = e.getDevice();
        if (!active || d == null || e.getActionMasked() == MotionEvent.ACTION_CANCEL) clearStick();
        else {
            analogDevice = e.getDeviceId();
            stickX = TouhouGamepad.axis(d, e, MotionEvent.AXIS_X);
            stickY = TouhouGamepad.axis(d, e, MotionEvent.AXIS_Y);
            monitor.postInvalidateOnAnimation();
        }
        return true;
    }

    private final class Monitor extends View {
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        Monitor() { super(PadCheckActivity.this); }

        @Override protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            if (w < 10 || h < 10) return;
            float text = Math.min(dp(14), Math.min(w / 26, h / 9));
            float body = h - 2.3f * text, cx = .18f * w, cy = body / 2;
            float r = Math.min(w * .14f, body * .38f);
            paint.setColor(0xff222d40);
            canvas.drawCircle(cx, cy, r, paint);
            paint.setStrokeWidth(dp(1));
            paint.setColor(0xff4c5b72);
            canvas.drawLine(cx - r, cy, cx + r, cy, paint);
            canvas.drawLine(cx, cy - r, cx, cy + r, paint);
            float len = Math.max(1f, (float)Math.hypot(stickX, stickY));
            paint.setColor(GREEN);
            canvas.drawCircle(cx + r * stickX / len, cy + r * stickY / len, Math.max(2, .12f * r), paint);
            paint.setTextAlign(Paint.Align.CENTER);
            float x = w * .36f, cell = (w - x) / 4f, pad = Math.min(dp(4), body / 20);
            for (int i = 0; i < keys.length; i++) {
                int row = i < 4 ? 0 : 1 + (i - 4) / 2;
                float width = i < 4 ? cell : 2 * cell;
                float left = x + (i < 4 ? i : i % 2) * width;
                float top = row * body / 3f, mid = top + body / 6f;
                paint.setColor(down[i] ? GREEN : 0xff222d40);
                canvas.drawRoundRect(left + pad, top + pad, left + width - pad, top + body/3f - pad,
                        dp(6), dp(6), paint);
                paint.setColor(down[i] ? 0xff102322 : INK);
                paint.setTextSize(text);
                canvas.drawText(labels[i], left + width/2, mid + .35f * text, paint);
            }
            paint.setColor(MUTED);
            paint.setTextSize(text * .92f);
            int offset = Math.min(100, Math.round(100 * (float)Math.hypot(stickX, stickY)));
            canvas.drawText("左摇杆  " + offset + "%", cx, h - text * .65f, paint);
            canvas.drawText(movement(), x + (w - x)/2, h - text * .65f, paint);
        }
    }
}
