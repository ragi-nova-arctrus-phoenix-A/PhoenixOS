package app.socialos

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import androidx.compose.material3.MaterialTheme

/**
 * Lightweight Aurora glass surface.
 *
 * Uses only cached Compose brushes, translucent fills and a thin outline.
 * It deliberately does not use blur, shaders, bitmap capture or continuous
 * animation, so it is safe as the default building block on 4 GB devices.
 */
@Composable
internal fun AuroraGlassSurface(
    modifier: Modifier = Modifier,
    shape: CornerBasedShape = RoundedCornerShape(24.dp),
    contentPadding: PaddingValues = PaddingValues(18.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val baseBrush = remember(scheme.surface, scheme.surfaceVariant) {
        Brush.linearGradient(
            listOf(
                scheme.surface.copy(alpha = 0.96f),
                scheme.surfaceVariant.copy(alpha = 0.88f),
                scheme.surface.copy(alpha = 0.94f)
            )
        )
    }
    val accentBrush = remember(scheme.primary, scheme.secondary, scheme.tertiary) {
        Brush.linearGradient(
            listOf(
                scheme.primary.copy(alpha = 0.055f),
                scheme.tertiary.copy(alpha = 0.025f),
                scheme.secondary.copy(alpha = 0.045f)
            )
        )
    }
    val outline = remember(scheme.outline) { scheme.outline.copy(alpha = 0.34f) }

    Column(
        modifier = modifier
            .clip(shape)
            .background(baseBrush, shape)
            .background(accentBrush, shape)
            .border(width = 1.dp, color = outline, shape = shape)
            .padding(contentPadding),
        content = content
    )
}
