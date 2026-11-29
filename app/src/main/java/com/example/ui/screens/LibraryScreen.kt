package com.example.ui.screens

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.db.PackWithStickers
import com.example.engine.WhatsAppStickerBridge
import com.example.ui.components.CreateOrEditPackDialog
import com.example.ui.components.MohConfirmDialog
import com.example.ui.components.MohRoseEmblem
import com.example.ui.components.MohSectionHeader
import com.example.ui.components.MohStatusChip
import com.example.ui.components.StickerFilePreview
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
import java.io.File

@Composable
fun LibraryScreen(
    packs: List<PackWithStickers>,
    onOpenPack: (String) -> Unit,
    onOpenStudio: () -> Unit,
    onOpenSmartTools: () -> Unit,
    onCreatePack: (name: String, author: String, coverUri: android.net.Uri?) -> Unit,
    onImportZipUri: (android.net.Uri) -> Unit,
    onImportMohLink: (String) -> Unit,
    onDeletePackToTrash: (String) -> Unit,
    onSendToWhatsApp: (PackWithStickers) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var showCreateDialog by remember { mutableStateOf(false) }
    var showLinkImportDialog by remember { mutableStateOf(false) }
    var packToDelete by remember { mutableStateOf<PackWithStickers?>(null) }

    val zipPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let(onImportZipUri)
    }

    val filteredPacks = remember(packs, searchQuery) {
        if (searchQuery.isBlank()) packs
        else packs.filter {
            it.pack.name.contains(searchQuery, ignoreCase = true) ||
                it.pack.author.contains(searchQuery, ignoreCase = true)
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Editorial Hero Banner
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(188.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .border(1.dp, SubtleBorder, RoundedCornerShape(22.dp))
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_studio_rose_hero),
                        contentDescription = "Atelier MOH Sticker Maker",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        ObsidianBlack.copy(alpha = 0.94f),
                                        ObsidianBlack.copy(alpha = 0.72f),
                                        ObsidianBlack.copy(alpha = 0.28f)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            MohRoseEmblem(size = 34.dp)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "MOH STICKER MAKER",
                                    style = MaterialTheme.typography.labelMedium,
                                    letterSpacing = 2.sp,
                                    color = CrimsonHighlight,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Créé par MOH HOUTAROU.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CoolGrey
                                )
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Craft your expression.",
                                style = MaterialTheme.typography.displayLarge.copy(fontSize = 30.sp, lineHeight = 34.sp),
                                color = PureWhite
                            )
                            Text(
                                text = "100% local • Statique, animé, vidéo et sonore",
                                style = MaterialTheme.typography.bodyMedium,
                                color = CoolGrey
                            )
                        }
                    }
                }
            }

            // Quick Actions Row
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { showCreateDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("create_pack_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Nouveau pack", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = onOpenStudio,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("open_studio_quick")
                    ) {
                        Icon(Icons.Rounded.Brush, contentDescription = null, tint = PureWhite, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Studio", color = PureWhite, maxLines = 1)
                    }
                }
            }

            // Import Shortcuts
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickActionPill(
                        icon = Icons.Outlined.FolderZip,
                        label = "Importer ZIP",
                        onClick = { zipPicker.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) },
                        modifier = Modifier.weight(1f).testTag("import_zip_quick")
                    )
                    QuickActionPill(
                        icon = Icons.Outlined.Link,
                        label = "Lien MOH",
                        onClick = { showLinkImportDialog = true },
                        modifier = Modifier.weight(1f).testTag("import_link_quick")
                    )
                    QuickActionPill(
                        icon = Icons.Outlined.AutoAwesome,
                        label = "Outils Pro",
                        onClick = onOpenSmartTools,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Search bar if packs exist
            if (packs.isNotEmpty()) {
                item {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Rechercher un pack ou un auteur…", color = MutedGrey) },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = CoolGrey) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Effacer la recherche", tint = CoolGrey)
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CrimsonPrimary,
                            unfocusedBorderColor = SubtleBorder,
                            focusedContainerColor = ElevatedSurface,
                            unfocusedContainerColor = ElevatedSurface,
                            focusedTextColor = PureWhite,
                            unfocusedTextColor = PureWhite
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            item {
                MohSectionHeader(
                    title = "Bibliothèque personnelle",
                    subtitle = "${packs.size} pack(s) enregistré(s) localement"
                )
            }

            if (filteredPacks.isEmpty()) {
                item {
                    EmptyLibraryCard(
                        hasPacksButFiltered = packs.isNotEmpty(),
                        onCreatePack = { showCreateDialog = true }
                    )
                }
            } else {
                items(filteredPacks, key = { it.pack.id }) { packWithStickers ->
                    PackLibraryCard(
                        packWithStickers = packWithStickers,
                        onClick = { onOpenPack(packWithStickers.pack.id) },
                        onDeleteClick = { packToDelete = packWithStickers },
                        onWhatsAppClick = { onSendToWhatsApp(packWithStickers) }
                    )
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    if (showCreateDialog) {
        CreateOrEditPackDialog(
            title = "Créer un pack de stickers",
            onConfirm = { name, author, coverUri, _ ->
                showCreateDialog = false
                onCreatePack(name, author, coverUri)
            },
            onDismiss = { showCreateDialog = false }
        )
    }

    if (showLinkImportDialog) {
        MohLinkImportDialog(
            onImport = { link ->
                showLinkImportDialog = false
                onImportMohLink(link)
            },
            onDismiss = { showLinkImportDialog = false }
        )
    }

    packToDelete?.let { target ->
        MohConfirmDialog(
            title = "Déplacer vers la corbeille ?",
            message = "Le pack « ${target.pack.name} » restera récupérable pendant 24 heures avant sa suppression définitive.",
            confirmLabel = "Mettre à la corbeille",
            isDestructive = true,
            onConfirm = {
                onDeletePackToTrash(target.pack.id)
                packToDelete = null
            },
            onDismiss = { packToDelete = null }
        )
    }
}

@Composable
private fun QuickActionPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = ElevatedSurface,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, SubtleBorder, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp)
        ) {
            Icon(icon, contentDescription = null, tint = CrimsonHighlight, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, color = PureWhite, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun PackLibraryCard(
    packWithStickers: PackWithStickers,
    onClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onWhatsAppClick: () -> Unit
) {
    val pack = packWithStickers.pack
    val stickers = packWithStickers.orderedStickers
    val compliance = remember(packWithStickers) {
        WhatsAppStickerBridge.validateForWhatsApp(packWithStickers)
    }
    val coverBmp = remember(pack.coverPath, pack.updatedAt) {
        pack.coverPath?.takeIf { File(it).exists() }?.let { BitmapFactory.decodeFile(it) }
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = ElevatedSurface),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, SubtleBorder, RoundedCornerShape(18.dp))
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("pack_card_${pack.id}")
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(CardSurfaceHigh)
                        .border(1.dp, SubtleBorder, RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (coverBmp != null) {
                        Image(
                            bitmap = coverBmp.asImageBitmap(),
                            contentDescription = "Couverture de ${pack.name}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        MohRoseEmblem(size = 30.dp)
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = pack.name,
                        style = MaterialTheme.typography.titleLarge,
                        color = PureWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${pack.author} • ${stickers.size} sticker(s)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = CoolGrey,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onDeleteClick,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Supprimer le pack",
                        tint = MutedGrey
                    )
                }
            }

            // Sticker preview strip
            if (stickers.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(stickers.take(6), key = { it.id }) { st ->
                        StickerFilePreview(
                            filePath = st.filePath,
                            stickerType = st.type,
                            contentDescription = "Aperçu sticker",
                            modifier = Modifier.size(56.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                MohStatusChip(
                    label = if (compliance.isCompatible) {
                        if (compliance.isAnimatedPack) "WhatsApp Animé prêt" else "WhatsApp prêt"
                    } else {
                        "${stickers.size}/3 min"
                    },
                    isPositive = compliance.isCompatible,
                    icon = if (compliance.isCompatible) Icons.Outlined.CheckCircle else Icons.Outlined.WarningAmber
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (compliance.isCompatible) {
                        TextButton(onClick = onWhatsAppClick) {
                            Text("WhatsApp", color = CrimsonHighlight, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    TextButton(onClick = onClick) {
                        Text("Ouvrir", color = PureWhite)
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyLibraryCard(
    hasPacksButFiltered: Boolean,
    onCreatePack: () -> Unit
) {
    Surface(
        color = ElevatedSurface,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, SubtleBorder, RoundedCornerShape(18.dp))
    ) {
        Column(
            modifier = Modifier.padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Layers,
                contentDescription = null,
                tint = CrimsonHighlight,
                modifier = Modifier.size(40.dp)
            )
            Text(
                text = if (hasPacksButFiltered) "Aucun résultat" else "Votre atelier est prêt",
                style = MaterialTheme.typography.titleLarge,
                color = PureWhite
            )
            Text(
                text = if (hasPacksButFiltered) {
                    "Essayez un autre mot-clé ou effacez le filtre."
                } else {
                    "Créez votre premier pack pour assembler vos stickers statiques, animés, vidéo ou sonores."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = CoolGrey
            )
            if (!hasPacksButFiltered) {
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = onCreatePack,
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary)
                ) {
                    Text("Créer mon premier pack")
                }
            }
        }
    }
}

@Composable
fun MohLinkImportDialog(
    onImport: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var link by remember { mutableStateOf("") }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ElevatedSurface,
        title = { Text("Importer via un lien MOH", color = PureWhite) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Collez un lien mohsticker://pack ou une URL directe vers une archive .zip de pack MOH pour la prévisualiser et créer une copie locale indépendante.",
                    color = CoolGrey,
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = link,
                    onValueChange = { link = it },
                    label = { Text("Lien MOH ou URL ZIP") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CrimsonPrimary,
                        unfocusedBorderColor = SubtleBorder,
                        focusedTextColor = PureWhite,
                        unfocusedTextColor = PureWhite
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onImport(link) },
                enabled = link.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary)
            ) {
                Text("Prévisualiser")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler", color = CoolGrey) }
        }
    )
}
