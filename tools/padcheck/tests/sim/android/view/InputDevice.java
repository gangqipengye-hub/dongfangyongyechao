package android.view;

public class InputDevice {
    public final int id, sources;
    public final String name;
    public boolean virtual;
    public String descriptor;
    public String getDescriptor() {return descriptor;}
    public Float flat;
    public InputDevice(int id, int sources, String name) {this.id=id; this.sources=sources; this.name=name; this.descriptor="descriptor-" + name;}
    public String getName() {return name;}
    public boolean isVirtual() {return virtual;}
    public int getSources() {return sources;}
    public MotionRange getMotionRange(int axis, int source) {return flat == null ? null : new MotionRange(flat);}
    public static class MotionRange {
        final float flat;
        public MotionRange(float flat) {this.flat=flat;}
        public float getFlat() {return flat;}
    }
}
