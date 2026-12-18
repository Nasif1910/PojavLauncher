package net.kdt.pojavlaunch.plugins;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.util.Log;

import androidx.annotation.Nullable;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Finds renderer plugin APKs (FCL / ZalithLauncher format) that are installed on the device.
 * This is how MobileGlues (com.fcl.plugin.mobileglues) is made available, same as in ZalithLauncher.
 * <p>
 * Plugin manifest meta-data:
 * <ul>
 *   <li>fclPlugin or zalithRendererPlugin (boolean): marks the APK as a renderer plugin</li>
 *   <li>renderer: "rendererId:glLibName:eglLibName"</li>
 *   <li>des: display name</li>
 *   <li>pojavEnv: "KEY=VALUE:KEY=VALUE:DLOPEN=libA.so,libB.so"</li>
 * </ul>
 */
public class RendererPluginManager {
    private static final String TAG = "RendererPluginManager";
    private static final int PACKAGE_FLAGS =
            PackageManager.GET_META_DATA | PackageManager.GET_SHARED_LIBRARY_FILES;

    private static final List<RendererPlugin> sPlugins = new ArrayList<>();
    private static boolean sDiscovered = false;

    private RendererPluginManager() {}

    /** Scan installed apps for renderer plugins. Safe to call many times, scans only once. */
    public static void discover(Context context) {
        discover(context, false);
    }

    /** @param force rescan even if it was already scanned */
    @SuppressLint("QueryPermissionsNeeded")
    @SuppressWarnings("deprecation")
    public static synchronized void discover(Context context, boolean force) {
        if (sDiscovered && !force) return;
        sDiscovered = true;
        sPlugins.clear();

        PackageManager pm = context.getPackageManager();
        List<ResolveInfo> activities;
        try {
            activities = pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN), PACKAGE_FLAGS);
        } catch (Exception e) {
            Log.e(TAG, "Failed to query installed apps for renderer plugins", e);
            return;
        }

        Set<String> seenPackages = new HashSet<>();
        for (ResolveInfo resolveInfo : activities) {
            if (resolveInfo.activityInfo == null) continue;
            ApplicationInfo info = resolveInfo.activityInfo.applicationInfo;
            if (info == null || !seenPackages.add(info.packageName)) continue;
            try {
                RendererPlugin plugin = parseApkPlugin(context, info);
                if (plugin != null) {
                    sPlugins.add(plugin);
                    Log.i(TAG, "Renderer plugin found: " + plugin.displayName
                            + " (" + plugin.id + " - " + plugin.packageName + ")");
                }
            } catch (Exception e) {
                Log.w(TAG, "Failed to parse renderer plugin " + info.packageName, e);
            }
        }
    }

    @Nullable
    private static RendererPlugin parseApkPlugin(Context context, ApplicationInfo info) {
        if ((info.flags & ApplicationInfo.FLAG_SYSTEM) != 0) return null;
        Bundle metaData = info.metaData;
        if (metaData == null) return null;
        if (!metaData.getBoolean("fclPlugin", false)
                && !metaData.getBoolean("zalithRendererPlugin", false)) return null;

        String rendererString = metaData.getString("renderer");
        String des = metaData.getString("des");
        String pojavEnvString = metaData.getString("pojavEnv");
        if (rendererString == null || des == null || pojavEnvString == null) return null;

        String nativeLibraryDir = info.nativeLibraryDir;
        String[] renderer = rendererString.split(":");
        if (renderer.length < 3) {
            Log.w(TAG, info.packageName + ": malformed renderer meta-data: " + rendererString);
            return null;
        }

        String rendererId = renderer[0];
        Map<String, String> env = new LinkedHashMap<>();
        List<String> dlopenList = new ArrayList<>();
        for (String envString : pojavEnvString.split(":")) {
            int eq = envString.indexOf('=');
            if (eq <= 0) continue;
            String key = envString.substring(0, eq);
            String value = envString.substring(eq + 1);
            switch (key) {
                case "POJAV_RENDERER":
                    rendererId = value;
                    break;
                case "DLOPEN":
                    for (String lib : value.split(",")) {
                        if (!lib.isEmpty()) dlopenList.add(lib);
                    }
                    break;
                case "LIB_MESA_NAME":
                case "MESA_LIBRARY":
                    env.put(key, nativeLibraryDir + "/" + value);
                    break;
                default:
                    env.put(key, value);
            }
        }

        String glName = renderer[1];
        String eglName = renderer[2];
        if (eglName.startsWith("/")) eglName = nativeLibraryDir + eglName;

        // Don't offer a renderer whose library isn't there, it would only fail at launch
        if (!new File(nativeLibraryDir, glName).exists()) {
            Log.w(TAG, info.packageName + ": library " + glName + " not found in " + nativeLibraryDir);
            return null;
        }

        CharSequence label;
        try {
            label = context.getPackageManager().getApplicationLabel(info);
        } catch (Exception e) {
            label = info.packageName;
        }
        String displayName = des + " (" + context.getString(R.string.setting_renderer_from_plugins, label) + ")";

        return new RendererPlugin(rendererId, displayName, info.packageName,
                glName, eglName, nativeLibraryDir,
                Collections.unmodifiableMap(env), Collections.unmodifiableList(dlopenList));
    }

    /** @return all the renderer plugins that were found (never null) */
    public static synchronized List<RendererPlugin> getPlugins() {
        return new ArrayList<>(sPlugins);
    }

    /** @return the plugin for a renderer key as stored in preferences, or null if it isn't a plugin */
    @Nullable
    public static synchronized RendererPlugin getPluginByKey(@Nullable String key) {
        if (key == null || !key.startsWith(RendererPlugin.KEY_PREFIX)) return null;
        for (RendererPlugin plugin : sPlugins) {
            if (plugin.getKey().equals(key)) return plugin;
        }
        return null;
    }

    /** @return the plugin behind the currently selected renderer (Tools.LOCAL_RENDERER), or null */
    @Nullable
    public static RendererPlugin getSelectedPlugin() {
        return getPluginByKey(Tools.LOCAL_RENDERER);
    }
}
