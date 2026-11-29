package android.os;
public final class VibrationAttributes {
    public static final int USAGE_MEDIA = 19, USAGE_TOUCH = 18;
    private final int usage;
    private VibrationAttributes(int usage) { this.usage = usage; }
    public static VibrationAttributes createForUsage(int usage) { return new VibrationAttributes(usage); }
    public int getUsage() { return usage; }
    public int getFlags() { return 0; }
}
