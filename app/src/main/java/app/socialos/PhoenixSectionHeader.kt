package app.socialos

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

internal data class PhoenixSectionPresentation(
    val eyebrow: String,
    val title: String,
    val description: String
)

internal fun phoenixSectionPresentation(section: String): PhoenixSectionPresentation = when (section) {
    "People" -> PhoenixSectionPresentation(
        "PEOPLE & IDENTITIES",
        "Your people",
        "Manage profiles, confirm who appears in each imported conversation, and explore evidence-backed context."
    )
    "Relationship Map" -> PhoenixSectionPresentation(
        "CONFIRMED CONNECTIONS",
        "Relationship map",
        "Explore the connections you have explicitly confirmed. Suggestions never become relationships automatically."
    )
    "Conversations" -> PhoenixSectionPresentation(
        "PRIVATE ARCHIVE",
        "Conversation history",
        "Import and review supported exports stored on this device. Existing conversations remain in your archive."
    )
    "Communication Profile" -> PhoenixSectionPresentation(
        "WRITING IDENTITY",
        "Your communication profile",
        "Build a trusted writing baseline from messages you explicitly approve. A difference is a review cue, not proof of authorship."
    )
    "Settings" -> PhoenixSectionPresentation(
        "DEVICE & PRIVACY",
        "Settings",
        "Control your local model, appearance, storage maintenance and privacy preferences."
    )
    else -> PhoenixSectionPresentation(
        "PHOENIXOS",
        section,
        "Private tools for your conversations and relationships."
    )
}

@Composable
internal fun PhoenixSectionHeader(
    section: String,
    actionLabel: String? = null,
    onAction: () -> Unit = {}
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.68f),
        tonalElevation = 1.dp
    ) {
        AnimatedContent(
            targetState = section,
            transitionSpec = {
                (fadeIn(tween(180)) + slideInVertically(tween(180)) { it / 10 }) togetherWith
                    (fadeOut(tween(120)) + slideOutVertically(tween(120)) { -it / 10 })
            },
            label = "Phoenix section introduction"
        ) { targetSection ->
            val presentation = phoenixSectionPresentation(targetSection)
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Text(
                    presentation.eyebrow,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            presentation.title,
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            presentation.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (actionLabel != null && targetSection == section) {
                        OutlinedButton(onClick = onAction) { Text(actionLabel) }
                    }
                }
            }
        }
    }
}
