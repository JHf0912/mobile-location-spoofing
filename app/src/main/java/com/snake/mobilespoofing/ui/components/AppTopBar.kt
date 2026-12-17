package com.snake.mobilespoofing.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.snake.mobilespoofing.R
import com.snake.mobilespoofing.core.model.SessionState
import com.snake.mobilespoofing.ui.theme.appColors

/**
 * A true backdrop blur needs the content drawn under the bar, which Compose does not expose below
 * API 31 through a simple modifier. A near-opaque surface plus a hairline gives the same quiet
 * "toolbar over content" feel and works on every supported API.
 *
 * The second row carries the course UI's top-level entry points: scenario library, run history and
 * the AI assistant. They are plain icon buttons whose content description is the destination name,
 * so TalkBack announces them.
 */
@Composable
fun AppTopBar(
    session: SessionState,
    modifier: Modifier = Modifier,
    onOpenScenarios: () -> Unit = {},
    onOpenHistory: () -> Unit = {},
    onOpenAi: () -> Unit = {},
) {
    val colors = MaterialTheme.appColors

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.background.copy(alpha = 0.96f))
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.ink,
                )
                Text(
                    text = stringResource(R.string.app_tagline),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                )
            }
            StatusPill(session)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.End,
        ) {
            TopBarNavButton(
                icon = Icons.AutoMirrored.Filled.List,
                label = stringResource(R.string.nav_scenarios),
                onClick = onOpenScenarios,
            )
            TopBarNavButton(
                icon = Icons.Default.DateRange,
                label = stringResource(R.string.nav_history),
                onClick = onOpenHistory,
            )
            TopBarNavButton(
                icon = Icons.Default.Star,
                label = stringResource(R.string.nav_ai),
                onClick = onOpenAi,
            )
        }
    }
    HorizontalDivider(color = colors.hairline)
}

/**
 * An icon-only navigation action. The destination name is the icon's content description, which
 * is what makes the three entry points usable with TalkBack.
 */
@Composable
private fun TopBarNavButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.appColors
    IconButton(onClick = onClick) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = colors.ink,
        )
    }
}
