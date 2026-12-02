package com.rafi.cyroplayer.ui.settings

import android.os.Build
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rafi.cyroplayer.data.local.*
import com.rafi.cyroplayer.ui.components.ColorPickerDialog
import com.rafi.cyroplayer.ui.theme.*
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ThemeSettingsViewModel @Inject constructor(
    private val prefsRepository: UserPreferencesRepository,
    private val iconPackController: IconPackController
) : ViewModel() {

    val settings: StateFlow<CustomizationSettings> = prefsRepository.settings.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5_000), CustomizationSettings()
    )

    fun setTheme(theme: AppTheme) = viewModelScope.launch { prefsRepository.setTheme(theme) }

    fun setAccent(argb: Long?) = viewModelScope.launch { prefsRepository.setCustomAccent(argb) }

    fun setFont(choice: FontChoice, customPath: String? = null) =
        viewModelScope.launch { prefsRepository.setFontChoice(choice, customPath) }

    fun setIconPack(pack: IconPack) = viewModelScope.launch {
        prefsRepository.setIconPack(pack)
        iconPackController.applyIconPack(pack)
    }

    fun setNotificationFavorite(show: Boolean) =
        viewModelScope.launch { prefsRepository.setNotificationShowFavorite(show) }

    fun setScreenshotJpeg(jpeg: Boolean) =
        viewModelScope.launch { prefsRepository.setScreenshotAsJpeg(jpeg) }
}

private data class ThemeSpec(
    val theme: AppTheme,
    val label: String,
    val preview: List<Color>, // background, surface, accent
    val requiresApi31: Boolean = false
)

private val themeSpecs = listOf(
    ThemeSpec(AppTheme.MATERIAL_YOU, "Material You", listOf(Color(0xFF1B1B1B), Color(0xFF333333), Color(0xFF8AB4F8)), requiresApi31 = true),
    ThemeSpec(AppTheme.DARK, "Dark", listOf(Charcoal, CharcoalElevated, Amber)),
    ThemeSpec(AppTheme.AMOLED, "AMOLED", listOf(AmoledBlack, AmoledSurface, Amber)),
    ThemeSpec(AppTheme.LIGHT, "Light", listOf(Cream, Color.White, AmberDim)),
    ThemeSpec(AppTheme.GOLD_LUXURY, "Gold Luxury", listOf(LuxuryBlack, LuxurySurface, Gold)),
    ThemeSpec(AppTheme.GLASS, "Glass", listOf(GlassBackdropStart, GlassBackdropEnd, GlassAccent)),
    ThemeSpec(AppTheme.NEON, "Neon", listOf(NeonBlack, NeonSurface, NeonMagenta))
)

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun ThemeSettingsScreen(
    onBack: () -> Unit,
    viewModel: ThemeSettingsViewModel = hiltViewModel()
) {
    val settings by viewModel.settings.collectAsState()
    var showColorPicker by remember { mutableStateOf(false) }
    var showFontSheet by remember { mutableStateOf(false) }

    val fontImportLauncher = rememberLauncherForActivityResultCompat(viewModel)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Theme and customization") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = "Back") }
                }
            )
        }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            SectionHeader("Theme")
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.height(340.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(themeSpecs) { spec ->
                    val unavailable = spec.requiresApi31 && Build.VERSION.SDK_INT < Build.VERSION_CODES.S
                    ThemeCard(
                        spec = spec,
                        selected = settings.theme == spec.theme,
                        unavailable = unavailable,
                        onClick = { if (!unavailable) viewModel.setTheme(spec.theme) }
                    )
                }
            }

            Spacer(Modifier.height(24.dp))
            SectionHeader("Accent color")
            val accentDisabled = settings.theme == AppTheme.MATERIAL_YOU
            ListItem(
                leadingContent = {
                    Box(
                        Modifier.size(32.dp).clip(CircleShape)
                            .background(settings.customAccentArgb?.let { Color(it) } ?: Amber)
                            .border(1.dp, Color.White.copy(alpha = 0.3f), CircleShape)
                    )
                },
                headlineContent = { Text("Custom accent") },
                supportingContent = {
                    Text(
                        if (accentDisabled) "Not available with Material You; colors are taken from your wallpaper."
                        else "Change the app accent color."
                    )
                },
                trailingContent = { Icon(Icons.Filled.ChevronRight, contentDescription = null) },
                modifier = Modifier.clickable(enabled = !accentDisabled) { showColorPicker = true }
            )

            Spacer(Modifier.height(24.dp))
            SectionHeader("Font")
            ListItem(
                leadingContent = { Icon(Icons.Filled.FontDownload, contentDescription = null) },
                headlineContent = { Text("App font") },
                supportingContent = { Text(fontChoiceLabel(settings.fontChoice)) },
                trailingContent = { Icon(Icons.Filled.ChevronRight, contentDescription = null) },
                modifier = Modifier.clickable { showFontSheet = true }
            )

            Spacer(Modifier.height(24.dp))
            SectionHeader("Icon pack")
            Row(
                Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                IconPack.entries.forEach { pack ->
                    IconPackSwatch(
                        pack = pack,
                        selected = settings.iconPack == pack,
                        onClick = { viewModel.setIconPack(pack) }
                    )
                }
            }
            Text(
                "After changing the icon, your launcher may take a few seconds to update it.",
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(top = 4.dp)
            )

            Spacer(Modifier.height(24.dp))
            SectionHeader("Notifications")
            ListItem(
                leadingContent = { Icon(Icons.Filled.Favorite, contentDescription = null) },
                headlineContent = { Text("Favorite button in notification") },
                supportingContent = { Text("Show a Favorite (♥) button in media notifications.") },
                trailingContent = {
                    Switch(
                        checked = settings.notificationShowFavorite,
                        onCheckedChange = viewModel::setNotificationFavorite
                    )
                }
            )

            Spacer(Modifier.height(24.dp))
            SectionHeader("Screenshot")
            ListItem(
                leadingContent = { Icon(Icons.Filled.CameraAlt, contentDescription = null) },
                headlineContent = { Text("Screenshot format") },
                supportingContent = { Text(if (settings.screenshotAsJpeg) "JPEG" else "PNG") },
                trailingContent = {
                    Switch(
                        checked = settings.screenshotAsJpeg,
                        onCheckedChange = viewModel::setScreenshotJpeg
                    )
                }
            )

            Spacer(Modifier.height(32.dp))
        }
    }

    if (showColorPicker) {
        ColorPickerDialog(
            currentArgb = settings.customAccentArgb,
            onDismiss = { showColorPicker = false },
            onColorSelected = { viewModel.setAccent(it) }
        )
    }

    if (showFontSheet) {
        FontPickerSheet(
            current = settings.fontChoice,
            onDismiss = { showFontSheet = false },
            onChoose = { choice ->
                if (choice == FontChoice.CUSTOM) {
                    fontImportLauncher.launch(arrayOf("font/ttf", "font/otf", "application/x-font-ttf", "*/*"))
                } else {
                    viewModel.setFont(choice)
                }
                showFontSheet = false
            }
        )
    }
}

