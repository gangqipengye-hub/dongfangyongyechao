package com.winlator.inputcontrols;

import android.content.Context;
import android.os.Handler;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import com.winlator.xserver.XKeycode;
import org.junit.Before;
import org.junit.Test;
import java.util.*;
import static com.winlator.xserver.XKeycode.*;
import static org.junit.Assert.*;

// Numeric constants are Android API 35 event codes. These devices are simulated, not physical.
public class PadBridgeTest {
    static final int GAMEPAD = 0x401, JOYSTICK = 0x1000010, MOUSE = 0x2002;
    final InputDevice pad = new InputDevice(7, GAMEPAD | JOYSTICK, "Standard gamepad");
    final InputDevice other = new InputDevice(8, GAMEPAD, "Generic buttons");
    final Context ctx = new Context();
    final Set<XKeycode> keys = EnumSet.noneOf(XKeycode.class);
    TouhouGamepad bridge;
    @Before public void init() {
        Handler.queue.clear(); SystemClock.now = 0;
        start();
    }
    void start() {
        bridge = new TouhouGamepad(ctx, (key, down) -> assertTrue(down ? keys.add(key) : keys.remove(key)));
        bridge.resume();
    }
    void check(XKeycode... expected) {
        assertEquals(new HashSet<>(Arrays.asList(expected)), keys);
    }
    void key(InputDevice device, int code, boolean down) {
        assertTrue(bridge.key(new KeyEvent(device, code, down), true));
    }
    @Test public void standardAndroidFaceShoulderStartAndTimer() {
        key(pad, 96, true); key(pad, 102, true); check(KEY_Z, KEY_SHIFT_L);
        key(pad, 97, true); key(pad, 97, false); check(KEY_Z, KEY_SHIFT_L, KEY_X);
        Handler.advance(59); check(KEY_Z, KEY_SHIFT_L, KEY_X);
        Handler.advance(60); check(KEY_Z, KEY_SHIFT_L);
        key(pad, 108, true); check(KEY_ESC); Handler.advance(120); check();
        assertTrue(Handler.queue.isEmpty());
    }
    @Test public void dpadButtonsAndHatMotion() {
        key(pad, 19, true);
        MotionEvent m = new MotionEvent(pad, JOYSTICK).axis(15, 1);
        assertTrue(bridge.motion(m, true)); check(KEY_UP, KEY_RIGHT);
        key(pad, 19, false); check(KEY_RIGHT);
        bridge.motion(m.axis(15, 0).axis(16, 1), true); check(KEY_DOWN);
        bridge.motion(m.axis(16, 0), true); check();
        key(pad, 268, true); check(KEY_UP, KEY_LEFT);
    }
    @Test public void rangeFlatAndMissingRange() {
        pad.flat = .45f;
        MotionEvent m = new MotionEvent(pad, JOYSTICK).axis(0, .4f);
        assertTrue(bridge.motion(m, true)); check();
        pad.flat = null; bridge.motion(m, true); check(KEY_RIGHT);
        bridge.motion(m.axis(0, 0), true); check();
    }
    @Test public void aliasesAndDuplicatedTriggerButtonState() {
        bridge.stop();
        ctx.data.put("focus", 10); ctx.data.put("shot", 11); start();
        MotionEvent m = new MotionEvent(pad, JOYSTICK).axis(23, .9f).axis(22, .8f);
        assertTrue(bridge.motion(m, true)); check(KEY_SHIFT_L, KEY_Z);
        key(pad, 104, true);
        bridge.motion(m.axis(23, 0).axis(22, 0), true); check(KEY_SHIFT_L);
        key(pad, 104, false); check();
        bridge.motion(m.axis(17, 1).axis(18, 1), true); check(KEY_SHIFT_L, KEY_Z);
    }
    @Test public void savedNumberedButtonsAndGamepadOnlySource() {
        bridge.stop();
        ctx.data.put("shot", 12); ctx.data.put("bomb", 27); ctx.data.put("focus", 30);
        ctx.data.put("pause", 28); ctx.data.put("zone", 55); start();
        key(other, 188, true); key(other, 23, true); key(other, 203, true);
        check(KEY_Z, KEY_SHIFT_L, KEY_X);
        Handler.advance(60); check(KEY_Z, KEY_SHIFT_L);
        MotionEvent m = new MotionEvent(other, GAMEPAD).axis(0, -.5f);
        assertTrue(bridge.motion(m, true)); check(KEY_Z, KEY_SHIFT_L);
        bridge.motion(m.axis(0, -.6f), true); check(KEY_Z, KEY_SHIFT_L, KEY_LEFT);
        key(other, 98, true); check(KEY_ESC);
    }
    @Test public void invalidSavedMappingUsesDefaults() {
        bridge.stop(); ctx.data.put("shot", 4); start();
        key(pad, 96, true); check(KEY_Z);
    }
    @Test public void keyboardMouseBackAndVirtualDevicesFallThrough() {
        assertFalse(bridge.key(new KeyEvent(new InputDevice(2, 0x101, "Keyboard"), 19, true), true));
        assertFalse(bridge.key(new KeyEvent(pad, 4, true), true));
        assertFalse(bridge.motion(new MotionEvent(pad, MOUSE), true));
        assertFalse(bridge.key(new KeyEvent(new InputDevice(3, GAMEPAD, "uinput-fpc"), 96, true), true));
        pad.virtual=true;
        assertFalse(bridge.key(new KeyEvent(pad, 96, true), true));
        check();
    }
    @Test public void lifecycleAndStaleAutoRepeat() {
        bridge.resume();
        key(pad, 96, true); key(pad, 97, true);
        bridge.stop(); bridge.stop(); check();
        assertNull(ctx.manager.listener); assertTrue(Handler.queue.isEmpty());
        key(pad, 96, true); check();
        bridge.resume();
        KeyEvent repeat = new KeyEvent(pad, 96, true); repeat.repeat=3;
        assertTrue(bridge.key(repeat, true)); check();
        assertTrue(bridge.key(new KeyEvent(pad, 96, true), false)); check();
        assertTrue(bridge.motion(new MotionEvent(pad, JOYSTICK).axis(0, 1), false)); check();
        key(pad, 96, true); check(KEY_Z); bridge.cancel(); check();
    }
    @Test public void unplugChangeReconnectAndCancel() {
        key(pad, 96, true); key(other, 102, true); key(pad, 97, true);
        ctx.manager.listener.onInputDeviceRemoved(7); check(KEY_SHIFT_L);
        assertTrue(Handler.queue.isEmpty());
        ctx.manager.listener.onInputDeviceChanged(8); check();
        ctx.manager.listener.onInputDeviceAdded(7);
        key(pad, 96, true); check(KEY_Z);
        MotionEvent cancel = new MotionEvent(pad, JOYSTICK); cancel.action=3;
        assertTrue(bridge.motion(cancel, true)); check();
    }
    @Test public void pendingEventsAfterRemovalAreHandledBeforeListenerCallback() {
        key(pad, 96, true); key(other, 102, true);
        MotionEvent stale = new MotionEvent(pad, JOYSTICK).axis(0, 1);
        stale.removed = true;
        assertTrue(bridge.motion(stale, true)); check(KEY_SHIFT_L);
        KeyEvent up = new KeyEvent(other, 102, false);
        up.removed = true;
        assertTrue(bridge.key(up, true)); check();
        ctx.manager.listener.onInputDeviceRemoved(pad.id);
        ctx.manager.listener.onInputDeviceRemoved(other.id);
        check();
    }
    @Test public void savingAllActionsCancelsLiveInputAndSurvivesReconstruction() {
        key(pad, 97, true);
        bridge.saveProfile("", new TouhouInput.Profile(43, 2, 5, 3, 6));
        assertTrue(Handler.queue.isEmpty()); check();
        bridge.stop(); start();
        key(pad, 99, true); key(pad, 103, true); key(pad, 100, true);
        check(KEY_Z, KEY_SHIFT_L, KEY_X);
        Handler.advance(60);
        bridge.motion(new MotionEvent(pad, JOYSTICK).axis(0, .4f), true);
        check(KEY_Z, KEY_SHIFT_L);
        key(pad, 109, true); check(KEY_ESC);
        Handler.advance(120); check();
    }
    @Test public void inactiveDispatchImmediatelyReleasesExistingState() {
        key(pad, 96, true); key(pad, 97, true);
        assertTrue(bridge.motion(new MotionEvent(pad, JOYSTICK), false));
        check(); assertTrue(Handler.queue.isEmpty());
        key(pad, 102, true);
        assertTrue(bridge.key(new KeyEvent(pad, 102, false), false)); check();
    }
    @Test public void deadlinesAreRescheduledPerDevice() {
        key(pad, 97, true);
        Handler.advance(25); key(other, 97, true);
        Handler.advance(60); check(KEY_X);
        Handler.advance(85); check();
        assertTrue(Handler.queue.isEmpty());
    }
    @Test public void deviceProfilesAndZonesAreIndependentAtTheSameTime() {
        bridge.saveProfile(pad.descriptor, new TouhouInput.Profile(45, 2, 5, 3, 6));
        key(pad, 96, true); check();
        key(other, 96, true); check(KEY_Z);
        key(pad, 103, true); check(KEY_Z, KEY_SHIFT_L);
        bridge.motion(new MotionEvent(pad, JOYSTICK).axis(0, -.35f), true);
        bridge.motion(new MotionEvent(other, GAMEPAD).axis(0, .35f), true);
        check(KEY_RIGHT, KEY_Z, KEY_SHIFT_L);
        ctx.manager.listener.onInputDeviceRemoved(other.id);
        check(KEY_SHIFT_L);
        bridge.motion(new MotionEvent(pad, JOYSTICK).axis(0, -.5f), true);
        key(pad, 99, true); check(KEY_SHIFT_L, KEY_LEFT, KEY_Z);
    }
    @Test public void reconnectWithNewAndroidIdAndRenamedDeviceRetainsProfile() {
        bridge.saveProfile(pad.descriptor, new TouhouInput.Profile(33, 12, 5, 3, 6));
        bridge.stop(); start();
        InputDevice reconnected = new InputDevice(72, GAMEPAD, "Renamed");
        reconnected.descriptor = pad.descriptor;
        key(reconnected, 188, true); check(KEY_Z);
        for (String k : ctx.data.keySet()) assertFalse(k.contains(pad.descriptor));
    }
    @Test public void reconnectDuringRecycledIdDropsOldHoldsEvenBeforeRemoval() {
        bridge.saveProfile(pad.descriptor, new TouhouInput.Profile(40, 12, 4, 3, 6));
        key(pad, 188, true); key(pad, 100, true); check(KEY_Z, KEY_X);
        InputDevice replacement = new InputDevice(pad.id, GAMEPAD, "Different");
        key(replacement, 102, true); check(KEY_SHIFT_L);
        assertTrue(Handler.queue.isEmpty());
        key(replacement, 96, true); check(KEY_Z, KEY_SHIFT_L);
    }
    @Test public void inheritedProfileFollowsLaterChangesAndClearedCustomStaysCleared() {
        bridge.saveProfile(pad.descriptor, new TouhouInput.Profile(40, 12, 4, 3, 6));
        bridge.saveProfile("", new TouhouInput.Profile(25, 2, 5, 3, 6));
        key(pad, 99, true); check();
        key(other, 99, true); check(KEY_Z);
        bridge.saveProfile(pad.descriptor, null); check();
        assertEquals(5, ctx.data.size());
        bridge.stop(); start();
        key(pad, 99, true); check(KEY_Z);
        bridge.saveProfile("", TouhouInput.Profile.defaults());
        key(pad, 96, true); check(KEY_Z);
    }
    @Test public void incompleteOrBrokenDeviceRecordsFallBackAsAWhole() {
        bridge.saveProfile("", new TouhouInput.Profile(25, 2, 5, 3, 6));
        bridge.saveProfile(pad.descriptor, new TouhouInput.Profile(40, 12, 4, 3, 6));
        ctx.data.keySet().removeIf(k -> k.endsWith("_pause"));
        key(pad, 99, true); check(KEY_Z);
        bridge.saveProfile(pad.descriptor, new TouhouInput.Profile(40, 12, 4, 3, 6));
        ctx.data.replaceAll((k, v) -> k.endsWith("_zone") ? 83 : v);
        key(pad, 99, true); check(KEY_Z);
        assertThrows(IllegalArgumentException.class, () -> bridge.saveProfile("", null));
    }
    @Test public void noDescriptorUsesCommonWithoutOverwritingAnyDevice() {
        bridge.saveProfile(pad.descriptor, new TouhouInput.Profile(42, 27, 4, 3, 6));
        other.descriptor = null;
        key(other, 96, true); check(KEY_Z);
        key(other, 96, false); check();
        bridge.input.clearPads();
        key(pad, 203, true); check(KEY_Z);
        bridge.input.clearPads();
        key(pad, 96, true); check();
    }
    @Test public void batchedTriggerTapFiresOnceAndNeverLatches() {
        bridge.saveProfile(pad.descriptor, new TouhouInput.Profile(20, 0, 4, 10, 11));
        MotionEvent event = new MotionEvent(pad, JOYSTICK).axis(23, .8f).batch()
                .axis(23, .51f).batch().axis(23, 0);
        bridge.motion(event, true); check(KEY_X);
        Handler.advance(59); check(KEY_X);
        Handler.advance(60); check();
        assertTrue(Handler.queue.isEmpty());
        bridge.motion(new MotionEvent(pad, JOYSTICK).axis(18, .95f).batch().axis(18, 0), true);
        check(KEY_ESC);
        Handler.advance(120); check();
    }
    @Test public void perDevicePauseBlocksDriftingStickAndOtherHeldKeysUntilReleased() {
        bridge.saveProfile(other.descriptor, new TouhouInput.Profile(20, 12, 4, 3, 6));
        key(other, 188, true);
        bridge.motion(new MotionEvent(pad, JOYSTICK).axis(0, -.45f), true);
        check(KEY_Z, KEY_LEFT);
        key(other, 109, true); check(KEY_ESC);
        Handler.advance(60);
        bridge.motion(new MotionEvent(pad, JOYSTICK).axis(0, -.3f), true);
        check();
        key(other, 188, false); key(other, 188, true);
        bridge.motion(new MotionEvent(pad, JOYSTICK).axis(0, 0f).batch().axis(0, .45f), true);
        check(KEY_Z, KEY_RIGHT);
    }
}
