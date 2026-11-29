package android.content;
import android.content.res.Resources;
import java.io.File;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
public class Context {
    public static final String VIBRATOR_SERVICE = "vibrator";
    public static final String VIBRATOR_MANAGER_SERVICE = "vibrator_manager";
    private final ContentResolver resolver = new ContentResolver();
    private final Map<String, Object> values = new HashMap<>();
    private final SharedPreferences.Editor editor = (SharedPreferences.Editor) Proxy.newProxyInstance(
        SharedPreferences.Editor.class.getClassLoader(), new Class<?>[] {SharedPreferences.Editor.class}, (p,m,a) -> {
            if (m.getName().startsWith("put")) { values.put((String)a[0], a[1]); return p; }
            if (m.getName().equals("remove")) { values.remove(a[0]); return p; }
            if (m.getName().equals("commit")) return true;
            return null;
        });
    private final SharedPreferences prefs = (SharedPreferences) Proxy.newProxyInstance(
        SharedPreferences.class.getClassLoader(), new Class<?>[] {SharedPreferences.class}, (p,m,a) -> {
            if (m.getName().equals("edit")) return editor;
            if (m.getName().startsWith("get") && a != null && a.length == 2) return values.getOrDefault(a[0], a[1]);
            return null;
        });
    public Resources getResources() { return new Resources(); }
    public SharedPreferences getSharedPreferences(String name, int mode) { return prefs; }
    public Object getSystemService(String name) { return null; }
    public ContentResolver getContentResolver() { return resolver; }
    public File getExternalFilesDir(String type) { return new File(System.getProperty("java.io.tmpdir"), "protore-jvm-input-test"); }
    public File getFilesDir() { return getExternalFilesDir(null); }
}
