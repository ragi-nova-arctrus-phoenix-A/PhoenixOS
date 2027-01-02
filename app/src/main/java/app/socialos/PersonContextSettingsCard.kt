package app.socialos

import androidx.compose.animation.animateContentSize

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.socialos.intelligence.PersonContextPreference

@Composable
fun PersonContextSettingsCard() {
    val context = LocalContext.current
    val preferences = remember(context) {
        context.getSharedPreferences("phoenixos_ai", Context.MODE_PRIVATE)
    }
    var enabled by remember {
        mutableStateOf(
            PersonContextPreference.decode(
                if (preferences.contains(PersonContextPreference.STORAGE_KEY)) {
                    preferences.getBoolean(PersonContextPreference.STORAGE_KEY, PersonContextPreference.DEFAULT_ENABLED)
                } else null
            )
        )
    }

    AuroraGlassSurface(
        modifier = Modifier.fillMaxWidth().animateContentSize(),
        contentPadding = PaddingValues(16.dp)
    ) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("Use People intelligence in Local AI", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Include up to six user-confirmed notes or evidence-backed observations when you prepare cross-chat context for a selected person.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = { value ->
                        enabled = value
                        preferences.edit().putBoolean(PersonContextPreference.STORAGE_KEY, value).apply()
                    }
                )
            }
            Text(
                "This affects only local reply-draft context. It does not send messages or upload profile information.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
