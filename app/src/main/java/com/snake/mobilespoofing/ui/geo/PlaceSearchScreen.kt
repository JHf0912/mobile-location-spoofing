package com.snake.mobilespoofing.ui.geo

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.snake.mobilespoofing.R
import com.snake.mobilespoofing.core.model.FavoriteItem
import com.snake.mobilespoofing.core.model.GeoPoint
import com.snake.mobilespoofing.ui.map.AMapConsent
import com.snake.mobilespoofing.ui.map.AMapPrivacy
import com.snake.mobilespoofing.ui.theme.AppRadius
import com.snake.mobilespoofing.ui.theme.AppSpacing
import com.snake.mobilespoofing.ui.theme.appColors
import kotlinx.coroutines.delay
import kotlin.coroutines.cancellation.CancellationException

/**
 * Full-screen detailed place search.
 *
 * Search is debounced 300 ms so typing does not fire one AMap request per character. The screen
 * owns only presentation state; the caller supplies the search function (online AMap + offline
 * fallback) and applies the picked hit. Recent searches are stored by [PlaceSearchHistory].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlaceSearchScreen(
    search: suspend (String, Int) -> PlaceSearchOutcome,
    history: PlaceSearchHistory,
    currentPoint: GeoPoint?,
    onPick: (PlaceHit) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    initialQuery: String = "",
    favorites: List<FavoriteItem> = emptyList(),
    onToggleFavorite: (PlaceHit) -> Unit = {},
) {
    val colors = MaterialTheme.appColors
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf(initialQuery) }
    var outcome by remember { mutableStateOf<PlaceSearchOutcome?>(null) }
    var loading by remember { mutableStateOf(false) }
    var searchedTerm by remember { mutableStateOf("") }
    var retryToken by remember { mutableStateOf(0) }
    var recents by remember { mutableStateOf(history.load()) }
    var agreed by remember { mutableStateOf(AMapPrivacy.isAgreed(context)) }
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val errorMessage = stringResource(R.string.place_search_error)

    BackHandler(onBack = onClose)
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    fun commitRecent(term: String) {
        if (term.isNotBlank()) recents = history.add(term)
    }

    LaunchedEffect(query, retryToken, agreed) {
        if (!agreed) {
            outcome = null
            loading = false
            searchedTerm = ""
            return@LaunchedEffect
        }
        val term = query.trim()
        if (term.isEmpty()) {
            outcome = null
            loading = false
            searchedTerm = ""
            return@LaunchedEffect
        }
        loading = true
        delay(300)
        outcome = try {
            search(term, 20)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            PlaceSearchOutcome(emptyList(), PlaceSearchSource.ONLINE, errorMessage)
        }
        searchedTerm = term
        loading = false
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = colors.background,
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(
                        start = AppSpacing.xs,
                        end = AppSpacing.lg,
                        top = AppSpacing.md,
                        bottom = AppSpacing.sm,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                        tint = colors.ink,
                    )
                }
                SearchField(
                    query = query,
                    onQueryChange = { query = it },
                    focusRequester = focusRequester,
                    onSubmit = {
                        commitRecent(query)
                        focusManager.clearFocus()
                    },
                    onClear = {
                        query = ""
                        focusRequester.requestFocus()
                    },
                    modifier = Modifier.weight(1f),
                )
            }

            if (!agreed) {
                AMapConsent(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.lg),
                    onAgree = {
                        AMapPrivacy.agree(context)
                        agreed = true
                    },
                )
            } else {
                Content(
                    query = query,
                    loading = loading,
                    outcome = outcome,
                    currentPoint = currentPoint,
                    favorites = favorites,
                    onToggleFavorite = onToggleFavorite,
                    recents = recents,
                    onRecentClick = { term ->
                        query = term
                        commitRecent(term)
                        focusRequester.requestFocus()
                    },
                    onPick = { hit ->
                        commitRecent(searchedTerm.ifBlank { query })
                        onPick(hit)
                    },
                    onRetry = { retryToken += 1 },
                )
            }
        }
    }
}

@Composable
private fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    focusRequester: FocusRequester,
    onSubmit: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.appColors
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier.focusRequester(focusRequester),
        leadingIcon = {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = null,
                tint = colors.muted,
                modifier = Modifier.size(20.dp),
            )
        },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = onClear) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.action_close),
                        tint = colors.muted,
                    )
                }
            }
        },
        placeholder = {
            Text(
                text = stringResource(R.string.place_search_hint),
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        singleLine = true,
        shape = RoundedCornerShape(AppRadius.chip),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = colors.surface,
            unfocusedContainerColor = colors.surface,
            focusedBorderColor = colors.accentCyan,
            unfocusedBorderColor = colors.hairline,
            focusedTextColor = colors.ink,
            unfocusedTextColor = colors.ink,
            focusedPlaceholderColor = colors.muted,
            unfocusedPlaceholderColor = colors.muted,
            cursorColor = colors.accentCyan,
        ),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Content(
    query: String,
    loading: Boolean,
    outcome: PlaceSearchOutcome?,
    currentPoint: GeoPoint?,
    favorites: List<FavoriteItem>,
    onToggleFavorite: (PlaceHit) -> Unit,
    recents: List<String>,
    onRecentClick: (String) -> Unit,
    onPick: (PlaceHit) -> Unit,
    onRetry: () -> Unit,
) {
    val colors = MaterialTheme.appColors
    val trimmed = query.trim()

    when {
        trimmed.isEmpty() -> EmptyPrompt(recents = recents, onRecentClick = onRecentClick)

        loading -> Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = AppSpacing.xxl),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(modifier = Modifier.size(22.dp))
            Text(
                text = stringResource(R.string.geo_search_loading),
                modifier = Modifier.padding(start = AppSpacing.sm),
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
            )
        }

        outcome == null -> Unit

        outcome.hits.isEmpty() -> Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.xl, vertical = AppSpacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        ) {
            Text(
                text = outcome.message ?: stringResource(R.string.geo_search_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.muted,
            )
            TextButton(onClick = onRetry) {
                Text(
                    text = stringResource(R.string.place_search_retry),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.accentCyan,
                )
            }
        }

        else -> LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = AppSpacing.xl,
                end = AppSpacing.xl,
                top = AppSpacing.sm,
                bottom = AppSpacing.huge,
            ),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        ) {
            item(key = "source-badge") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                ) {
                    SourceBadge(outcome.source)
                    outcome.message?.let { note ->
                        Text(
                            text = note,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.muted,
                        )
                    }
                }
            }
            items(outcome.hits) { hit ->
                val isFavorite = PlaceFavoriteMatcher.findFavorite(hit, favorites) != null
                PlaceResultCard(
                    hit = hit,
                    distanceMeters = hit.distanceMeters ?: distanceMetersFrom(currentPoint, hit),
                    isFavorite = isFavorite,
                    onToggleFavorite = { onToggleFavorite(hit) },
                    onClick = { onPick(hit) },
                )
            }
        }
    }
}

@Composable
private fun EmptyPrompt(
    recents: List<String>,
    onRecentClick: (String) -> Unit,
) {
    val colors = MaterialTheme.appColors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.xl, vertical = AppSpacing.xl),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
    ) {
        Text(
            text = stringResource(R.string.place_search_prompt),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.muted,
        )
        if (recents.isNotEmpty()) {
            Text(
                text = stringResource(R.string.place_search_recent),
                style = MaterialTheme.typography.labelSmall,
                color = colors.muted,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            ) {
                recents.forEach { term ->
                    RecentChip(text = term, onClick = { onRecentClick(term) })
                }
            }
        }
    }
}

@Composable
private fun RecentChip(text: String, onClick: () -> Unit) {
    val colors = MaterialTheme.appColors
    val shape = RoundedCornerShape(AppRadius.chip)
    Surface(
        modifier = Modifier.clickable(role = Role.Button, onClick = onClick),
        shape = shape,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.hairline),
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = 8.dp),
            style = MaterialTheme.typography.labelMedium,
            color = colors.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SourceBadge(source: PlaceSearchSource) {
    val colors = MaterialTheme.appColors
    Surface(
        shape = RoundedCornerShape(AppRadius.chip),
        color = if (source == PlaceSearchSource.ONLINE) colors.cyanSoft else colors.surfaceMuted,
    ) {
        Text(
            text = stringResource(
                if (source == PlaceSearchSource.ONLINE) {
                    R.string.place_search_source_online
                } else {
                    R.string.place_search_source_offline
                },
            ),
            modifier = Modifier.padding(horizontal = AppSpacing.sm, vertical = 2.dp),
            style = MaterialTheme.typography.labelSmall,
            color = colors.ink,
        )
    }
}

@Composable
private fun PlaceResultCard(
    hit: PlaceHit,
    distanceMeters: Double?,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.appColors
    val distanceText = distanceMeters
        ?.takeIf { it.isFinite() && it >= 0.0 }
        ?.let { stringResource(R.string.place_search_distance, formatDistanceMeters(it)) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(role = Role.Button, onClick = onClick),
        shape = RoundedCornerShape(AppRadius.control),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.hairline),
    ) {
        Row(
            modifier = Modifier.padding(
                start = AppSpacing.md,
                end = AppSpacing.md,
                top = AppSpacing.sm,
                bottom = AppSpacing.sm,
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(shape = CircleShape, color = colors.cyanSoft) {
                Box(
                    modifier = Modifier.padding(AppSpacing.sm),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.Place,
                        contentDescription = null,
                        tint = colors.accentCyan,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Spacer(Modifier.width(AppSpacing.md))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = hit.name.ifBlank { hit.address },
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (hit.address.isNotBlank() && hit.address != hit.name) {
                    Text(
                        text = hit.address,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (distanceText != null) {
                    Text(
                        text = distanceText,
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = colors.muted,
                    )
                }
            }
            Spacer(Modifier.width(AppSpacing.sm))
            IconButton(onClick = onToggleFavorite) {
                Icon(
                    imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    contentDescription = stringResource(
                        if (isFavorite) R.string.place_search_favorite_remove else R.string.place_search_favorite_add,
                    ),
                    tint = if (isFavorite) colors.danger else colors.muted,
                )
            }
            Text(
                text = stringResource(R.string.place_search_choose),
                style = MaterialTheme.typography.labelMedium,
                color = colors.accentCyan,
            )
        }
    }
}
