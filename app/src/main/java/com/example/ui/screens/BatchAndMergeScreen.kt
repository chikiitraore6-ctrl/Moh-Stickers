package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesomeMotion
import androidx.compose.material.icons.outlined.CallMerge
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.db.PackWithStickers
import com.example.domain.model.QualityMode
import com.example.domain.model.StickerEditRecipe
import com.example.domain.model.StickerFrameDecoration
import com.example.domain.model.StickerShapeMask
import com.example.domain.model.StickerType
import com.example.domain.model.TextOverlaySpec
import com.example.ui.MohViewModel
import com.example.ui.components.CheckerboardBackground
import com.example.ui.components.StickerFilePreview
import com.example.ui.theme.CardSurfaceHigh
import com.example.ui.theme.CoolGrey
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonHighlight
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.ElevatedSurface
import com.example.ui.theme.MutedGrey
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SubtleBorder

@Composable
fun BatchCreatorSection(
    viewModel: MohViewModel,
    packs: List<PackWithStickers>
) {
    val previews by viewModel.batchCreatorPreviews.collectAsStateWithLifecycle()
    var autoRemoveBg by remember { mutableStateOf(true) }
    var whiteOutline by remember { mutableStateOf(true) }
    var shapeMask by remember { mutableStateOf(StickerShapeMask.NONE) }
    var qualityMode by remember { mutableStateOf(QualityMode.MAX_QUALITY) }
    var targetPackId by remember { mutableStateOf<String?>(null) }
    var newPackName by remember { mutableStateOf("Lot MOH") }
    var lastUris by remember { mutableStateOf<List<Uri>>(emptyList()) }

    val multiPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 20)
    ) { uris ->
        if (uris.isNotEmpty()) {
            lastUris = uris
            viewModel.generateBatchCreatorPreviews(
                uris = uris,
                autoRemoveBg = autoRemoveBg,
                recipe = StickerEditRecipe(
                    shapeMask = shapeMask,
                    whiteOutlineWidthPx = if (whiteOutline) 10f else 0f,
                    qualityMode = qualityMode
                )
            )
        }
    }

    Surface(
        color = ElevatedSurface,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, SubtleBorder, RoundedCornerShape(18.dp))
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.AutoAwesomeMotion, contentDescription = null, tint = CrimsonHighlight)
                Spacer(Modifier.width(8.dp))
                Text("MOH Batch Creator", style = MaterialTheme.typography.titleLarge, color = PureWhite)
            }
            Text(
                "Transformez jusqu'à 20 photos en stickers harmonisés avec détourage, contour blanc et qualité optimisée.",
                style = MaterialTheme.typography.bodyMedium,
                color = CoolGrey
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Détourage auto du fond", color = PureWhite)
                Switch(
                    checked = autoRemoveBg,
                    onCheckedChange = { autoRemoveBg = it },
                    colors = SwitchDefaults.colors(checkedTrackColor = CrimsonPrimary)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Contour blanc sticker", color = PureWhite)
                Switch(
                    checked = whiteOutline,
                    onCheckedChange = { whiteOutline = it },
                    colors = SwitchDefaults.colors(checkedTrackColor = CrimsonPrimary)
                )
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(StickerShapeMask.entries) { mask ->
                    FilterChip(
                        selected = shapeMask == mask,
                        onClick = { shapeMask = mask },
                        label = { Text(mask.labelFr) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CrimsonContainer,
                            selectedLabelColor = PureWhite
                        )
                    )
                }
            }

            Button(
                onClick = {
                    multiPhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("batch_creator_pick")
            ) {
                Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Sélectionner plusieurs photos")
            }

            if (lastUris.isNotEmpty()) {
                OutlinedButton(
                    onClick = {
                        viewModel.generateBatchCreatorPreviews(
                            uris = lastUris,
                            autoRemoveBg = autoRemoveBg,
                            recipe = StickerEditRecipe(
                                shapeMask = shapeMask,
                                whiteOutlineWidthPx = if (whiteOutline) 10f else 0f,
                                qualityMode = qualityMode
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Actualiser l'aperçu avec ces réglages")
                }
            }

            if (previews.isNotEmpty()) {
                Text("${previews.size} sticker(s) prévisualisés :", color = PureWhite, style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(previews, key = { it.id }) { item ->
                        Box(
                            modifier = Modifier
                                .size(82.dp)
                                .clip(RoundedCornerShape(12.dp))
                        ) {
                            CheckerboardBackground(Modifier.fillMaxSize())
                            Image(
                                bitmap = item.previewBitmap.asImageBitmap(),
                                contentDescription = "Aperçu lot",
                                modifier = Modifier.fillMaxSize().padding(4.dp)
                            )
                        }
                    }
                }

                PackTargetSelector(packs = packs, selectedPackId = targetPackId, onSelect = { targetPackId = it })
                if (targetPackId == null) {
                    OutlinedTextField(
                        value = newPackName,
                        onValueChange = { newPackName = it },
                        label = { Text("Nom du nouveau pack") },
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
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { viewModel.clearBatchCreator() }, modifier = Modifier.weight(1f)) {
                        Text("Annuler")
                    }
                    Button(
                        onClick = { viewModel.commitBatchCreator(targetPackId, newPackName, qualityMode) },
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                        modifier = Modifier.weight(1.4f).testTag("batch_creator_commit")
                    ) {
                        Text("Ajouter au pack")
                    }
                }
            }
        }
    }
}

@Composable
fun BatchEditorSection(
    viewModel: MohViewModel,
    packs: List<PackWithStickers>,
    initialPackId: String? = null
) {
    val previews by viewModel.batchEditPreviews.collectAsStateWithLifecycle()
    var selectedPackId by remember(initialPackId, packs) {
        mutableStateOf(initialPackId ?: packs.firstOrNull()?.pack?.id)
    }
    val chosenPack = packs.find { it.pack.id == selectedPackId }

    var autoRemoveBg by remember { mutableStateOf(false) }
    var whiteOutline by remember { mutableStateOf(true) }
    var decoration by remember { mutableStateOf(StickerFrameDecoration.NONE) }
    var sharpen by remember { mutableFloatStateOf(0.25f) }
    var watermark by remember { mutableStateOf("") }

    Surface(
        color = ElevatedSurface,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, SubtleBorder, RoundedCornerShape(18.dp))
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Style, contentDescription = null, tint = CrimsonHighlight)
                Spacer(Modifier.width(8.dp))
                Text("MOH Batch Editor", style = MaterialTheme.typography.titleLarge, color = PureWhite)
            }
            Text(
                "Configurez un style modèle à partir du 1er sticker et appliquez-le aux autres stickers statiques du pack en préservant les originaux.",
                style = MaterialTheme.typography.bodyMedium,
                color = CoolGrey
            )

            if (packs.isEmpty()) {
                Text("Créez d'abord un pack avec des stickers statiques.", color = MutedGrey)
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(packs, key = { it.pack.id }) { p ->
                        FilterChip(
                            selected = selectedPackId == p.pack.id,
                            onClick = {
                                selectedPackId = p.pack.id
                                viewModel.clearBatchEdit()
                            },
                            label = { Text(p.pack.name) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CrimsonContainer,
                                selectedLabelColor = PureWhite
                            )
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Détourer le fond", color = PureWhite)
                    Switch(checked = autoRemoveBg, onCheckedChange = { autoRemoveBg = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Contour blanc sticker", color = PureWhite)
                    Switch(checked = whiteOutline, onCheckedChange = { whiteOutline = it })
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(StickerFrameDecoration.entries) { dec ->
                        FilterChip(
                            selected = decoration == dec,
                            onClick = { decoration = dec },
                            label = { Text(dec.labelFr) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CrimsonContainer,
                                selectedLabelColor = PureWhite
                            )
                        )
                    }
                }
                Text("Netteté : ${(sharpen * 100).toInt()}%", color = CoolGrey, style = MaterialTheme.typography.bodyMedium)
                Slider(
                    value = sharpen,
                    onValueChange = { sharpen = it },
                    valueRange = 0f..0.75f,
                    colors = SliderDefaults.colors(thumbColor = CrimsonPrimary, activeTrackColor = CrimsonPrimary)
                )
                OutlinedTextField(
                    value = watermark,
                    onValueChange = { watermark = it },
                    label = { Text("Signature / texte commun optionnel") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CrimsonPrimary,
                        unfocusedBorderColor = SubtleBorder,
                        focusedTextColor = PureWhite,
                        unfocusedTextColor = PureWhite
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                val staticStickers = chosenPack?.orderedStickers?.filter {
                    !it.type.isAnimatedVisual && it.type != StickerType.SOUND_CLIP
                }.orEmpty()

                OutlinedButton(
                    onClick = {
                        val recipe = StickerEditRecipe(
                            frameDecoration = decoration,
                            whiteOutlineWidthPx = if (whiteOutline) 10f else 0f,
                            sharpenIntensity = sharpen,
                            watermarkText = if (watermark.isNotBlank()) TextOverlaySpec("bm", watermark) else null
                        )
                        viewModel.generateBatchEditPreviews(staticStickers, autoRemoveBg, recipe)
                    },
                    enabled = staticStickers.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().testTag("batch_editor_preview")
                ) {
                    Text("Prévisualiser sur ${staticStickers.size} sticker(s)")
                }

                if (previews.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(previews, key = { it.first.id }) { (_, bmp) ->
                            Box(
                                modifier = Modifier
                                    .size(82.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            ) {
                                CheckerboardBackground(Modifier.fillMaxSize())
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Aperçu édition lot",
                                    modifier = Modifier.fillMaxSize().padding(4.dp)
                                )
                            }
                        }
                    }
                    Button(
                        onClick = { viewModel.commitBatchEdit(QualityMode.MAX_QUALITY) },
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                        modifier = Modifier.fillMaxWidth().testTag("batch_editor_commit")
                    ) {
                        Text("Appliquer et sauvegarder (originaux intacts)")
                    }
                }
            }
        }
    }
}

@Composable
fun PackMergerSection(
    viewModel: MohViewModel,
    packs: List<PackWithStickers>,
    onMergedPackCreated: (String) -> Unit
) {
    val selectedPackIds = remember { mutableStateListOf<String>() }
    val selectedStickerIds = remember { mutableStateListOf<String>() }
    var mergedName by remember { mutableStateOf("Pack Fusionné MOH") }
    var mergedAuthor by remember { mutableStateOf("MOH HOUTAROU") }
    var deduplicate by remember { mutableStateOf(true) }
    var coverUri by remember { mutableStateOf<Uri?>(null) }

    val coverPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) coverUri = uri }

    val selectedPacks = packs.filter { it.pack.id in selectedPackIds }

    Surface(
        color = ElevatedSurface,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, SubtleBorder, RoundedCornerShape(18.dp))
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.CallMerge, contentDescription = null, tint = CrimsonHighlight)
                Spacer(Modifier.width(8.dp))
                Text("MOH Pack Merger", style = MaterialTheme.typography.titleLarge, color = PureWhite)
            }
            Text(
                "Fusionnez plusieurs packs en un nouveau pack indépendant avec dédoublonnage automatique. Les packs sources ne sont jamais modifiés.",
                style = MaterialTheme.typography.bodyMedium,
                color = CoolGrey
            )

            if (packs.size < 2) {
                Text("Créez au moins 2 packs pour utiliser la fusion.", color = MutedGrey)
            } else {
                Text("1. Sélectionnez les packs sources :", color = PureWhite, style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(packs, key = { it.pack.id }) { p ->
                        val isSel = p.pack.id in selectedPackIds
                        FilterChip(
                            selected = isSel,
                            onClick = {
                                if (isSel) {
                                    selectedPackIds.remove(p.pack.id)
                                    val ids = p.orderedStickers.map { it.id }.toSet()
                                    selectedStickerIds.removeAll(ids)
                                } else {
                                    selectedPackIds.add(p.pack.id)
                                    p.orderedStickers.forEach { st ->
                                        if (st.id !in selectedStickerIds) selectedStickerIds.add(st.id)
                                    }
                                }
                            },
                            label = { Text("${p.pack.name} (${p.stickers.size})") },
                            leadingIcon = if (isSel) {
                                { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(15.dp)) }
                            } else null,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CrimsonContainer,
                                selectedLabelColor = PureWhite
                            )
                        )
                    }
                }

                if (selectedPacks.isNotEmpty()) {
                    val allCandidateStickers = selectedPacks.flatMap { it.orderedStickers }
                    Text(
                        "2. Sélectionnez les stickers à conserver (${selectedStickerIds.size}/${allCandidateStickers.size}) :",
                        color = PureWhite,
                        style = MaterialTheme.typography.labelLarge
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(allCandidateStickers, key = { it.id }) { st ->
                            val keep = st.id in selectedStickerIds
                            Box(
                                modifier = Modifier
                                    .size(68.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .border(
                                        width = if (keep) 2.dp else 1.dp,
                                        color = if (keep) CrimsonPrimary else SubtleBorder,
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    .clickable {
                                        if (keep) selectedStickerIds.remove(st.id)
                                        else selectedStickerIds.add(st.id)
                                    }
                            ) {
                                StickerFilePreview(
                                    filePath = st.filePath,
                                    stickerType = st.type,
                                    contentDescription = "Sticker candidat fusion",
                                    modifier = Modifier.fillMaxSize()
                                )
                                if (keep) {
                                    Icon(
                                        Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = CrimsonHighlight,
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(4.dp)
                                            .size(16.dp)
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = mergedName,
                        onValueChange = { mergedName = it },
                        label = { Text("Nom du pack fusionné") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CrimsonPrimary,
                            unfocusedBorderColor = SubtleBorder,
                            focusedTextColor = PureWhite,
                            unfocusedTextColor = PureWhite
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = mergedAuthor,
                        onValueChange = { mergedAuthor = it },
                        label = { Text("Auteur") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CrimsonPrimary,
                            unfocusedBorderColor = SubtleBorder,
                            focusedTextColor = PureWhite,
                            unfocusedTextColor = PureWhite
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Ignorer les doublons automatiquement", color = PureWhite)
                        Switch(checked = deduplicate, onCheckedChange = { deduplicate = it })
                    }
                    OutlinedButton(
                        onClick = {
                            coverPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (coverUri != null) "Couverture personnalisée choisie" else "Choisir une couverture (galerie)")
                    }
                    Button(
                        onClick = {
                            viewModel.mergePacks(
                                sourcePacks = selectedPacks,
                                selectedStickerIds = selectedStickerIds.toSet(),
                                newName = mergedName,
                                newAuthor = mergedAuthor,
                                coverUri = coverUri,
                                deduplicate = deduplicate,
                                onMerged = onMergedPackCreated
                            )
                        },
                        enabled = selectedPacks.size >= 2 && selectedStickerIds.isNotEmpty() && mergedName.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("merge_packs_button")
                    ) {
                        Text("Fusionner en un nouveau pack")
                    }
                }
            }
        }
    }
}
