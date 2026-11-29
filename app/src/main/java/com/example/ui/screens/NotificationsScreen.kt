package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.GroupAdd
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.NotificationItem
import com.example.domain.model.NotificationType
import com.example.domain.model.UiState
import com.example.ui.CloudViewModel
import com.example.ui.components.MohAvatar
import com.example.ui.theme.CardSurfaceHigh
import com.example.ui.theme.CoolGrey
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonHighlight
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.ElevatedSurface
import com.example.ui.theme.MutedGrey
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SubtleBorder
import java.text.SimpleDateFormat
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsScreen(
    cloudViewModel: CloudViewModel,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val state by cloudViewModel.notifications.collectAsStateWithLifecycle()

    var hasNotifPerm by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        )
    }
    val notifPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasNotifPerm = granted
    }

    val list = (state as? UiState.Success)?.data.orEmpty()
    val dateFormat = remember { SimpleDateFormat("dd/MM HH:mm", Locale.FRANCE) }

    Column(modifier = Modifier.fillMaxSize().background(ObsidianBlack)) {
        TopAppBar(
            title = { Text("Notifications MOH", color = PureWhite) },
            navigationIcon = {
                IconButton(onClick = onBack, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Retour", tint = PureWhite)
                }
            },
            actions = {
                if (list.any { !it.readFlag }) {
                    IconButton(
                        onClick = { cloudViewModel.markAllNotificationsRead(list) },
                        modifier = Modifier.testTag("mark_all_read_button")
                    ) {
                        Icon(Icons.Outlined.DoneAll, contentDescription = "Tout marquer comme lu", tint = CrimsonHighlight)
                    }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = ObsidianBlack)
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize().widthIn(max = 680.dp).align(Alignment.CenterHorizontally),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (!hasNotifPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                item {
                    Surface(
                        color = CrimsonContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(12.dp)) {
                            Text(
                                "Activez les notifications système Android pour recevoir vos alertes.",
                                color = PureWhite,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
                                Text("Autoriser", color = CrimsonHighlight)
                            }
                        }
                    }
                }
            }

            when (state) {
                is UiState.Loading -> {
                    item {
                        Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = CrimsonHighlight)
                        }
                    }
                }
                is UiState.Error -> {
                    item { Text((state as UiState.Error).message, color = CrimsonHighlight) }
                }
                is UiState.Success -> {
                    if (list.isEmpty()) {
                        item {
                            Surface(
                                color = ElevatedSurface,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth().border(1.dp, SubtleBorder, RoundedCornerShape(16.dp))
                            ) {
                                Column(
                                    modifier = Modifier.padding(28.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Outlined.NotificationsNone, contentDescription = null, tint = CoolGrey, modifier = Modifier.size(36.dp))
                                    Text("Aucune notification", color = PureWhite, fontWeight = FontWeight.Bold)
                                    Text("Vos alertes d'abonnés, j'aime, commentaires, messages, chaînes et invitations apparaîtront ici.", color = CoolGrey)
                                }
                            }
                        }
                    } else {
                        items(list, key = { it.id }) { item ->
                            NotificationRowCard(
                                item = item,
                                timeText = item.createdAt?.toDate()?.let { dateFormat.format(it) } ?: "À l'instant",
                                onClick = { cloudViewModel.onNotificationClicked(item) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationRowCard(
    item: NotificationItem,
    timeText: String,
    onClick: () -> Unit
) {
    val typeIcon = when (item.typeEnum()) {
        NotificationType.NEW_FOLLOWER -> Icons.Outlined.PersonAdd
        NotificationType.POST_LIKE, NotificationType.CHANNEL_REACTION -> Icons.Outlined.FavoriteBorder
        NotificationType.POST_COMMENT, NotificationType.COMMENT_REPLY, NotificationType.PRIVATE_MESSAGE, NotificationType.TEAM_CHAT_MESSAGE -> Icons.Outlined.ChatBubbleOutline
        NotificationType.TEAM_INVITE -> Icons.Outlined.GroupAdd
        else -> Icons.Outlined.Campaign
    }

    Surface(
        color = if (!item.readFlag) CardSurfaceHigh else ElevatedSurface,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, if (!item.readFlag) CrimsonPrimary.copy(alpha = 0.5f) else SubtleBorder, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("notif_item_${item.id}")
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(12.dp)) {
            MohAvatar(item.senderAvatarBase64, item.senderUsername, size = 42.dp)
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(typeIcon, contentDescription = null, tint = CrimsonHighlight, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(item.title, color = PureWhite, fontWeight = if (!item.readFlag) FontWeight.Bold else FontWeight.Medium)
                }
                Text(item.body, color = CoolGrey, style = MaterialTheme.typography.bodySmall)
                Text("${item.typeEnum().labelFr} • $timeText", color = MutedGrey, style = MaterialTheme.typography.labelSmall)
            }
            if (!item.readFlag) {
                Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(CrimsonHighlight))
            }
        }
    }
}
