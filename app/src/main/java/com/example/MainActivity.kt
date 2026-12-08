package com.example

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.ui.MainTab
import com.example.ui.RouteOptimizerViewModel
import com.example.ui.UiEvent
import com.example.ui.components.ThemeWallpaperPanel
import com.example.ui.screens.OptimizerScreen
import com.example.ui.screens.TownFeedScreen
import com.example.ui.theme.GpxRouteTheme
import java.io.File

class MainActivity : ComponentActivity() {

    private val viewModel: RouteOptimizerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            GpxRouteTheme {
                GpxOptimizerApp(viewModel = viewModel)
            }
        }
    }
}

@Composable
fun GpxOptimizerApp(viewModel: RouteOptimizerViewModel) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val themePrefs by viewModel.themePreferences.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var pendingSaveGpxContent by remember { mutableStateOf<String?>(null) }

    val importRouteLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val name = resolveDisplayName(context, uri)
            viewModel.importFileFromUri(uri, name)
        }
    }

    val importFeedLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val name = resolveDisplayName(context, uri)
            viewModel.importFeedFileFromUri(uri, name)
        }
    }

    val saveGpxLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/gpx+xml")
    ) { uri: Uri? ->
        val content = pendingSaveGpxContent
        pendingSaveGpxContent = null
        if (uri != null && content != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(content) }
            }.onSuccess {
                snackbarHostState.currentSnackbarData?.dismiss()
            }
        }
    }

    val pickWallpaperLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.applyPickedPhoto(uri)
        }
    }

    BackHandler(enabled = uiState.activeTab == MainTab.TOWN_FEED) {
        viewModel.selectTab(MainTab.OPTIMIZER)
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is UiEvent.TriggerSaveGpx -> {
                    pendingSaveGpxContent = event.gpxContent
                    saveGpxLauncher.launch(event.filename)
                }
                is UiEvent.TriggerShareGpx -> {
                    shareGpxFile(context, event.filename, event.gpxContent)
                }
                is UiEvent.CopyText -> {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("GPX Route", event.text))
                    snackbarHostState.showSnackbar(event.toast)
                }
                is UiEvent.OpenUrl -> {
                    runCatching {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(event.url))
                        context.startActivity(intent)
                    }.onFailure {
                        snackbarHostState.showSnackbar("No browser found to open link.")
                    }
                }
                is UiEvent.ShowSnackbar -> {
                    snackbarHostState.showSnackbar(event.message)
                }
            }
        }
    }

    val hasWallpaper = themePrefs.wallpaperUriOrUrl.isNotBlank()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        if (hasWallpaper) {
            AsyncImage(
                model = themePrefs.wallpaperUriOrUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF0A0C12).copy(alpha = themePrefs.darknessTint))
            )
        }

        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 680.dp)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .navigationBarsPadding(),
                    verticalArrangement = Arrangement.Top
                ) {
                    // Topbar matching .topbar in GpxOptimizer.html
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "GPX Route Optimizer",
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = Color(0xFFF8FAFC)
                            )
                            Text(
                                text = stringResource(R.string.app_subtitle),
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                onClick = { viewModel.toggleThemePanel() },
                                shape = RoundedCornerShape(99.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.testTag("theme_toggle_button")
                            ) {
                                Text(
                                    text = "🖼 Theme",
                                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                    color = Color(0xFFE2E8F0),
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(99.dp),
                                color = Color(0xFF1E293B),
                                border = BorderStroke(1.dp, Color(0xFF334155))
                            ) {
                                Text(
                                    text = "V14 ✓",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                                    color = Color(0xFF93C5FD),
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    // Top Segmented Pill Tabs matching .tabs in GpxOptimizer.html
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (hasWallpaper) Color(0xD10F1520) else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(5.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            HtmlTabButton(
                                text = "🧭 Optimizer",
                                selected = uiState.activeTab == MainTab.OPTIMIZER,
                                onClick = { viewModel.selectTab(MainTab.OPTIMIZER) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("nav_tab_optimizer")
                            )
                            HtmlTabButton(
                                text = "🌍 Town & Feed Maker",
                                selected = uiState.activeTab == MainTab.TOWN_FEED,
                                onClick = { viewModel.selectTab(MainTab.TOWN_FEED) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("nav_tab_town_feed")
                            )
                        }
                    }

                    ThemeWallpaperPanel(
                        visible = uiState.showThemePanel,
                        hasWallpaper = hasWallpaper,
                        bgUrlInput = uiState.bgUrlInput,
                        tint = themePrefs.darknessTint,
                        bgStatus = uiState.bgStatus,
                        onUrlChange = { viewModel.updateBgUrlInput(it) },
                        onApplyUrl = { viewModel.applyBgUrl() },
                        onPickPhoto = {
                            pickWallpaperLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onTintChange = { viewModel.updateBgTint(it) },
                        onReset = { viewModel.resetBackground() },
                        onDone = { viewModel.toggleThemePanel() }
                    )

                    when (uiState.activeTab) {
                        MainTab.OPTIMIZER -> OptimizerScreen(
                            state = uiState,
                            hasWallpaper = hasWallpaper,
                            viewModel = viewModel,
                            onPickGpxFile = { importRouteLauncher.launch(arrayOf("*/*")) }
                        )
                        MainTab.TOWN_FEED -> TownFeedScreen(
                            state = uiState,
                            hasWallpaper = hasWallpaper,
                            viewModel = viewModel,
                            onPickFeedFile = { importFeedLauncher.launch(arrayOf("*/*")) }
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
        }
    }
}

@Composable
private fun HtmlTabButton(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.5.sp, fontWeight = FontWeight.Bold),
            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

private fun resolveDisplayName(context: Context, uri: Uri): String {
    var name: String? = null
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) name = cursor.getString(idx)
            }
        }
    }
    return name ?: uri.lastPathSegment ?: "imported_route.gpx"
}

private fun shareGpxFile(context: Context, filename: String, gpxContent: String) {
    runCatching {
        val dir = File(context.cacheDir, "gpx").apply { mkdirs() }
        val file = File(dir, filename.ifBlank { "optimized_route.gpx" })
        file.writeText(gpxContent)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/gpx+xml"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Optimized GPX Route")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Share GPX Route"))
    }
}
