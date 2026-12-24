package app.amessage.android.core.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.amessage.android.core.common.PhoneUtils
import app.amessage.android.domain.models.MessageSource
import kotlin.math.abs

/**
 * Curated Charcoal & Dark Cherry editorial avatar palette.
 * Zero navy, zero neon — calm, warm, distinguished tones.
 */
private val AvatarPalettesLight: List<Pair<Color, Color>> = listOf(
    Color(0xFFF3DDE3) to Color(0xFF7A1833), // Soft Cherry
    Color(0xFFECE6E0) to Color(0xFF5A4535), // Warm Taupe
    Color(0xFFE2ECE6) to Color(0xFF285842), // Muted Sage
    Color(0xFFEAE3EC) to Color(0xFF5C385E), // Dusk Plum
    Color(0xFFF3E8D9) to Color(0xFF7A4E16), // Warm Amber
    Color(0xFFE6E6EA) to Color(0xFF3E3E46), // Soft Charcoal
    Color(0xFFF1E0DC) to Color(0xFF7C3227), // Clay Terracotta
    Color(0xFFE5EAE6) to Color(0xFF3A4F42)  // Moss Stone
)

private val AvatarPalettesDark: List<Pair<Color, Color>> = listOf(
    Color(0xFF421925) to Color(0xFFF2CCD7),
    Color(0xFF352C25) to Color(0xFFE2D4C8),
    Color(0xFF1F342A) to Color(0xFFB7D9C8),
    Color(0xFF352238) to Color(0xFFDCC6E0),
    Color(0xFF3A2C19) to Color(0xFFEBD0A4),
    Color(0xFF2E2E34) to Color(0xFFD5D5DC),
    Color(0xFF3B221F) to Color(0xFFEBC6BF),
    Color(0xFF243029) to Color(0xFFC2D4C8)
)

@Composable
fun InitialsAvatar(
    label: String,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    accent: Boolean = false
) {
    val isDark = MaterialTheme.colorScheme.background.red < 0.2f
    val (bg, fg) = remember(label, accent, isDark) {
        if (accent) {
            if (isDark) Color(0xFF4A1827) to Color(0xFFF7D5DF)
            else Color(0xFF8F1D3D) to Color(0xFFFFFFFF)
        } else {
            val palette = if (isDark) AvatarPalettesDark else AvatarPalettesLight
            palette[abs(label.hashCode()) % palette.size]
        }
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(
                if (accent && !isDark) Brush.linearGradient(listOf(Color(0xFF961F40), Color(0xFF6E142D)))
                else Brush.linearGradient(listOf(bg, bg))
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = PhoneUtils.initialsFor(label),
            style = MaterialTheme.typography.titleSmall.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = (size.value * 0.34f).sp,
                letterSpacing = 0.2.sp
            ),
            color = fg,
            maxLines = 1
        )
    }
}

/**
 * Modern One UI 7 / iOS 18 rounded-square tinted icon badge for Settings & list rows.
 */
@Composable
fun TintedIconBadge(
    icon: ImageVector,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    size: Dp = 36.dp
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(11.dp))
            .background(containerColor),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(size * 0.56f)
        )
    }
}

/**
 * Borderless tonal rounded container (zero 2016 wireframe strokes!).
 */
@Composable
fun EditorialCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    if (onClick != null) {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = AMessageTheme.semantic.elevatedSurface,
            tonalElevation = 0.dp,
            onClick = onClick
        ) {
            content()
        }
    } else {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = AMessageTheme.semantic.elevatedSurface,
            tonalElevation = 0.dp
        ) {
            content()
        }
    }
}

@Composable
fun SourceBadge(
    source: MessageSource,
    modifier: Modifier = Modifier
) {
    val label = when (source) {
        MessageSource.SMS -> "SMS"
        MessageSource.MMS -> "MMS"
        MessageSource.EMAIL -> "Email"
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = AMessageTheme.semantic.mutedText,
            maxLines = 1
        )
    }
}

@Composable
fun SubtleTagPill(
    label: String,
    color: Color = MaterialTheme.colorScheme.surfaceContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = color
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun EmptyStatePanel(
    icon: ImageVector,
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(68.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(30.dp)
            )
        }
        Spacer(modifier = Modifier.height(18.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        if (description.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = AMessageTheme.semantic.mutedText,
                textAlign = TextAlign.Center
            )
        }
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.height(22.dp))
            Button(
                onClick = onAction,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier.height(48.dp)
            ) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = title.uppercase(),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        style = MaterialTheme.typography.labelMedium.copy(
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.6.sp
        ),
        color = AMessageTheme.semantic.mutedText
    )
}

@Composable
fun UnreadCountBadge(
    count: Int,
    modifier: Modifier = Modifier
) {
    if (count <= 0) return
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primary
    ) {
        Text(
            text = if (count > 99) "99+" else count.toString(),
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = Color.White,
            maxLines = 1
        )
    }
}

@Composable
fun InlineStatusBanner(
    icon: ImageVector,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    isWarning: Boolean = false
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = if (isWarning) AMessageTheme.semantic.warningContainer else AMessageTheme.semantic.elevatedSurface
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TintedIconBadge(
                    icon = icon,
                    containerColor = if (isWarning) AMessageTheme.semantic.warning.copy(alpha = 0.14f) else MaterialTheme.colorScheme.primaryContainer,
                    iconTint = if (isWarning) AMessageTheme.semantic.warning else MaterialTheme.colorScheme.primary,
                    size = 38.dp
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (body.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = body,
                            style = MaterialTheme.typography.bodySmall,
                            color = AMessageTheme.semantic.mutedText
                        )
                    }
                }
            }
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = onAction,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.height(44.dp)
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}
