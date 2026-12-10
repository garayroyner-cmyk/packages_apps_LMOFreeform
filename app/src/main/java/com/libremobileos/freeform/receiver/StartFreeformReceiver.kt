package com.libremobileos.freeform.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.os.Bundle
import android.os.Process
import com.libremobileos.freeform.LMOFreeform
import com.libremobileos.freeform.LMOFreeformServiceManager
import com.libremobileos.freeform.utils.Debug
import com.libremobileos.freeform.utils.Logger
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

/**
 * System-UID broker for HyperFloat. Accept only root/system or the installed
 * HyperFloat package UID; window controls additionally require a random token.
 */
class StartFreeformReceiver : BroadcastReceiver() {
    private val logger = Logger(TAG)

    private data class Grant(val instanceId: String, val ownerUid: Int)
    companion object {
        private const val TAG = "StartFreeformReceiver"
        private const val HYPERFLOAT_PACKAGE = "com.hyperfloat"
        private const val ACTION = "com.libremobileos.freeform.START_FREEFORM"
        private const val ACTION_CONTROL = "com.libremobileos.freeform.HYPERFLOAT_CONTROL"
        private const val EXTRA_REQUEST_CONTROL = "hyperfloat_request_control"
        private const val EXTRA_CONTROL_TOKEN = "hyperfloat_control_token"
        private const val EXTRA_INSTANCE_ID = "hyperfloat_instance_id"
        private const val EXTRA_OPERATION = "hyperfloat_operation"
        private const val EXTRA_RESULT_OK = "hyperfloat_result_ok"
        private const val EXTRA_RESULT_BOUNDS = "hyperfloat_result_bounds"
        private const val INITIAL_MAX_WIDTH = 600
        private const val INITIAL_MAX_HEIGHT = 600
        private val grants = ConcurrentHashMap<String, Grant>()
    }

    private fun callerUid(): Int = sentFromUid

    private fun isTrustedCaller(context: Context, uid: Int): Boolean {
        if (uid == Process.ROOT_UID || uid == Process.SYSTEM_UID) return true
        // HyperFloat sends ordered broadcasts directly from its app process.
        // Resolve the real sender UID through PackageManager; never trust an
        // intent extra or caller-supplied package name as an identity claim.
        val packages = context.packageManager.getPackagesForUid(uid) ?: return false
        return packages.contains(HYPERFLOAT_PACKAGE)
    }

    private fun finish(result: Bundle) {
        setResultExtras(result)
        setResultCode(if (result.getBoolean(EXTRA_RESULT_OK, false)) 1 else 0)
    }

    override fun onReceive(context: Context, intent: Intent) {
        val uid = callerUid()
        if (!isTrustedCaller(context, uid)) {
            logger.w("Rejected untrusted caller uid=$uid action=${intent.action}")
            if (isOrderedBroadcast) finish(Bundle().apply { putBoolean(EXTRA_RESULT_OK, false) })
            return
        }

        when (intent.action) {
            ACTION -> handleStart(context, intent, uid)
            ACTION_CONTROL -> handleControl(intent, uid)
        }
    }

    private fun handleStart(context: Context, intent: Intent, uid: Int) {
        if (Debug.isDebug) logger.d("onReceive ${intent.extras}")
        val packageName = intent.getStringExtra("packageName")
        val activityName = intent.getStringExtra("activityName")
        val userId = intent.getIntExtra("userId", 0)
        val taskId = intent.getIntExtra("taskId", -1)
        if (packageName == null || activityName == null) {
            if (intent.getBooleanExtra(EXTRA_REQUEST_CONTROL, false))
                finish(Bundle().apply { putBoolean(EXTRA_RESULT_OK, false) })
            return
        }

        val sp = context.getSharedPreferences(LMOFreeform.CONFIG, Context.MODE_PRIVATE)
        val screenWidth = context.resources.displayMetrics.widthPixels
        val screenHeight = context.resources.displayMetrics.heightPixels
        val screenDensityDpi = context.resources.displayMetrics.densityDpi
        val freeformWidth = sp.getInt("freeform_width", (screenWidth * 0.6f).roundToInt())
            .coerceAtMost(INITIAL_MAX_WIDTH)
        val freeformHeight = sp.getInt("freeform_height", (screenHeight * 0.5f).roundToInt())
            .coerceAtMost(INITIAL_MAX_HEIGHT)
        val density = sp.getInt("freeform_dpi", screenDensityDpi)

        if (intent.getBooleanExtra(EXTRA_REQUEST_CONTROL, false)) {
            val instanceId = UUID.randomUUID().toString()
            val accepted = LMOFreeformServiceManager.createWindow(
                packageName, activityName, userId, taskId,
                freeformWidth, freeformHeight, density, instanceId
            )
            if (!accepted) {
                finish(Bundle().apply { putBoolean(EXTRA_RESULT_OK, false) })
                return
            }
            // The window is initialized asynchronously on the system handler.
            // Do not grant control until its actual native surface is attached.
            var ready = false
            var attempts = 0
            while (!ready && attempts < 40) {
                ready = LMOFreeformServiceManager.getWindowBounds(instanceId) != null
                if (!ready) {
                    try {
                        Thread.sleep(50)
                    } catch (_: InterruptedException) {
                        Thread.currentThread().interrupt()
                        break
                    }
                }
                attempts++
            }
            if (!ready) {
                LMOFreeformServiceManager.removeWindowInstance(instanceId)
                finish(Bundle().apply { putBoolean(EXTRA_RESULT_OK, false) })
                return
            }
            val token = UUID.randomUUID().toString()
            grants[token] = Grant(instanceId, uid)
            finish(Bundle().apply {
                putBoolean(EXTRA_RESULT_OK, true)
                putString(EXTRA_CONTROL_TOKEN, token)
                putString(EXTRA_INSTANCE_ID, instanceId)
            })
        } else {
            LMOFreeformServiceManager.createWindow(
                packageName, activityName, userId, taskId,
                freeformWidth, freeformHeight, density
            )
        }
    }

    private fun handleControl(intent: Intent, uid: Int) {
        val token = intent.getStringExtra(EXTRA_CONTROL_TOKEN)
        val grant = token?.let { grants[it] }
        if (grant == null || grant.ownerUid != uid) {
            finish(Bundle().apply { putBoolean(EXTRA_RESULT_OK, false) })
            return
        }

        val instanceId = grant.instanceId
        val result = Bundle()
        val ok = when (intent.getStringExtra(EXTRA_OPERATION)) {
            "bounds" -> {
                val bounds = LMOFreeformServiceManager.getWindowBounds(instanceId)
                if (bounds != null) {
                    result.putBundle(EXTRA_RESULT_BOUNDS, Bundle().apply {
                        putBoolean("exists", true)
                        putInt("x", bounds.left)
                        putInt("y", bounds.top)
                        putInt("width", bounds.width())
                        putInt("height", bounds.height())
                    })
                    true
                } else false
            }
            "setBounds" -> {
                val x = intent.getIntExtra("x", 0)
                val y = intent.getIntExtra("y", 0)
                val width = intent.getIntExtra("width", 0)
                val height = intent.getIntExtra("height", 0)
                width > 0 && height > 0 &&
                    LMOFreeformServiceManager.setWindowBounds(
                        instanceId, Rect(x, y, x + width, y + height)
                    )
            }
            "remove" -> {
                val removed = LMOFreeformServiceManager.removeWindowInstance(instanceId)
                if (removed) grants.remove(token)
                removed
            }
            else -> false
        }
        result.putBoolean(EXTRA_RESULT_OK, ok)
        finish(result)
    }
}
