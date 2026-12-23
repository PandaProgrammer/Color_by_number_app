package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ColorSwatch
import com.example.model.CvParameters
import com.example.model.ProjectResult
import com.example.model.StudioViewMode
import kotlin.math.min
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioScreen(
    project: ProjectResult,
    viewMode: StudioViewMode,
    splitFraction: Float,
    selectedSwatchNumber: Int?,
    canUndo: Boolean,
    isRecomputing: Boolean,
    showCvSheet: Boolean,
    editingSwatch: ColorSwatch?,
    infoBanner: String?,
    onBack: () -> Unit,
    onViewModeChange: (StudioViewMode) -> Unit,
    onSplitChange: (Float) -> Unit,
    onCanvasTap: (Float, Float) -> Unit,
    onSelectSwatch: (Int) -> Unit,
    onEditSwatch: (ColorSwatch) -> Unit,
    onApplySwatchEdit: (Int, String, String) -> Unit,
    onDismissSwatchEditor: () -> Unit,
    onUndo: () -> Unit,
    onOpenCvSheet: () -> Unit,
    onDismissCvSheet: () -> Unit,
    onUpdateCvParams: (CvParameters, Boolean) -> Unit,
    onResetEdits: () -> Unit,
    onShare: () -> Unit,
    onDismissInfoBanner: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val density = LocalDensity.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        TopAppBar(
            title = {
                Column {
                    Text(
                        text = project.title,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${project.regionAssignments.size}/${project.scene.regions.size} regions • ${project.palette.size} colors",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            navigationIcon = {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("studio_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.action_back)
                    )
                }
            },
            actions = {
                IconButton(
                    onClick = onUndo,
                    enabled = canUndo,
                    modifier = Modifier.testTag("studio_undo_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Undo,
                        contentDescription = stringResource(R.string.action_undo)
                    )
                }
                IconButton(
                    onClick = onOpenCvSheet,
                    modifier = Modifier.testTag("studio_cv_tune_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = stringResource(R.string.action_cv_settings)
                    )
                }
                IconButton(
                    onClick = onShare,
                    modifier = Modifier.testTag("studio_share_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = stringResource(R.string.action_share)
                    )
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background
            )
        )

        // View Mode Segmented Switcher
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                StudioViewMode.SPLIT to stringResource(R.string.view_mode_split),
                StudioViewMode.PAINTED to stringResource(R.string.view_mode_painted),
                StudioViewMode.ORIGINAL to stringResource(R.string.view_mode_original),
                StudioViewMode.INK_MASK to stringResource(R.string.view_mode_mask)
            ).forEach { (mode, label) ->
                val selected = viewMode == mode
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onViewModeChange(mode) }
                        .testTag("view_mode_${mode.name.lowercase()}")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                            ),
                            color = if (selected) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1
                        )
                    }
                }
            }
        }

        if (infoBanner != null) {
            Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .clickable(onClick = onDismissInfoBanner)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = infoBanner,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "Got it",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
            }
        }

        // Main Interactive Preview Canvas
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            val origImg = remember(project.originalBitmap) { project.originalBitmap.asImageBitmap() }
            val paintedImg = remember(project.paintedBitmap) { project.paintedBitmap.asImageBitmap() }
            val maskImg = remember(project.inkMaskBitmap) { project.inkMaskBitmap.asImageBitmap() }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxSize()
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val containerW = constraints.maxWidth.toFloat()
                    val containerH = constraints.maxHeight.toFloat()
                    val bmpW = project.originalBitmap.width.toFloat()
                    val bmpH = project.originalBitmap.height.toFloat()
                    val scale = min(containerW / bmpW, containerH / bmpH)
                    val fitW = (bmpW * scale).coerceAtLeast(1f)
                    val fitH = (bmpH * scale).coerceAtLeast(1f)
                    val fitWDp = with(density) { fitW.toDp() }
                    val fitHDp = with(density) { fitH.toDp() }

                    Box(
                        modifier = Modifier
                            .size(fitWDp, fitHDp)
                            .clip(RoundedCornerShape(12.dp))
                            .pointerInput(viewMode, selectedSwatchNumber) {
                                if (viewMode == StudioViewMode.PAINTED || viewMode == StudioViewMode.INK_MASK) {
                                    detectTapGestures { offset ->
                                        val nx = (offset.x / fitW).coerceIn(0f, 1f)
                                        val ny = (offset.y / fitH).coerceIn(0f, 1f)
                                        onCanvasTap(nx, ny)
                                    }
                                }
                            }
                            .pointerInput(viewMode) {
                                if (viewMode == StudioViewMode.SPLIT) {
                                    detectHorizontalDragGestures { change, _ ->
                                        change.consume()
                                        val frac = (change.position.x / fitW).coerceIn(0.05f, 0.95f)
                                        onSplitChange(frac)
                                    }
                                }
                            }
                    ) {
                        when (viewMode) {
                            StudioViewMode.ORIGINAL -> {
                                Image(
                                    bitmap = origImg,
                                    contentDescription = stringResource(R.string.label_before),
                                    contentScale = ContentScale.FillBounds,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            StudioViewMode.PAINTED -> {
                                Image(
                                    bitmap = paintedImg,
                                    contentDescription = stringResource(R.string.cd_preview_canvas),
                                    contentScale = ContentScale.FillBounds,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            StudioViewMode.INK_MASK -> {
                                Image(
                                    bitmap = maskImg,
                                    contentDescription = "Detected computer vision ink mask",
                                    contentScale = ContentScale.FillBounds,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            StudioViewMode.SPLIT -> {
                                // Left: Original, Right: Painted Preview
                                Image(
                                    bitmap = paintedImg,
                                    contentDescription = stringResource(R.string.cd_preview_canvas),
                                    contentScale = ContentScale.FillBounds,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Image(
                                    bitmap = origImg,
                                    contentDescription = stringResource(R.string.label_before),
                                    contentScale = ContentScale.FillBounds,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .drawWithContent {
                                            clipRect(right = size.width * splitFraction) {
                                                this@drawWithContent.drawContent()
                                            }
                                        }
                                )

                                // Draggable divider line + tactile knob
                                val dividerX = (fitW * splitFraction).roundToInt()
                                Box(
                                    modifier = Modifier
                                        .offset { IntOffset(dividerX - with(density) { 1.5.dp.roundToPx() }, 0) }
                                        .width(3.dp)
                                        .fillMaxHeight()
                                        .background(Color.White)
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primary,
                                    border = BorderStroke(2.dp, Color.White),
                                    modifier = Modifier
                                        .offset {
                                            IntOffset(
                                                dividerX - with(density) { 24.dp.roundToPx() },
                                                (fitH / 2f).roundToInt() - with(density) { 24.dp.roundToPx() }
                                            )
                                        }
                                        .size(48.dp)
                                        .shadow(6.dp, CircleShape)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.CompareArrows,
                                            contentDescription = stringResource(R.string.cd_split_handle),
                                            tint = Color.White,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }

                                // Subtle corner pills
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = Color(0xBB1C2541),
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(8.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.label_before),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = Color(0xCCD9533F),
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(8.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.label_after),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }

                        // Optional detected number seed pins
                        if (project.cvParams.showRegionPins && viewMode != StudioViewMode.ORIGINAL) {
                            project.seeds.forEach { seed ->
                                val px = (seed.normX * fitW).roundToInt() - with(density) { 10.dp.roundToPx() }
                                val py = (seed.normY * fitH).roundToInt() - with(density) { 10.dp.roundToPx() }
                                Box(
                                    modifier = Modifier
                                        .offset { IntOffset(px, py) }
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xDD1C2541))
                                        .border(1.dp, Color.White, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = seed.number.toString(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White
                                    )
                                }
                            }
                        }

                        if (isRecomputing) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color(0x44000000)),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = Color.White)
                            }
                        }
                    }
                }
            }
        }

        // Color Key Palette Dock
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.section_color_key),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = when {
                            viewMode == StudioViewMode.PAINTED && selectedSwatchNumber != null ->
                                "Tap any shape to fill #$selectedSwatchNumber"
                            viewMode == StudioViewMode.INK_MASK ->
                                "Navy = edges • Coral = digits"
                            else -> "Tap pencil to edit color"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(project.palette, key = { it.number }) { swatch ->
                        val isSelected = selectedSwatchNumber == swatch.number
                        ColorKeySwatchChip(
                            swatch = swatch,
                            selected = isSelected,
                            onClick = { onSelectSwatch(swatch.number) },
                            onEditClick = { onEditSwatch(swatch) }
                        )
                    }
                }
            }
        }
    }

    if (showCvSheet) {
        CvTuneBottomSheet(
            params = project.cvParams,
            regionCount = project.scene.regions.size,
            onUpdate = onUpdateCvParams,
            onReset = {
                onResetEdits()
                onDismissCvSheet()
            },
            onDismiss = onDismissCvSheet
        )
    }

    if (editingSwatch != null) {
        SwatchEditorDialog(
            swatch = editingSwatch,
            onApply = onApplySwatchEdit,
            onDismiss = onDismissSwatchEditor
        )
    }
}

@Composable
private fun ColorKeySwatchChip(
    swatch: ColorSwatch,
    selected: Boolean,
    onClick: () -> Unit,
    onEditClick: () -> Unit
) {
    val pigmentColor = Color(swatch.argb)
    val onPigment = if (pigmentColor.luminance() > 0.55f) Color(0xFF1A1E29) else Color.White

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("swatch_chip_${swatch.number}")
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(pigmentColor)
                    .border(1.dp, Color(0x33000000), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = swatch.number.toString(),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = onPigment
                )
            }

            Column {
                Text(
                    text = swatch.name,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    text = swatch.hexColor,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            IconButton(
                onClick = onEditClick,
                modifier = Modifier.testTag("swatch_edit_${swatch.number}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = "${stringResource(R.string.action_edit_color)} ${swatch.name}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
