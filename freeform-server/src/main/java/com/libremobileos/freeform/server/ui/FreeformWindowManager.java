package com.libremobileos.freeform.server.ui;

import static com.libremobileos.freeform.server.Debug.dlog;

import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.os.Handler;
import android.util.ArrayMap;
import android.util.Slog;

import java.util.HashMap;
import java.util.UUID;

public class FreeformWindowManager {
    private static final HashMap<String, FreeformWindow> freeformWindows = new HashMap<>(4);
    private static final String TAG = "FreeformWindowManager";

    public static void addWindow(
            Handler handler, Context context,
            String packageName, String activityName, int userId, int taskId,
            PendingIntent pendingIntent, int width, int height, int densityDpi) {
        addWindow(handler, context, packageName, activityName, userId, taskId, pendingIntent, width, height, densityDpi, UUID.randomUUID().toString());
    }

    public static synchronized boolean addWindow(
            Handler handler, Context context,
            String packageName, String activityName, int userId, int taskId,
            PendingIntent pendingIntent, int width, int height, int densityDpi, String instanceId) {
        AppConfig appConfig = new AppConfig(packageName, activityName, pendingIntent, userId, taskId);
        FreeformConfig freeformConfig = new FreeformConfig(width, height, densityDpi);
        FreeformWindow window = new FreeformWindow(handler, context, appConfig, freeformConfig, instanceId);
        dlog(TAG, "addWindow: " + packageName + "/" + activityName + ", freeformId=" + window.getFreeformId()
                + ", existing freeformWindows=" + freeformWindows);
        if (freeformWindows.containsKey(instanceId)) return false;
        // Register before asynchronous initialization so destroy() can never race
        // ahead of insertion and leave a dead window in the registry.
        freeformWindows.put(instanceId, window);
        window.initialize();
        return true;
    }

    /**
     * @param freeformId packageName,activityName,userId
     */
    public static synchronized void removeWindow(String freeformId, Boolean close) {
        FreeformWindow removedWindow = freeformWindows.remove(freeformId);
        if (removedWindow == null) {
            // Backward compatibility with the original package/activity/user key.
            for (String key : new java.util.ArrayList<>(freeformWindows.keySet())) {
                FreeformWindow candidate = freeformWindows.get(key);
                if (candidate != null && candidate.getFreeformId().equals(freeformId)) {
                    removedWindow = freeformWindows.remove(key);
                    break;
                }
            }
        }
        if (close && removedWindow != null) removedWindow.close();
    }

    public static synchronized FreeformWindow getWindow(String instanceId) {
        return freeformWindows.get(instanceId);
    }

    public static synchronized void removeWindow(String freeformId) {
        removeWindow(freeformId, false /*close*/);
    }
}
