package net.kdt.pojavlaunch.plugins;

import java.util.List;
import java.util.Map;

/**
 * A renderer that is provided by an external plugin APK (FCL / ZalithLauncher renderer plugin
 * format, e.g. MobileGlues: com.fcl.plugin.mobileglues).
 */
public class RendererPlugin {
    /** Prefix that marks a plugin renderer inside the "renderer" preference / profile value. */
    public static final String KEY_PREFIX = "plugin:";

    /** The value for POJAV_RENDERER (what the native bridge looks at, e.g. "opengles3") */
    public final String id;
    /** Name shown in the renderer lists */
    public final String displayName;
    /** Package name of the plugin APK. Unique. */
    public final String packageName;
    /** Name of the GL library inside the plugin's native lib dir */
    public final String glName;
    /** Name (or absolute path) of the EGL library, used for POJAVEXEC_EGL */
    public final String eglName;
    /** The plugin's native library directory */
    public final String path;
    /** Extra environment variables to export before launching the JVM */
    public final Map<String, String> env;
    /** Libraries (relative to {@link #path}) that must be dlopen()'d before the renderer */
    public final List<String> dlopen;

    public RendererPlugin(String id, String displayName, String packageName,
                          String glName, String eglName, String path,
                          Map<String, String> env, List<String> dlopen) {
        this.id = id;
        this.displayName = displayName;
        this.packageName = packageName;
        this.glName = glName;
        this.eglName = eglName;
        this.path = path;
        this.env = env;
        this.dlopen = dlopen;
    }

    /**
     * The value that is stored in preferences/profiles to select this renderer.
     * It is distinct from {@link #id} because several renderers can share the same POJAV_RENDERER.
     */
    public String getKey() {
        return KEY_PREFIX + packageName;
    }

    /** Absolute path to the GL library of this plugin */
    public String getGlLibraryPath() {
        return path + "/" + glName;
    }
}
