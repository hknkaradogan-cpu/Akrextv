package com.akrex.tv.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Hd
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akrex.tv.R
import com.akrex.tv.ui.theme.AkrexColors

/** AKREX TV açılış ekranı — referans tasarımdaki splash görseli + canlı yükleme göstergesi. */
@Composable
fun SplashScreen() {
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, tween(1100, easing = FastOutSlowInEasing)) }

    // Görsel ekrana sığdırılır (Fit): hiçbir telefonda kenarlardan taşmaz/kesilmez
    Column(
        Modifier.fillMaxSize().background(AkrexColors.Black).statusBarsPadding().navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            painterResource(R.drawable.splash_art), contentDescription = "AKREX TV",
            contentScale = ContentScale.Fit, alignment = Alignment.Center,
            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp).graphicsLayer {
                alpha = appear.value
                val s = 1.04f - 0.04f * appear.value
                scaleX = s; scaleY = s
            },
        )
        Column(
            Modifier.fillMaxWidth().padding(bottom = 20.dp)
                .graphicsLayer { alpha = appear.value; translationY = (1f - appear.value) * 40f },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                Feature(Icons.Filled.Language, "Dünya\nKanalları")
                Feature(Icons.Filled.Bolt, "Kesintisiz\nYayın")
                Feature(Icons.Filled.Star, "Favori\nKanallar")
                Feature(Icons.Filled.Hd, "HD\nKalite")
            }
            Spacer(Modifier.height(18.dp))
            CircularProgressIndicator(color = AkrexColors.Cyan, strokeWidth = 3.dp, modifier = Modifier.size(36.dp))
            Spacer(Modifier.height(8.dp))
            Text("Yükleniyor...", color = Color.White, fontSize = 16.sp)
        }
    }
}

@Composable
private fun Feature(icon: ImageVector, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(32.dp))
        Spacer(Modifier.height(4.dp))
        Text(label, color = Color.White, fontSize = 12.sp, textAlign = TextAlign.Center, lineHeight = 14.sp, maxLines = 2)
    }
}
