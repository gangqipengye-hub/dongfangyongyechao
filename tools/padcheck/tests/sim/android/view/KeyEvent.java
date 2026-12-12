package android.view;

public class KeyEvent {
    final InputDevice device;
    final int code, action;
    public int repeat;
    public boolean canceled;
    public KeyEvent(InputDevice d, int key, boolean down) {device=d; code=key; action=down ? 0 : 1;}
    public boolean removed;
    public InputDevice getDevice() {return removed ? null : device;}
    public int getDeviceId() {return device.id;}
    public int getKeyCode() {return code;}
    public int getAction() {return action;}
    public int getRepeatCount() {return repeat;}
    public boolean isCanceled() {return canceled;}
    public boolean isFromSource(int source) {return (device.sources & source)==source;}
}
