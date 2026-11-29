package com.example.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.local.db.PackWithStickers
import com.example.domain.model.CommunityCategory
import com.example.domain.model.PublicProfile
import com.example.domain.model.ReportReason
import com.example.domain.model.ReportTargetType
import com.example.engine.AppMediaCodec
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

@Composable
fun MohAvatar(
    avatarBase64: String?,
    label: String,
    size: Dp = 42.dp,
    modifier: Modifier = Modifier
) {
    val bmp = remember(avatarBase64) {
        AppMediaCodec.decodeBase64ToBitmap(avatarBase64)
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(CardSurfaceHigh)
            .border(1.dp, SubtleBorder, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "Avatar de $label",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                text = label.trim().firstOrNull()?.uppercase() ?: "M",
                style = MaterialTheme.typography.titleMedium,
                color = CrimsonHighlight,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun MohVerifiedBadge(
    size: Dp = 16.dp,
    modifier: Modifier = Modifier
) {
    Icon(
        imageVector = Icons.Rounded.Verified,
        contentDescription = "Compte MOH VERIFIED",
        tint = CrimsonHighlight,
        modifier = modifier.size(size)
    )
}

@Composable
fun Base64ImagePreview(
    base64: String?,
    contentDescription: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val bmp = remember(base64) { AppMediaCodec.decodeBase64ToBitmap(base64) }
    if (bmp != null) {
        Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = modifier
        )
    } else {
        Box(
            modifier = modifier.background(CardSurfaceHigh),
            contentAlignment = Alignment.Center
        ) {
            MohRoseEmblem(size = 28.dp)
        }
    }
}

@Composable
fun ReportContentDialog(
    targetType: ReportTargetType,
    targetLabel: String,
    onSubmit: (ReportReason, String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedReason by remember { mutableStateOf(ReportReason.INAPPROPRIATE) }
    var details by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ElevatedSurface,
        icon = {
            Icon(Icons.Outlined.Flag, contentDescription = null, tint = CrimsonHighlight)
        },
        title = {
            Text("Signaler : ${targetType.labelFr}", color = PureWhite)
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.heightIn(max = 380.dp)
            ) {
                Text(
                    "Élément : $targetLabel",
                    style = MaterialTheme.typography.bodyMedium,
                    color = CoolGrey,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    items(ReportReason.entries) { reason ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { selectedReason = reason }
                                .padding(vertical = 2.dp)
                        ) {
                            RadioButton(
                                selected = selectedReason == reason,
                                onClick = { selectedReason = reason },
                                colors = RadioButtonDefaults.colors(selectedColor = CrimsonHighlight)
                            )
                            Text(reason.labelFr, color = PureWhite, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                OutlinedTextField(
                    value = details,
                    onValueChange = { details = it },
                    label = { Text("Précisions (optionnel)") },
                    maxLines = 3,
                    colors = mohFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(selectedReason, details) },
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                modifier = Modifier.testTag("submit_report_button")
            ) {
                Text("Signaler")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Annuler", color = CoolGrey)
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PublishPackToCommunityDialog(
    packs: List<PackWithStickers>,
    initialPackId: String? = null,
    onConfirmPublish: (pack: PackWithStickers, title: String, desc: String, category: String, hashtagsCsv: String) -> Unit,
    onDismiss: () -> Unit
) {
    val nonEmptyPacks = remember(packs) { packs.filter { it.stickers.isNotEmpty() } }
    var selectedPack by remember(nonEmptyPacks, initialPackId) {
        mutableStateOf(
            nonEmptyPacks.firstOrNull { it.pack.id == initialPackId } ?: nonEmptyPacks.firstOrNull()
        )
    }
    var title by remember(selectedPack) { mutableStateOf(selectedPack?.pack?.name.orEmpty()) }
    var description by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(CommunityCategory.REACTIONS.labelFr) }
    var hashtagsCsv by remember { mutableStateOf("#stickers, #moh") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ElevatedSurface,
        title = { Text("Publier dans MOH Community", color = PureWhite) },
        text = {
            if (nonEmptyPacks.isEmpty()) {
                Text(
                    "Vous devez d'abord créer un pack contenant au moins 1 sticker dans votre bibliothèque locale.",
                    color = CoolGrey
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.heightIn(max = 420.dp)
                ) {
                    item {
                        Text("Choisissez le pack local à publier :", style = MaterialTheme.typography.labelMedium, color = CoolGrey)
                        Spacer(Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            nonEmptyPacks.forEach { p ->
                                FilterChip(
                                    selected = selectedPack?.pack?.id == p.pack.id,
                                    onClick = {
                                        selectedPack = p
                                        title = p.pack.name
                                    },
                                    label = { Text("${p.pack.name} (${p.stickers.size})") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = CrimsonContainer,
                                        selectedLabelColor = PureWhite
                                    )
                                )
                            }
                        }
                    }
                    item {
                        OutlinedTextField(
                            value = title,
                            onValueChange = { title = it },
                            label = { Text("Titre de la publication") },
                            singleLine = true,
                            colors = mohFieldColors(),
                            modifier = Modifier.fillMaxWidth().testTag("publish_title_input")
                        )
                    }
                    item {
                        OutlinedTextField(
                            value = description,
                            onValueChange = { description = it },
                            label = { Text("Description") },
                            maxLines = 3,
                            colors = mohFieldColors(),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    item {
                        Text("Catégorie", style = MaterialTheme.typography.labelMedium, color = CoolGrey)
                        Spacer(Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            CommunityCategory.entries.filter { it != CommunityCategory.ALL }.forEach { cat ->
                                FilterChip(
                                    selected = selectedCategory == cat.labelFr,
                                    onClick = { selectedCategory = cat.labelFr },
                                    label = { Text(cat.labelFr) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = CrimsonPrimary,
                                        selectedLabelColor = PureWhite
                                    )
                                )
                            }
                        }
                    }
                    item {
                        OutlinedTextField(
                            value = hashtagsCsv,
                            onValueChange = { hashtagsCsv = it },
                            label = { Text("Hashtags (séparés par des virgules)") },
                            singleLine = true,
                            colors = mohFieldColors(),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    item {
                        Text(
                            "Le pack original reste conservé dans votre bibliothèque locale. Vous pourrez modifier ou retirer la publication à tout moment.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MutedGrey
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (nonEmptyPacks.isNotEmpty() && selectedPack != null) {
                Button(
                    onClick = {
                        selectedPack?.let { p ->
                            onConfirmPublish(p, title.ifBlank { p.pack.name }, description, selectedCategory, hashtagsCsv)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                    modifier = Modifier.testTag("confirm_publish_community")
                ) {
                    Text("Publier")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler", color = CoolGrey) }
        }
    )
}

@Composable
fun SelectCreatorForDmDialog(
    title: String,
    profiles: List<PublicProfile>,
    myUid: String,
    onSelect: (PublicProfile) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val candidates = remember(profiles, query, myUid) {
        profiles.filter { it.userId != myUid && !it.suspended }
            .filter { query.isBlank() || it.username.contains(query, ignoreCase = true) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ElevatedSurface,
        title = { Text(title, color = PureWhite) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.heightIn(max = 380.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Rechercher un créateur…", color = MutedGrey) },
                    singleLine = true,
                    colors = mohFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                if (candidates.isEmpty()) {
                    Text("Aucun autre créateur inscrit trouvé pour le moment.", color = CoolGrey)
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(candidates, key = { it.userId }) { prof ->
                            Surface(
                                color = CardSurfaceHigh,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onSelect(prof) }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(10.dp)
                                ) {
                                    MohAvatar(prof.avatarBase64, prof.username, size = 36.dp)
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(prof.username, color = PureWhite, fontWeight = FontWeight.SemiBold)
                                            if (prof.verified) {
                                                Spacer(Modifier.width(4.dp))
                                                MohVerifiedBadge(size = 14.dp)
                                            }
                                        }
                                        Text("${prof.packsCount} packs • ${prof.followersCount} abonnés", color = CoolGrey, style = MaterialTheme.typography.labelSmall)
                                    }
                                    Icon(Icons.Rounded.Send, contentDescription = "Envoyer", tint = CrimsonHighlight, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Fermer", color = CoolGrey) }
        }
    )
}

@Composable
fun mohFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = CrimsonPrimary,
    unfocusedBorderColor = SubtleBorder,
    focusedContainerColor = CardSurfaceHigh,
    unfocusedContainerColor = CardSurfaceHigh,
    focusedTextColor = PureWhite,
    unfocusedTextColor = PureWhite,
    focusedLabelColor = CrimsonHighlight,
    unfocusedLabelColor = CoolGrey
)
