package com.yara.fittrack

import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel
import java.util.TimeZone
import android.content.pm.ApplicationInfo
import android.content.Intent

class MainActivity : FlutterActivity() {
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, "fittrack/device")
            .setMethodCallHandler { call, result ->
                try {
                    when (call.method) {
                        "timeZone" -> result.success(TimeZone.getDefault().id)
                        "consumeReminderTap" -> {
                            val opened = intent.getBooleanExtra("workoutReminder", false)
                            intent.removeExtra("workoutReminder")
                            result.success(opened)
                        }
                        "reminderAccount" -> {
                            DailyReminderReceiver.keepAccount(this, call.arguments as String?)
                            result.success(null)
                        }
                        "setDailyReminder" -> {
                            DailyReminderReceiver.update(this, call.arguments as Map<*, *>)
                            result.success(null)
                        }
                        "debugReminder" -> {
                            if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
                                DailyReminderReceiver.accelerate(this)
                                result.success(null)
                            } else {
                                result.notImplemented()
                            }
                        }
                        else -> result.notImplemented()
                    }
                } catch (e: Exception) {
                    result.error("device_operation", e.message, null)
                }
            }
    }
}
