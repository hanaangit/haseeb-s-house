package com.example.ui

import android.app.ActivityManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AgedParchment
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.BoneParchment
import com.example.ui.theme.ManorVoid
import com.example.ui.theme.OxidizedIronBorder
import com.example.ui.theme.RivetBronze
import com.example.ui.theme.WaxSealCrimson
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CrashReportHelper {
    private const val TAG = "CrashReportHelper"
    private const val PREFS_NAME = "haseeb_crash_log"
    private const val KEY_REPORT = "last_crash_report"
    private const val MAX_REPORT_CHARS = 3800

    @Volatile
    private var installed = false

    @Volatile
    private var appContext: Context? = null

    fun install(context: Context) {
        appContext = context.applicationContext
        if (installed) return
        synchronized(this) {
            if (installed) return
            installed = true
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                try {
                    appContext?.let { saveReport(it, "UNCAUGHT [${thread.name}]", throwable) }
                } catch (_: Throwable) {
                    // Never mask the original crash
                }
                previous?.uncaughtException(thread, throwable)
            }
        }
    }

    fun recordDiagnosticError(context: Context?, tag: String, throwable: Throwable) {
        Log.e(TAG, "$tag: ${throwable.message}", throwable)
        val ctx = context?.applicationContext ?: appContext ?: return
        runCatching {
            saveReport(ctx, tag, throwable)
        }
    }

    private fun saveReport(context: Context, label: String, throwable: Throwable) {
        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        val ramMb = runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val mi = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(mi)
            mi.totalMem / (1024L * 1024L)
        }.getOrDefault(-1L)
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        val header = buildString {
            appendLine("Time: $stamp")
            appendLine("Type: $label")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (SDK ${Build.VERSION.SDK_INT})")
            appendLine("RAM: ${ramMb} MB | Cores: ${Runtime.getRuntime().availableProcessors()}")
            appendLine("Error: ${throwable.javaClass.name}: ${throwable.message}")
            appendLine("---")
        }
        val full = (header + sw.toString()).take(MAX_REPORT_CHARS)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_REPORT, full)
            .commit()
    }

    fun loadPendingReport(context: Context): String? {
        return runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_REPORT, null)
                ?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    fun clearPendingReport(context: Context) {
        runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .remove(KEY_REPORT)
                .apply()
        }
    }
}

@Composable
fun CrashReportOverlay(
    report: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(ManorVoid.copy(alpha = 0.88f))
            .padding(20.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color(0xFF171112),
            border = BorderStroke(1.5.dp, OxidizedIronBorder),
            modifier = Modifier
                .widthIn(max = 580.dp)
                .fillMaxWidth()
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(18.dp)
            ) {
                Text(
                    text = "PREVIOUS CRASH REPORT",
                    style = MaterialTheme.typography.titleMedium,
                    color = AmberGlow
                )
                Text(
                    text = "The game saved details from the last crash. Copy this report to help diagnose the exact cause.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AgedParchment
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFF0C090A),
                    border = BorderStroke(1.dp, OxidizedIronBorder.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 80.dp, max = 180.dp)
                ) {
                    Text(
                        text = report,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            lineHeight = 13.sp
                        ),
                        color = BoneParchment,
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(10.dp)
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    ForgedActionButton(
                        onClick = {
                            runCatching {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("Crash Report", report))
                                Toast.makeText(context, "Crash report copied", Toast.LENGTH_SHORT).show()
                            }
                        },
                        containerColor = Color(0xFF2B2021),
                        borderColor = RivetBronze,
                        minHeight = 48.dp,
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("copy_crash_report_button")
                    ) {
                        Text("COPY REPORT", style = MaterialTheme.typography.labelLarge)
                    }
                    Spacer(Modifier.width(10.dp))
                    ForgedActionButton(
                        onClick = onDismiss,
                        containerColor = WaxSealCrimson,
                        borderColor = RivetBronze,
                        minHeight = 48.dp,
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("dismiss_crash_report_button")
                    ) {
                        Text("DISMISS", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}
