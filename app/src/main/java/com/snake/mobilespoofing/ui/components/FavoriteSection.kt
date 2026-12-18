package com.snake.mobilespoofing.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.snake.mobilespoofing.R
import com.snake.mobilespoofing.core.model.FavoriteItem
import com.snake.mobilespoofing.ui.formatPoint
import com.snake.mobilespoofing.ui.theme.AppRadius
import com.snake.mobilespoofing.ui.theme.AppSize
import com.snake.mobilespoofing.ui.theme.AppSpacing
import com.snake.mobilespoofing.ui.theme.appColors

/**
 * Favorites with optional groups and a local search box.
 *
 * [onSave] receives the trimmed group too; an empty group means "ungrouped". The group text field
 * keeps its value after a save so the user can add several points to the same group in a row.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FavoriteSection(
    favorites: List<FavoriteItem>,
    favoriteName: String,
    onFavoriteNameChange: (String) -> Unit,
    canSave: Boolean,
    onSave: (String, String) -> Unit,
    onPick: (FavoriteItem) -> Unit,
    onDelete: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.appColors
    val unnamed = stringResource(R.string.favorite_unnamed)
    var groupName by rememberSaveable { mutableStateOf("") }
    var query by rememberSaveable { mutableStateOf("") }
    var selectedGroup by rememberSaveable { mutableStateOf("") }

    val groups = remember(favorites) {
        favorites.map { it.groupName.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .sorted()
    }
    val activeGroup = selectedGroup.takeIf { groups.contains(it) }.orEmpty()
    val visible = remember(favorites, query, activeGroup) {
        val term = query.trim()
        favorites.filter { item ->
            val inGroup = activeGroup.isEmpty() || item.groupName.trim() == activeGroup
            val inQuery = term.isEmpty() || item.name.contains(term, ignoreCase = true) ||
                item.groupName.contains(term, ignoreCase = true)
            inGroup && inQuery
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = favoriteName,
                onValueChange = onFavoriteNameChange,
                modifier = Modifier.weight(1f),
                placeholder = {
                    Text(
                        text = stringResource(R.string.favorite_name_hint),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(AppRadius.chip),
                colors = fieldColors(colors.surface, colors.accentCyan, colors.hairline, colors.ink, colors.muted),
            )
            Button(
                onClick = { onSave(favoriteName.ifBlank { unnamed }, groupName.trim()) },
                enabled = canSave,
                modifier = Modifier.height(AppSize.primaryButton),
                shape = RoundedCornerShape(AppRadius.chip),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primary,
                    contentColor = colors.onPrimary,
                    disabledContainerColor = colors.surfaceMuted,
                    disabledContentColor = colors.muted,
                ),
            ) {
                Text(
                    text = stringResource(R.string.favorite_save),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }

        OutlinedTextField(
            value = groupName,
            onValueChange = { groupName = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = {
                Text(
                    text = stringResource(R.string.favorite_group_hint),
                    style = MaterialTheme.typography.bodySmall,
                )
            },
            singleLine = true,
            shape = RoundedCornerShape(AppRadius.chip),
            colors = fieldColors(colors.surface, colors.accentCyan, colors.hairline, colors.ink, colors.muted),
        )

        if (favorites.isNotEmpty()) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = colors.muted,
                        modifier = Modifier.size(18.dp),
                    )
                },
                placeholder = {
                    Text(
                        text = stringResource(R.string.favorite_search_hint),
                        style = MaterialTheme.typography.bodySmall,
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(AppRadius.chip),
                colors = fieldColors(colors.surface, colors.accentCyan, colors.hairline, colors.ink, colors.muted),
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            ) {
                GroupChip(
                    label = stringResource(R.string.favorite_group_all),
                    selected = activeGroup.isEmpty(),
                    onClick = { selectedGroup = "" },
                )
                groups.forEach { group ->
                    GroupChip(
                        label = group,
                        selected = activeGroup == group,
                        onClick = { selectedGroup = group },
                    )
                }
            }
        }

        if (favorites.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(AppRadius.control),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.hairline),
            ) {
                Text(
                    text = stringResource(R.string.favorites_empty),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xl),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                    textAlign = TextAlign.Center,
                )
            }
        } else if (visible.isEmpty()) {
            Text(
                text = stringResource(R.string.favorite_search_empty),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
                textAlign = TextAlign.Center,
            )
        } else {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(AppRadius.control),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.hairline),
            ) {
                Column {
                    visible.forEachIndexed { index, item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(role = Role.Button) { onPick(item) }
                                .padding(start = AppSpacing.lg, end = 4.dp, top = 10.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Place,
                                contentDescription = null,
                                tint = colors.accentCyan,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(AppSpacing.md))
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = item.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                                ) {
                                    Text(
                                        text = formatPoint(item.point.latitude, item.point.longitude),
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFeatureSettings = "tnum",
                                        ),
                                        color = colors.muted,
                                    )
                                    val group = item.groupName.trim()
                                    if (group.isNotEmpty()) {
                                        Text(
                                            text = group,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.accentCyan,
                                        )
                                    }
                                }
                            }
                            IconButton(onClick = { onDelete(item.id) }) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = stringResource(R.string.favorite_delete),
                                    tint = colors.muted,
                                )
                            }
                        }
                        if (index < visible.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 48.dp),
                                color = colors.hairline,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.appColors
    val shape = RoundedCornerShape(AppRadius.chip)
    androidx.compose.foundation.layout.Box(
        modifier = Modifier
            .heightIn(min = 36.dp)
            .background(if (selected) colors.cyanSoft else colors.surface, shape)
            .border(1.dp, if (selected) colors.accentCyan else colors.hairline, shape)
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .padding(horizontal = AppSpacing.md),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) colors.ink else colors.muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun fieldColors(
    container: androidx.compose.ui.graphics.Color,
    focusBorder: androidx.compose.ui.graphics.Color,
    unfocusBorder: androidx.compose.ui.graphics.Color,
    text: androidx.compose.ui.graphics.Color,
    placeholder: androidx.compose.ui.graphics.Color,
) = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = container,
    unfocusedContainerColor = container,
    focusedBorderColor = focusBorder,
    unfocusedBorderColor = unfocusBorder,
    focusedTextColor = text,
    unfocusedTextColor = text,
    focusedPlaceholderColor = placeholder,
    unfocusedPlaceholderColor = placeholder,
    cursorColor = focusBorder,
)
