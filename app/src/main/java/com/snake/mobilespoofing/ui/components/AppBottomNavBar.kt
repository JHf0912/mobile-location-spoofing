package com.snake.mobilespoofing.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.snake.mobilespoofing.R
import com.snake.mobilespoofing.ui.AppTab
import com.snake.mobilespoofing.ui.theme.appColors
import com.snake.mobilespoofing.ui.social.unreadBadge

/**
 * The bottom-tab shell's navigation bar: four equal Material3 tabs —
 * AI 助手 / 模拟定位 / 聊天 / 我的.
 *
 * Icons come from the already-declared material-icons-core artifact only (Star / Place / Person).
 * The visible label is also the icon's contentDescription, so TalkBack announces each tab.
 */
@Composable
fun AppBottomNavBar(
    selected: AppTab,
    onSelected: (AppTab) -> Unit,
    modifier: Modifier = Modifier,
    /** Total unread conversations; shown as a badge on the 聊天 tab (0 hides it). */
    chatUnreadCount: Int = 0,
) {
    val colors = MaterialTheme.appColors

    NavigationBar(modifier = modifier, containerColor = colors.surface) {
        AppTab.entries.forEach { tab ->
            val label = stringResource(tab.labelRes())
            val badgeCount = if (tab == AppTab.CHAT) chatUnreadCount else 0
            NavigationBarItem(
                selected = selected == tab,
                onClick = { onSelected(tab) },
                icon = {
                    if (badgeCount > 0) {
                        BadgedBox(
                            badge = {
                                Badge { Text(text = unreadBadge(badgeCount)) }
                            },
                        ) {
                            Icon(imageVector = tab.icon(), contentDescription = label)
                        }
                    } else {
                        Icon(imageVector = tab.icon(), contentDescription = label)
                    }
                },
                label = { Text(text = label, maxLines = 1) },
                alwaysShowLabel = true,
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = colors.ink,
                    selectedTextColor = colors.ink,
                    indicatorColor = colors.cyanSoft,
                    unselectedIconColor = colors.muted,
                    unselectedTextColor = colors.muted,
                ),
            )
        }
    }
}

private fun AppTab.labelRes(): Int = when (this) {
    AppTab.AI -> R.string.tab_ai
    AppTab.LOCATION -> R.string.tab_location
    AppTab.CHAT -> R.string.tab_chat
    AppTab.ME -> R.string.tab_me
}

private fun AppTab.icon(): ImageVector = when (this) {
    // The old top-bar AI entry used Star; keep the same icon for continuity.
    AppTab.AI -> Icons.Default.Star
    AppTab.LOCATION -> Icons.Default.Place
    AppTab.CHAT -> Icons.Default.Email
    AppTab.ME -> Icons.Default.Person
}
