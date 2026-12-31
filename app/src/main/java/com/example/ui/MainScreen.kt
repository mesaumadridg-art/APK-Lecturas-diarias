package com.example.ui

import android.app.DatePickerDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.DatePicker
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.data.model.ReadingKind
import com.example.data.model.ReadingOption
import com.example.data.model.ReadingSection
import com.example.data.model.classifyReading
import com.example.data.model.readingOrdinal
import com.example.data.model.resolveReadingKinds
import com.example.data.model.romanOrdinal
import com.example.ui.theme.GospelGoldBorderDark
import com.example.ui.theme.GospelGoldBorderLight
import com.example.ui.theme.SacredGold
import java.util.Calendar
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(viewModelFactory: AppViewModelFactory, isDarkTheme: Boolean, onToggleTheme: () -> Unit) {
    val viewModel: AppViewModel = viewModel(factory = viewModelFactory)
    val uiState by viewModel.uiState.collectAsState()
    val currentDate by viewModel.currentDate.collectAsState()
    val isFavorite by viewModel.isFavorite.collectAsState()
    val favoriteReadings by viewModel.favoriteReadings.collectAsState()
    val fontSizeOffset by viewModel.fontSizeOffset.collectAsState()
    val cachedCount by viewModel.cachedCount.collectAsState()
    val isCurrentDateCached by viewModel.isCurrentDateCached.collectAsState()
    val isPrefetching by viewModel.isPrefetching.collectAsState()
    val solemnityItems by viewModel.solemnityItems.collectAsState()
    val solemnityProgress by viewModel.solemnityProgress.collectAsState()
    var showFavoritesList by remember { mutableStateOf(false) }
    var showSolemnities by remember { mutableStateOf(false) }
    var solemnityYear by remember { mutableIntStateOf(Calendar.getInstance().get(Calendar.YEAR)) }

    val context = LocalContext.current
    val calendar = Calendar.getInstance()
    calendar.time = currentDate

    val todayCalendar = Calendar.getInstance()
    val isViewingToday = calendar.get(Calendar.YEAR) == todayCalendar.get(Calendar.YEAR) &&
            calendar.get(Calendar.DAY_OF_YEAR) == todayCalendar.get(Calendar.DAY_OF_YEAR)

    val datePickerDialog = DatePickerDialog(
        context,
        { _: DatePicker, year: Int, month: Int, dayOfMonth: Int ->
            val setCal = Calendar.getInstance()
            setCal.set(year, month, dayOfMonth)
            viewModel.setDate(setCal.time)
        },
        calendar.get(Calendar.YEAR),
        calendar.get(Calendar.MONTH),
        calendar.get(Calendar.DAY_OF_MONTH)
    )

    BackHandler(enabled = showFavoritesList || showSolemnities) {
        if (showSolemnities) showSolemnities = false else showFavoritesList = false
    }

    LaunchedEffect(showSolemnities, solemnityYear) {
        if (showSolemnities) viewModel.loadSolemnities(solemnityYear)
    }

    Scaffold(
        topBar = {
            if (showSolemnities) {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                "Solemnidades",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                "Fiestas de guardar y solemnidades · $solemnityYear",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = { showSolemnities = false }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Volver a las lecturas",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier.shadow(2.dp)
                )
            } else if (!showFavoritesList) {
                UnifiedLiturgyHeader(
                    uiState = uiState,
                    currentDate = currentDate,
                    isViewingToday = isViewingToday,
                    isFavorite = isFavorite,
                    isDarkTheme = isDarkTheme,
                    favoriteCount = favoriteReadings.size,
                    cachedCount = cachedCount,
                    isCurrentDateCached = isCurrentDateCached,
                    isPrefetching = isPrefetching,
                    onToggleTheme = onToggleTheme,
                    onToggleFavorite = {
                        viewModel.toggleFavorite()
                        val msg = if (!isFavorite) "Lectura guardada en favoritos" else "Lectura eliminada de favoritos"
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    },
                    onDecreaseFontSize = { viewModel.decreaseFontSize() },
                    onIncreaseFontSize = { viewModel.increaseFontSize() },
                    onToggleFavoritesList = { showFavoritesList = !showFavoritesList },
                    onToggleSolemnitiesList = { showSolemnities = true },
                    onPreviousDay = { viewModel.previousDay() },
                    onNextDay = { viewModel.nextDay() },
                    onToday = { viewModel.setToday() },
                    onOpenCalendar = { datePickerDialog.show() }
                )
            } else {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                "Mis Días Preferidos",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                "Lecturas y meditaciones guardadas",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = { showFavoritesList = false }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Volver a las lecturas",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier.shadow(2.dp)
                )
            }
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (showSolemnities) {
                SolemnitiesScreen(
                    items = solemnityItems,
                    progress = solemnityProgress,
                    year = solemnityYear,
                    onYearChange = { solemnityYear = it },
                    onSelect = { item ->
                        viewModel.openSolemnity(item.solemnity.dateCode, item.solemnity.optionId)
                        showSolemnities = false
                    }
                )
            } else if (showFavoritesList) {
                FavoritesScreen(
                    favoriteReadings = favoriteReadings,
                    onSelectDate = { code ->
                        viewModel.setDateFromCode(code)
                        showFavoritesList = false
                    },
                    onBack = { showFavoritesList = false }
                )
            } else {
                AnimatedContent(
                    targetState = uiState,
                    transitionSpec = {
                        fadeIn(animationSpec = tween(300)) togetherWith fadeOut(animationSpec = tween(300))
                    },
                    label = "ReadingStateAnimation"
                ) { state ->
                    when (state) {
                        is ReadingUiState.Loading -> {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    CircularProgressIndicator(
                                        color = MaterialTheme.colorScheme.primary,
                                        strokeWidth = 3.dp,
                                        modifier = Modifier.size(48.dp)
                                    )
                                    Text(
                                        "Cargando la Palabra de Dios...",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        "Consultando USCCB Oficial",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.outline
                                    )
                                }
                            }
                        }

                        is ReadingUiState.Error -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(24.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.errorContainer),
                                    shadowElevation = 3.dp,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.padding(24.dp)
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.errorContainer,
                                            modifier = Modifier.size(56.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Default.Refresh,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.size(32.dp)
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(16.dp))
                                        Text(
                                            text = "No se pudieron obtener las lecturas",
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.error,
                                            textAlign = TextAlign.Center
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = state.message,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center
                                        )
                                        Spacer(modifier = Modifier.height(20.dp))
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            OutlinedButton(
                                                onClick = { viewModel.setToday() }
                                            ) {
                                                Text("Ir a Hoy (guardado)")
                                            }
                                            Button(
                                                onClick = { viewModel.refreshCurrentDate() },
                                                modifier = Modifier.testTag("retry_button"),
                                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                                            ) {
                                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Reintentar")
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        is ReadingUiState.Success -> {
                            val kinds = remember(state.sections) { resolveReadingKinds(state.sections) }
                            LazyColumn(
                                contentPadding = PaddingValues(top = 12.dp, bottom = 48.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                // Celebration selector on days with several Masses (Christmas, Assumption...)
                                if (state.options.size > 1) {
                                    item {
                                        ReadingOptionsRow(
                                            options = state.options,
                                            selectedOptionId = state.selectedOptionId,
                                            onSelect = { optionId -> viewModel.selectOption(optionId) }
                                        )
                                    }
                                }

                                // Diagnostic notice if a section heading wasn't recognised (still shown as-is)
                                if (state.warnings.isNotEmpty()) {
                                    item {
                                        SectionWarningsNote(state.warnings)
                                    }
                                }

                                // Liturgical Sections Cards (Primera Lectura, Salmo, Segunda Lectura, Aclamación, Evangelio)
                                itemsIndexed(state.sections) { index, section ->
                                    LiturgicalReadingCard(
                                        section = section,
                                        kind = kinds.getOrElse(index) { classifyReading(section.type) },
                                        fontSizeOffset = fontSizeOffset,
                                        isDarkTheme = isDarkTheme
                                    )
                                }

                                // Liturgical End of Page Blessing
                                item {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 16.dp, bottom = 24.dp)
                                    ) {
                                        Text(
                                            "☩",
                                            style = MaterialTheme.typography.titleLarge,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            "Conferencia de Obispos Católicos de los Estados Unidos",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.outline
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Compact translucent circular button for the header. Plain Box+clickable instead of IconButton:
 * Material3's IconButton enforces a 48dp minimum touch target, so the circles overlapped.
 */
@Composable
private fun HeaderCircleButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 34.dp,
    backgroundColor: Color = Color.White.copy(alpha = 0.20f),
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(backgroundColor, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
        content = content
    )
}

/**
 * Unified liturgical header featuring the sacred altar image as the background,
 * with top actions, celebration title, date, and quick day navigation seamlessly overlaid on top.
 * This maximizes reading space and provides a divine, luminous experience.
 */
@Composable
fun UnifiedLiturgyHeader(
    uiState: ReadingUiState,
    currentDate: Date,
    isViewingToday: Boolean,
    isFavorite: Boolean,
    isDarkTheme: Boolean,
    favoriteCount: Int,
    cachedCount: Int,
    isCurrentDateCached: Boolean,
    isPrefetching: Boolean,
    onToggleTheme: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDecreaseFontSize: () -> Unit,
    onIncreaseFontSize: () -> Unit,
    onToggleFavoritesList: () -> Unit,
    onToggleSolemnitiesList: () -> Unit,
    onPreviousDay: () -> Unit,
    onNextDay: () -> Unit,
    onToday: () -> Unit,
    onOpenCalendar: () -> Unit
) {
    // On narrow phones (e.g. 360dp) the five action buttons must still fit next to the title.
    val compactHeader = LocalConfiguration.current.screenWidthDp < 390
    val actionButtonSize = if (compactHeader) 30.dp else 34.dp
    val actionSpacing = if (compactHeader) 4.dp else 8.dp

    val formattedDateFallback = remember(currentDate) {
        try {
            val sdf = java.text.SimpleDateFormat("EEEE, d 'de' MMMM", java.util.Locale.forLanguageTag("es-ES"))
            sdf.format(currentDate).replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
        } catch (e: Exception) {
            ""
        }
    }

    val displayDate = when (uiState) {
        is ReadingUiState.Success -> uiState.dateDisplay.ifBlank { formattedDateFallback }
        else -> formattedDateFallback
    }

    val displayTitle = when (uiState) {
        is ReadingUiState.Success -> uiState.title.ifBlank { "Lecturas del Día" }
        is ReadingUiState.Loading -> "Cargando lecturas del día..."
        is ReadingUiState.Error -> "Lecturas de la Santa Misa"
    }

    val lectionary = when (uiState) {
        is ReadingUiState.Success -> uiState.lectionary
        else -> ""
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(4.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        Box(
            modifier = Modifier.fillMaxWidth()
        ) {
            // Background Image
            Image(
                painter = painterResource(id = R.drawable.img_liturgy_banner),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )

            // Radiant gradient scrim for contrast, elegance, and readability
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.50f),
                                Color.Black.copy(alpha = 0.65f),
                                Color.Black.copy(alpha = 0.85f)
                            )
                        )
                    )
            )

            // Header elements laid out over the sacred image
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // ROW 1: App Branding & Top Control Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // Sacred Cross badge + App Title (weighted: the actions always get their room)
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (compactHeader) 6.dp else 8.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = SacredGold,
                            modifier = Modifier.size(if (compactHeader) 28.dp else 32.dp),
                            shadowElevation = 2.dp
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    "✝",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = Color(0xFF241500)
                                )
                            }
                        }
                        Column {
                            Text(
                                "Lecturas Diarias",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                if (compactHeader) "Misa Católica" else "Misa Católica · USCCB",
                                style = MaterialTheme.typography.labelSmall,
                                color = SacredGold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Action controls (Font size, Theme, Favorites, Solemnities)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(actionSpacing)
                    ) {
                        // Font A-
                        HeaderCircleButton(
                            onClick = onDecreaseFontSize,
                            modifier = Modifier.testTag("font_decrease_button"),
                            size = actionButtonSize
                        ) {
                            Text(
                                "A-",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                        }

                        // Font A+
                        HeaderCircleButton(
                            onClick = onIncreaseFontSize,
                            modifier = Modifier.testTag("font_increase_button"),
                            size = actionButtonSize
                        ) {
                            Text(
                                "A+",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = SacredGold
                            )
                        }

                        // Theme switch
                        HeaderCircleButton(
                            onClick = onToggleTheme,
                            modifier = Modifier.testTag("theme_toggle_button"),
                            size = actionButtonSize
                        ) {
                            Icon(
                                imageVector = if (isDarkTheme) Icons.Default.LightMode else Icons.Default.DarkMode,
                                contentDescription = if (isDarkTheme) "Modo claro" else "Modo oscuro",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        // Saved readings bookmark
                        HeaderCircleButton(
                            onClick = onToggleFavoritesList,
                            modifier = Modifier.testTag("favorites_list_toggle"),
                            size = actionButtonSize
                        ) {
                            BadgedBox(
                                badge = {
                                    if (favoriteCount > 0) {
                                        Badge(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = Color.White
                                        ) {
                                            Text(favoriteCount.toString(), fontSize = 9.sp)
                                        }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Bookmark,
                                    contentDescription = "Ver mis lecturas guardadas",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        // Solemnities / holy days of obligation
                        HeaderCircleButton(
                            onClick = onToggleSolemnitiesList,
                            modifier = Modifier.testTag("solemnities_toggle"),
                            size = actionButtonSize
                        ) {
                            Text(
                                "⛪",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White
                            )
                        }
                    }
                }

                // ROW 2: Celebration Title, Liturgical Date Badge, Cache Badge & Favorite Heart
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Liturgical date badge
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = SacredGold.copy(alpha = 0.25f),
                            border = BorderStroke(1.dp, SacredGold.copy(alpha = 0.6f))
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text("📅", fontSize = 11.sp)
                                Text(
                                    text = displayDate.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() },
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White
                                )
                            }
                        }

                        // Offline Cache indicator badge
                        if (isCurrentDateCached) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFF1B5E20).copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, Color(0xFF81C784).copy(alpha = 0.7f))
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text("💾", fontSize = 10.sp)
                                    Text(
                                        text = "Sin conexión",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 10.sp
                                        ),
                                        color = Color(0xFFA5D6A7)
                                    )
                                }
                            }
                        } else if (isPrefetching) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFF0D47A1).copy(alpha = 0.40f),
                                border = BorderStroke(1.dp, Color(0xFF64B5F6).copy(alpha = 0.6f))
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text("⚡", fontSize = 10.sp)
                                    Text(
                                        text = "Guardando semana...",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 10.sp
                                        ),
                                        color = Color(0xFFBBDEFB)
                                    )
                                }
                            }
                        }
                    }

                    // Favorite toggle heart button
                    HeaderCircleButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier.testTag("favorite_toggle_button"),
                        size = 32.dp,
                        backgroundColor = if (isFavorite) Color(0xFFE91E63).copy(alpha = 0.35f) else Color.White.copy(alpha = 0.20f)
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = if (isFavorite) "Guardado en favoritos" else "Guardar en favoritos",
                            tint = if (isFavorite) Color(0xFFFF4081) else Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // Celebration Title & Lectionary
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = displayTitle,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.2.sp
                        ),
                        color = Color.White,
                        maxLines = 2
                    )
                    if (lectionary.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = lectionary,
                            style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                            color = SacredGold
                        )
                    }
                }

                // ROW 3: Quick Date Navigation Pill Strip (on top of the header image)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Previous day
                        IconButton(
                            onClick = onPreviousDay,
                            modifier = Modifier
                                .size(34.dp)
                                .testTag("previous_day_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Día anterior",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        // Hoy button
                        Button(
                            onClick = onToday,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isViewingToday) SacredGold else Color.White.copy(alpha = 0.22f),
                                contentColor = if (isViewingToday) Color.Black else Color.White
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .height(30.dp)
                                .testTag("today_button")
                        ) {
                            Text(
                                text = if (isViewingToday) "⭐ Hoy" else "Ir a Hoy",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
                            )
                        }

                        // Next day
                        IconButton(
                            onClick = onNextDay,
                            modifier = Modifier
                                .size(34.dp)
                                .testTag("next_day_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = "Día siguiente",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        // Calendar button
                        IconButton(
                            onClick = onOpenCalendar,
                            modifier = Modifier
                                .size(34.dp)
                                .testTag("calendar_picker_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.CalendarMonth,
                                contentDescription = "Seleccionar fecha en calendario",
                                tint = SacredGold,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Small notice listing sections whose heading wasn't recognised (they are still displayed as-is).
 */
@Composable
private fun SectionWarningsNote(warnings: List<String>) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            warnings.forEach { note ->
                Text(
                    text = "⚠ $note",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }
    }
}

/**
 * Chip row shown on days with several celebrations (Christmas: Vigil / Midnight / Dawn / Day).
 * Selecting one re-fetches that Mass's readings.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReadingOptionsRow(
    options: List<ReadingOption>,
    selectedOptionId: String?,
    onSelect: (String) -> Unit
) {
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { option ->
            val selected = option.id.equals(selectedOptionId, ignoreCase = true)
            Surface(
                onClick = { if (!selected) onSelect(option.id) },
                shape = RoundedCornerShape(50),
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                border = BorderStroke(
                    1.dp,
                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                ),
                shadowElevation = if (selected) 0.dp else 1.dp
            ) {
                Text(
                    text = optionChipLabel(option),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    ),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }
    }
}

/** Short, readable chip labels (the USCCB link texts are long: "Misa vespertina de la vigilia"...). */
private fun optionChipLabel(option: ReadingOption): String = when (option.id.lowercase()) {
    "vigil" -> "Vigilia"
    "night" -> "Medianoche"
    "dawn" -> "Aurora"
    "day" -> "Día"
    "extended" -> "Vigilia extensa"
    "chrism" -> "Misa del Crisma"
    "supper" -> "Cena del Señor"
    "ascension" -> "Ascensión"
    "ordinary" -> "Tiempo ordinario"
    "thanksgiving" -> "Acción de Gracias"
    else -> option.label.removePrefix("Fiesta de ").replaceFirstChar { it.titlecase() }
}

/**
 * Highly polished liturgical reading card with tailored styling for each reading type
 */
@Composable
private fun LiturgicalReadingCard(
    section: ReadingSection,
    kind: ReadingKind,
    fontSizeOffset: Int,
    isDarkTheme: Boolean
) {
    val context = LocalContext.current
    val isGospel = kind == ReadingKind.EVANGELIO
    val isPsalm = kind == ReadingKind.SALMO
    val isAcclamation = kind == ReadingKind.ACLAMACION

    // Liturgical border and styling
    val cardBorder = when {
        isGospel -> BorderStroke(2.dp, if (isDarkTheme) GospelGoldBorderDark else GospelGoldBorderLight)
        isAcclamation -> BorderStroke(1.dp, SacredGold.copy(alpha = 0.6f))
        else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    }

    val cardElevation = if (isGospel) 4.dp else 2.dp

    val cardColor = when {
        isGospel -> if (isDarkTheme) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f) else MaterialTheme.colorScheme.surface
        // Opaque colors on purpose: a translucent color here makes the Surface shadow
        // bleed through the padding and renders as a thick double frame around the text.
        isAcclamation -> if (isDarkTheme) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surface
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = RoundedCornerShape(22.dp),
        color = cardColor,
        border = cardBorder,
        shadowElevation = cardElevation
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            // Section Header Badge
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val badgeIcon = when (kind) {
                        ReadingKind.EVANGELIO -> "☩"
                        ReadingKind.SALMO -> "🎶"
                        ReadingKind.ACLAMACION -> "✨"
                        ReadingKind.SECUENCIA -> "♪"
                        ReadingKind.PRIMERA -> "I"
                        ReadingKind.SEGUNDA -> "II"
                        else -> readingOrdinal(section.type)?.let { romanOrdinal(it) } ?: "✟"
                    }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isGospel) SacredGold else MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = badgeIcon,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (isGospel) Color.Black else MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }

                    Text(
                        text = section.type.uppercase(),
                        style = MaterialTheme.typography.titleSmall,
                        color = if (isGospel) (if (isDarkTheme) GospelGoldBorderDark else MaterialTheme.colorScheme.primary) else MaterialTheme.colorScheme.primary
                    )
                }
            }

            // Biblical Address / Citation
            if (section.address.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.padding(bottom = 14.dp)
                ) {
                    Text(
                        text = section.address,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontStyle = FontStyle.Italic,
                            fontWeight = FontWeight.Medium
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            // Special callout presentation for Psalm Response (Antífona)
            if (isPsalm && section.content.contains("R.")) {
                PsalmFormattedContent(
                    content = section.content,
                    fontSizeOffset = fontSizeOffset
                )
            } else {
                // Scripture Body
                Text(
                    text = parseMarkdown(section.content),
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = (17 + fontSizeOffset).sp,
                        lineHeight = (28 + fontSizeOffset).sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            // Footer specification strictly compliant with user's rules:
            // - Gospel: "PALABRA DEL SEÑOR"
            // - First/Second reading: "PALABRA DE DIOS"
            // - Psalm and Acclamation: NOTHING (ends cleanly)
            val footerText = when {
                isPsalm || isAcclamation || kind == ReadingKind.SECUENCIA -> ""
                isGospel -> "☩ PALABRA DEL SEÑOR"
                else -> "✟ PALABRA DE DIOS"
            }

            HorizontalDivider(
                modifier = Modifier.padding(top = 20.dp, bottom = 12.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (footerText.isNotEmpty()) {
                    Text(
                        text = footerText,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        ),
                        color = if (isGospel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                    )
                } else {
                    Spacer(modifier = Modifier.width(8.dp))
                }

                // Action buttons: Copy & Share
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Copy button
                    IconButton(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val clip = ClipData.newPlainText(section.type, "${section.type}\n${section.address}\n\n${section.content}")
                            clipboard.setPrimaryClip(clip)
                            Toast.makeText(context, "Texto copiado al portapapeles", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = "Copiar texto de esta lectura",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // Share button
                    IconButton(
                        onClick = {
                            val sendIntent = Intent().apply {
                                action = Intent.ACTION_SEND
                                putExtra(Intent.EXTRA_TEXT, "✝ ${section.type}\n📖 ${section.address}\n\n${section.content}\n\n— Lecturas Diarias Misa Católica (USCCB)")
                                type = "text/plain"
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "Compartir ${section.type}"))
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = "Compartir esta lectura",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Formats the responsorial psalm with a distinguished antiphon callout box
 */
@Composable
private fun PsalmFormattedContent(content: String, fontSizeOffset: Int) {
    val lines = content.split("\n")
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.startsWith("R.") || trimmed.startsWith("R/.") || trimmed.startsWith("R/")) {
                // Highlighted Antiphon Callout Box
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    "R",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                        }
                        Text(
                            text = parseMarkdown(trimmed.substringAfter("R.").substringAfter("R/.").substringAfter("R/").trim()),
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = (17 + fontSizeOffset).sp,
                                lineHeight = (26 + fontSizeOffset).sp
                            ),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            } else if (trimmed.isNotBlank()) {
                Text(
                    text = parseMarkdown(trimmed),
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = (17 + fontSizeOffset).sp,
                        lineHeight = (28 + fontSizeOffset).sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

/**
 * "Solemnidades" screen: Honduras' holy days of obligation plus the main solemnities of the year.
 * Movable dates come from Easter; readings are downloaded in background so the list works offline.
 */
@Composable
private fun SolemnitiesScreen(
    items: List<SolemnityItem>,
    progress: SolemnityProgress?,
    year: Int,
    onYearChange: (Int) -> Unit,
    onSelect: (SolemnityItem) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = { onYearChange(year - 1) }) {
                    Icon(
                        imageVector = Icons.Default.ChevronLeft,
                        contentDescription = "Año anterior",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    "Año $year",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                IconButton(onClick = { onYearChange(year + 1) }) {
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = "Año siguiente",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        if (progress != null) {
            item {
                val allDone = progress.total == 0 || progress.done >= progress.total
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (allDone) "✓ Lecturas descargadas para consulta sin conexión"
                            else "Descargando lecturas sin conexión… ${progress.done}/${progress.total}",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        if (!allDone && progress.total > 0) {
                            LinearProgressIndicator(
                                progress = { progress.done.toFloat() / progress.total.toFloat() },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }

        items(items) { item -> SolemnityRow(item, onSelect) }
    }
}

@Composable
private fun SolemnityRow(item: SolemnityItem, onSelect: (SolemnityItem) -> Unit) {
    val s = item.solemnity
    val esLocale = java.util.Locale.forLanguageTag("es-ES")
    val dayNum = remember(s.dateCode) { java.text.SimpleDateFormat("d", java.util.Locale.US).format(s.date.time) }
    val monthAbbr = remember(s.dateCode) {
        java.text.SimpleDateFormat("MMM", esLocale).format(s.date.time).trimEnd('.').uppercase()
    }

    Surface(
        onClick = { onSelect(item) },
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (s.precept) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.size(52.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        dayNum,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (s.precept) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        monthAbbr,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (s.precept) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = s.name,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (s.precept) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    ) {
                        Text(
                            text = if (s.precept) "Precepto" else "Solemnidad",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (s.precept) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    if (item.cached) {
                        Text(
                            text = "✓ sin conexión",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

/**
 * Screen displaying the user's saved favorite readings
 */
@Composable
private fun FavoritesScreen(
    favoriteReadings: List<com.example.data.room.DailyReading>,
    onSelectDate: (String) -> Unit,
    onBack: () -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize()
    ) {

        if (favoriteReadings.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.padding(horizontal = 24.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(100.dp),
                            shadowElevation = 2.dp
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Image(
                                    painter = painterResource(id = R.drawable.img_sacred_cross),
                                    contentDescription = "Cruz sagrada",
                                    modifier = Modifier
                                        .size(80.dp)
                                        .clip(CircleShape)
                                )
                            }
                        }
                        Text(
                            text = "Aún no tienes lecturas guardadas",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "Toca el icono del corazón en la parte superior derecha de cualquier lectura para guardarla en tus días preferidos.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = onBack,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                        ) {
                            Text("Explorar lecturas de hoy")
                        }
                    }
                }
            }
        } else {
            items(favoriteReadings) { fav ->
                Surface(
                    onClick = { onSelectDate(fav.date) },
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    shadowElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(46.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    "✝",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = fav.title,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (fav.lectionary.isNotBlank()) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = fav.lectionary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.Default.Favorite,
                            contentDescription = "Favorito",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

/**
 * Parses bold markdown annotations (`**text**`) into Compose AnnotatedString with bold weight
 */
@Composable
fun parseMarkdown(text: String): AnnotatedString {
    return buildAnnotatedString {
        val parts = text.split("**")
        for ((index, part) in parts.withIndex()) {
            if (index % 2 == 1) {
                withStyle(style = SpanStyle(fontWeight = FontWeight.Bold)) {
                    append(part)
                }
            } else {
                append(part)
            }
        }
    }
}