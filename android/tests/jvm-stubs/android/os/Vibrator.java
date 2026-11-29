package android.os;
import android.media.AudioAttributes;
import java.util.ArrayList;
import java.util.List;
public class Vibrator {
    public boolean present = true, amplitudeControl = true, denyVibrate;
    public final List<VibrationEffect> effects = new ArrayList<>();
    public final List<AudioAttributes> attributes = new ArrayList<>();
    public final List<VibrationAttributes> vibrationAttributes = new ArrayList<>();
    public boolean hasVibrator() { return present; }
    public boolean hasAmplitudeControl() { return amplitudeControl; }
    public void vibrate(VibrationEffect effect, AudioAttributes audio) {
        if (denyVibrate) throw new SecurityException("test vibration denied");
        effects.add(effect); attributes.add(audio);
    }
    public void vibrate(VibrationEffect effect, VibrationAttributes attributes) {
        if (denyVibrate) throw new SecurityException("test vibration denied");
        effects.add(effect); vibrationAttributes.add(attributes);
    }
}
