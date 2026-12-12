package android.hardware.input;
import android.os.Handler;

public class InputManager {
    public interface InputDeviceListener {
        void onInputDeviceAdded(int id);
        void onInputDeviceChanged(int id);
        void onInputDeviceRemoved(int id);
    }
    public InputDeviceListener listener;
    public void registerInputDeviceListener(InputDeviceListener item, Handler handler) {
        if (listener != null) throw new AssertionError("double registration");
        listener = item;
    }
    public void unregisterInputDeviceListener(InputDeviceListener item) {
        if (listener != item) throw new AssertionError("listener mismatch");
        listener = null;
    }
}
