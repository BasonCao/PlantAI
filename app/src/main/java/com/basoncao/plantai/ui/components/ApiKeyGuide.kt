package com.basoncao.plantai.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/**
 * Official pages where the user creates their own free API keys.
 * Verified against the providers' public docs:
 * - Pl@ntNet: account settings API-key page (docs: /settings/api-key).
 * - Gemini: Google AI Studio API keys page.
 * - Perenual: pricing page with the free Personal plan sign-up,
 *   plus the API documentation page.
 */
object ApiKeyLinks {
    const val PLANTNET = "https://my.plantnet.org/settings/api-key"
    const val GEMINI = "https://aistudio.google.com/apikey"
    const val PERENUAL_SIGNUP = "https://www.perenual.com/subscription-api-pricing"
    const val PERENUAL_DOCS = "https://www.perenual.com/docs/api"
}

/** Opens [url] in the browser; shows a gentle toast if none is available. */
fun openExternalUrl(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(
            context,
            "Không tìm thấy trình duyệt để mở liên kết.",
            Toast.LENGTH_SHORT
        ).show()
    } catch (e: Exception) {
        Toast.makeText(
            context,
            "Không mở được liên kết, hãy thử lại sau.",
            Toast.LENGTH_SHORT
        ).show()
    }
}

/**
 * Collapsible step-by-step guide for obtaining one API key, with a
 * button that opens the provider's official key page. Steps are shown
 * only after tapping "Xem hướng dẫn lấy key" so Settings stays compact.
 */
@Composable
fun ApiKeyGuideBlock(
    buttonLabel: String,
    url: String,
    steps: List<String>,
    note: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var expanded by rememberSaveable(url) { mutableStateOf(false) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = { openExternalUrl(context, url) },
                shape = RoundedCornerShape(999.dp)
            ) { Text(buttonLabel) }
            OutlinedButton(
                onClick = { expanded = !expanded },
                shape = RoundedCornerShape(999.dp)
            ) {
                Text(if (expanded) "Thu gọn hướng dẫn" else "Xem hướng dẫn lấy key")
            }
        }
        if (expanded) {
            steps.forEachIndexed { index, step ->
                Text(
                    "${index + 1}. $step",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                note,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
