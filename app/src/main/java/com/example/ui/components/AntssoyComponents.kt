package com.example.ui.components

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Group
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ImageUtils
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

fun parseHexColor(hex: String?, fallback: Color): Color {
    if (hex.isNullOrBlank()) return fallback
    return try {
        Color(AndroidColor.parseColor(hex))
    } catch (_: Exception) {
        fallback
    }
}

@Composable
fun AvatarBadge(
    name: String,
    colorHex: String = "#C2536F",
    photoBase64: String? = null,
    size: Dp = 48.dp,
    isGroup: Boolean = false,
    isSelfChat: Boolean = false,
    showRoseRing: Boolean = false,
    modifier: Modifier = Modifier
) {
    val fallbackColor = MaterialTheme.colorScheme.primary
    val bgColor = remember(colorHex, fallbackColor) { parseHexColor(colorHex, fallbackColor) }
    val bitmap = remember(photoBase64) { ImageUtils.decodeBase64ToImageBitmap(photoBase64) }
    val initials = remember(name) {
        val parts = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        when {
            parts.size >= 2 -> "${parts[0].first().uppercaseChar()}${parts[1].first().uppercaseChar()}"
            parts.size == 1 -> parts[0].take(2).uppercase()
            else -> "A"
        }
    }

    val ringModifier = if (showRoseRing) {
        modifier
            .size(size + 6.dp)
            .clip(CircleShape)
            .border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
            .border(4.dp, MaterialTheme.colorScheme.background, CircleShape)
    } else {
        modifier.size(size)
    }

    Box(
        modifier = ringModifier,
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(
                    when {
                        isSelfChat -> MaterialTheme.colorScheme.tertiaryContainer
                        isGroup -> MaterialTheme.colorScheme.primaryContainer
                        else -> bgColor
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            when {
                bitmap != null && !isGroup && !isSelfChat -> {
                    Image(
                        bitmap = bitmap,
                        contentDescription = name,
                        modifier = Modifier.size(size),
                        contentScale = ContentScale.Crop
                    )
                }
                isSelfChat -> {
                    Icon(
                        imageVector = Icons.Filled.Bookmark,
                        contentDescription = name,
                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.size(size * 0.48f)
                    )
                }
                isGroup -> {
                    Icon(
                        imageVector = Icons.Filled.Group,
                        contentDescription = name,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(size * 0.52f)
                    )
                }
                else -> {
                    Text(
                        text = initials,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = (size.value * 0.36f).sp
                    )
                }
            }
        }
    }
}

fun formatMessageTime(timestamp: Timestamp?): String {
    val date = timestamp?.toDate() ?: Date()
    val fmt = SimpleDateFormat("HH:mm", Locale.FRANCE)
    return fmt.format(date)
}

fun formatChatListDate(timestamp: Timestamp?): String {
    val date = timestamp?.toDate() ?: return ""
    val nowCal = Calendar.getInstance()
    val msgCal = Calendar.getInstance().apply { time = date }
    return when {
        nowCal.get(Calendar.YEAR) == msgCal.get(Calendar.YEAR) &&
            nowCal.get(Calendar.DAY_OF_YEAR) == msgCal.get(Calendar.DAY_OF_YEAR) -> {
            SimpleDateFormat("HH:mm", Locale.FRANCE).format(date)
        }
        nowCal.get(Calendar.YEAR) == msgCal.get(Calendar.YEAR) &&
            nowCal.get(Calendar.DAY_OF_YEAR) - msgCal.get(Calendar.DAY_OF_YEAR) == 1 -> {
            "Hier"
        }
        else -> {
            SimpleDateFormat("dd/MM", Locale.FRANCE).format(date)
        }
    }
}

fun formatDaySeparator(timestamp: Timestamp?): String {
    val date = timestamp?.toDate() ?: Date()
    val nowCal = Calendar.getInstance()
    val msgCal = Calendar.getInstance().apply { time = date }
    return when {
        nowCal.get(Calendar.YEAR) == msgCal.get(Calendar.YEAR) &&
            nowCal.get(Calendar.DAY_OF_YEAR) == msgCal.get(Calendar.DAY_OF_YEAR) -> {
            "Aujourd'hui"
        }
        nowCal.get(Calendar.YEAR) == msgCal.get(Calendar.YEAR) &&
            nowCal.get(Calendar.DAY_OF_YEAR) - msgCal.get(Calendar.DAY_OF_YEAR) == 1 -> {
            "Hier"
        }
        else -> {
            SimpleDateFormat("d MMMM yyyy", Locale.FRANCE).format(date)
        }
    }
}
