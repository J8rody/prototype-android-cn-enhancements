package android.media;
public final class AudioAttributes {
    public static final int USAGE_ASSISTANCE_SONIFICATION = 13;
    public static final int USAGE_GAME = 14;
    public static final int CONTENT_TYPE_SONIFICATION = 4;
    private int usage, contentType;
    public int getUsage() { return usage; }
    public int getContentType() { return contentType; }
    public static final class Builder {
        private final AudioAttributes value = new AudioAttributes();
        public Builder setUsage(int usage) { value.usage = usage; return this; }
        public Builder setContentType(int type) { value.contentType = type; return this; }
        public AudioAttributes build() { return value; }
    }
}
