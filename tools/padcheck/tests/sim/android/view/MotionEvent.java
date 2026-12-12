package android.view;

public class MotionEvent {
    final InputDevice device;
    final int source;
    public int action = 2;
    final float[] values = new float[64];
    public MotionEvent(InputDevice d, int source) {this.device=d; this.source=source;}
    public MotionEvent axis(int id, float value) {values[id]=value; return this;}
    private final java.util.List<float[]> history = new java.util.ArrayList<>();
    public MotionEvent batch() {history.add(values.clone()); return this;}
    public int getHistorySize() {return history.size();}
    public float getHistoricalAxisValue(int axis, int i) {return history.get(i)[axis];}
    public boolean removed;
    public InputDevice getDevice() {return removed ? null : device;}
    public int getDeviceId() {return device.id;}
    public int getSource() {return source;}
    public int getAction() {return action;}
    public int getActionMasked() {return action;}
    public float getAxisValue(int axis) {return values[axis];}
    public boolean isFromSource(int source) {return (this.source & source)==source;}
}
