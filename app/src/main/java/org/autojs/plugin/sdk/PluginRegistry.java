package org.autojs.plugin.sdk;

import android.content.Context;
import android.util.Log;
import java.util.HashMap;

/* JADX INFO: loaded from: classes2.dex */
public abstract class PluginRegistry {
    private static final String LOG_TAG = "Plugin";
    private static final String NAME_DEFAULT = "::default";
    static final int VERSION = 2;
    private static HashMap<String, PluginLoader> sPluginLoaders = new HashMap<>();

    public void onAttached() {
    }

    public void onDetached() {
    }

    public static Plugin load(String str, Context context, Context context2, Object obj, Object obj2) {
        PluginLoader pluginLoader = sPluginLoaders.get(str);
        Log.i(LOG_TAG, "load: name = " + str + ", loader = " + pluginLoader);
        if (pluginLoader == null) {
            return null;
        }
        return pluginLoader.load(context, context2, obj, obj2);
    }

    public static Plugin loadDefault(Context context, Context context2, Object obj, Object obj2) {
        return load(NAME_DEFAULT, context, context2, obj, obj2);
    }

    public static void registerPlugin(String str, PluginLoader pluginLoader) {
        Log.i(LOG_TAG, "registerPlugin: name = " + str + ", loader = " + pluginLoader);
        sPluginLoaders.put(str, pluginLoader);
    }

    public static void registerDefaultPlugin(PluginLoader pluginLoader) {
        registerPlugin(NAME_DEFAULT, pluginLoader);
    }
}
