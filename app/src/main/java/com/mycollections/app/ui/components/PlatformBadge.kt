package com.mycollections.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mycollections.app.data.model.Platform
import com.mycollections.app.ui.theme.FacebookBlue
import com.mycollections.app.ui.theme.InstagramRose
import com.mycollections.app.ui.theme.ThreadsInkDark
import com.mycollections.app.ui.theme.ThreadsInkLight
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun PlatformBadge(
    platform: Platform,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val isDark = isSystemInDarkTheme()
    val (bg, fg) = when (platform) {
        Platform.FACEBOOK -> FacebookBlue.copy(alpha = if (isDark) 0.25f else 0.12f) to
            if (isDark) Color(0xFF60A5FA) else FacebookBlue
        Platform.INSTAGRAM -> InstagramRose.copy(alpha = if (isDark) 0.25f else 0.12f) to
            if (isDark) Color(0xFFF472B6) else InstagramRose
        Platform.THREADS -> (if (isDark) ThreadsInkDark else ThreadsInkLight).copy(alpha = 0.12f) to
            (if (isDark) ThreadsInkDark else ThreadsInkLight)
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .padding(horizontal = if (compact) 6.dp else 8.dp, vertical = 2.dp)
    ) {
        Text(
            text = if (compact) platform.shortLabel else platform.displayName,
            color = fg,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = if (compact) 11.sp else 12.sp
            )
        )
    }
}

object DateDisplayFormatter {
    private val dateFormatter = DateTimeFormatter.ofPattern("yyyy/MM/dd")
    private val dateTimeFormatter = DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm")

    fun formatSavedDate(rawIso: String): String {
        val trimmed = rawIso.trim()
        if (trimmed.isBlank()) return ""
        val zone = ZoneId.systemDefault()
        runCatching {
            return dateFormatter.format(Instant.parse(trimmed).atZone(zone))
        }
        runCatching {
            return dateFormatter.format(OffsetDateTime.parse(trimmed).atZoneSameInstant(zone))
        }
        runCatching {
            return dateFormatter.format(LocalDateTime.parse(trimmed))
        }
        runCatching {
            return dateFormatter.format(LocalDate.parse(trimmed.take(10)))
        }
        return trimmed.take(10)
    }

    fun formatDateTime(rawIso: String?): String {
        if (rawIso.isNullOrBlank()) return "尚未同步"
        val zone = ZoneId.systemDefault()
        runCatching {
            return dateTimeFormatter.format(Instant.parse(rawIso).atZone(zone))
        }
        runCatching {
            return dateTimeFormatter.format(OffsetDateTime.parse(rawIso).atZoneSameInstant(zone))
        }
        return rawIso.take(16)
    }
}
