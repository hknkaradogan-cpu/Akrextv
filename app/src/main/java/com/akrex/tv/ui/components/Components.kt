package com.akrex.tv.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Theaters
import androidx.compose.material.icons.filled.ChildCare
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.TheaterComedy
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.akrex.tv.data.Catalog
import com.akrex.tv.data.Channel
import com.akrex.tv.ui.theme.AkrexColors

/** Basıldığında hafifçe küçülen, premium hissi veren tıklama modifier'ı. */
@Composable
fun Modifier.pressable(onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.95f else 1f, tween(120, easing = FastOutSlowInEasing), label = "press")
    return this
        .scale(scale)
        .clickable(interactionSource = source, indication = null, onClick = onClick)
}

@Composable
fun AkrexWordmark(size: TextUnit = 26.sp, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(
            "AKREX",
            style = MaterialTheme.typography.headlineMedium.copy(
                brush = AkrexColors.ChromeBrush, fontSize = size, fontStyle = FontStyle.Italic,
                fontWeight = FontWeight.Black, letterSpacing = 1.sp,
            ),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            "TV",
            style = MaterialTheme.typography.headlineMedium.copy(
                brush = AkrexColors.ElectricBrush, fontSize = size, fontStyle = FontStyle.Italic,
                fontWeight = FontWeight.Black,
            ),
        )
    }
}

