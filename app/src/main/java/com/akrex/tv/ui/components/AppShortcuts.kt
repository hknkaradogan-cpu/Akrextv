package com.akrex.tv.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akrex.tv.ui.theme.AkrexColors

/**
 * Netflix, YouTube ve Exxen gibi platformlar kendi resmî uygulamalarında açılır
 * (kullanıcının kendi hesabı/aboneliğiyle). Uygulama yüklü değilse Google Play / web sayfası açılır.
 */
private data class Platform(
    val name: String,
    val badge: String,
    val color: Color,
    val packages: List<String>,
    val fallbackUrl: String,
)

private val platforms = listOf(
    Platform("Netflix", "N", Color(0xFFE50914), listOf("com.netflix.mediaclient"),
        "https://play.google.com/store/apps/details?id=com.netflix.mediaclient"),
    Platform("YouTube", "▶", Color(0xFFFF0033), listOf("com.google.android.youtube"),
        "https://www.youtube.com"),
    Platform("Exxen", "E", Color(0xFFFFC400), emptyList(),
        "https://play.google.com/store/search?q=Exxen&c=apps"),
)

fun openPlatform(context: Context, packages: List<String>, fallbackUrl: String) {
    for (pkg in packages) {
        val launch = context.packageManager.getLaunchIntentForPackage(pkg)
        if (launch != null) {
            context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
    }
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(fallbackUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
    }
}

@Composable
fun PlatformShortcuts() {
    val context = LocalContext.current
    androidx.compose.foundation.lazy.LazyRow(
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(platforms.size) { i -> val p = platforms[i]
            Column(
                Modifier.width(104.dp).akrexCard().pressable { openPlatform(context, p.packages, p.fallbackUrl) }
                    .padding(vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(p.color),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(p.badge, color = if (p.name == "Exxen") Color.Black else Color.White, fontWeight = FontWeight.Black, fontSize = 24.sp)
                }
                Spacer(Modifier.height(6.dp))
                Text(p.name, color = AkrexColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                Text("Uygulamada aç", color = AkrexColors.TextSecondary, fontSize = 10.sp)
            }
        }
    }
}
