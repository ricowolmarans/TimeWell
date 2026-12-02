package com.timewell.app.enforce

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.timewell.core.BlockCause
import java.text.DateFormat
import java.util.Date

/** Deliberately has no "5 more minutes", no unlock and no settings. The only action is going home. */
class BlockActivity : ComponentActivity() {
    companion object {
        const val EXTRA_PKG = "pkg"
        const val EXTRA_CAUSE = "cause"
        const val EXTRA_RESET_AT = "reset_at"
    }

    private fun goHome() {
        startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) { override fun handleOnBackPressed() = goHome() })
        val pkg = intent.getStringExtra(EXTRA_PKG).orEmpty()
        val cause = intent.getStringExtra(EXTRA_CAUSE)?.let { runCatching { BlockCause.valueOf(it) }.getOrNull() }
        val resetAt = intent.getLongExtra(EXTRA_RESET_AT, 0)
        val label = InstalledApps.label(this, pkg)
        val reason = when (cause) {
            BlockCause.SHARED_BUDGET -> "Your daily recreational budget is used up."
            BlockCause.APP_LIMIT -> "$label hit its daily limit."
            BlockCause.FOCUS_SESSION -> "A focus session is running."
            null -> "Blocked by your weekly commitment."
        }
        val reset = if (resetAt > 0) "Back at ${DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(resetAt))}." else ""
        setContent {
            Column(
                Modifier.fillMaxSize().background(Color(0xFF0A0F1E)).safeDrawingPadding().padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("LOCKED", color = Color(0xFFFBBF24), style = MaterialTheme.typography.headlineLarge)
                Spacer(Modifier.height(16.dp))
                Text("$label is unavailable", color = Color.White, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                Spacer(Modifier.height(8.dp))
                Text("$reason $reset", color = Color(0xFF9CA3AF), textAlign = TextAlign.Center)
                Spacer(Modifier.height(32.dp))
                Button(onClick = { goHome() }) { Text("Go home") }
            }
        }
    }
}
