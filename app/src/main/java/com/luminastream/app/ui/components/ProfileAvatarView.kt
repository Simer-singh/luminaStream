package com.luminastream.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luminastream.app.data.model.ProfileAvatarCatalog

@Composable
fun ProfileAvatarBadge(
    avatarId: String,
    size: Dp = 64.dp,
    isLocked: Boolean = false,
    isSelected: Boolean = false,
    circular: Boolean = false,
    modifier: Modifier = Modifier
) {
    val spec = ProfileAvatarCatalog.findById(avatarId)
    val shape = if (circular) CircleShape else RoundedCornerShape(size * 0.28f)
    val borderColor = if (isSelected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.16f)
    val borderWidth = if (isSelected) 2.5.dp else 1.dp

    Box(modifier = modifier.size(size)) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(size)
                .clip(shape)
                .background(
                    Brush.linearGradient(
                        listOf(
                            Color(spec.startColorHex),
                            Color(spec.endColorHex)
                        )
                    )
                )
                .border(borderWidth, borderColor, shape)
        ) {
            Text(
                text = spec.glyph,
                fontSize = (size.value * 0.46f).sp
            )
        }
        if (isLocked) {
            Surface(
                color = Color.Black.copy(alpha = 0.78f),
                shape = CircleShape,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(2.dp)
                    .size(size * 0.30f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "PIN Protected",
                        tint = Color.White,
                        modifier = Modifier.size(size * 0.18f)
                    )
                }
            }
        }
    }
}
