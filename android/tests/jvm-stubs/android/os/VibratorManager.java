package android.os;
public final class VibratorManager {
    private final Vibrator vibrator;
    public int requests;
    public VibratorManager(Vibrator vibrator) { this.vibrator = vibrator; }
    public Vibrator getDefaultVibrator() { requests++; return vibrator; }
}
