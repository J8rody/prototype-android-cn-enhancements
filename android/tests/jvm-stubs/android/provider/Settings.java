package android.provider;
import android.content.ContentResolver;
public final class Settings {
    public static final class System {
        public static final String HAPTIC_FEEDBACK_ENABLED = "haptic_feedback_enabled";
        public static int getInt(ContentResolver resolver, String key, int fallback) {
            if (resolver.denySettings) throw new SecurityException("test denied settings access");
            return resolver.hapticFeedbackEnabled;
        }
    }
}
