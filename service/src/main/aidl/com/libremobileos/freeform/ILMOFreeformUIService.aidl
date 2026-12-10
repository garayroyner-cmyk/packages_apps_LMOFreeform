package com.libremobileos.freeform;

import android.app.PendingIntent;
import android.graphics.Rect;
import android.content.ComponentName;
import android.view.InputEvent;
import android.view.Surface;
import android.os.IBinder;
import com.libremobileos.freeform.ILMOFreeformDisplayCallback;

/** {@hide} */
@PermissionManuallyEnforced
interface ILMOFreeformUIService {
    // start freeform in system
    void startAppInFreeform(String packageName, String activityName, int userId, int taskId,
                       in PendingIntent pendingIntent, int width, int height, int densityDpi) = 0;
    // remove freeform by freeformId: packageName,activityName,userId
    void removeFreeform(String freeformId) = 1;
    // create freeform in user
    void createFreeformInUser(String name, int width, int height, int densityDpi, float refreshRate,
                       long presentationDeadlineNanos, boolean secure, boolean ownContentOnly,
                       boolean shouldShowSystemDecorations, in Surface surface,
                       ILMOFreeformDisplayCallback callback) = 2;
    void resizeFreeform(IBinder appToken, int width, int height, int densityDpi) = 3;
    void releaseFreeform(IBinder appToken) = 4;
    boolean ping() = 5;
    // HyperFloat-compatible, instance-scoped controls. Existing transaction IDs remain unchanged.
    boolean startAppInFreeformWithId(String packageName, String activityName, int userId, int taskId,
                       in PendingIntent pendingIntent, int width, int height, int densityDpi, String instanceId) = 6;
    Rect getFreeformBounds(String instanceId) = 7;
    boolean setFreeformBounds(String instanceId, in Rect bounds) = 8;
    boolean removeFreeformInstance(String instanceId) = 9;
}