@Composable
fun SectionHeader(icon: ImageVector, title: String, onSeeAll: (() -> Unit)? = null, iconTint: Color = AkrexColors.ElectricLight) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = iconTint, modifier = Modifier.size(26.dp))
        Spacer(Modifier.width(10.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, color = AkrexColors.TextPrimary, modifier = Modifier.weight(1f))
        if (onSeeAll != null) {
            Row(
                Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onSeeAll).padding(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Tümünü Gör", color = AkrexColors.ElectricLight, style = MaterialTheme.typography.labelMedium)
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = AkrexColors.ElectricLight, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/** Koyu, ince mavi kenarlıklı premium kart zemini. */
fun Modifier.akrexCard(radius: Dp = 14.dp, highlighted: Boolean = false): Modifier = this
    .clip(RoundedCornerShape(radius))
    .background(AkrexColors.CardBrush)
    .border(
        1.dp,
        if (highlighted) AkrexColors.Electric else AkrexColors.CardBorder.copy(alpha = 0.9f),
        RoundedCornerShape(radius),
    )

@Composable
fun CountryTile(flag: String, name: String, count: Int?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier.akrexCard().pressable(onClick).padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(flag, fontSize = 34.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(
            name, color = AkrexColors.TextPrimary, fontSize = if (name.length > 9) 10.sp else 13.sp,
            fontWeight = FontWeight.Medium, lineHeight = 13.sp,
            maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
        )
        if (count != null) {
            Text("$count kanal", color = AkrexColors.TextSecondary, fontSize = 10.sp)
        }
    }
}

fun categoryIcon(key: String): ImageVector = when (key) {
    "news" -> Icons.Filled.Newspaper
    "sports" -> Icons.Filled.SportsSoccer
    "movies" -> Icons.Filled.Movie
    "series" -> Icons.Filled.Theaters
    "animation" -> Icons.Filled.AutoAwesome
    "music" -> Icons.Filled.MusicNote
    "documentary" -> Icons.Filled.TravelExplore
    "kids" -> Icons.Filled.ChildCare
    "entertainment" -> Icons.Filled.TheaterComedy
    else -> Icons.Filled.Apps
}

fun categoryColor(key: String): Color = when (key) {
    "news" -> Color(0xFF4FC3FF)
    "sports" -> Color(0xFFFFFFFF)
    "movies" -> Color(0xFF7FB3FF)
    "series" -> Color(0xFF5CE1E6)
    "animation" -> Color(0xFFFF8A65)
    "music" -> Color(0xFF2AA8FF)
    "documentary" -> Color(0xFF3DDCFF)
    "kids" -> Color(0xFFFFB74D)
    "entertainment" -> Color(0xFFB388FF)
    else -> Color(0xFF64B5FF)
}

@Composable
fun CategoryTile(key: String, name: String, count: Int?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier.akrexCard().pressable(onClick).padding(vertical = 12.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(42.dp).clip(CircleShape)
                .background(Brush.radialGradient(listOf(categoryColor(key).copy(alpha = 0.28f), Color.Transparent))),
            contentAlignment = Alignment.Center,
        ) {
            Icon(categoryIcon(key), null, tint = categoryColor(key), modifier = Modifier.size(30.dp))
        }
        Spacer(Modifier.height(4.dp))
        Text(name, color = AkrexColors.TextPrimary, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (count != null) Text("$count kanal", color = AkrexColors.TextSecondary, fontSize = 10.sp)
    }
}

/** Kanal logosu; logo yoksa veya yüklenemezse kanal adının baş harflerinden şık bir rozet çizer. */
@Composable
fun ChannelLogo(channel: Channel, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Box(modifier, contentAlignment = Alignment.Center) {
        if (channel.logo != null) {
            SubcomposeAsyncImage(
                model = ImageRequest.Builder(context).data(channel.logo).crossfade(true).build(),
                contentDescription = channel.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding(6.dp),
                loading = { Monogram(channel.name) },
                error = { Monogram(channel.name) },
            )
        } else {
            Monogram(channel.name)
        }
    }
}

@Composable
private fun Monogram(name: String) {
    val letters = name.split(' ', '-', '_').filter { it.isNotBlank() }.take(2)
        .joinToString("") { it.first().uppercase() }.ifBlank { "TV" }
    Box(
        Modifier.fillMaxSize().background(
            Brush.linearGradient(listOf(Color(0xFF0D3B8C), Color(0xFF0A1C44)))
        ),
        contentAlignment = Alignment.Center,
    ) {
        Text(letters, color = Color.White, fontWeight = FontWeight.Black, fontSize = 22.sp, fontStyle = FontStyle.Italic)
    }
}

@Composable
fun LiveBadge(modifier: Modifier = Modifier) {
    Row(
        modifier.clip(RoundedCornerShape(6.dp)).background(AkrexColors.Live).padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(Color.White))
        Spacer(Modifier.width(4.dp))
        Text("CANLI", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun PaidBadge(text: String, modifier: Modifier = Modifier) {
    Text(
        text, color = Color.Black, fontSize = 9.sp, fontWeight = FontWeight.Bold,
        modifier = modifier.clip(RoundedCornerShape(6.dp)).background(AkrexColors.Gold).padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

@Composable
fun ChannelCard(
    channel: Channel,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.akrexCard().pressable(onClick)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(16f / 10f)
                .background(Brush.verticalGradient(listOf(Color(0xFF13285A), Color(0xFF081430)))),
        ) {
            ChannelLogo(channel, Modifier.fillMaxSize().padding(10.dp).clip(RoundedCornerShape(10.dp)))
            if (channel.playable) LiveBadge(Modifier.align(Alignment.TopStart).padding(6.dp))
            else PaidBadge(if (channel.paid) "ÜCRETLİ" else "WEB", Modifier.align(Alignment.TopStart).padding(6.dp))
            IconButton(onClick = onToggleFavorite, modifier = Modifier.align(Alignment.TopEnd).size(36.dp)) {
                Icon(
                    if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = if (isFavorite) "Favoriden çıkar" else "Favorilere ekle",
                    tint = if (isFavorite) AkrexColors.Live else Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                channel.name, color = AkrexColors.TextPrimary, style = MaterialTheme.typography.titleMedium,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(Catalog.flag(channel.country), fontSize = 12.sp)
                Spacer(Modifier.width(4.dp))
                Text(
                    "${Catalog.countryName(channel.country)} • ${Catalog.category(channel.category).name}" +
                        (channel.quality?.let { " • $it" } ?: "") +
                        (channel.geo?.let { " • yalnızca ${Catalog.countryName(it)}" } ?: ""),
                    color = AkrexColors.TextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Ana sayfadaki "Popüler Kanallar" satırı için kompakt kart. */
@Composable
fun ChannelMiniCard(channel: Channel, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier.width(108.dp).akrexCard().pressable(onClick).padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ChannelLogo(channel, Modifier.fillMaxWidth().aspectRatio(1.5f).clip(RoundedCornerShape(8.dp)))
        Spacer(Modifier.height(6.dp))
        Text(
            channel.name, color = AkrexColors.TextPrimary, style = MaterialTheme.typography.labelMedium,
            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun EmptyState(title: String, message: String, icon: ImageVector = Icons.Filled.Public, action: (@Composable () -> Unit)? = null) {
    Column(
        Modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, tint = AkrexColors.Electric, modifier = Modifier.size(64.dp))
        Spacer(Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, color = AkrexColors.TextPrimary, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(message, color = AkrexColors.TextSecondary, textAlign = TextAlign.Center)
        if (action != null) {
            Spacer(Modifier.height(16.dp))
            action()
        }
    }
}