@Composable
private fun rememberLauncherForActivityResultCompat(
    viewModel: ThemeSettingsViewModel
): androidx.activity.compose.ManagedActivityResultLauncher<Array<String>, android.net.Uri?> {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    return androidx.activity.compose.rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val name = queryDisplayName(context, uri) ?: "font.ttf"
                val path = FontImportManager.importFont(context, uri, name)
                if (path != null) viewModel.setFont(FontChoice.CUSTOM, path)
            }
        }
    }
}

private fun queryDisplayName(context: android.content.Context, uri: android.net.Uri): String? {
    val cursor = context.contentResolver.query(uri, null, null, null, null) ?: return null
    return cursor.use {
        val nameIndex = it.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
        if (it.moveToFirst() && nameIndex >= 0) it.getString(nameIndex) else null
    }
}

private fun fontChoiceLabel(choice: FontChoice) = when (choice) {
    FontChoice.DEFAULT -> "Default (Sans Serif)"
    FontChoice.SERIF -> "Serif"
    FontChoice.MONOSPACE -> "Monospace"
    FontChoice.CURSIVE -> "Cursive"
    FontChoice.CUSTOM -> "Custom font (imported)"
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun FontPickerSheet(current: FontChoice, onDismiss: () -> Unit, onChoose: (FontChoice) -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(bottom = 24.dp)) {
            Text("Choose a font", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(16.dp))
            FontChoice.entries.forEach { choice ->
                val family = if (choice == FontChoice.CUSTOM) FontFamily.Default else resolveFontFamily(choice, null)
                ListItem(
                    headlineContent = {
                        Text(
                            if (choice == FontChoice.CUSTOM) "Import a custom font (.ttf/.otf)" else "The quick brown fox",
                            fontFamily = family
                        )
                    },
                    supportingContent = { Text(fontChoiceLabel(choice)) },
                    trailingContent = { if (current == choice) Icon(Icons.Filled.Check, contentDescription = null) },
                    modifier = Modifier.clickable { onChoose(choice) }
                )
            }
        }
    }
}

@Composable
private fun ThemeCard(spec: ThemeSpec, selected: Boolean, unavailable: Boolean, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(150.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(spec.preview[0])
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) spec.preview[2] else Color.White.copy(alpha = 0.15f),
                shape = RoundedCornerShape(16.dp)
            )
            .clickable(enabled = !unavailable, onClick = onClick)
            .padding(12.dp)
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(10.dp))
                .background(spec.preview[1])
        ) {
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(8.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(spec.preview[2])
            )
            if (selected) {
                Icon(
                    Icons.Filled.Check,
                    contentDescription = null,
                    tint = spec.preview[2],
                    modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            spec.label,
            color = if (spec.preview[0].luminanceIsDark()) Color.White else Color.Black,
            style = MaterialTheme.typography.titleMedium
        )
        if (unavailable) {
            Text(
                "Requires Android 12 or later",
                color = (if (spec.preview[0].luminanceIsDark()) Color.White else Color.Black).copy(alpha = 0.6f),
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}

private fun Color.luminanceIsDark(): Boolean =
    (0.299f * red + 0.587f * green + 0.114f * blue) < 0.5f

@Composable
private fun IconPackSwatch(pack: IconPack, selected: Boolean, onClick: () -> Unit) {
    val bg = when (pack) {
        IconPack.DEFAULT -> Charcoal
        IconPack.AMOLED -> AmoledBlack
        IconPack.GOLD -> LuxuryBlack
        IconPack.NEON -> NeonBlack
    }
    val accent = when (pack) {
        IconPack.DEFAULT -> Amber
        IconPack.AMOLED -> Amber
        IconPack.GOLD -> Gold
        IconPack.NEON -> NeonMagenta
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(bg)
                .border(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) accent else Color.White.copy(alpha = 0.2f),
                    shape = RoundedCornerShape(16.dp)
                )
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = accent)
        }
        Text(
            when (pack) {
                IconPack.DEFAULT -> "Default"
                IconPack.AMOLED -> "AMOLED"
                IconPack.GOLD -> "Gold"
                IconPack.NEON -> "Neon"
            },
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(top = 4.dp)
        )
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 8.dp))
}
