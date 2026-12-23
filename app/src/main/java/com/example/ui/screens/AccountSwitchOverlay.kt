package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.accounts.SavedAccount
import com.example.ui.components.UserAvatarImage
import kotlinx.coroutines.delay

private val SwitchBgEdge = Color(0xFF1A0432)
private val SwitchBgMid = Color(0xFF28094B)
private val SwitchBgCenter = Color(0xFF3E126E)
private val SwitchAccentGold = Color(0xFFFFC31F)
private val SwitchGridViolet = Color(0xFF8B5CF6)

/**
 * Brief startup-style loading transition overlay displayed whenever the user switches
 * between saved accounts (double-tap on Profile, AccountSwitcherSheet, notification tap,
 * or sign-out fallback).
 */
@Composable
fun AccountSwitchOverlay(
    targetAccount: SavedAccount?,
    switchNonce: Long,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = targetAccount != null,
        enter = fadeIn(animationSpec = tween(durationMillis = 120)),
        exit = fadeOut(animationSpec = tween(durationMillis = 220))
    ) {
        val account = targetAccount ?: return@AnimatedVisibility
        val scale = remember(switchNonce) { Animatable(0.88f) }

        LaunchedEffect(switchNonce, account.uid) {
            scale.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)
            )
            delay(680L)
            onFinished()
        }

        Box(
            modifier = modifier
                .fillMaxSize()
                .background(SwitchBgEdge)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .semantics { contentDescription = "Hesap değiştiriliyor: ${account.shortLabel()}" }
                .testTag("account_switch_overlay"),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(SwitchBgCenter, SwitchBgMid, SwitchBgEdge),
                        center = Offset(size.width / 2f, size.height / 2f),
                        radius = size.maxDimension * 0.72f
                    )
                )
                val gridStep = 44.dp.toPx()
                val gridColor = SwitchGridViolet.copy(alpha = 0.045f)
                var gx = (size.width % gridStep) / 2f
                while (gx < size.width) {
                    drawLine(gridColor, Offset(gx, 0f), Offset(gx, size.height), strokeWidth = 1f)
                    gx += gridStep
                }
                var gy = (size.height % gridStep) / 2f
                while (gy < size.height) {
                    drawLine(gridColor, Offset(0f, gy), Offset(size.width, gy), strokeWidth = 1f)
                    gy += gridStep
                }
            }

            Column(
                modifier = Modifier
                    .padding(horizontal = 32.dp)
                    .graphicsLayer {
                        scaleX = scale.value
                        scaleY = scale.value
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_bsr_logo_emblem),
                    contentDescription = "BLACKSEA ROBOTICS",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(116.dp)
                )

                Spacer(modifier = Modifier.height(20.dp))

                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .border(2.dp, SwitchAccentGold.copy(alpha = 0.7f), CircleShape)
                        .padding(4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    UserAvatarImage(
                        photoUrl = account.photoUrl,
                        fallbackInitial = account.displayTitle().take(1).uppercase(),
                        contentDescription = account.displayTitle(),
                        size = 64.dp,
                        initialFontSize = 24.sp
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = account.shortLabel(),
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = "Hesaba geçiliyor...",
                    color = Color(0xFFD3AEFF),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(22.dp))

                CircularProgressIndicator(
                    color = SwitchAccentGold,
                    trackColor = Color.White.copy(alpha = 0.16f),
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
    }
}
