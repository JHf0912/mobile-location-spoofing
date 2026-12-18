package com.snake.mobilespoofing.ui.map

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.snake.mobilespoofing.R
import com.snake.mobilespoofing.ui.theme.AppRadius
import com.snake.mobilespoofing.ui.theme.appColors

/** AMap's privacy policy, opened from the consent card. */
private const val AMAP_PRIVACY_URL = "https://lbs.amap.com/pages/privacy/"

/**
 * The single AMap privacy-consent card shared by the map picker and the place-search screen.
 *
 * AMap's SDKs refuse to work until the host app shows this notice and records consent; both entry
 * points must present the same UI and only touch the SDK after the user taps agree
 * ([AMapPrivacy.agree] applies the per-process consent flags, including the Search SDK's).
 */
@Composable
internal fun AMapConsent(
    modifier: Modifier = Modifier,
    onAgree: () -> Unit,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.appColors

    Surface(
        modifier = modifier.padding(12.dp),
        shape = RoundedCornerShape(AppRadius.card),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.hairline),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.map_consent_title),
                style = MaterialTheme.typography.titleSmall,
                color = colors.ink,
            )
            Text(
                text = stringResource(R.string.map_consent_body),
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(onClick = onAgree) {
                    Text(stringResource(R.string.map_consent_agree))
                }
                TextButton(
                    onClick = {
                        try {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(AMAP_PRIVACY_URL)))
                        } catch (_: ActivityNotFoundException) {
                            // No browser; the consent text above is still shown.
                        }
                    },
                ) {
                    Text(stringResource(R.string.map_consent_policy))
                }
            }
        }
    }
}
