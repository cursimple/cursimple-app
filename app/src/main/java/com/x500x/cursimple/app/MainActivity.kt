package com.x500x.cursimple.app

import androidx.lifecycle.lifecycleScope
import com.x500x.cursimple.core.data.toLocale
import com.x500x.cursimple.core.plugin.install.isPluginInstallEnabled
import com.x500x.cursimple.feature.plugin.home.PluginHomeRefresh
import com.x500x.cursimple.feature.plugin.home.PluginSyncStamp
import com.x500x.cursimple.feature.plugin.ui.AppOutlinedTextField
import com.x500x.cursimple.feature.plugin.ui.AppAtomicText
import com.x500x.cursimple.feature.plugin.ui.rememberAppHaptics

import com.x500x.cursimple.feature.plugin.ui.AppToolbarIconButton
import com.x500x.cursimple.feature.widget.WidgetDeepLinks
import com.x500x.cursimple.feature.widget.selectTermStartDate
import com.x500x.cursimple.core.data.term.termStartDateIsoOf
import com.x500x.cursimple.core.plugin.logging.PluginLogBuffer
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import com.x500x.cursimple.feature.plugin.ui.AppMotion
import com.x500x.cursimple.feature.plugin.ui.AppOutlinedButton
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.widget.Toast
import android.content.Context
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.automirrored.rounded.ListAlt
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.EventNote
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PriorityHigh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.ListAlt
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import com.x500x.cursimple.feature.plugin.ui.AppModalBottomSheet
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ripple
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.testTag
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.x500x.cursimple.feature.schedule.CalendarMonthPicker
import com.x500x.cursimple.R
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.luminance
import androidx.core.view.WindowCompat
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import androidx.lifecycle.viewmodel.compose.viewModel
import com.x500x.cursimple.app.guide.FirstRunGuideDialog
import com.x500x.cursimple.app.guide.FirstRunPermissionsPage
import com.x500x.cursimple.app.guide.GuidePreferenceActions
import com.x500x.cursimple.app.guide.shouldShowFirstRunGuide
import com.x500x.cursimple.app.guide.shouldReviewFirstRunPermissions
import com.x500x.cursimple.app.theme.ClassScheduleTheme
import com.x500x.cursimple.app.ai.AiImportConfig
import com.x500x.cursimple.app.ai.AiScheduleConversationScreen
import com.x500x.cursimple.app.ai.AiChatHistoryModel
import com.x500x.cursimple.app.ai.AiSetting
import com.x500x.cursimple.app.ai.AiSettings
import com.x500x.cursimple.app.ai.AiTimetables
import com.x500x.cursimple.app.ai.recognizedTerm
import com.x500x.cursimple.app.mcp.ScheduleMcpDialog
import com.x500x.cursimple.app.term.TermStartReminderDialog
import com.x500x.cursimple.app.term.shouldPromptForTermStart
import com.x500x.cursimple.app.term.suggestedTermStartDate
import com.x500x.cursimple.app.ai.AiSchedulePreviewContext
import com.x500x.cursimple.app.ai.AiScheduleImportClient
import com.x500x.cursimple.app.util.ScheduleMetadataExportSnapshot
import com.x500x.cursimple.app.util.ScheduleMetadataExporter
import com.x500x.cursimple.app.util.buildHarmonyWidgetExport
import com.x500x.cursimple.app.webdav.WebDavConfig
import com.x500x.cursimple.app.webdav.WebDavClient
import com.x500x.cursimple.BuildConfig
import com.x500x.cursimple.app.update.UpdateNoticeState
import com.x500x.cursimple.app.update.shouldShowAutomaticUpdateDialog
import com.x500x.cursimple.app.navigation.AnimatedRoutes
import com.x500x.cursimple.app.navigation.NavigationSwitchButton
import com.x500x.cursimple.app.navigation.NavigationSwitchDialog
import com.x500x.cursimple.app.navigation.NavigationTarget
import com.x500x.cursimple.app.navigation.isExamPrepWeek
import com.x500x.cursimple.app.update.shouldShowUpdateBadge
import com.x500x.cursimple.core.data.AppLanguage
import com.x500x.cursimple.core.data.AppLocale
import com.x500x.cursimple.core.data.ThemeAccent
import com.x500x.cursimple.core.kernel.model.allCoursesWith
import com.x500x.cursimple.core.kernel.model.courseWeekPreview
import com.x500x.cursimple.core.kernel.time.WeekStartDay
import com.x500x.cursimple.core.kernel.time.displayWeekStartOf
import com.x500x.cursimple.feature.schedule.CourseSwapScreen
import com.x500x.cursimple.core.kernel.model.isCurrentTermWeek
import com.x500x.cursimple.core.kernel.model.termWeekLabel
import com.x500x.cursimple.core.kernel.model.termWeekText
import com.x500x.cursimple.core.kernel.model.planCourseMove
import com.x500x.cursimple.core.data.ThemeMode
import com.x500x.cursimple.feature.plugin.PluginMarketRoute
import com.x500x.cursimple.feature.plugin.availableUpdateKeys
import com.x500x.cursimple.feature.plugin.PluginUpdateAutoCheck
import com.x500x.cursimple.feature.plugin.PluginMarketViewModel
import com.x500x.cursimple.feature.plugin.PluginMarketViewModelFactory
import androidx.compose.material.icons.rounded.Event
import com.x500x.cursimple.feature.plugin.SchoolImportRoute
import com.x500x.cursimple.feature.schedule.AddCourseDialog
import com.x500x.cursimple.feature.schedule.CourseLibraryRoute
import com.x500x.cursimple.feature.schedule.MemoRoute
import com.x500x.cursimple.feature.schedule.ScheduleItemType
import com.x500x.cursimple.feature.schedule.ScheduleBannerHost
import com.x500x.cursimple.feature.schedule.ScheduleDetailState
import com.x500x.cursimple.feature.schedule.ScheduleRoute
import com.x500x.cursimple.feature.schedule.ScheduleViewMode
import com.x500x.cursimple.feature.schedule.ScheduleViewModel
import com.x500x.cursimple.core.kernel.time.BeijingTime
import com.x500x.cursimple.core.kernel.time.resolveAppTimeZone
import com.x500x.cursimple.feature.schedule.ScheduleViewModelFactory
import com.x500x.cursimple.feature.schedule.time.LocalAppZone
import com.x500x.cursimple.feature.schedule.time.today
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import com.x500x.cursimple.app.navigation.toDestination
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.MoreHoriz
import com.x500x.cursimple.app.navigation.toAppScreen
import com.x500x.cursimple.app.navigation.currentEffectiveLayout
import com.x500x.cursimple.app.navigation.rememberEffectiveLayout
import com.x500x.cursimple.core.data.navigation.NavDestination
import com.x500x.cursimple.core.data.navigation.BUILT_IN_BOTTOM_BAR
import com.x500x.cursimple.feature.plugin.ui.AppCircleIconButton
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import com.x500x.cursimple.feature.plugin.ui.AppAlertDialog
import com.x500x.cursimple.feature.plugin.ui.AppDialogDangerButton
import com.x500x.cursimple.feature.plugin.ui.AppDialogTone
import com.x500x.cursimple.feature.plugin.ui.AppDialogPrimaryButton
import com.x500x.cursimple.feature.plugin.ui.AppDialogSecondaryButton
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.WarningAmber

class MainActivity : ComponentActivity() {

    private val extensionFeedRequest = androidx.compose.runtime.mutableStateOf<String?>(null)

    private val componentAboutRequest = androidx.compose.runtime.mutableStateOf<String?>(null)

    private data class ScheduleOpenRequest(val date: String?, val todayWidgetAnchor: String?)

    private val scheduleOpenRequest = androidx.compose.runtime.mutableStateOf<ScheduleOpenRequest?>(null)

    private val memoRequest = androidx.compose.runtime.mutableStateOf<String?>(null)
    private val memoImportRequest = androidx.compose.runtime.mutableStateOf<android.net.Uri?>(null)
    private val memoCodeImportRequest = androidx.compose.runtime.mutableStateOf<String?>(null)

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocale.wrap(newBase))
    }

    override fun onStart() {
        super.onStart()
        val container = (application as ClassScheduleApplication).appContainer
        container.extensionCoordinator.syncDueInBackground("app_foreground")
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        memoTransferUri(intent)?.let { memoImportRequest.value = it; memoCodeImportRequest.value = null }
        memoTransferCode(intent)?.let { memoCodeImportRequest.value = it; memoImportRequest.value = null }
        intent.getStringExtra(WidgetDeepLinks.EXTRA_OPEN_MEMO)?.let { memoRequest.value = it }
        intent.getStringExtra(EXTRA_OPEN_EXTENSION_FEED)?.let { extensionFeedRequest.value = it }
        intent.getStringExtra(WidgetDeepLinks.EXTRA_OPEN_COMPONENT_ABOUT)?.let { componentAboutRequest.value = it }
        intent.getStringExtra(EXTRA_OPEN_EXTENSION_SETTINGS)?.let { openExtensionSettingsRequest.value = it }
        readScheduleOpenRequest(intent)
    }

    private fun readScheduleOpenRequest(intent: Intent?) {
        val date = com.x500x.cursimple.app.vendor.vendorScheduleDate(intent?.dataString, packageName)
            ?: intent?.getStringExtra(EXTRA_OPEN_SCHEDULE_DATE)
        val widgetAnchor = intent?.getStringExtra(WidgetDeepLinks.EXTRA_TODAY_WIDGET_ANCHOR)
        if (date != null || widgetAnchor != null) {
            scheduleOpenRequest.value = ScheduleOpenRequest(date, widgetAnchor)
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // The process may have started during direct boot, before BOOT_COMPLETED arrived.
        val app = application as ClassScheduleApplication
        app.initializeAfterUnlock()
        val container = app.appContainer
        if (savedInstanceState == null) {
            memoTransferUri(intent)?.let { memoImportRequest.value = it; memoCodeImportRequest.value = null }
            memoTransferCode(intent)?.let { memoCodeImportRequest.value = it; memoImportRequest.value = null }
            intent?.getStringExtra(WidgetDeepLinks.EXTRA_OPEN_MEMO)?.let { memoRequest.value = it }
            intent?.getStringExtra(EXTRA_OPEN_EXTENSION_FEED)?.let { extensionFeedRequest.value = it }
            intent?.getStringExtra(WidgetDeepLinks.EXTRA_OPEN_COMPONENT_ABOUT)?.let { componentAboutRequest.value = it }
            intent?.getStringExtra(EXTRA_OPEN_EXTENSION_SETTINGS)?.let { openExtensionSettingsRequest.value = it }
            readScheduleOpenRequest(intent)
        }
        setContent {
            val prefsViewModel: AppPreferencesViewModel = viewModel(
                factory = AppPreferencesViewModelFactory(
                    container.userPreferencesRepository,
                    refreshScheduleOutputs = { container.refreshScheduleOutputs() },
                ),
            )
            val prefs by prefsViewModel.state.collectAsStateWithLifecycle()
            val widgetPrefsViewModel: WidgetPreferencesViewModel = viewModel(
                factory = WidgetPreferencesViewModelFactory(
                    container.widgetPreferencesRepository,
                    refreshWidgetPresentation = { container.refreshWidgetPresentation() },
                ),
            )
            val widgetPrefs by widgetPrefsViewModel.state.collectAsStateWithLifecycle()

            ClassScheduleTheme(
                themeMode = if (prefs.loaded) prefs.themeMode else ThemeMode.System,
                themeAccent = prefs.themeAccent,
                customAccentArgb = prefs.themeCustomColorArgb,
                paletteStyle = prefs.scheduleCardStyle.coursePaletteStyle,
            ) {
                val lightSystemBars = MaterialTheme.colorScheme.background.luminance() > 0.5f
                val windowBackground = MaterialTheme.colorScheme.background.toArgb()
                androidx.compose.runtime.LaunchedEffect(windowBackground) {
                    window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(windowBackground))
                }
                SideEffect {
                    val controller = WindowCompat.getInsetsController(window, window.decorView)
                    controller.isAppearanceLightStatusBars = lightSystemBars
                    controller.isAppearanceLightNavigationBars = lightSystemBars
                }
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    if (prefs.loaded && !prefs.disclaimerAccepted) {
                        OnboardingGate(
                            onAccept = { prefsViewModel.setDisclaimerAccepted(true) },
                            onReject = { finishAndRemoveTask() },
                        )
                    }
                    if (prefs.loaded && prefs.disclaimerAccepted) {
                    val appZone = resolveAppTimeZone(prefs.appTimeZoneId)
                    val embeddedPageGestures = remember { com.x500x.cursimple.feature.plugin.ui.EmbeddedPageGestures() }
                    val reusableCourses = rememberCourseReuseCatalog(container.termProfileRepository)
                    val registry by container.pluginManager.installedPluginsFlow.collectAsStateWithLifecycle(initialValue = null)
                    val installedPlugins = registry.orEmpty()
                    val timetableRowDefinitions by rememberPluginTimetableRowDefinitions(installedPlugins)
                    androidx.compose.runtime.CompositionLocalProvider(
                        LocalAppZone provides appZone,
                        com.x500x.cursimple.feature.schedule.LocalCourseReuseCatalog provides reusableCourses,
                        com.x500x.cursimple.feature.schedule.LocalPluginTimetableRowPreferences provides prefs.pluginTimetableRowVisibility,
                        com.x500x.cursimple.feature.schedule.LocalPluginTimetableRowDefinitions provides timetableRowDefinitions,
                        com.x500x.cursimple.feature.plugin.ui.LocalEmbeddedPageGestures provides embeddedPageGestures,
                    ) {
                    var currentScreen by rememberSaveable { mutableStateOf(AppScreen.Schedule) }
                    var currentExtension by rememberSaveable { mutableStateOf<String?>(null) }
                    var subScreen by rememberSaveable { mutableStateOf<MainActivity.SubScreen?>(null) }
                    var aiPage by rememberSaveable { mutableStateOf<AiSetting?>(null) }
                    var aiPreviousSubScreen by rememberSaveable { mutableStateOf<MainActivity.SubScreen?>(null) }
                    var openSettingsDestination by rememberSaveable { mutableStateOf<SettingsDestination?>(null) }
                    var settingsResetNonce by rememberSaveable { mutableIntStateOf(0) }
                    var openExtensionSettings by remember { mutableStateOf<String?>(null) }
                    var openMarketExtensionsTab by remember { mutableStateOf(false) }
                    var screenReturnTarget by rememberSaveable(
                        stateSaver = androidx.compose.runtime.saveable.listSaver(
                            save = { target ->
                                if (target == null) emptyList()
                                else listOf(target.screen.name, target.extension.orEmpty(), target.subScreen?.name.orEmpty())
                            },
                            restore = { saved ->
                                if (saved.size < 3) null
                                else runCatching {
                                    ScreenReturnTarget(
                                        screen = AppScreen.valueOf(saved[0]),
                                        extension = saved[1].takeIf { it.isNotEmpty() },
                                        subScreen = saved[2].takeIf { it.isNotEmpty() }?.let(MainActivity.SubScreen::valueOf),
                                    )
                                }.getOrNull()
                            },
                        ),
                    ) { mutableStateOf<ScreenReturnTarget?>(null) }
                    fun openScreen(screen: AppScreen, clearReturn: Boolean = true) {
                        if (clearReturn) {
                            aiPage = null
                            screenReturnTarget = null
                            if (screen == AppScreen.Settings) {
                                openSettingsDestination = null
                                settingsResetNonce += 1
                            }
                        }
                        if (currentScreen != screen || currentExtension != null) {
                            currentExtension = null
                            currentScreen = screen
                            componentAboutRequest.value = null
                        }
                    }
                    fun openSettingsShortcut(destination: SettingsDestination) {
                        screenReturnTarget = ScreenReturnTarget(currentScreen, currentExtension, subScreen)
                        openSettingsDestination = destination
                        subScreen = null
                        openScreen(AppScreen.Settings, clearReturn = false)
                    }
                    fun openPluginsFromCurrent(extensionsTab: Boolean = false, extensionSettingsKey: String? = null) {
                        screenReturnTarget = ScreenReturnTarget(currentScreen, currentExtension, subScreen)
                        if (extensionsTab) openMarketExtensionsTab = true
                        if (extensionSettingsKey != null) openExtensionSettings = extensionSettingsKey
                        subScreen = null
                        openScreen(AppScreen.Plugins, clearReturn = false)
                    }
                    fun returnToTarget(): Boolean {
                        val target = screenReturnTarget ?: return false
                        screenReturnTarget = null
                        aiPage = null
                        openSettingsDestination = null
                        if (target.screen == AppScreen.Settings && target.extension == null && target.subScreen == null &&
                            currentScreen == AppScreen.Settings
                        ) {
                            settingsResetNonce += 1
                        }
                        currentScreen = target.screen
                        currentExtension = target.extension
                        subScreen = target.subScreen
                        componentAboutRequest.value = null
                        return true
                    }
                    val firstRunSession = rememberSaveable { !prefs.firstRunGuideCompleted }
                    var replayFirstRunGuide by rememberSaveable { mutableStateOf(false) }
                    val libraryGrid by remember { lazy { mutableStateOf(GridPreference.Library.load(applicationContext)) } }
                    var memoSearchOpen by rememberSaveable { mutableStateOf(false) }
                    var memoShareOpen by remember { mutableStateOf(false) }
                    var settingsTopBar by remember { mutableStateOf<SettingsTopBar?>(null) }
                    var pluginTopBar by remember { mutableStateOf<com.x500x.cursimple.feature.plugin.PluginTopBar?>(null) }
                    var aboutTopBar by remember { mutableStateOf<AboutTopBar?>(null) }
                    var linkedExtensionContent by remember {
                        mutableStateOf<Triple<com.x500x.cursimple.core.plugin.install.InstalledPluginRecord, com.x500x.cursimple.feature.plugin.extension.ExtensionFeedItem, com.x500x.cursimple.core.kernel.model.ScheduleEvent>?>(null)
                    }
                    val pendingOpenSettings by openExtensionSettingsRequest
                    LaunchedEffect(pendingOpenSettings) {
                        pendingOpenSettings?.let {
                            openScreen(AppScreen.Plugins)
                            openExtensionSettings = it
                            openExtensionSettingsRequest.value = null
                        }
                    }
                    val extensionData by container.extensionCoordinator.store.all.collectAsStateWithLifecycle()
                    val extensionTitles = remember { androidx.compose.runtime.mutableStateMapOf<String, String>() }
                    LaunchedEffect(installedPlugins) {
                        container.extensionCoordinator.store.ensureLoaded()
                        installedPlugins.filter { it.isExtension }.forEach { record ->
                            val manifest = runCatching { container.pluginManager.loadExtensionPackage(record).first }.getOrNull()
                            extensionTitles[record.pluginId] =
                                com.x500x.cursimple.app.extension.ExtensionCoordinator.titleOf(manifest, record)
                            extensionTitles[record.installKey] =
                                com.x500x.cursimple.app.extension.ExtensionCoordinator.titleOf(manifest, record)
                        }
                    }
                    val activeExtensions = remember(installedPlugins, prefs.enabledPluginIds) {
                        com.x500x.cursimple.app.extension.activeExtensionRecords(installedPlugins, prefs.enabledPluginIds)
                    }
                    val effectiveLayout = container.pluginManager.rememberEffectiveLayout(
                        prefs.appLayout, activeExtensions.takeIf { registry != null },
                    )
                    val barItems = effectiveLayout?.items
                    var pendingLayout by rememberSaveable { mutableStateOf<NavigationTarget?>(null) }
                    pendingLayout?.let { target ->
                        NavigationSwitchDialog(
                            target = target,
                            onConfirm = {
                                pendingLayout = null
                                prefsViewModel.setAppLayout(if (target == NavigationTarget.BottomBar) BUILT_IN_BOTTOM_BAR else null)
                            },
                            onDismiss = { pendingLayout = null },
                        )
                    }
                    // A component page that switched back to the drawer stays open until the user leaves it.
                    LaunchedEffect(barItems == null, currentExtension == null, currentScreen) {
                        if (barItems == null && currentExtension == null &&
                            (currentScreen == AppScreen.Me || currentScreen == AppScreen.ComponentsHub)
                        ) {
                            openScreen(AppScreen.Schedule)
                        }
                    }
                    val sidebarExtensions by remember(activeExtensions) {
                        androidx.compose.runtime.derivedStateOf(androidx.compose.runtime.structuralEqualityPolicy()) {
                            activeExtensions.filter { extensionData[it.pluginId]?.host?.showInSidebar != false }
                                .map { it.installKey to (extensionTitles[it.installKey] ?: it.name) }
                        }
                    }
                    val pendingMemo by memoRequest
                    val pendingMemoImport by memoImportRequest
                    val pendingMemoCodeImport by memoCodeImportRequest
                    LaunchedEffect(pendingMemoImport, pendingMemoCodeImport) {
                        if (pendingMemoImport != null || pendingMemoCodeImport != null) {
                            openScreen(AppScreen.Memos)
                        }
                    }
                    LaunchedEffect(pendingMemo) {
                        if (pendingMemo != null) {
                            openScreen(AppScreen.Memos)
                            if (pendingMemo!!.isEmpty()) memoRequest.value = null
                        }
                    }
                    val pendingExtensionFeed by extensionFeedRequest
                    LaunchedEffect(pendingExtensionFeed) {
                        pendingExtensionFeed?.let {
                            currentExtension = it
                            extensionFeedRequest.value = null
                        }
                    }
                    val pendingComponentAbout by componentAboutRequest
                    LaunchedEffect(pendingComponentAbout) {
                        pendingComponentAbout?.let {
                            currentScreen = AppScreen.Plugins
                            currentExtension = it
                        }
                    }
                    val extensionActions = remember {
                        object : com.x500x.cursimple.feature.plugin.extension.ExtensionHostActions {
                            override suspend fun loadPackage(record: com.x500x.cursimple.core.plugin.install.InstalledPluginRecord) =
                                container.pluginManager.loadExtensionPackage(record)

                            override suspend fun loadUi(record: com.x500x.cursimple.core.plugin.install.InstalledPluginRecord) =
                                container.pluginManager.loadExtensionUi(record)

                            override suspend fun loadUi(record: com.x500x.cursimple.core.plugin.install.InstalledPluginRecord, page: com.x500x.cursimple.core.plugin.manifest.PluginExtensionUiPage) =
                                container.pluginManager.loadExtensionUi(record, page)

                            override suspend fun isCurrent(record: com.x500x.cursimple.core.plugin.install.InstalledPluginRecord) =
                                container.pluginManager.getInstalledPlugins().any { it.packageRevision == record.packageRevision }

                            override suspend fun syncNow(record: com.x500x.cursimple.core.plugin.install.InstalledPluginRecord) =
                                container.extensionCoordinator.syncNow(record)

                            override fun syncAfterLogin(record: com.x500x.cursimple.core.plugin.install.InstalledPluginRecord, sessionRevision: Long): Boolean {
                                container.extensionCoordinator.syncAfterLogin(record, sessionRevision)
                                return true
                            }

                            override fun onDataChanged(pluginId: String) =
                                container.extensionCoordinator.onDataChanged(pluginId)

                            override suspend fun markRead(record: com.x500x.cursimple.core.plugin.install.InstalledPluginRecord, itemId: String) =
                                container.extensionCoordinator.markRead(record, itemId)

                            override suspend fun setItemIgnored(record: com.x500x.cursimple.core.plugin.install.InstalledPluginRecord, itemId: String, ignored: Boolean) =
                                container.extensionCoordinator.setItemIgnored(record, itemId, ignored)

                            override suspend fun notificationCommand(record: com.x500x.cursimple.core.plugin.install.InstalledPluginRecord, command: String, payload: kotlinx.serialization.json.JsonObject) =
                                container.notificationDeliveryCoordinator.command(record, command, payload)

                            override suspend fun debugLogs(record: com.x500x.cursimple.core.plugin.install.InstalledPluginRecord): kotlinx.serialization.json.JsonElement =
                                buildJsonArray {
                                    PluginLogBuffer.instance.recentForPlugin(record.pluginId, limit = 80)
                                        .forEach { entry ->
                                            add(buildJsonObject {
                                                put("time", entry.timestampMs)
                                                put("level", entry.level.short)
                                                put("event", entry.event)
                                                put("source", entry.source.token)
                                                put("message", entry.fields.entries.joinToString(", ") { (key, value) -> "$key=$value" })
                                            })
                                        }
                                }

                            override suspend fun applyLayout(record: com.x500x.cursimple.core.plugin.install.InstalledPluginRecord, payload: kotlinx.serialization.json.JsonObject): kotlinx.serialization.json.JsonElement {
                                val repository = container.userPreferencesRepository
                                val saved = repository.preferencesFlow.first()
                                val active = com.x500x.cursimple.app.extension.activeExtensionRecords(
                                    container.pluginManager.getInstalledPlugins(), saved.enabledPluginIds,
                                ).firstOrNull { it.pluginId == record.pluginId }
                                if (active?.installKey != record.installKey) return currentLayout(record)
                                val declared = container.pluginManager.loadExtensionPackage(record).first
                                    .extension?.layouts.orEmpty().map { it.shell }.toSet()
                                val selection = com.x500x.cursimple.feature.plugin.extension.applyLayoutRequest(record.pluginId, declared, payload)
                                if (selection != null) {
                                    repository.setAppLayout(selection)
                                } else if (saved.appLayout?.componentOwnerId == record.pluginId && saved.appLayout?.shell in declared) {
                                    repository.clearComponentLayout(record.pluginId)
                                }
                                return currentLayout(record)
                            }

                            override suspend fun currentLayout(record: com.x500x.cursimple.core.plugin.install.InstalledPluginRecord): kotlinx.serialization.json.JsonElement {
                                val saved = container.userPreferencesRepository.preferencesFlow.first()
                                val effective = container.pluginManager.currentEffectiveLayout(saved)
                                return com.x500x.cursimple.feature.plugin.extension.currentLayoutJson(effective, record.pluginId)
                            }

                            override fun refreshWidget(record: com.x500x.cursimple.core.plugin.install.InstalledPluginRecord) {
                                container.extensionCoordinator.onDataChanged(record.pluginId)
                            }

                            override fun openFeed(pluginId: String) {
                                currentExtension = pluginId
                            }

                            override fun openFeed(record: com.x500x.cursimple.core.plugin.install.InstalledPluginRecord) {
                                currentExtension = record.installKey
                            }
                        }
                    }
                    linkedExtensionContent?.let { (record, opened, event) ->
                        val item = extensionData[record.pluginId]?.items?.firstOrNull { it.id == opened.id } ?: opened
                        com.x500x.cursimple.feature.plugin.extension.ExtensionContentDetailSheet(
                            record = record,
                            item = item,
                            actions = extensionActions,
                            onDismiss = { linkedExtensionContent = null },
                            scheduleEvent = event,
                        )
                    }
                    val onScheduleScreen = currentScreen == AppScreen.Schedule && currentExtension == null
                    LaunchedEffect(pendingMemoImport) { if (pendingMemoImport != null) subScreen = null }
                    var swapTargetDate by rememberSaveable { mutableStateOf<java.time.LocalDate?>(null) }
                    var swapSourceDate by rememberSaveable { mutableStateOf<java.time.LocalDate?>(null) }
                    var showAiImportChat by rememberSaveable { mutableStateOf(false) }
                    fun openAiChat() {
                        if (aiPage == AiSetting.ImportExport) subScreen = aiPreviousSubScreen
                        aiPage = null
                        showAiImportChat = currentScreen != AppScreen.Assistant || currentExtension != null
                    }
                    var showAiConnectionSettings by rememberSaveable { mutableStateOf(false) }
                    var showScheduleMcp by rememberSaveable { mutableStateOf(false) }
                    var showAddMenu by remember { mutableStateOf(false) }
                    var showScheduleEvents by rememberSaveable { mutableStateOf(false) }
                    var endLegend by remember { mutableStateOf(false to false) }
                    val scheduleViewModel: ScheduleViewModel = viewModel(
                        factory = ScheduleViewModelFactory(
                            appContext = applicationContext,
                            scheduleRepository = container.scheduleRepository,
                            pluginManager = container.pluginManager,
                            reminderCoordinator = container.reminderCoordinator,
                            manualCourseRepository = container.manualCourseRepository,
                            courseNoteRepository = container.courseNoteRepository,
                            scheduleEventRepository = container.scheduleEventRepository,
                            memoRepository = container.memoRepository,
                            attendanceRepository = container.attendanceRepository,
                            normalizeTimingProfile = { profile ->
                                container.normalizeTimingProfileForActiveTerm(profile)
                            },
                            onSyncCompleted = { profile -> container.refreshWidgets(profile) },
                            onSyncSucceeded = { pluginId ->
                                PluginSyncStamp.record(this@MainActivity, pluginId)
                                lifecycleScope.launch {
                                    val installed = container.pluginManager.getInstalledPlugins()
                                    val record = installed.firstOrNull { (it.installKey == pluginId || it.pluginId == pluginId) && !it.isExtension }
                                        ?: return@launch
                                    val language = (AppLocale.current(this@MainActivity).toLocale()
                                        ?: resources.configuration.locales[0]).toLanguageTag()
                                    PluginHomeRefresh.refreshAfterLogin(this@MainActivity, record, language) {
                                        val current = container.pluginManager.getInstalledPlugins()
                                        val enabled = container.userPreferencesRepository.preferencesFlow.first().enabledPluginIds
                                        current.any { it.packageRevision == record.packageRevision && isPluginInstallEnabled(it, enabled, current) }
                                    }
                                }
                            },
                            onSchoolTimingImported = { name, profile ->
                                container.widgetPreferencesRepository.selectImportedTimingProfile(name, profile)
                            },
                            onAlarmSyncChecked = {
                                container.userPreferencesRepository.markAlarmPollAt(System.currentTimeMillis())
                            },
                            resolveTimingProfile = { container.widgetPreferencesRepository.timingProfileFlow.first() },
                            timingProfileFlow = container.widgetPreferencesRepository.timingProfileFlow,
                            scheduleImports = container.scheduleImports,
                        ),
                    )
                    val scheduleState by scheduleViewModel.uiState.collectAsStateWithLifecycle()

                    val termProfileViewModel: TermProfileViewModel = viewModel(
                        factory = TermProfileViewModelFactory(
                            termRepo = container.termProfileRepository,
                            userPrefs = container.userPreferencesRepository,
                            onActiveTermChanged = {
                                container.applyActiveTermTimingProfile()
                                container.refreshWidgets()
                            },
                            merger = { ids, name, alignment, anchorTermId -> container.termMerger.merge(ids, name, alignment, anchorTermId) },
                            readTerm = { id -> container.readTermSnapshot(id) },
                            writeTerm = { id, manual, schedule -> container.writeTermCopy(id, manual, schedule) },
                        ),
                    )
                    val termProfileState by termProfileViewModel.state.collectAsStateWithLifecycle()
                    val gitHubSessionKey by container.gitHubSessionKeys.collectAsStateWithLifecycle()
                    val pluginMarketViewModel: PluginMarketViewModel = viewModel(
                        factory = PluginMarketViewModelFactory(
                            pluginManager = container.pluginManager,
                            gitHubRegistryRepository = container.gitHubRegistryRepository,
                            userPreferencesRepository = container.userPreferencesRepository,
                            accountKeyFlow = container.gitHubSessionKeys,
                        ),
                    )
                    val pluginUpdates by remember(pluginMarketViewModel) {
                        pluginMarketViewModel.uiState.map { state ->
                            state.availableUpdateKeys().size to state.showUpdateBadge
                        }.distinctUntilChanged()
                    }.collectAsStateWithLifecycle(initialValue = 0 to false)
                    val pluginAvailableUpdateCount = pluginUpdates.first
                    val pluginUpdateBadgeVisible = pluginUpdates.second && pluginAvailableUpdateCount > 0
                    // Foreground checks cover installed packages. Load the full market on entry.
                    LaunchedEffect(prefs.pluginSources, prefs.componentSources) {
                        pluginMarketViewModel.setSources(prefs.pluginSources, prefs.componentSources)
                    }
                    PluginUpdateAutoCheck(pluginMarketViewModel)
                    fun setActiveTermStartDate(date: LocalDate?) {
                        prefsViewModel.markTermStartUserDecided()
                        val activeTermId = termProfileState.activeTermId
                        if (activeTermId.isNotBlank()) {
                            termProfileViewModel.setStartDate(activeTermId, date)
                        } else {
                            prefsViewModel.setTermStartDate(date)
                        }
                    }

                    val updateNotice = UpdateNoticeState(
                        versionCode = prefs.updateNoticeVersionCode,
                        versionName = prefs.updateNoticeVersionName,
                        ignoredVersionCode = prefs.ignoredUpdateVersionCode,
                    )
                    val updateBadgeVisible = shouldShowUpdateBadge(updateNotice, BuildConfig.VERSION_CODE)

                    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
                    val scope = rememberCoroutineScope()
                    val haptics = rememberAppHaptics()
                    var pendingDrawerDialog by remember { mutableStateOf<(() -> Unit)?>(null) }
                    var pendingDrawerNavJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
                    val drawerMotionEnabled = AppMotion.isMotionEnabled(LocalContext.current)
                    /** Close the drawer and trigger the screen slide once the drawer starts clearing, never dropping navigation on scrim taps. */
                    fun navigateFromDrawer(waitForClose: Boolean = false, action: () -> Unit) {
                        if (!waitForClose) {
                            scope.launch {
                                runCatching { drawerState.close() }
                            }
                            pendingDrawerNavJob?.cancel()
                            if (!drawerMotionEnabled) {
                                action()
                            } else {
                                pendingDrawerNavJob = scope.launch {
                                    kotlinx.coroutines.delay(110)
                                    action()
                                }
                            }
                            return
                        }
                        if (pendingDrawerDialog != null) return
                        pendingDrawerDialog = action
                        scope.launch {
                            var executed = false
                            try {
                                drawerState.close()
                                executed = true
                                pendingDrawerDialog?.invoke()
                            } finally {
                                val remaining = pendingDrawerDialog
                                pendingDrawerDialog = null
                                // If a stray scrim tap interrupted drawerState.close(), still complete the dialog action.
                                if (!executed) remaining?.invoke()
                            }
                        }
                    }
                    // Pages listed on the me page return there instead of to the timetable.
                    val underMe = barItems != null && currentScreen != AppScreen.Me &&
                        currentScreen.toDestination()?.let { it !in barItems } == true
                    val drawerGesturesEnabled = barItems == null && pendingDrawerDialog == null &&
                        !scheduleState.isSyncing && scheduleState.pendingWebSession == null &&
                        (drawerState.isOpen || (currentExtension == null && !embeddedPageGestures.ownsContentGestures))
                    // Turning gestures off mid-drag can cancel the drawer's settle and leave a partial
                    // offset that shifts the whole content pane right with the panel itself hidden.
                    // Settle back to closed only when no drawer animation is already running.
                    androidx.compose.runtime.LaunchedEffect(drawerGesturesEnabled, barItems == null) {
                        if (barItems != null || (!drawerGesturesEnabled && drawerState.currentValue == DrawerValue.Closed && !drawerState.isAnimationRunning)) {
                            runCatching { drawerState.close() }
                        }
                    }
                    var showDatePicker by rememberSaveable { mutableStateOf(false) }
                    var showCurrentWeekDialog by rememberSaveable { mutableStateOf(false) }
                    var pendingCurrentWeek by rememberSaveable { mutableStateOf<Int?>(null) }
                    var requestedTermStartReminder by rememberSaveable { mutableStateOf<String?>(null) }
                    var autoPromptedThisSession by rememberSaveable { mutableStateOf(false) }
                    var dismissedStartReview by rememberSaveable { mutableStateOf<String?>(null) }
                    val startReviews by container.scheduleImports.pendingStartReviews.collectAsStateWithLifecycle(initialValue = emptyMap())
                    var announcementVisible by remember { mutableStateOf(false) }
                    // Explain missed alarms after a force-stop.
                    val appContext = androidx.compose.ui.platform.LocalContext.current.applicationContext
                    var showForceStopPrompt by remember { mutableStateOf(false) }
                    LaunchedEffect(container) {
                        container.forceStopCheck.join()
                        showForceStopPrompt = com.x500x.cursimple.app.reminder.ForceStopMonitor.promptPending(appContext)
                    }
                    if (!firstRunSession && showForceStopPrompt) {
                        AppAlertDialog(
                            tone = AppDialogTone.Warning,
                            onDismissRequest = {
                                showForceStopPrompt = false
                                com.x500x.cursimple.app.reminder.ForceStopMonitor.markPrompted(appContext)
                            },
                            icon = { Icon(Icons.Rounded.WarningAmber, contentDescription = null, modifier = Modifier.size(22.dp)) },
                            title = { Text(stringResource(R.string.force_stop_prompt_title)) },
                            text = { Text(stringResource(R.string.force_stop_prompt_body)) },
                            confirmButton = {
                                AppDialogPrimaryButton(onClick = {
                                    showForceStopPrompt = false
                                    com.x500x.cursimple.app.reminder.ForceStopMonitor.markPrompted(appContext)
                                    openSettingsShortcut(SettingsDestination.Permissions)
                                }) { Text(stringResource(R.string.main_go_to_settings)) }
                            },
                            dismissButton = {
                                AppDialogSecondaryButton(onClick = {
                                    showForceStopPrompt = false
                                    com.x500x.cursimple.app.reminder.ForceStopMonitor.markPrompted(appContext)
                                }) { Text(stringResource(R.string.main_later)) }
                            },
                        )
                    }
                    var showUpdateCheckDialog by rememberSaveable { mutableStateOf(false) }
                    val automaticOffer by prefsViewModel.automaticUpdateOffer.collectAsStateWithLifecycle()
                    val discoveredUpdate = automaticOffer?.takeIf { it.first == prefs.betaUpdatesEnabled }?.second
                    // Close the offer on the tap, even while DataStore is still writing the mute.
                    var deferredOffer by rememberSaveable(prefs.betaUpdatesEnabled) { mutableStateOf<Int?>(null) }
                    fun deferOffer(versionCode: Int) {
                        deferredOffer = versionCode
                        prefsViewModel.setMutedUpdateVersionCode(versionCode)
                    }
                    LaunchedEffect(prefs.autoUpdateEnabled, prefs.betaUpdatesEnabled, automaticOffer?.first) {
                        val offerChannel = automaticOffer?.first ?: return@LaunchedEffect
                        if (!prefs.autoUpdateEnabled || offerChannel != prefs.betaUpdatesEnabled) {
                            prefsViewModel.setAutomaticUpdateOffer(prefs.betaUpdatesEnabled, null)
                        }
                    }
                    AutomaticUpdateCheck(
                        autoCheckEnabled = prefs.autoUpdateEnabled && prefs.firstRunGuideCompleted,
                        betaUpdatesEnabled = prefs.betaUpdatesEnabled,
                        updateNotice = updateNotice,
                        onUpdateFound = prefsViewModel::setUpdateNotice,
                        onUpdateNoticeCleared = prefsViewModel::clearUpdateNotice,
                        onOfferChanged = prefsViewModel::setAutomaticUpdateOffer,
                    )
                    if (showUpdateCheckDialog) {
                        UpdateCheckDialog(
                            autoCheckEnabled = prefs.autoUpdateEnabled,
                            betaUpdatesEnabled = prefs.betaUpdatesEnabled,
                            updateNotice = updateNotice,
                            onAutoCheckEnabledChange = prefsViewModel::setAutoUpdateEnabled,
                            onBetaUpdatesEnabledChange = prefsViewModel::setBetaUpdatesEnabled,
                            onIgnoreUpdateVersion = prefsViewModel::setIgnoredUpdateVersionCode,
                            onUpdateFound = prefsViewModel::setUpdateNotice,
                            onUpdateNoticeCleared = prefsViewModel::clearUpdateNotice,
                            onDismiss = { showUpdateCheckDialog = false },
                        )
                    }
                    if (prefs.firstRunGuideCompleted) {
                        ReleaseAnnouncementGate(
                            lastSeenVersionCode = prefs.lastSeenVersionCode,
                            onSeen = prefsViewModel::setLastSeenVersionCode,
                            announcementAutoPlayEnabled = prefs.announcementAutoPlayEnabled,
                            onDialogVisibleChange = { announcementVisible = it },
                        )
                    }
                    var showThemeSheet by rememberSaveable { mutableStateOf(false) }
                    var showThemeAccentDialog by rememberSaveable { mutableStateOf(false) }
                    var drawerAppearance by rememberSaveable { mutableStateOf<DrawerAppearance?>(null) }
                    var showAppLanguageDialog by rememberSaveable { mutableStateOf(false) }
                    var showWidgetThemeAccentDialog by rememberSaveable { mutableStateOf(false) }
                    var showAddCourseDialog by rememberSaveable { mutableStateOf(false) }
                    var addCourseInitialType by rememberSaveable { mutableStateOf(ScheduleItemType.Course) }
                    var showClearTermStartConfirm by rememberSaveable { mutableStateOf(false) }
                    var showWidgetPicker by rememberSaveable { mutableStateOf(false) }
                    var showClearSheet by rememberSaveable { mutableStateOf(false) }
                    val webDavClient = remember { WebDavClient() }
                    val snackbarHostState = remember { androidx.compose.material3.SnackbarHostState() }
                    var weekOffset by rememberSaveable { mutableIntStateOf(0) }
                    var dayOffset by rememberSaveable { mutableIntStateOf(0) }
                    var scheduleViewMode by rememberSaveable { mutableStateOf(ScheduleViewMode.Week) }
                    var showWeekMenu by remember { mutableStateOf(false) }
                    var syncWasActive by rememberSaveable { mutableStateOf(false) }
                    var lastNavigatedSyncCount by rememberSaveable { mutableIntStateOf(0) }
                    var pendingSystemRingtoneResult by remember {
                        mutableStateOf<((String?) -> Unit)?>(null)
                    }
                    var pendingLocalAudioResult by remember {
                        mutableStateOf<((String?) -> Unit)?>(null)
                    }
                    val systemRingtoneLauncher = rememberLauncherForActivityResult(
                        ActivityResultContracts.StartActivityForResult(),
                    ) { result ->
                        val callback = pendingSystemRingtoneResult
                        pendingSystemRingtoneResult = null
                        if (result.resultCode == Activity.RESULT_OK) {
                            val uri = result.data?.pickedRingtoneUri()
                            callback?.invoke(uri?.toString())
                        }
                    }
                    val localAudioLauncher = rememberLauncherForActivityResult(
                        ActivityResultContracts.OpenDocument(),
                    ) { uri ->
                        val callback = pendingLocalAudioResult
                        pendingLocalAudioResult = null
                        if (uri != null) {
                            val persisted = runCatching {
                                contentResolver.takePersistableUriPermission(
                                    uri,
                                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                                )
                            }.isSuccess
                            if (persisted) {
                                callback?.invoke(uri.toString())
                            } else {
                                Toast.makeText(this, getString(R.string.main_audio_grant_failed), Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                    fun pickSystemRingtone(onPicked: (String?) -> Unit) {
                        pendingSystemRingtoneResult = onPicked
                        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, false)
                            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                            prefs.alarmRingtoneUri?.let {
                                putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, android.net.Uri.parse(it))
                            }
                        }
                        systemRingtoneLauncher.launch(intent)
                    }
                    fun pickLocalAudio(onPicked: (String?) -> Unit) {
                        pendingLocalAudioResult = onPicked
                        localAudioLauncher.launch(arrayOf("audio/*"))
                    }
                    // Save consumed feedback across Activity recreation so locale changes cannot replay old messages.
                    var lastShownStatusMessage by rememberSaveable { mutableStateOf<String?>(null) }
                    var lastSuppressedSyncCount by rememberSaveable { mutableIntStateOf(0) }
                    androidx.compose.runtime.LaunchedEffect(scheduleState.statusMessage) {
                        val message = scheduleState.statusMessage
                        val isSyncCompletion = scheduleState.syncCompletedCount != lastSuppressedSyncCount
                        if (isSyncCompletion) {
                            lastSuppressedSyncCount = scheduleState.syncCompletedCount
                            lastShownStatusMessage = message
                            return@LaunchedEffect
                        }
                        if (message != null && message != lastShownStatusMessage) {
                            lastShownStatusMessage = message
                            snackbarHostState.showSnackbar(message)
                        }
                    }
                    scheduleState.pendingImport?.let { pending ->
                        ImportDiffDialog(
                            diff = pending.diff,
                            suggestedTermName = pending.suggestedTermName,
                            onOverwrite = scheduleViewModel::confirmPendingImportOverwrite,
                            onCreateNewTerm = scheduleViewModel::confirmPendingImportAsNewTerm,
                            onDismiss = scheduleViewModel::dismissPendingImport,
                        )
                    }
                    androidx.compose.runtime.LaunchedEffect(
                        scheduleState.isSyncing,
                        scheduleState.pendingWebSession,
                        scheduleState.schedule,
                        scheduleState.syncCompletedCount,
                    ) {
                        val syncActive = scheduleState.isSyncing || scheduleState.pendingWebSession != null
                        val justCompleted = syncWasActive &&
                            !syncActive &&
                            scheduleState.schedule != null &&
                            scheduleState.syncCompletedCount != lastNavigatedSyncCount
                        if (justCompleted) {
                            lastNavigatedSyncCount = scheduleState.syncCompletedCount
                            openScreen(AppScreen.Schedule)
                            subScreen = null
                            weekOffset = 0
                            dayOffset = 0
                            scheduleViewMode = ScheduleViewMode.Week
                            snackbarHostState.showSnackbar(getString(R.string.sync_back_to_schedule))
                        }
                        syncWasActive = syncActive
                    }
                    androidx.compose.runtime.LaunchedEffect(
                        scheduleState.initialized,
                        scheduleState.schedule,
                        scheduleState.manualCourses,
                        scheduleState.reminderRules,
                        scheduleState.timingProfile,
                        prefs.termStartDate,
                        prefs.debugForcedDateTime,
                    ) {
                        if (scheduleState.initialized) {
                            container.refreshWidgets(scheduleState.timingProfile)
                        }
                    }

                    val effectiveTermStart = prefs.termStartDate
                    val today = prefs.debugForcedDateTime?.toLocalDate() ?: LocalDate.now(appZone)
                    val settingsLocale = LocalConfiguration.current.locales[0]
                    val pendingScheduleOpen by scheduleOpenRequest
                    LaunchedEffect(pendingScheduleOpen, today, prefs.scheduleDisplay.weekStartDay) {
                        val request = pendingScheduleOpen ?: return@LaunchedEffect
                        val fromTodayWidget = request.todayWidgetAnchor != null
                        val openWeek = fromTodayWidget &&
                            !container.widgetPreferencesRepository.themePreferencesFlow.first().openTodayWidgetInDayView
                        val requestedDate = request.date?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                        val target = if (fromTodayWidget && request.todayWidgetAnchor != today.toString()) {
                            today
                        } else {
                            requestedDate ?: today.takeIf { fromTodayWidget }
                        }
                        scheduleOpenRequest.value = null
                        if (target == null) return@LaunchedEffect
                        openScreen(AppScreen.Schedule)
                        subScreen = null
                        dayOffset = ChronoUnit.DAYS.between(today, target).toInt()
                        if (fromTodayWidget) {
                            val weekStart = prefs.scheduleDisplay.weekStartDay
                            weekOffset = ChronoUnit.WEEKS.between(
                                displayWeekStartOf(today, weekStart),
                                displayWeekStartOf(target, weekStart),
                            ).toInt()
                        }
                        scheduleViewMode = if (openWeek) ScheduleViewMode.Week else ScheduleViewMode.Day
                    }
                    val weekPreview = remember(effectiveTermStart, scheduleState.schedule, scheduleState.manualCourses) {
                        if (effectiveTermStart != null) null
                        else courseWeekPreview(scheduleState.schedule.allCoursesWith(scheduleState.manualCourses))
                    }
                    val selectedDayDate = today.plusDays(dayOffset.toLong())
                    val currentWeekIndex = weekPreview?.firstCourseWeek ?: resolveWeekIndexForDate(effectiveTermStart, today)
                    val dayWeekIndex = weekPreview?.sourceWeekForPageDate(today, selectedDayDate, prefs.scheduleDisplay.weekStartDay)
                        ?: resolveWeekIndexForDate(
                        effectiveTermStart,
                        selectedDayDate,
                    )
                    val displayedWeekIndex = when (scheduleViewMode) {
                        ScheduleViewMode.Week -> currentWeekIndex + weekOffset
                        ScheduleViewMode.Day -> dayWeekIndex
                    }
                    // Track user-added blank weeks separately from course-derived weeks.
                    val activeTermExtraWeeks = termProfileState.terms
                        .firstOrNull { it.id == termProfileState.activeTermId }
                        ?.extraWeekCount
                        ?: 0
                    // Exclude the viewed week from inferred totals to avoid a growth loop.
                    val derivedWeeks = remember(
                        scheduleState.schedule,
                        scheduleState.manualCourses,
                        currentWeekIndex,
                    ) {
                        derivedWeekCount(
                            schedule = scheduleState.schedule,
                            manualCourses = scheduleState.manualCourses,
                            currentWeek = currentWeekIndex,
                        )
                    }
                    val weekPickerTotalWeeks = derivedWeeks + activeTermExtraWeeks
                    LaunchedEffect(weekPreview, weekPickerTotalWeeks, scheduleState.initialized) {
                        if (weekPreview != null && scheduleState.initialized) {
                            weekOffset = weekOffset.coerceIn(0, (weekPickerTotalWeeks - currentWeekIndex).coerceAtLeast(0))
                        }
                    }
                    // Use an atomic repository update; UI values can lag repeated taps.
                    val addWeek: () -> Unit = {
                        scope.launch { container.termProfileRepository.adjustActiveTermExtraWeekCount(1) }
                    }
                    val deleteWeek: (Int) -> Unit = { week ->
                        // Only user-added weeks beyond the course range can be removed.
                        if (week > derivedWeeks) {
                            // Step back onto the last remaining week instead of staying on one that no longer exists.
                            val remaining = (weekPickerTotalWeeks - 1).coerceAtLeast(1)
                            val overshoot = displayedWeekIndex - remaining
                            if (overshoot > 0) {
                                when (scheduleViewMode) {
                                    ScheduleViewMode.Week -> weekOffset -= overshoot
                                    ScheduleViewMode.Day -> dayOffset -= overshoot * 7
                                }
                            }
                            scope.launch { container.termProfileRepository.adjustActiveTermExtraWeekCount(-1) }
                        }
                    }

                    @Composable
                    fun AssistantPage(standalone: Boolean) {
                        val aiImportClient = remember { AiScheduleImportClient() }
                        val source = stringResource(R.string.ai_chat_source)
                        LaunchedEffect(aiPage, subScreen) {
                            if (aiPage in listOf(AiSetting.Timetables, AiSetting.ImportExport) && subScreen == null &&
                                screenReturnTarget == null) {
                                subScreen = aiPreviousSubScreen
                                aiPage = null
                            }
                        }
                        if (aiPage == AiSetting.TimeZone) TimeZonePickerDialog(
                            selected = prefs.appTimeZoneId,
                            onDismiss = { aiPage = null },
                            onSelect = { prefsViewModel.setAppTimeZoneId(it); aiPage = null },
                        )
                        val localeTags = LocalConfiguration.current.locales.toLanguageTags()
                        val termContext = remember(prefs.termStartDate, scheduleState.timingProfile, localeTags, today) {
                            buildString {
                                append("Active timetable start date: ${prefs.termStartDate ?: "unknown"}. Today: $today. Reply language when unspecified: $localeTags.")
                                val periods = scheduleState.timingProfile?.slotTimes.orEmpty().take(64).joinToString(", ") {
                                    "${it.startNode}-${it.endNode} ${it.startTime}-${it.endTime}"
                                }
                                if (periods.isNotEmpty()) append(" Period clock times: $periods.")
                            }
                        }
                        AiScheduleConversationScreen(
                            chats = viewModel<AiChatHistoryModel>().chats,
                            config = AiImportConfig(prefs.aiImportApiUrl, prefs.aiImportApiKey, prefs.aiImportModel, prefs.aiImportTimeoutSeconds),
                            client = aiImportClient,
                            termContext = termContext,
                            today = today,
                            visible = aiPage == null,
                            standalone = standalone,
                            onOpenDrawer = if (standalone && barItems == null) {
                                { scope.launch { drawerState.open() } }
                            } else null,
                            drawerBadge = updateBadgeVisible || pluginUpdateBadgeVisible,
                            isBarTab = standalone && barItems?.contains(NavDestination.Assistant) == true,
                            settings = AiSettings(prefs, widgetPrefs, currentWeekIndex, scheduleState.timingProfile, bottomBarActive = barItems != null) { topic ->
                                when (topic) {
                                    AiSetting.ThemeMode -> showThemeSheet = true
                                    AiSetting.Accent -> showThemeAccentDialog = true
                                    AiSetting.Language -> showAppLanguageDialog = true
                                    AiSetting.TermStart -> showDatePicker = true
                                    AiSetting.CurrentWeek -> showCurrentWeekDialog = true
                                    AiSetting.TimeZone -> aiPage = topic
                                    AiSetting.ExternalMcp -> showScheduleMcp = true
                                    AiSetting.AiConnection -> showAiConnectionSettings = true
                                    AiSetting.Timetables, AiSetting.ImportExport -> {
                                        aiPreviousSubScreen = subScreen
                                        aiPage = topic
                                        subScreen = if (topic == AiSetting.Timetables) SubScreen.TermManagement else SubScreen.ImportExport
                                    }
                                    AiSetting.Alarms, AiSetting.Banners -> {
                                        aiPage = topic
                                        screenReturnTarget = ScreenReturnTarget(currentScreen, currentExtension, subScreen)
                                        subScreen = null
                                        openScreen(AppScreen.Reminders, clearReturn = false)
                                    }
                                    else -> {
                                        aiPage = topic
                                        openSettingsShortcut(checkNotNull(topic.page))
                                    }
                                }
                            },
                            mcpToolExecutor = { toolName, toolArgs ->
                                container.scheduleMcpTools.call(toolName, toolArgs) { true }
                            },
                            previewContext = AiSchedulePreviewContext(
                                schedule = scheduleState.schedule, manualCourses = scheduleState.manualCourses,
                                termStart = prefs.termStartDate, timingProfile = scheduleState.timingProfile,
                                temporaryOverrides = prefs.temporaryScheduleOverrides, holidays = prefs.holidayCalendar,
                                events = scheduleState.events, textStyle = prefs.scheduleTextStyle, cardStyle = prefs.scheduleCardStyle,
                                background = prefs.scheduleBackground, display = prefs.scheduleDisplay,
                                adaptColors = prefs.scheduleCustomColorsAdaptToTheme, uiSchema = scheduleState.uiSchema,
                                showEvents = showScheduleEvents, extraWeekCount = activeTermExtraWeeks,
                            ),
                            timetables = AiTimetables(
                                termProfileState,
                                load = container.scheduleMcpTools::timetable,
                                append = container.scheduleMcpTools::appendReviewedCourses,
                                create = { name, reference, courses ->
                                    container.scheduleMcpTools.createReviewedTerm(name, reference, recognizedTerm(courses, source))
                                },
                                recycledCourse = { termId, id ->
                                    container.manualCourseRepository.deletedCoursesFlow.first()
                                        .firstOrNull { it.termId == termId && it.course.id == id }?.course
                                },
                                itemName = { tool, id ->
                                    when (tool) {
                                        "get_memo", "update_memo", "remove_memo", "set_memo_checklist_item" ->
                                            container.memoRepository.notesFlow.first().firstOrNull { it.id == id }?.let {
                                                it.title.ifBlank { it.body.lineSequence().first().take(80) }
                                            }
                                        "remove_course_reminder" -> container.reminderCoordinator.getRules().firstOrNull { it.ruleId == id }?.displayName
                                        "remove_schedule_adjustment" -> prefs.temporaryScheduleOverrides.firstOrNull { it.id == id }?.let {
                                            listOf(it.startDate, it.sourceDate, it.targetDate).filter(String::isNotBlank).joinToString(" → ")
                                        }
                                        else -> null
                                    }
                                },
                            ),
                            onOpenSettings = { showAiConnectionSettings = true },
                            connectionSettings = { connection, useDefault ->
                                if (showAiConnectionSettings) AiImportSettingsSection(
                                    apiUrl = connection.apiUrl, apiKey = connection.apiKey,
                                    model = connection.model, timeoutSeconds = connection.timeoutSeconds,
                                    client = aiImportClient,
                                    onSave = prefsViewModel::setAiImportSettings,
                                    onSaved = { complete ->
                                        if (complete) useDefault()
                                        showAiConnectionSettings = false
                                    },
                                    onClose = { showAiConnectionSettings = false },
                                )
                            },
                            onDismiss = {
                                if (standalone) openScreen(if (underMe) AppScreen.Me else AppScreen.Schedule)
                                else showAiImportChat = false
                            },
                        )
                    }

                    val scheduleDetails = remember(scheduleState.termId, onScheduleScreen) { ScheduleDetailState() }
                    // Let the open drawer consume Back first; other pages return to their caller or timetable.
                    androidx.activity.compose.BackHandler(
                        enabled = subScreen == null &&
                            (screenReturnTarget != null || currentScreen != AppScreen.Schedule || currentExtension != null) &&
                            !drawerState.isOpen,
                    ) {
                        if (currentExtension != null) {
                            currentExtension = null
                            componentAboutRequest.value = null
                        } else if (!returnToTarget()) {
                            openScreen(if (underMe) AppScreen.Me else AppScreen.Schedule)
                        }
                    }

                    ModalNavigationDrawer(
                        drawerState = drawerState,
                        gesturesEnabled = drawerGesturesEnabled,
                        drawerContent = {
                            AppDrawer(
                                drawerLayout = prefs.drawerLayout,
                                currentScreen = currentScreen,
                                extensionEntries = sidebarExtensions,
                                currentExtension = currentExtension,
                                onSelectExtension = {
                                    navigateFromDrawer {
                                        screenReturnTarget = null
                                        currentExtension = it
                                    }
                                },
                                onShowAllExtensions = {
                                    navigateFromDrawer { subScreen = MainActivity.SubScreen.AllExtensions }
                                },
                                termStartDate = prefs.termStartDate,
                                currentWeekIndex = currentWeekIndex,
                                appVersionName = BuildConfig.VERSION_NAME,
                                updateBadgeVisible = updateBadgeVisible,
                                pluginUpdateBadgeVisible = pluginUpdateBadgeVisible,
                                onSelectScreen = {
                                    haptics.click()
                                    navigateFromDrawer { openScreen(it) }
                                },
                                onPickThemeAccent = {
                                    navigateFromDrawer(waitForClose = true) { drawerAppearance = DrawerAppearance.Theme }
                                },
                                onOpenTemporaryOverrides = {
                                    navigateFromDrawer {
                                        openSettingsShortcut(SettingsDestination.TemporaryOverrides)
                                    }
                                },
                                onOpenUpdateCheck = {
                                    navigateFromDrawer(waitForClose = true) { showUpdateCheckDialog = true }
                                },
                                onToggleNavigationLayout = { pendingLayout = NavigationTarget.BottomBar },
                                onPickScheduleBackground = {
                                    navigateFromDrawer(waitForClose = true) { drawerAppearance = DrawerAppearance.Background }
                                },
                            )
                        },
                    ) {
                        Scaffold(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background),
                            containerColor = MaterialTheme.colorScheme.background,
                            snackbarHost = { androidx.compose.material3.SnackbarHost(snackbarHostState) },
                            bottomBar = {
                                if (barItems != null) {
                                    com.x500x.cursimple.app.navigation.AppBottomBar(
                                        items = barItems,
                                        selected = com.x500x.cursimple.app.navigation.selectedBarTab(
                                            barItems,
                                            currentScreen.toDestination(),
                                        ),
                                        meBadge = updateBadgeVisible || (pluginUpdateBadgeVisible && NavDestination.Plugins !in barItems),
                                        pluginBadge = pluginUpdateBadgeVisible,
                                        size = prefs.bottomBarSize,
                                        onSelect = { tab ->
                                            openScreen(when (tab) {
                                                is com.x500x.cursimple.app.navigation.BarTab.Destination -> tab.destination.toAppScreen()
                                                com.x500x.cursimple.app.navigation.BarTab.Me -> AppScreen.Me
                                            })
                                        },
                                    )
                                }
                            },
                            topBar = toolbar@{
                                if (currentScreen == AppScreen.Assistant && currentExtension == null) return@toolbar
                                CenterAlignedTopAppBar(
                                    title = {
                                        if (onScheduleScreen) {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                modifier = Modifier.widthIn(max = 196.dp),
                                            ) {
                                                val isCurrentWeek = isCurrentTermWeek(
                                                    termStart = effectiveTermStart,
                                                    displayedWeekIndex = displayedWeekIndex,
                                                    currentWeekIndex = currentWeekIndex,
                                                )
                                                Surface(
                                                    color = MaterialTheme.colorScheme.surface,
                                                    shape = CircleShape,
                                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                                    shadowElevation = 1.dp,
                                                    modifier = Modifier
                                                        .clip(CircleShape)
                                                        .combinedClickable(
                                                            interactionSource = remember { MutableInteractionSource() },
                                                            indication = androidx.compose.material3.ripple(bounded = true),
                                                            onClick = {
                                                                haptics.click()
                                                                showWeekMenu = true
                                                            },
                                                            onDoubleClick = {
                                                                haptics.tick()
                                                                weekOffset = 0
                                                                dayOffset = 0
                                                            },
                                                        ),
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        modifier = Modifier
                                                            .clip(CircleShape)
                                                            .heightIn(min = 38.dp)
                                                            .padding(start = 16.dp, end = 8.dp),
                                                    ) {
                                                        AppAtomicText(
                                                            text = LocalContext.current.termWeekText(
                                                                if (weekPreview != null) termWeekLabel(weekPreview.displayWeek(displayedWeekIndex))
                                                                else termWeekLabel(effectiveTermStart, displayedWeekIndex),
                                                            ),
                                                            style = MaterialTheme.typography.titleMedium.copy(
                                                                fontSize = 15.sp,
                                                                fontWeight = FontWeight.Bold,
                                                            ),
                                                            color = MaterialTheme.colorScheme.onSurface,
                                                        )
                                                        val topBarMotion = AppMotion.isMotionEnabled(LocalContext.current)
                                                        AnimatedVisibility(
                                                            visible = isCurrentWeek,
                                                            enter = if (topBarMotion) {
                                                                expandHorizontally(tween(200, easing = AppMotion.EmphasizedDecelerate)) +
                                                                    fadeIn(tween(180, easing = AppMotion.EmphasizedDecelerate))
                                                            } else EnterTransition.None,
                                                            exit = if (topBarMotion) {
                                                                shrinkHorizontally(tween(160, easing = AppMotion.EmphasizedAccelerate)) +
                                                                    fadeOut(tween(120, easing = AppMotion.EmphasizedAccelerate))
                                                            } else ExitTransition.None,
                                                        ) {
                                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                                Spacer(Modifier.width(6.dp))
                                                                Surface(
                                                                    color = MaterialTheme.colorScheme.primary,
                                                                    shape = RoundedCornerShape(9.dp),
                                                                ) {
                                                                    AppAtomicText(
                                                                        text = stringResource(R.string.main_this_week),
                                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                                            fontSize = 10.sp,
                                                                            fontWeight = FontWeight.Bold,
                                                                        ),
                                                                        color = MaterialTheme.colorScheme.onPrimary,
                                                                        modifier = Modifier.padding(
                                                                            horizontal = 8.dp,
                                                                            vertical = 2.dp,
                                                                        ),
                                                                    )
                                                                }
                                                            }
                                                        }
                                                        Spacer(Modifier.width(2.dp))
                                                        Icon(
                                                            imageVector = Icons.Rounded.ArrowDropDown,
                                                            contentDescription = stringResource(R.string.main_switch_week),
                                                            tint = MaterialTheme.colorScheme.onSurface,
                                                            modifier = Modifier.size(26.dp),
                                                        )
                                                    }
                                                }
                                                val termLabel = when {
                                                    scheduleViewMode == ScheduleViewMode.Day && effectiveTermStart == null -> ""
                                                    weekPreview != null -> stringResource(R.string.main_drawer_term_start_unset)
                                                    else -> formatTermLabel(effectiveTermStart)
                                                }
                                                val (legendFinal, legendNear) = endLegend
                                                if (termLabel.isNotBlank() || legendFinal || legendNear) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                        modifier = Modifier.padding(top = 2.dp),
                                                    ) {
                                                        if (termLabel.isNotBlank()) {
                                                            Text(
                                                                text = termLabel,
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                maxLines = 1,
                                                            )
                                                        }
                                                        if (legendFinal || legendNear) EndWarningLegendEntry(final = legendFinal, near = legendNear)
                                                    }
                                                }
                                            }
                                        } else {
                                            val titleMotion = AppMotion.isMotionEnabled(LocalContext.current)
                                            val topTitle = currentExtension?.let { extensionTitles[it] }
                                                ?: settingsTopBar?.title?.takeIf { currentScreen == AppScreen.Settings }
                                                ?: pluginTopBar?.title?.takeIf { currentScreen == AppScreen.Plugins }
                                                ?: aboutTopBar?.title?.takeIf { currentScreen == AppScreen.About }
                                                ?: stringResource(currentScreen.labelRes)
                                            AnimatedContent(
                                                targetState = topTitle,
                                                transitionSpec = {
                                                    if (!titleMotion) {
                                                        ContentTransform(EnterTransition.None, ExitTransition.None, sizeTransform = null)
                                                    } else {
                                                        ContentTransform(
                                                            fadeIn(tween(150, easing = AppMotion.EmphasizedDecelerate)),
                                                            fadeOut(tween(80, easing = AppMotion.EmphasizedAccelerate)),
                                                            sizeTransform = null,
                                                        )
                                                    }
                                                },
                                                modifier = Modifier.clipToBounds(),
                                                label = "main_top_bar_title",
                                            ) { title ->
                                                Text(
                                                    text = title,
                                                    style = MaterialTheme.typography.titleMedium.copy(
                                                        fontSize = 16.sp,
                                                    ),
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    },
                                    navigationIcon = {
                                        val settingsBack = settingsTopBar?.onBack
                                            ?.takeIf { currentExtension == null && currentScreen == AppScreen.Settings }
                                        val pluginBack = pluginTopBar?.onBack
                                            ?.takeIf { currentExtension == null && currentScreen == AppScreen.Plugins }
                                        val aboutBack = aboutTopBar?.onBack
                                            ?.takeIf { currentExtension == null && currentScreen == AppScreen.About }
                                        val nestedBack = settingsBack ?: pluginBack ?: aboutBack
                                        val hostBack = if (currentExtension != null) barItems != null else underMe || screenReturnTarget != null
                                        if (nestedBack != null || hostBack) {
                                            AppToolbarIconButton(
                                                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                                                contentDescription = stringResource(R.string.settings_back),
                                                onClick = nestedBack ?: { onBackPressedDispatcher.onBackPressed() },
                                                modifier = if (barItems != null) Modifier.testTag("bar-back") else Modifier,
                                            )
                                        } else if (barItems == null) {
                                            AppDrawerMenuButton(
                                                badge = updateBadgeVisible || pluginUpdateBadgeVisible,
                                                onClick = { scope.launch { drawerState.open() } },
                                            )
                                        }
                                    },
                                    actions = {
                                        if (currentExtension == null && currentScreen == AppScreen.Plugins &&
                                            pluginTopBar == null && pluginAvailableUpdateCount > 0
                                        ) {
                                            val compact = LocalConfiguration.current.screenWidthDp < 350
                                            val batchLabel = stringResource(
                                                com.x500x.cursimple.feature.plugin.R.string.plugin_batch_update_entry_count,
                                                pluginAvailableUpdateCount,
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .padding(end = 12.dp),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Surface(
                                                    onClick = {
                                                        haptics.click()
                                                        pluginMarketViewModel.startBatchUpdate()
                                                    },
                                                    shape = CircleShape,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                                    modifier = Modifier
                                                        .height(36.dp)
                                                        .testTag("plugin-topbar-batch-update"),
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = if (compact) 10.dp else 12.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.SystemUpdate,
                                                            contentDescription = if (compact) batchLabel else null,
                                                            modifier = Modifier.size(16.dp),
                                                        )
                                                        Text(
                                                            text = if (compact) pluginAvailableUpdateCount.toString() else batchLabel,
                                                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.5.sp),
                                                            fontWeight = FontWeight.SemiBold,
                                                            maxLines = 1,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        if (currentExtension == null && currentScreen == AppScreen.Courses) {
                                            var grid by libraryGrid
                                            GridLayoutToggle(grid, Modifier.padding(end = 12.dp).testTag("library-layout-toggle")) {
                                                grid = !grid
                                                GridPreference.Library.save(applicationContext, grid)
                                            }
                                        }
                                        if (currentExtension == null && currentScreen == AppScreen.Memos) {
                                            AppToolbarIconButton(
                                                icon = Icons.Rounded.Share,
                                                contentDescription = stringResource(R.string.main_memo_share),
                                                onClick = { memoShareOpen = true },
                                                selected = memoShareOpen,
                                                modifier = Modifier.testTag("memo-share-action"),
                                            )
                                            AppToolbarIconButton(
                                                icon = Icons.Rounded.Search,
                                                contentDescription = stringResource(R.string.main_memo_search),
                                                onClick = { memoSearchOpen = !memoSearchOpen },
                                                selected = memoSearchOpen,
                                                modifier = Modifier.padding(end = 12.dp).testTag("memo-search-action"),
                                            )
                                        }
                                        if (prefs.loaded && prefs.termStartDate == null && onScheduleScreen) {
                                            IconButton(onClick = { requestedTermStartReminder = termProfileState.activeTermId }) {
                                                Surface(
                                                    shape = CircleShape,
                                                    color = MaterialTheme.colorScheme.errorContainer,
                                                    modifier = Modifier.size(28.dp),
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.PriorityHigh,
                                                            contentDescription = stringResource(R.string.main_set_term_start),
                                                            tint = MaterialTheme.colorScheme.onErrorContainer,
                                                            modifier = Modifier.size(18.dp),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        if (currentExtension == null && currentScreen == AppScreen.Me && barItems != null) {
                                            NavigationSwitchButton(
                                                target = NavigationTarget.Sidebar,
                                                onClick = { pendingLayout = NavigationTarget.Sidebar },
                                                modifier = Modifier.padding(end = 12.dp).testTag("me-layout-toggle"),
                                            )
                                        }
                                        if (onScheduleScreen) {
                                            ScheduleToolbarButton(
                                                label = stringResource(
                                                    if (scheduleViewMode == ScheduleViewMode.Week) R.string.schedule_view_mode_week
                                                    else R.string.schedule_view_mode_day,
                                                ),
                                                selected = scheduleViewMode == ScheduleViewMode.Week,
                                                onClick = {
                                                    scheduleViewMode = if (scheduleViewMode == ScheduleViewMode.Week) {
                                                        dayOffset = 0
                                                        ScheduleViewMode.Day
                                                    } else {
                                                        ScheduleViewMode.Week
                                                    }
                                                },
                                            )
                                            Box {
                                                AppToolbarIconButton(
                                                    icon = Icons.Rounded.Add,
                                                    contentDescription = stringResource(R.string.main_add_to_schedule),
                                                    onClick = { showAddMenu = true },
                                                    highlighted = true,
                                                )
                                                DropdownMenu(
                                                    expanded = showAddMenu,
                                                    onDismissRequest = { showAddMenu = false },
                                                ) {
                                                    DropdownMenuItem(
                                                        text = { Text(stringResource(R.string.main_import_from_school)) },
                                                        leadingIcon = {
                                                            Icon(
                                                                Icons.Rounded.School,
                                                                contentDescription = null,
                                                            )
                                                        },
                                                        onClick = {
                                                            showAddMenu = false
                                                            subScreen = MainActivity.SubScreen.SchoolImport
                                                        },
                                                    )
                                                    DropdownMenuItem(
                                                        text = { Text(stringResource(R.string.main_manage_terms)) },
                                                        leadingIcon = {
                                                            Icon(
                                                                Icons.Rounded.CalendarMonth,
                                                                contentDescription = null,
                                                            )
                                                        },
                                                        onClick = {
                                                            showAddMenu = false
                                                            subScreen = MainActivity.SubScreen.TermManagement
                                                        },
                                                    )
                                                    DropdownMenuItem(
                                                        text = { Text(stringResource(R.string.main_add_course_manually)) },
                                                        leadingIcon = {
                                                            Icon(
                                                                Icons.Rounded.Add,
                                                                contentDescription = null,
                                                            )
                                                        },
                                                        onClick = {
                                                            showAddMenu = false
                                                            addCourseInitialType = ScheduleItemType.Course
                                                            showAddCourseDialog = true
                                                        },
                                                    )
                                                    DropdownMenuItem(
                                                        text = { Text(stringResource(R.string.main_add_event_manually)) },
                                                        leadingIcon = {
                                                            Icon(
                                                                Icons.Rounded.Event,
                                                                contentDescription = null,
                                                            )
                                                        },
                                                        onClick = {
                                                            showAddMenu = false
                                                            addCourseInitialType = ScheduleItemType.Event
                                                            showAddCourseDialog = true
                                                        },
                                                    )
                                                    DropdownMenuItem(
                                                        text = { Text(stringResource(R.string.main_clear_schedule)) },
                                                        leadingIcon = {
                                                            Icon(
                                                                Icons.Rounded.CleaningServices,
                                                                contentDescription = null,
                                                            )
                                                        },
                                                        onClick = {
                                                            showAddMenu = false
                                                            showClearSheet = true
                                                        },
                                                    )
                                                    DropdownMenuItem(
                                                        text = { Text(stringResource(R.string.main_import_export)) },
                                                        leadingIcon = {
                                                            Icon(
                                                                Icons.Rounded.Archive,
                                                                contentDescription = null,
                                                            )
                                                        },
                                                        onClick = {
                                                            showAddMenu = false
                                                            subScreen = MainActivity.SubScreen.ImportExport
                                                        },
                                                    )
                                                    if (scheduleState.events.isNotEmpty()) {
                                                        DropdownMenuItem(
                                                            text = { Text(stringResource(if (showScheduleEvents) R.string.main_hide_schedule_events else R.string.main_show_schedule_events)) },
                                                            leadingIcon = {
                                                                Icon(Icons.Rounded.Event, contentDescription = null)
                                                            },
                                                            onClick = {
                                                                showScheduleEvents = !showScheduleEvents
                                                                showAddMenu = false
                                                            },
                                                        )
                                                    }
                                                }

                                            }
                                        }
                                    },
                                    colors = TopAppBarDefaults.topAppBarColors(
                                        containerColor = MaterialTheme.colorScheme.background,
                                    ),
                                )
                            },
                        ) { innerPadding ->
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(innerPadding),
                            ) {
                                val navigationOrder = barItems ?: prefs.drawerLayout.order
                                fun navigationPosition(screen: AppScreen): Int =
                                    navigationOrder.indexOf(screen.toDestination()).takeIf { it >= 0 }
                                        ?: (navigationOrder.size + if (screen == AppScreen.Me) 0 else screen.navigationRank() + 1)
                                AnimatedRoutes(
                                    target = currentScreen to currentExtension,
                                    routeKey = { (screen, extension) -> extension?.let { "extension:$it" } ?: screen.name },
                                    movesForward = { (source, sourceExtension), (destination, destinationExtension) ->
                                        when {
                                            sourceExtension == null && destinationExtension != null -> true
                                            sourceExtension != null && destinationExtension == null -> false
                                            barItems != null && source == AppScreen.Me -> destination.toDestination() !in barItems
                                            barItems != null && destination == AppScreen.Me -> source.toDestination() in barItems
                                            else -> navigationPosition(destination) >= navigationPosition(source)
                                        }
                                    },
                                ) { (targetScreen, targetExtension) ->
                                val extensionRecord = targetExtension?.let { id ->
                                    installedPlugins.firstOrNull { it.installKey == id && it.isExtension }
                                        ?: activeExtensions.firstOrNull { it.pluginId == id }
                                }
                                if (extensionRecord != null) {
                                    com.x500x.cursimple.feature.plugin.extension.ExtensionFeedScreen(
                                        record = extensionRecord,
                                        actions = extensionActions,
                                        openWidgetAbout = componentAboutRequest.value == extensionRecord.installKey ||
                                            componentAboutRequest.value == extensionRecord.pluginId,
                                        onBack = {
                                            currentExtension = null
                                            componentAboutRequest.value = null
                                        },
                                        onRemove = {
                                            pluginMarketViewModel.removePlugin(extensionRecord.installKey)
                                            openScreen(AppScreen.Plugins)
                                        },
                                        onOpenSettings = {
                                            openPluginsFromCurrent(
                                                extensionsTab = true,
                                                extensionSettingsKey = extensionRecord.installKey,
                                            )
                                        },
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else when (targetScreen) {
                                    AppScreen.Assistant -> Box(Modifier.fillMaxSize().consumeWindowInsets(innerPadding)) {
                                        AssistantPage(standalone = true)
                                    }

                                    AppScreen.Me -> com.x500x.cursimple.app.navigation.MeScreen(
                                        overflow = com.x500x.cursimple.core.data.navigation.bottomBarOverflow(barItems.orEmpty()),
                                        weekLabel = LocalContext.current.termWeekText(
                                            if (weekPreview != null) termWeekLabel(weekPreview.displayWeek(currentWeekIndex))
                                            else termWeekLabel(effectiveTermStart, currentWeekIndex),
                                        ),
                                        termLabel = formatTermLabel(effectiveTermStart),
                                        examPrep = isExamPrepWeek(effectiveTermStart?.let { currentWeekIndex }, weekPickerTotalWeeks),
                                        versionName = BuildConfig.VERSION_NAME,
                                        updateBadge = updateBadgeVisible,
                                        badgeFor = { destination ->
                                            (updateBadgeVisible && destination == com.x500x.cursimple.core.data.navigation.NavDestination.About) ||
                                                (pluginUpdateBadgeVisible && destination == com.x500x.cursimple.core.data.navigation.NavDestination.Plugins)
                                        },
                                        onOpen = { openScreen(it.toAppScreen()) },
                                        onShortcut = { id ->
                                            when (id) {
                                                "action.theme" -> showThemeAccentDialog = true
                                                "action.background" -> openSettingsShortcut(SettingsDestination.ScheduleBackground)
                                                "action.overrides" -> openSettingsShortcut(SettingsDestination.TemporaryOverrides)
                                                "action.update" -> showUpdateCheckDialog = true
                                            }
                                        },
                                        onOpenUpdate = { showUpdateCheckDialog = true },
                                        modifier = Modifier.fillMaxSize(),
                                    )

                                    AppScreen.ComponentsHub -> com.x500x.cursimple.app.navigation.ComponentsHubScreen(
                                        entries = sidebarExtensions,
                                        current = currentExtension,
                                        onOpen = { currentExtension = it },
                                        onOpenMarket = {
                                            openPluginsFromCurrent(extensionsTab = true)
                                        },
                                        modifier = Modifier.fillMaxSize(),
                                    )

                                    AppScreen.Schedule -> ScheduleRoute(
                                        viewModel = scheduleViewModel,
                                        overrideTermStart = prefs.termStartDate,
                                        weekOffset = weekOffset,
                                        // Bound backward navigation by the current pre-term week or week one.
                                        minWeekOffset = if (weekPreview != null) 0 else (1 - currentWeekIndex).coerceAtMost(0),
                                        maxWeekOffset = weekPickerTotalWeeks - currentWeekIndex,
                                        termWeekCount = weekPickerTotalWeeks,
                                        onAddWeek = addWeek,
                                        onPrevWeek = { weekOffset -= 1 },
                                        onNextWeek = { weekOffset += 1 },
                                        onWeekOffsetChange = { weekOffset = it },
                                        viewMode = scheduleViewMode,
                                        dayOffset = dayOffset,
                                        onPrevDay = { dayOffset -= 1 },
                                        onNextDay = { dayOffset += 1 },
                                        onDayOffsetChange = { dayOffset = it },
                                        onResetDay = { dayOffset = 0 },
                                        onOpenPluginMarket = { openPluginsFromCurrent() },
                                        onSetViewMode = { scheduleViewMode = it },
                                        onOpenLinkedEvent = { event ->
                                            val found = installedPlugins.asSequence().filter { it.isExtension }.mapNotNull { record ->
                                                val data = extensionData[record.pluginId] ?: return@mapNotNull null
                                                com.x500x.cursimple.app.extension.ExtensionScheduleBridge.findSource(event, data)?.let { record to it }
                                            }.firstOrNull()
                                            if (found != null) linkedExtensionContent = Triple(found.first, found.second, event)
                                            found != null
                                        },
                                        scheduleTextStyle = prefs.scheduleTextStyle,
                                        scheduleCardStyle = prefs.scheduleCardStyle,
                                        scheduleBackground = prefs.scheduleBackground,
                                        scheduleDisplay = prefs.scheduleDisplay,
                                        scheduleEventReminder = prefs.scheduleEventReminder,
                                        scheduleBanner = prefs.scheduleBanner,
                                        detailState = scheduleDetails,
                                        customColorsAdaptToTheme = prefs.scheduleCustomColorsAdaptToTheme,
                                        temporaryScheduleOverrides = prefs.temporaryScheduleOverrides,
                                        holidayCalendar = prefs.holidayCalendar,
                                        onUpsertTemporaryScheduleOverride = prefsViewModel::upsertTemporaryScheduleOverride,
                                        onRemoveTemporaryScheduleOverride = prefsViewModel::removeTemporaryScheduleOverride,
                                        onUpsertHolidayEntry = prefsViewModel::upsertHolidayCalendarEntry,
                                        onRemoveHolidayEntry = { date ->
                                            prefsViewModel.removeHolidayCalendarEntry(date.toString())
                                        },
                                        onSetCustomCourseColor = prefsViewModel::setCustomCourseColor,
                                        showEvents = showScheduleEvents,
                                        onShowEventsChange = { showScheduleEvents = it },
                                        onEndWarningLegendChange = { final, near -> endLegend = final to near },
                                        modifier = Modifier.fillMaxSize(),
                                    )

                                    AppScreen.Plugins -> CompositionLocalProvider(
                                        com.x500x.cursimple.feature.plugin.LocalPluginHostTopBar provides true,
                                    ) { PluginMarketRoute(
                                        pluginMarketViewModel = pluginMarketViewModel,
                                        pluginSources = prefs.pluginSources,
                                        componentSources = prefs.componentSources,
                                        accountKey = gitHubSessionKey,
                                        enabledPluginIds = prefs.enabledPluginIds,
                                        syncingPluginId = if (scheduleState.isSyncing) scheduleState.pluginId else null,
                                        missingComponents = scheduleState.missingComponents,
                                        pendingWebSession = scheduleState.pendingWebSession,
                                        onSetPluginEnabled = prefsViewModel::setPluginEnabled,
                                        onSyncPlugin = scheduleViewModel::syncSchedule,
                                        onOpenSchoolPortal = scheduleViewModel::startSchoolPortal,
                                        onCompleteWebSession = scheduleViewModel::completeWebSession,
                                        onCancelWebSession = scheduleViewModel::cancelWebSession,
                                        modifier = Modifier.fillMaxSize(),
                                        syncStatusMessage = scheduleState.statusMessage,
                                        extensionActions = extensionActions,
                                        openExtensionPluginId = openExtensionSettings,
                                        onExtensionOpenConsumed = { openExtensionSettings = null },
                                        openExtensionsTab = openMarketExtensionsTab,
                                        onExtensionsTabConsumed = { openMarketExtensionsTab = false },
                                        onTopBarChange = { pluginTopBar = it },
                                        onCloseDirectExtensionSettings = if (screenReturnTarget?.extension != null) ({ returnToTarget() }) else null,
                                        onPluginRemoved = { removedKey ->
                                            if (screenReturnTarget?.extension == removedKey) {
                                                screenReturnTarget = null
                                            }
                                        },
                                    ) }

                                    AppScreen.Courses -> CourseLibraryRoute(
                                        viewModel = scheduleViewModel,
                                        grid = libraryGrid.value,
                                        customCourseColors = prefs.scheduleCardStyle.customCourseColors,
                                        onSetCustomCourseColor = prefsViewModel::setCustomCourseColor,
                                        scheduleDisplay = prefs.scheduleDisplay,
                                        maxWeekCount = resolveWeekPickerTotalWeeks(
                                            schedule = scheduleState.schedule,
                                            manualCourses = scheduleState.manualCourses,
                                            currentWeek = currentWeekIndex,
                                            extraWeekCount = activeTermExtraWeeks,
                                        ),
                                        termStartDate = prefs.termStartDate,
                                        modifier = Modifier.fillMaxSize(),
                                    )

                                    AppScreen.Memos -> MemoRoute(
                                        viewModel = scheduleViewModel,
                                        terms = termProfileState.terms,
                                        activeTermId = termProfileState.activeTermId,
                                        modifier = Modifier.fillMaxSize(),
                                        searchOpen = memoSearchOpen,
                                        onCloseSearch = { memoSearchOpen = false },
                                        openNoteId = pendingMemo?.takeIf { it.isNotBlank() },
                                        onNoteOpened = { memoRequest.value = null },
                                        shareOpen = memoShareOpen,
                                        onCloseShare = { memoShareOpen = false },
                                        importUri = pendingMemoImport,
                                        importCode = pendingMemoCodeImport,
                                        onCloseImport = { memoImportRequest.value = null; memoCodeImportRequest.value = null },
                                    )

                                    AppScreen.Reminders -> RemindersScreen(
                                        openAlarms = aiPage == AiSetting.Alarms,
                                        classNotice = prefs.classNotice,
                                        scheduleEventReminder = prefs.scheduleEventReminder,
                                        scheduleBanner = prefs.scheduleBanner,
                                        onScheduleBannerEnabledChange = prefsViewModel::setScheduleBannerEnabled,
                                        onScheduleBannerUpcomingClassEnabledChange = prefsViewModel::setScheduleBannerUpcomingClassEnabled,
                                        onScheduleBannerUpcomingClassMinutesChange = prefsViewModel::setScheduleBannerUpcomingClassMinutes,
                                        onScheduleBannerFestivalsEnabledChange = prefsViewModel::setScheduleBannerFestivalsEnabled,
                                        onScheduleBannerSolarTermsEnabledChange = prefsViewModel::setScheduleBannerSolarTermsEnabled,
                                        onScheduleBannerDailyTipsEnabledChange = prefsViewModel::setScheduleBannerDailyTipsEnabled,
                                        onClassNoticeEnabledChange = prefsViewModel::setClassNoticeEnabled,
                                        onScheduleEventReminderEnabledChange = prefsViewModel::setScheduleEventReminderEnabled,
                                        onScheduleEventReminderAdvanceMinutesChange = prefsViewModel::setScheduleEventReminderAdvanceMinutes,
                                        onClassNoticeAdvanceMinutesChange =
                                            prefsViewModel::setClassNoticeAdvanceMinutes,
                                        onClassNoticeHeadsUpChange =
                                            prefsViewModel::setClassNoticeHeadsUpEnabled,
                                        onClassNoticeVibrationChange =
                                            prefsViewModel::setClassNoticeVibrationEnabled,
                                        onClassNoticeLockScreenChange =
                                            prefsViewModel::setClassNoticeLockScreenEnabled,
                                        onClassNoticeFocusChange =
                                            prefsViewModel::setClassNoticeFocusNotificationEnabled,
                                        onClassNoticeSkinChange = prefsViewModel::setClassNoticeSkin,
                                        onClassNoticeAnimationChange = prefsViewModel::setClassNoticeAnimation,
                                        onClassNoticeBlurChange = prefsViewModel::setClassNoticeBlurEnabled,
                                        onClassNoticeBlurStrengthChange =
                                            prefsViewModel::setClassNoticeBlurStrength,
                                        onClassNoticeBannerDurationChange =
                                            prefsViewModel::setClassNoticeBannerDurationSeconds,
                                        onClassNoticeEveningBriefingChange =
                                            prefsViewModel::setEveningBriefingEnabled,
                                        onClassNoticeTransitReminderChange =
                                            prefsViewModel::setTransitReminderEnabled,
                                        onClassNoticeExamAlertChange =
                                            prefsViewModel::setExamAlertEnabled,
                                        alarmsContent = { alarmsModifier ->
                                            SettingsRoute(
                                                viewModel = scheduleViewModel,
                                                alarmRingtoneUri = prefs.alarmRingtoneUri,
                                                alarmAlertMode = prefs.alarmAlertMode,
                                                alarmRingDurationSeconds = prefs.alarmRingDurationSeconds,
                                                alarmRepeatIntervalSeconds = prefs.alarmRepeatIntervalSeconds,
                                                alarmRepeatCount = prefs.alarmRepeatCount,
                                                onAlarmRingtoneUriChange = prefsViewModel::setAlarmRingtoneUri,
                                                onAlarmAlertModeChange = prefsViewModel::setAlarmAlertMode,
                                                onAlarmRingDurationSecondsChange = prefsViewModel::setAlarmRingDurationSeconds,
                                                onAlarmRepeatIntervalSecondsChange = prefsViewModel::setAlarmRepeatIntervalSeconds,
                                                onAlarmRepeatCountChange = prefsViewModel::setAlarmRepeatCount,
                                                onPickSystemRingtone = ::pickSystemRingtone,
                                                onPickLocalAudio = ::pickLocalAudio,
                                                modifier = alarmsModifier,
                                            )
                                        },
                                        modifier = Modifier.fillMaxSize(),
                                    )

                                    AppScreen.Settings -> AppSettingsRoute(
                                        themeMode = prefs.themeMode,
                                        themeAccentLabel = themeAccentLabel(prefs.themeAccent, prefs.themeCustomColorArgb),
                                        termStartDate = prefs.termStartDate,
                                        termStartUserDecided = prefs.termStartUserDecided,
                                        scheduleTextStyle = prefs.scheduleTextStyle,
                                        scheduleCardStyle = prefs.scheduleCardStyle,
                                        scheduleBackground = prefs.scheduleBackground,
                                        scheduleDisplay = prefs.scheduleDisplay,
                                        scheduleCustomColorsAdaptToTheme =
                                            prefs.scheduleCustomColorsAdaptToTheme,
                                        widgetThemePreferences = widgetPrefs,
                                        currentWeekIndex = currentWeekIndex,
                                        alarmRingDurationSeconds = prefs.alarmRingDurationSeconds,
                                        alarmRepeatIntervalSeconds = prefs.alarmRepeatIntervalSeconds,
                                        alarmRepeatCount = prefs.alarmRepeatCount,
                                        temporaryScheduleOverrides = prefs.temporaryScheduleOverrides,
                                        appTimeZoneId = prefs.appTimeZoneId,
                                        pluginSources = prefs.pluginSources,
                                        componentSources = prefs.componentSources,
                                        marketSourceServices = container.marketSourceServices,
                                        privateFilesProviderEnabled = prefs.privateFilesProviderEnabled,
                                        webDavUrl = prefs.webDavUrl,
                                        webDavUsername = prefs.webDavUsername,
                                        webDavPassword = prefs.webDavPassword,
                                        advancedToolsEnabled = prefs.advancedToolsEnabled,
                                        debugForcedDateTime = prefs.debugForcedDateTime,
                                        onPickThemeMode = { showThemeSheet = true },
                                        onPickThemeAccent = { showThemeAccentDialog = true },
                                        appLanguage = prefs.appLanguage,
                                        onPickAppLanguage = { showAppLanguageDialog = true },
                                        onPickTermStartDate = { showDatePicker = true },
                                        onPickCurrentWeek = { showCurrentWeekDialog = true },
                                        onClearTermStartDate = { showClearTermStartConfirm = true },
                                        onScheduleCourseTextSizeSpChange = prefsViewModel::setScheduleCourseTextSizeSp,
                                        onScheduleCourseTextColorArgbChange = prefsViewModel::setScheduleCourseTextColorArgb,
                                        onScheduleExamTextSizeSpChange = prefsViewModel::setScheduleExamTextSizeSp,
                                        onScheduleExamTextColorArgbChange = prefsViewModel::setScheduleExamTextColorArgb,
                                        onScheduleHeaderTextSizeSpChange = prefsViewModel::setScheduleHeaderTextSizeSp,
                                        onScheduleHeaderTextColorArgbChange = prefsViewModel::setScheduleHeaderTextColorArgb,
                                        onScheduleTodayHeaderBackgroundColorArgbChange =
                                            prefsViewModel::setScheduleTodayHeaderBackgroundColorArgb,
                                        onScheduleTextHorizontalCenterChange = prefsViewModel::setScheduleTextHorizontalCenter,
                                        onScheduleTextVerticalCenterChange = prefsViewModel::setScheduleTextVerticalCenter,
                                        onScheduleAutoShrinkLongTitlesChange = prefsViewModel::setScheduleAutoShrinkLongTitles,
                                        onScheduleTruncationEllipsisChange = prefsViewModel::setScheduleTruncationEllipsis,
                                        classNotice = prefs.classNotice,
                                        onClassNoticeEnabledChange = prefsViewModel::setClassNoticeEnabled,
                                        onClassNoticeAdvanceMinutesChange =
                                            prefsViewModel::setClassNoticeAdvanceMinutes,
                                        onClassNoticeHeadsUpChange =
                                            prefsViewModel::setClassNoticeHeadsUpEnabled,
                                        onClassNoticeVibrationChange =
                                            prefsViewModel::setClassNoticeVibrationEnabled,
                                        onClassNoticeLockScreenChange =
                                            prefsViewModel::setClassNoticeLockScreenEnabled,
                                        onClassNoticeFocusChange =
                                            prefsViewModel::setClassNoticeFocusNotificationEnabled,
                                        onClassNoticeSkinChange =
                                            prefsViewModel::setClassNoticeSkin,
                                        onClassNoticeAnimationChange =
                                            prefsViewModel::setClassNoticeAnimation,
                                        onClassNoticeBlurChange =
                                            prefsViewModel::setClassNoticeBlurEnabled,
                                        onClassNoticeBlurStrengthChange =
                                            prefsViewModel::setClassNoticeBlurStrength,
                                        onClassNoticeBannerDurationChange =
                                            prefsViewModel::setClassNoticeBannerDurationSeconds,
                                        onClassNoticeEveningBriefingChange =
                                            prefsViewModel::setEveningBriefingEnabled,
                                        onClassNoticeTransitReminderChange =
                                            prefsViewModel::setTransitReminderEnabled,
                                        onClassNoticeExamAlertChange =
                                            prefsViewModel::setExamAlertEnabled,
                                        onCoursePaletteStyleChange = prefsViewModel::setCoursePaletteStyle,
                                        onScheduleCourseCornerRadiusDpChange = prefsViewModel::setScheduleCourseCornerRadiusDp,
                                        onScheduleCourseCardHeightDpChange = prefsViewModel::setScheduleCourseCardHeightDp,
                                        onScheduleOpacityPercentChange = prefsViewModel::setScheduleOpacityPercent,
                                        onScheduleInactiveCourseOpacityPercentChange = prefsViewModel::setScheduleInactiveCourseOpacityPercent,
                                        onScheduleGridBorderColorArgbChange = prefsViewModel::setScheduleGridBorderColorArgb,
                                        onScheduleGridBorderOpacityPercentChange = prefsViewModel::setScheduleGridBorderOpacityPercent,
                                        onScheduleGridBorderWidthDpChange = prefsViewModel::setScheduleGridBorderWidthDp,
                                        onScheduleGridBorderDashedChange = prefsViewModel::setScheduleGridBorderDashed,
                                        onScheduleBackgroundColorArgbChange = prefsViewModel::setScheduleBackgroundColorArgb,
                                        onScheduleBackgroundImageUriChange = prefsViewModel::setScheduleBackgroundImageUri,
                                        onScheduleBackgroundImageTransparencyPercentChange =
                                            prefsViewModel::setScheduleBackgroundImageTransparencyPercent,
                                        onClearScheduleBackgroundImage = prefsViewModel::clearScheduleBackgroundImage,
                                        onScheduleBackgroundUseHeaderColor =
                                            prefsViewModel::setScheduleBackgroundUseHeaderColor,
                                        onScheduleCustomColorsAdaptToThemeChange =
                                            prefsViewModel::setScheduleCustomColorsAdaptToTheme,
                                        onScheduleNodeColumnTimeEnabledChange = prefsViewModel::setScheduleNodeColumnTimeEnabled,
                                        onScheduleSaturdayVisibleChange = prefsViewModel::setScheduleSaturdayVisible,
                                        onScheduleWeekStartDayChange =
                                            prefsViewModel::setScheduleWeekStartDay,
                                        onCourseDragEnabledChange =
                                            prefsViewModel::setCourseDragEnabled,
                                        onSchedulePinchZoomEnabledChange =
                                            prefsViewModel::setSchedulePinchZoomEnabled,
                                        onTodayOverviewEnabledChange = prefsViewModel::setTodayOverviewEnabled,
                                        onCourseEndWarningModeChange = prefsViewModel::setCourseEndWarningMode,
                                        onCourseSessionCountIncludeHolidaysChange = prefsViewModel::setCourseSessionCountIncludeHolidays,
                                        onScheduleWeekendVisibleChange = prefsViewModel::setScheduleWeekendVisible,
                                        onScheduleRowFitModeChange = prefsViewModel::setScheduleRowFitMode,
                                        onScheduleAutoScrollWhenCrowdedChange = prefsViewModel::setScheduleAutoScrollWhenCrowded,
                                        onScheduleLocationVisibleChange = prefsViewModel::setScheduleLocationVisible,
                                        onScheduleLocationAtPrefixChange = prefsViewModel::setScheduleLocationAtPrefix,
                                        onScheduleTeacherVisibleChange = prefsViewModel::setScheduleTeacherVisible,
                                        onTotalScheduleDisplayChange = prefsViewModel::setTotalScheduleDisplayEnabled,
                                        onScheduleTimelineIndicatorEnabledChange = prefsViewModel::setTimelineIndicatorEnabled,
                                        onScheduleGridDashedLinesEnabledChange = prefsViewModel::setGridDashedLinesEnabled,
                                        onInactiveCourseDisplayModeChange = prefsViewModel::setInactiveCourseDisplayMode,
                                        onDayViewEventsEnabledChange = prefsViewModel::setDayViewEventsEnabled,
                                        onScheduleTimeColumnWidthDpChange = prefsViewModel::setTimeColumnWidthDp,
                                        onAlarmRingDurationSecondsChange = prefsViewModel::setAlarmRingDurationSeconds,
                                        onAlarmRepeatIntervalSecondsChange = prefsViewModel::setAlarmRepeatIntervalSeconds,
                                        onAlarmRepeatCountChange = prefsViewModel::setAlarmRepeatCount,
                                        onUpsertTemporaryScheduleOverride = prefsViewModel::upsertTemporaryScheduleOverride,
                                        onRemoveTemporaryScheduleOverride = prefsViewModel::removeTemporaryScheduleOverride,
                                        onClearTemporaryScheduleOverrides = prefsViewModel::clearTemporaryScheduleOverrides,
                                        holidayCalendar = prefs.holidayCalendar,
                                        onUpsertHolidayCalendarEntry = prefsViewModel::upsertHolidayCalendarEntry,
                                        onRemoveHolidayCalendarEntry = prefsViewModel::removeHolidayCalendarEntry,
                                        onClearHolidayCalendarEntries = prefsViewModel::clearHolidayCalendarEntries,
                                        onHolidayCalendarBuiltInEnabledChange =
                                            prefsViewModel::setHolidayCalendarBuiltInEnabled,
                                        skipRemindersOnHoliday = prefs.skipRemindersOnHoliday,
                                        onSkipRemindersOnHolidayChange =
                                            prefsViewModel::setSkipRemindersOnHoliday,
                                        alarmKeepAliveEnabled = prefs.alarmKeepAliveEnabled,
                                        onAlarmKeepAliveEnabledChange =
                                            prefsViewModel::setAlarmKeepAliveEnabled,
                                        onOpenWidgetPicker = { showWidgetPicker = true },
                                        onPickWidgetThemeAccent = { showWidgetThemeAccentDialog = true },
                                        onWidgetBackgroundImageUriChange = widgetPrefsViewModel::setWidgetBackgroundImageUri,
                                        onClearWidgetBackgroundImage = widgetPrefsViewModel::clearWidgetBackgroundImage,
                                        onWidgetBackgroundImageTransparencyPercentChange =
                                            widgetPrefsViewModel::setWidgetBackgroundImageTransparencyPercent,
                                        onWidgetBackgroundOpacityPercentChange =
                                            widgetPrefsViewModel::setWidgetBackgroundOpacityPercent,
                                        onWidgetFrostedGlassEnabledChange =
                                            widgetPrefsViewModel::setWidgetFrostedGlassEnabled,
                                        onWidgetThemeModeChange =
                                            widgetPrefsViewModel::setWidgetThemeMode,
                                        onWidgetOpenAppOnDoubleClickChange =
                                            widgetPrefsViewModel::setWidgetOpenAppOnDoubleClickEnabled,
                                        onOpenTodayWidgetInDayViewChange = widgetPrefsViewModel::setOpenTodayWidgetInDayView,
                                        onWidgetShowEventsChange = widgetPrefsViewModel::setWidgetShowEvents,
                                        onAppTimeZoneChange = prefsViewModel::setAppTimeZoneId,
                                        onPluginSourcesChange = prefsViewModel::setPluginSources,
                                        onComponentSourcesChange = prefsViewModel::setComponentSources,
                                        drawerLayout = prefs.drawerLayout,
                                        effectiveLayout = effectiveLayout,
                                        onDrawerLayoutChange = prefsViewModel::setDrawerLayout,
                                        onAppLayoutChange = prefsViewModel::setAppLayout,
                                        bottomBarSize = prefs.bottomBarSize,
                                        onBottomBarSizeChange = prefsViewModel::setBottomBarSize,
                                        onPrivateFilesProviderEnabledChange =
                                            prefsViewModel::setPrivateFilesProviderEnabled,
                                        onCreateAppBackup = container::exportAppBackup,
                                        onRestoreAppBackup = container::restoreAppBackup,
                                        onWebDavSettingsChange = prefsViewModel::setWebDavSettings,
                                        onTestWebDavSettings = { config ->
                                            withContext(Dispatchers.IO) {
                                                runCatching { webDavClient.test(config) }
                                            }
                                        },
                                        onOpenAiImport = ::openAiChat,
                                        onOpenScheduleMcp = { showScheduleMcp = true },
                                        onSetAdvancedTools = prefsViewModel::setAdvancedToolsEnabled,
                                        onSetDebugForcedDateTime = prefsViewModel::setDebugForcedDateTime,
                                        onResetScheduleAppearanceAndDisplay =
                                            prefsViewModel::resetScheduleAppearanceAndDisplay,
                                        onReplayFirstRunGuide = { replayFirstRunGuide = true },
                                        onResetAllSettings = {
                                            prefsViewModel.resetAllSettings()
                                            widgetPrefsViewModel.resetWidgetThemePreferences()
                                        },
                                        openDestination = openSettingsDestination,
                                        onOpenDestinationConsumed = { openSettingsDestination = null },
                                        hasHostReturnTarget = screenReturnTarget != null,
                                        resetRootNonce = settingsResetNonce,
                                        onOpenCourseSwap = { source, target ->
                                            swapTargetDate = target
                                            swapSourceDate = source
                                            subScreen = MainActivity.SubScreen.CourseSwap
                                        },
                                        scheduleTermWeekCount = weekPickerTotalWeeks,
                                        courseTitleOf = { id ->
                                            scheduleState.schedule
                                                .allCoursesWith(scheduleState.manualCourses)
                                                .firstOrNull { it.id == id }
                                                ?.title
                                        },
                                        scheduleCourses = scheduleState.schedule
                                            .allCoursesWith(scheduleState.manualCourses),
                                        scheduleTimingProfile = scheduleState.timingProfile,
                                        onApplyCancelPlan = prefsViewModel::applyCancelCoursePlan,
                                        onTopBarChange = { settingsTopBar = it },
                                        onExportScheduleMetadata = {
                                            scope.launch {
                                                val snapshot = ScheduleMetadataExportSnapshot(
                                                    schedule = scheduleState.schedule,
                                                    manualCourses = scheduleState.manualCourses,
                                                    timingProfile = scheduleState.timingProfile,
                                                    installedPlugins = scheduleState.installedPlugins,
                                                    enabledPluginIds = prefs.enabledPluginIds,
                                                    selectedPluginId = scheduleState.pluginId,
                                                    termStartDate = prefs.termStartDate,
                                                    currentWeekIndex = currentWeekIndex,
                                                    displayedWeekIndex = displayedWeekIndex,
                                                    isSyncing = scheduleState.isSyncing,
                                                    statusMessage = scheduleState.statusMessage,
                                                    messages = scheduleState.messages,
                                                )
                                                val intent = ScheduleMetadataExporter.export(this@MainActivity, snapshot)
                                                if (intent != null) {
                                                    runCatching {
                                                        val chooser = android.content.Intent.createChooser(intent, getString(R.string.main_export_metadata_chooser)).apply {
                                                            clipData = intent.clipData
                                                            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                                        }
                                                        startActivity(chooser)
                                                    }.onFailure {
                                                        android.widget.Toast.makeText(
                                                            this@MainActivity,
                                                            getString(R.string.main_share_failed, it.message.orEmpty()),
                                                            android.widget.Toast.LENGTH_SHORT,
                                                        ).show()
                                                    }
                                                } else {
                                                    android.widget.Toast.makeText(
                                                        this@MainActivity,
                                                        getString(R.string.main_export_failed),
                                                        android.widget.Toast.LENGTH_SHORT,
                                                    ).show()
                                                }
                                            }
                                        },
                                        modifier = Modifier.fillMaxSize(),
                                    )

                                    AppScreen.About -> AboutScreen(
                                        advancedToolsEnabled = prefs.advancedToolsEnabled,
                                        onSetAdvancedTools = prefsViewModel::setAdvancedToolsEnabled,
                                        autoUpdateEnabled = prefs.autoUpdateEnabled,
                                        updatePopupEnabled = prefs.updatePopupEnabled,
                                        betaUpdatesEnabled = prefs.betaUpdatesEnabled,
                                        announcementAutoPlayEnabled = prefs.announcementAutoPlayEnabled,
                                        updateNotice = updateNotice,
                                        discoveredUpdate = discoveredUpdate,
                                        onAutoUpdateEnabledChange = prefsViewModel::setAutoUpdateEnabled,
                                        onUpdatePopupEnabledChange = prefsViewModel::setUpdatePopupEnabled,
                                        onBetaUpdatesEnabledChange = prefsViewModel::setBetaUpdatesEnabled,
                                        onAnnouncementAutoPlayEnabledChange = prefsViewModel::setAnnouncementAutoPlayEnabled,
                                        onIgnoreUpdateVersion = prefsViewModel::setIgnoredUpdateVersionCode,
                                        onDeferUpdateVersion = ::deferOffer,
                                        onCheckForUpdates = { showUpdateCheckDialog = true },
                                        modifier = Modifier.fillMaxSize(),
                                        onTopBarChange = { aboutTopBar = it },
                                        onOpenDiagnostics = { openSettingsShortcut(SettingsDestination.DevHome) },
                                    )
                                }
                                }
                            }
                        }

                        // Overlay the toolbar without constraining the banner to its height or moving the grid.
                        if (onScheduleScreen && subScreen == null && !showAiImportChat && !announcementVisible &&
                            prefs.firstRunGuideCompleted && !showWeekMenu && !showAddMenu &&
                            (if (scheduleViewMode == ScheduleViewMode.Week) weekOffset == 0 else dayOffset == 0)
                        ) {
                            ScheduleBannerHost(
                                state = scheduleState,
                                prefs = prefs,
                                details = scheduleDetails,
                                onShown = prefsViewModel::dismissScheduleBanner,
                                suppressUpcomingClass = scheduleViewMode == ScheduleViewMode.Day && prefs.scheduleDisplay.todayOverviewEnabled,
                                modifier = Modifier.fillMaxWidth().windowInsetsPadding(TopAppBarDefaults.windowInsets),
                            )
                        }
                    }

                    com.x500x.cursimple.app.navigation.AnimatedPage(subScreen) { page ->
                    when (page) {
                        MainActivity.SubScreen.TermManagement -> {
                            // 先注册返回键，界面内的多选模式后注册，优先拦截返回。
                            androidx.activity.compose.BackHandler { subScreen = null }
                            TermManagementScreen(
                                state = termProfileState,
                                onBack = { subScreen = null },
                                onCreate = { name, date ->
                                    termProfileViewModel.createTerm(name, date)
                                    weekOffset = 0
                                    dayOffset = 0
                                },
                                onRename = termProfileViewModel::renameTerm,
                                onSetStartDate = { id, date ->
                                    termProfileViewModel.setStartDate(id, date)
                                    weekOffset = 0
                                    dayOffset = 0
                                },
                                onActivate = { id ->
                                    termProfileViewModel.activate(id)
                                    weekOffset = 0
                                    dayOffset = 0
                                },
                                onDelete = termProfileViewModel::delete,
                                onCopy = { sourceId, name, date, keepReminders ->
                                    termProfileViewModel.copyTerm(sourceId, name, date, keepReminders) { copiedName ->
                                        Toast.makeText(
                                            this@MainActivity,
                                            getString(R.string.term_copy_done, copiedName),
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                },
                                loadStats = container::readTermStats,
                                onArchive = { id, archived -> termProfileViewModel.setArchived(id, archived) },
                                onMerge = { ids, name ->
                                    termProfileViewModel.merge(ids, name) { mergedName ->
                                        Toast.makeText(
                                            this@MainActivity,
                                            getString(R.string.term_merge_done, mergedName),
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                    weekOffset = 0
                                    dayOffset = 0
                                },
                                onMergeWithAlignment = { ids, name, alignment, anchorTermId ->
                                    termProfileViewModel.merge(ids, name, alignment, anchorTermId) { mergedName ->
                                        Toast.makeText(
                                            this@MainActivity,
                                            getString(R.string.term_merge_done, mergedName),
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                    weekOffset = 0
                                    dayOffset = 0
                                },
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        MainActivity.SubScreen.ImportExport -> {
                            androidx.activity.compose.BackHandler { subScreen = null }
                            val activeTermProfile = termProfileState.terms
                                .firstOrNull { it.id == termProfileState.activeTermId }
                            ImportExportScreen(
                                weekStartDay = prefs.scheduleDisplay.weekStartDay,
                                schedule = scheduleState.schedule,
                                manualCourses = scheduleState.manualCourses,
                                scheduleEvents = scheduleState.events,
                                termName = activeTermProfile?.name,
                                termStartDate = prefs.termStartDate,
                                timingProfile = scheduleState.timingProfile,
                                temporaryScheduleOverrides = prefs.temporaryScheduleOverrides,
                                holidayCalendar = prefs.holidayCalendar,
                                webDavConfig = WebDavConfig(
                                    url = prefs.webDavUrl,
                                    username = prefs.webDavUsername,
                                    password = prefs.webDavPassword,
                                ),
                                webDavClient = webDavClient,
                                onApplyImport = { schedule, manual, newTermName, startDate, onDone ->
                                    scheduleViewModel.applyImportedSchedule(
                                        schedule = schedule,
                                        manualCourses = manual,
                                        asNewTermNamed = newTermName,
                                        startDate = startDate,
                                    ) { result ->
                                        if (result.isSuccess && (newTermName != null || startDate != null)) {
                                            weekOffset = 0
                                            dayOffset = 0
                                        }
                                        onDone(result)
                                    }
                                },
                                onCreateAppBackup = container::exportAppBackup,
                                onRestoreAppBackup = container::restoreAppBackup,
                                onOpenWebDavSettings = {
                                    openSettingsShortcut(SettingsDestination.WebDav)
                                },
                                onOpenAiImport = ::openAiChat,
                                onBack = { subScreen = null },
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        MainActivity.SubScreen.CourseSwap -> {
                            androidx.activity.compose.BackHandler { subScreen = null }
                            val today = LocalAppZone.current.today()
                            val source = swapSourceDate ?: today
                            val destination = swapTargetDate ?: source.plusDays(1)
                            var pickingSource by rememberSaveable { mutableStateOf<Boolean?>(null) }
                            val courses = remember(scheduleState.schedule, scheduleState.manualCourses) {
                                scheduleState.schedule.allCoursesWith(scheduleState.manualCourses)
                            }
                            CourseSwapScreen(
                                sourceDate = source,
                                destinationDate = destination,
                                timingProfile = scheduleState.timingProfile,
                                termStartDate = prefs.termStartDate,
                                allCourses = courses,
                                overrides = prefs.temporaryScheduleOverrides,
                                holidayCalendar = prefs.holidayCalendar,
                                onPickSourceDate = { pickingSource = true },
                                onPickDestinationDate = { pickingSource = false },
                                onMove = { course, from, to, startNode, endNode ->
                                    val natural = courses.firstOrNull { it.id == course.id }?.time ?: course.time
                                    prefsViewModel.applyCourseMove(
                                        planCourseMove(
                                            overrides = prefs.temporaryScheduleOverrides,
                                            courseId = course.id,
                                            from = from,
                                            to = to,
                                            toStartNode = startNode,
                                            toEndNode = endNode,
                                            naturalStartNode = natural.startNode,
                                            naturalEndNode = natural.endNode,
                                            newId = { java.util.UUID.randomUUID().toString() },
                                        ),
                                    )
                                },
                                onBack = { subScreen = null },
                                modifier = Modifier.fillMaxSize(),
                            )
                            pickingSource?.let { original ->
                                val preview = remember(courses, scheduleState.timingProfile, prefs.termStartDate, prefs.temporaryScheduleOverrides, prefs.holidayCalendar) {
                                    { day: LocalDate ->
                                        com.x500x.cursimple.core.kernel.model.scheduledCourseOccurrencesOn(
                                            day, courses, scheduleState.timingProfile, prefs.termStartDate,
                                            prefs.temporaryScheduleOverrides, prefs.holidayCalendar,
                                        )
                                    }
                                }
                                OverrideDatePicker(
                                    title = stringResource(if (original) R.string.settings_override_source_day else R.string.settings_override_target_makeup),
                                    initial = if (original) source else destination,
                                    termStart = prefs.termStartDate,
                                    termWeekCount = weekPickerTotalWeeks,
                                    weekStartDay = prefs.scheduleDisplay.weekStartDay,
                                    preview = preview,
                                    onConfirm = { day ->
                                        if (original) swapSourceDate = day else swapTargetDate = day
                                        pickingSource = null
                                    },
                                    onDismiss = { pickingSource = null },
                                )
                            }
                        }
                        MainActivity.SubScreen.SchoolImport -> {
                            androidx.activity.compose.BackHandler(
                                enabled = scheduleState.pendingWebSession == null,
                            ) { subScreen = null }
                            SchoolImportRoute(
                                pluginMarketViewModel = pluginMarketViewModel,
                                pluginSources = prefs.pluginSources,
                                componentSources = prefs.componentSources,
                                accountKey = gitHubSessionKey,
                                syncingPluginId = if (scheduleState.isSyncing) scheduleState.pluginId else null,
                                syncStatusMessage = scheduleState.statusMessage,
                                pendingWebSession = scheduleState.pendingWebSession,
                                onSyncPlugin = scheduleViewModel::syncSchedule,
                                onCompleteWebSession = scheduleViewModel::completeWebSession,
                                onCancelWebSession = scheduleViewModel::cancelWebSession,
                                onOpenSchoolPortal = scheduleViewModel::startSchoolPortal,
                                onOpenAiImport = ::openAiChat,
                                onBack = { subScreen = null },
                                onBrowseAllPlugins = {
                                    openPluginsFromCurrent()
                                },
                                onAddCourseManually = {
                                    subScreen = null
                                    addCourseInitialType = ScheduleItemType.Course
                                    showAddCourseDialog = true
                                },
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        MainActivity.SubScreen.AllExtensions -> {
                            androidx.activity.compose.BackHandler { subScreen = null }
                            AllExtensionsScreen(
                                entries = sidebarExtensions,
                                current = currentExtension,
                                onOpen = {
                                    currentExtension = it
                                    subScreen = null
                                },
                                onBack = { subScreen = null },
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                    }

                    if (showDatePicker) {
                        TermStartDatePicker(
                            initial = prefs.termStartDate ?: suggestedTermStartDate(today, appZone, settingsLocale),
                            onDismiss = { showDatePicker = false },
                            onConfirm = { date ->
                                setActiveTermStartDate(date)
                                weekOffset = 0
                                dayOffset = 0
                                showDatePicker = false
                            },
                            showHint = prefs.termStartDate == null,
                        )
                    }

                    if (showCurrentWeekDialog) {
                        CurrentWeekDialog(
                            initialWeek = currentWeekIndex,
                            onDismiss = { showCurrentWeekDialog = false },
                            onConfirm = { week ->
                                setActiveTermStartDate(
                                    deriveTermStartForCurrentWeek(today = today, currentWeek = week),
                                )
                                weekOffset = 0
                                dayOffset = 0
                                showCurrentWeekDialog = false
                            },
                        )
                    }

                    if (showThemeSheet) {
                        ThemeModeDialog(
                            current = prefs.themeMode,
                            onDismiss = { showThemeSheet = false },
                            onSelect = {
                                prefsViewModel.setThemeMode(it)
                                showThemeSheet = false
                            },
                        )
                    }

                    if (showAppLanguageDialog) {
                        AppLanguageDialog(
                            current = prefs.appLanguage,
                            onDismiss = { showAppLanguageDialog = false },
                            onSelect = { language ->
                                showAppLanguageDialog = false
                                if (language != prefs.appLanguage) {
                                    // Locale changes require Activity recreation to reattach the base context.
                                    AppLocale.cache(this@MainActivity, language)
                                    prefsViewModel.setAppLanguage(language)
                                    recreate()
                                }
                            },
                        )
                    }

                    drawerAppearance?.let { kind ->
                        DrawerAppearanceChooser(
                            kind = kind,
                            onDismiss = { drawerAppearance = null },
                            themeMode = prefs.themeMode,
                            onThemeMode = prefsViewModel::setThemeMode,
                            themeAccent = prefs.themeAccent,
                            themeCustomArgb = prefs.themeCustomColorArgb,
                            onThemeAccent = prefsViewModel::setThemeAccent,
                            onThemeColor = {
                                drawerAppearance = null
                                showThemeAccentDialog = true
                            },
                            onScheduleStyle = {
                                drawerAppearance = null
                                openSettingsShortcut(SettingsDestination.ScheduleAppearance)
                            },
                            onScheduleBackground = {
                                drawerAppearance = null
                                openSettingsShortcut(SettingsDestination.ScheduleBackground)
                            },
                            onWidgetBackground = {
                                drawerAppearance = null
                                openSettingsShortcut(SettingsDestination.WidgetBackground)
                            },
                        )
                    }
                    if (showAiImportChat) AssistantPage(standalone = false)
                    if (showScheduleMcp) ScheduleMcpDialog(container.scheduleMcp) { showScheduleMcp = false }

                    if (showThemeAccentDialog) {
                        ThemeAccentDialog(
                            current = prefs.themeAccent,
                            customArgb = prefs.themeCustomColorArgb,
                            onDismiss = { showThemeAccentDialog = false },
                            onSelect = {
                                prefsViewModel.setThemeAccent(it)
                                showThemeAccentDialog = false
                            },
                            onSelectCustom = {
                                prefsViewModel.setThemeCustomColor(it)
                                showThemeAccentDialog = false
                            },
                        )
                    }

                    if (showWidgetThemeAccentDialog) {
                        ThemeAccentDialog(
                            current = widgetPrefs.themeAccent,
                            customArgb = if (widgetPrefs.followsAppThemeAccent) {
                                prefs.themeCustomColorArgb
                            } else {
                                widgetPrefs.customColorArgb
                            },
                            onDismiss = { showWidgetThemeAccentDialog = false },
                            onSelect = {
                                widgetPrefsViewModel.setWidgetThemeAccent(it)
                                showWidgetThemeAccentDialog = false
                            },
                            onSelectCustom = {
                                widgetPrefsViewModel.setWidgetThemeCustomColor(it)
                                showWidgetThemeAccentDialog = false
                            },
                            followAppSelected = widgetPrefs.followsAppThemeAccent,
                            onSelectFollowApp = {
                                widgetPrefsViewModel.followAppThemeAccent()
                                showWidgetThemeAccentDialog = false
                            },
                        )
                    }

                    if (showClearTermStartConfirm) {
                        AppAlertDialog(
                            onDismissRequest = { showClearTermStartConfirm = false },
                            tone = AppDialogTone.Danger,
                            icon = { Icon(Icons.Rounded.EventBusy, contentDescription = null, modifier = Modifier.size(22.dp)) },
                            title = { Text(stringResource(R.string.main_clear_term_start_title)) },
                            text = { Text(stringResource(R.string.main_clear_term_start_body)) },
                            confirmButton = {
                                AppDialogDangerButton(onClick = {
                                    setActiveTermStartDate(null)
                                    showClearTermStartConfirm = false
                                }) { Text(stringResource(R.string.main_clear)) }
                            },
                            dismissButton = {
                                AppDialogSecondaryButton(onClick = { showClearTermStartConfirm = false }) { Text(stringResource(R.string.main_cancel)) }
                            },
                        )
                    }

                    if (showAddCourseDialog) {
                        AddCourseDialog(
                            existingCourses = scheduleState.manualCourses +
                                scheduleState.schedule?.dailySchedules.orEmpty().flatMap { it.courses },
                            onDismiss = { showAddCourseDialog = false },
                            onConfirm = { course ->
                                scheduleViewModel.addManualCourse(course)
                                showAddCourseDialog = false
                            },
                            onConfirmBatch = { courses ->
                                scheduleViewModel.addManualCourses(courses)
                                showAddCourseDialog = false
                            },
                            onConfirmEvent = { event ->
                                scheduleViewModel.saveEvent(event)
                                showAddCourseDialog = false
                            },
                            initialScheduleType = addCourseInitialType,
                            defaultDate = today,
                            termStartDate = effectiveTermStart,
                            maxWeekCount = weekPickerTotalWeeks,
                            slotTimes = scheduleState.timingProfile?.slotTimes.orEmpty(),
                            contextWeek = currentWeekIndex,
                            contextDate = today,
                            onPreviewSchedule = {
                                showAddCourseDialog = false
                                openScreen(AppScreen.Schedule)
                                subScreen = null
                                weekOffset = 0
                                dayOffset = 0
                                scheduleViewMode = ScheduleViewMode.Week
                            },
                        )
                    }

                    if (showWeekMenu) {
                        WeekPickerSheet(
                            termStart = effectiveTermStart,
                            preview = weekPreview,
                            currentWeek = currentWeekIndex,
                            selectedWeek = displayedWeekIndex,
                            totalWeeks = weekPickerTotalWeeks,
                            derivedWeeks = derivedWeeks,
                            onAddWeek = addWeek,
                            onDeleteWeek = deleteWeek,
                            onSelectWeek = { week ->
                                if (scheduleViewMode == ScheduleViewMode.Day) {
                                    dayOffset = resolveDayOffsetForSelectedWeek(
                                        today = today,
                                        currentDayOffset = dayOffset,
                                        selectedWeek = week,
                                        termStart = effectiveTermStart,
                                        currentWeek = currentWeekIndex,
                                        previewWeekStart = prefs.scheduleDisplay.weekStartDay,
                                    )
                                } else {
                                    weekOffset = week - currentWeekIndex
                                }
                                showWeekMenu = false
                            },
                            onSetSelectedAsCurrent = { selectedWeek ->
                                pendingCurrentWeek = selectedWeek
                                showWeekMenu = false
                            },
                            onDismiss = { showWeekMenu = false },
                        )
                    }

                    pendingCurrentWeek?.let { week ->
                        val derivedStart = deriveTermStartForCurrentWeek(today = today, currentWeek = week)
                        AppAlertDialog(
                            onDismissRequest = { pendingCurrentWeek = null },
                            icon = { Icon(Icons.Rounded.EventAvailable, contentDescription = null, modifier = Modifier.size(22.dp)) },
                            title = { Text(stringResource(R.string.main_set_current_week_confirm_title, week)) },
                            text = {
                                Text(
                                    stringResource(
                                        R.string.main_set_current_week_confirm_body,
                                        DateTimeFormatter.ofPattern("yyyy/M/d").format(derivedStart),
                                    ),
                                )
                            },
                            confirmButton = {
                                AppDialogPrimaryButton(onClick = {
                                    setActiveTermStartDate(derivedStart)
                                    weekOffset = 0
                                    dayOffset = 0
                                    pendingCurrentWeek = null
                                }) { Text(stringResource(R.string.main_set_current_week_confirm_action)) }
                            },
                            dismissButton = {
                                AppDialogSecondaryButton(onClick = { pendingCurrentWeek = null }) {
                                    Text(stringResource(R.string.main_cancel))
                                }
                            },
                        )
                    }

                    if (showWidgetPicker) {
                        val widgetSchedule = scheduleState
                        val widgetPreferences = prefs
                        val widgetStart = selectTermStartDate(
                            termProfileState.terms.termStartDateIsoOf(termProfileState.activeTermId),
                            widgetSchedule.timingProfile?.termStartDate,
                            widgetPreferences.termStartDate,
                        )
                        WidgetPickerSheet(
                            onDismiss = { showWidgetPicker = false },
                            // Use Toast above the widget window; Scaffold snackbars render behind it.
                            onShowMessage = { msg ->
                                android.widget.Toast.makeText(
                                    this@MainActivity,
                                    msg,
                                    android.widget.Toast.LENGTH_SHORT,
                                ).show()
                            },
                            vendorPermissionAcks = prefs.vendorPermissionAcks,
                            onVendorPermissionAckChange = prefsViewModel::setVendorPermissionAck,
                            pinUnsupportedOnDevice = prefs.widgetPinUnsupportedOnDevice,
                            onPinUnsupportedOnDeviceChange = prefsViewModel::setWidgetPinUnsupportedOnDevice,
                            harmonyExport = {
                                buildHarmonyWidgetExport(
                                    widgetStart, widgetSchedule.schedule, widgetSchedule.manualCourses,
                                    widgetSchedule.timingProfile, widgetPreferences.temporaryScheduleOverrides,
                                    widgetPreferences.holidayCalendar, appZone,
                                )
                            },
                        )
                    }

                    if (showClearSheet) {
                        val importedCourses = remember(scheduleState.schedule) {
                            scheduleState.schedule?.dailySchedules
                                ?.flatMap { it.courses }
                                ?.distinctBy { it.id }
                                .orEmpty()
                        }
                        ClearScheduleSheet(
                            manualCourses = scheduleState.manualCourses,
                            importedCourses = importedCourses,
                            onDismiss = { showClearSheet = false },
                            onConfirm = { selected ->
                                when (selected) {
                                    ClearScope.ManualOnly -> scheduleViewModel.clearManualCourses()
                                    ClearScope.ImportedOnly -> scheduleViewModel.clearImportedSchedule()
                                    ClearScope.Everything -> scheduleViewModel.clearAllSchedules()
                                }
                                showClearSheet = false
                            },
                        )
                    }

                    val showFirstRunGuide =
                        replayFirstRunGuide || shouldShowFirstRunGuide(
                            loaded = prefs.loaded,
                            disclaimerAccepted = prefs.disclaimerAccepted,
                            guideCompleted = prefs.firstRunGuideCompleted,
                            blockingDialogVisible = showDatePicker ||
                                announcementVisible || (!firstRunSession && showForceStopPrompt),
                        )
                    if (showFirstRunGuide) {
                        fun closeGuide() {
                            replayFirstRunGuide = false
                            if (!prefs.firstRunGuideCompleted) {
                                prefsViewModel.setFirstRunGuideCompleted(true)
                            }
                        }
                        if (!replayFirstRunGuide && shouldReviewFirstRunPermissions(
                                guideCompleted = prefs.firstRunGuideCompleted,
                                permissionsReviewed = prefs.firstRunPermissionsReviewed,
                            )
                        ) {
                            FirstRunPermissionsPage(onContinue = prefsViewModel::markFirstRunPermissionsReviewed)
                        } else {
                            FirstRunGuideDialog(
                                preferences = prefs,
                                actions = GuidePreferenceActions(
                                    appLayout = prefsViewModel::setAppLayout,
                                    themeMode = prefsViewModel::setThemeMode,
                                    themeAccent = prefsViewModel::setThemeAccent,
                                    customAccent = prefsViewModel::setThemeCustomColor,
                                    totalSchedule = prefsViewModel::setTotalScheduleDisplayEnabled,
                                    inactiveCourses = prefsViewModel::setInactiveCourseDisplayMode,
                                    palette = prefsViewModel::setCoursePaletteStyle,
                                    rowFit = prefsViewModel::setScheduleRowFitMode,
                                    weekStart = prefsViewModel::setScheduleWeekStartDay,
                                    saturday = prefsViewModel::setScheduleSaturdayVisible,
                                    sunday = prefsViewModel::setScheduleWeekendVisible,
                                    location = prefsViewModel::setScheduleLocationVisible,
                                    teacher = prefsViewModel::setScheduleTeacherVisible,
                                    periodTimes = prefsViewModel::setScheduleNodeColumnTimeEnabled,
                                    gridLines = prefsViewModel::setGridDashedLinesEnabled,
                                    courseTextSize = prefsViewModel::setScheduleCourseTextSizeSp,
                                    courseEndWarning = prefsViewModel::setCourseEndWarningMode,
                                    todayOverview = prefsViewModel::setTodayOverviewEnabled,
                                    dayEvents = prefsViewModel::setDayViewEventsEnabled,
                                    classNotice = prefsViewModel::setClassNoticeEnabled,
                                    eventReminder = prefsViewModel::setScheduleEventReminderEnabled,
                                ),
                                effectiveLayout = effectiveLayout,
                                onFinish = ::closeGuide,
                            )
                        }
                    }

                    val canShowPrompt = prefs.firstRunGuideCompleted && !showFirstRunGuide &&
                        !announcementVisible && prefs.lastSeenVersionCode !in 1 until BuildConfig.VERSION_CODE &&
                        !showUpdateCheckDialog && !showDatePicker && (firstRunSession || !showForceStopPrompt) &&
                        subScreen == null && !showCurrentWeekDialog && !showWeekMenu && !showAddMenu &&
                        !showAddCourseDialog && !showThemeSheet && !showThemeAccentDialog &&
                        !showWidgetPicker && !showClearSheet && pendingMemoImport == null &&
                        pendingMemoCodeImport == null && linkedExtensionContent == null &&
                        !showAiImportChat && !showScheduleMcp && !showAppLanguageDialog && !showWidgetThemeAccentDialog &&
                        !showClearTermStartConfirm && pendingCurrentWeek == null && drawerAppearance == null &&
                        pendingDrawerDialog == null &&
                        !scheduleState.isSyncing && scheduleState.pendingWebSession == null && scheduleState.pendingImport == null &&
                        drawerState.currentValue == DrawerValue.Closed && drawerState.targetValue == DrawerValue.Closed
                    val activeId = termProfileState.activeTermId
                    val review = startReviews[activeId]?.takeUnless { it == dismissedStartReview }
                    val showTermStartReminder = shouldPromptForTermStart(
                        ready = canShowPrompt && onScheduleScreen && scheduleState.initialized && activeId.isNotBlank(),
                        imported = review != null,
                        missing = prefs.termStartDate == null,
                        requested = requestedTermStartReminder == activeId,
                        firstRunSession = firstRunSession,
                        alreadyPrompted = autoPromptedThisSession,
                    )
                    if (showTermStartReminder) {
                        fun dismissReminder() {
                            requestedTermStartReminder = null
                            autoPromptedThisSession = true
                            if (review != null) {
                                dismissedStartReview = review
                                scope.launch { container.scheduleImports.dismissStartReview(activeId, review) }
                            }
                        }
                        TermStartReminderDialog(
                            termId = activeId,
                            date = prefs.termStartDate,
                            waitForNavigation = drawerMotionEnabled && requestedTermStartReminder == null,
                            onDismiss = ::dismissReminder,
                            onEdit = {
                                dismissReminder()
                                showDatePicker = true
                            },
                            onKeep = {
                                prefsViewModel.markTermStartUserDecided()
                                dismissReminder()
                            },
                        )
                    }
                    val updateCanInterrupt = canShowPrompt && !showTermStartReminder &&
                        currentScreen != AppScreen.About && prefs.autoUpdateEnabled &&
                        prefs.lastSeenVersionCode >= BuildConfig.VERSION_CODE
                    discoveredUpdate?.takeIf {
                        updateCanInterrupt && it.versionCode != deferredOffer && shouldShowAutomaticUpdateDialog(
                            updateNotice.copy(versionCode = it.versionCode, versionName = it.versionName),
                            BuildConfig.VERSION_CODE,
                            prefs.mutedUpdateVersionCode,
                            popupEnabled = prefs.updatePopupEnabled,
                        )
                    }?.let { info ->
                        UpdateOfferDialog(
                            info = info,
                            onIgnore = {
                                prefsViewModel.setAutomaticUpdateOffer(prefs.betaUpdatesEnabled, null)
                                prefsViewModel.setIgnoredUpdateVersionCode(info.versionCode)
                            },
                            onDismiss = { deferOffer(info.versionCode) },
                        )
                    }
                    }
                    }
                }
            }
        }
    }

    companion object {
        const val EXTRA_OPEN_EXTENSION_FEED = WidgetDeepLinks.EXTRA_OPEN_COMPONENT_PAGE

        const val EXTRA_OPEN_SCHEDULE_DATE = WidgetDeepLinks.EXTRA_OPEN_SCHEDULE_DATE

        const val EXTRA_OPEN_EXTENSION_SETTINGS = "com.x500x.cursimple.extra.OPEN_EXTENSION_SETTINGS"

        /**
         * Settings destination from [EXTRA_OPEN_EXTENSION_SETTINGS]; clear after consumption.
         */
        internal val openExtensionSettingsRequest = androidx.compose.runtime.mutableStateOf<String?>(null)
    }

    enum class AppScreen(
        val labelRes: Int,
        val icon: ImageVector,
        /** Line icon for unselected navigation rows; [icon] marks the selected one. */
        val outlinedIcon: ImageVector,
    ) {
        Schedule(R.string.screen_schedule, Icons.AutoMirrored.Rounded.MenuBook, Icons.AutoMirrored.Outlined.MenuBook),
        Courses(R.string.screen_courses, Icons.AutoMirrored.Rounded.ListAlt, Icons.AutoMirrored.Outlined.ListAlt),
        Memos(R.string.screen_memos, Icons.Rounded.EditNote, Icons.Outlined.EditNote),
        Assistant(R.string.screen_ai_assistant, Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome),
        Plugins(R.string.screen_plugins, Icons.Rounded.Extension, Icons.Outlined.Extension),
        Reminders(R.string.screen_reminders, Icons.Rounded.Notifications, Icons.Outlined.Notifications),
        Settings(R.string.screen_settings, Icons.Rounded.Settings, Icons.Outlined.Settings),
        About(R.string.screen_about, Icons.Rounded.Info, Icons.Outlined.Info),

        /** Bottom bar shell only. */
        Me(R.string.nav_me, Icons.Rounded.AccountCircle, Icons.Outlined.AccountCircle),

        /** Bottom bar shell only. */
        ComponentsHub(R.string.nav_components, Icons.Rounded.Widgets, Icons.Outlined.Widgets);

        fun navigationRank(): Int = when (this) {
            Schedule -> 0
            Courses -> 1
            Memos -> 2
            Assistant -> 3
            Plugins, ComponentsHub -> 4
            Reminders -> 5
            Settings -> 6
            About -> 7
            Me -> 8
        }
    }

    enum class SubScreen { TermManagement, ImportExport, SchoolImport, CourseSwap, AllExtensions }
}

private data class ScreenReturnTarget(
    val screen: MainActivity.AppScreen,
    val extension: String? = null,
    val subScreen: MainActivity.SubScreen? = null,
)

private fun Intent.pickedRingtoneUri(): Uri? =
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
        getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
    } else {
        @Suppress("DEPRECATION")
        getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
    }

@Composable
internal fun AppDrawerMenuButton(badge: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    AppCircleIconButton(onClick = onClick, enabled = enabled, size = 48.dp,
        contentColor = MaterialTheme.colorScheme.onSurface, containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Box {
            Icon(Icons.Rounded.Menu, contentDescription = stringResource(R.string.main_open_drawer))
            if (badge) UpdateBadgeDot(Modifier.align(Alignment.TopEnd).offset(x = 2.dp, y = (-2).dp).testTag("menu-update-dot"))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppDrawer(
    drawerLayout: com.x500x.cursimple.core.data.navigation.DrawerLayout,
    currentScreen: MainActivity.AppScreen,
    extensionEntries: List<Pair<String, String>>,
    currentExtension: String?,
    onSelectExtension: (String) -> Unit,
    onShowAllExtensions: () -> Unit,
    termStartDate: LocalDate?,
    currentWeekIndex: Int,
    appVersionName: String,
    updateBadgeVisible: Boolean,
    pluginUpdateBadgeVisible: Boolean,
    onSelectScreen: (MainActivity.AppScreen) -> Unit,
    onPickThemeAccent: () -> Unit,
    onPickScheduleBackground: () -> Unit,
    onOpenTemporaryOverrides: () -> Unit,
    onOpenUpdateCheck: () -> Unit,
    onToggleNavigationLayout: () -> Unit,
) {
    val visibleScreens = remember(drawerLayout) { drawerLayout.visible.map { it.toAppScreen() } }
    val overflowScreens = remember(drawerLayout) { drawerLayout.overflow.map { it.toAppScreen() } }
    ModalDrawerSheet(
        // Cap at the Material drawer width so landscape does not stretch rows across the screen.
        modifier = Modifier.width(minOf(LocalConfiguration.current.screenWidthDp * 0.72f, 360f).dp),
        drawerShape = RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp),
        drawerContainerColor = MaterialTheme.colorScheme.surface,
    ) {
        val scrollState = rememberScrollState()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Vertical)),
        ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(scrollState)
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FlowRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    AppAtomicText(
                        text = stringResource(R.string.main_app_name),
                        modifier = Modifier.align(Alignment.CenterVertically),
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 19.sp, fontWeight = FontWeight.Bold),
                    )
                    if (termStartDate != null && currentWeekIndex >= 1) {
                        Surface(
                            modifier = Modifier.align(Alignment.CenterVertically),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = CircleShape,
                        ) {
                            AppAtomicText(
                                text = stringResource(R.string.ie_week_label, currentWeekIndex),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
                NavigationSwitchButton(
                    target = NavigationTarget.BottomBar,
                    onClick = onToggleNavigationLayout,
                    modifier = Modifier.testTag("drawer-layout-toggle"),
                )
            }
            if (termStartDate == null || currentWeekIndex < 1) {
                Text(
                    text = if (termStartDate == null) stringResource(R.string.main_drawer_term_start_unset)
                        else pluralStringResource(R.plurals.main_drawer_before_term, 1 - currentWeekIndex, 1 - currentWeekIndex),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 12.dp, bottom = 4.dp),
                )
            }
            Spacer(Modifier.height(8.dp))

            val badgeFor = { screen: MainActivity.AppScreen ->
                (updateBadgeVisible && screen == MainActivity.AppScreen.About) ||
                    (pluginUpdateBadgeVisible && screen == MainActivity.AppScreen.Plugins)
            }
            visibleScreens.forEach { screen ->
                val selected = screen == currentScreen && currentExtension == null
                DrawerMenuRow(
                    label = stringResource(screen.labelRes),
                    icon = if (selected) screen.icon else screen.outlinedIcon,
                    selected = selected,
                    badge = badgeFor(screen),
                    modifier = Modifier.testTag("drawer-${screen.toDestination()?.id}"),
                    onClick = { onSelectScreen(screen) },
                )
            }
            if (extensionEntries.isNotEmpty()) {
                DrawerDivider()
                sidebarExtensionPreview(extensionEntries, currentExtension).forEach { (pluginId, title) ->
                    DrawerMenuRow(
                        label = title,
                        icon = Icons.AutoMirrored.Rounded.EventNote,
                        selected = pluginId == currentExtension,
                        onClick = { onSelectExtension(pluginId) },
                    )
                }
                if (extensionEntries.size > SIDEBAR_EXTENSION_LIMIT) {
                    AppOutlinedButton(
                        onClick = onShowAllExtensions,
                        modifier = Modifier.padding(start = 8.dp).testTag("drawer-all-extensions"),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Icon(Icons.Rounded.Apps, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.main_drawer_extensions_all, extensionEntries.size),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                        )
                    }
                }
            }

            DrawerDivider()

            if (drawerLayout.shortcutsVisible) {
                val shortcuts = listOf(
                    DrawerShortcut(Icons.Rounded.Style, R.string.main_drawer_theme_shortcut, onPickThemeAccent, false),
                    DrawerShortcut(Icons.Rounded.Wallpaper, R.string.main_drawer_background_shortcut, onPickScheduleBackground, false),
                    DrawerShortcut(Icons.Rounded.SwapHoriz, R.string.main_drawer_overrides_shortcut, onOpenTemporaryOverrides, false),
                    DrawerShortcut(Icons.Rounded.SystemUpdate, R.string.main_drawer_update_shortcut, onOpenUpdateCheck, updateBadgeVisible),
                )
                BoxWithConstraints {
                    val fontScale = LocalDensity.current.fontScale
                    val columns = if (maxWidth < 192.dp || fontScale > 1.35f) 1 else 2
                    val stacked = columns == 2 && (maxWidth < 232.dp || fontScale > 1.15f)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        shortcuts.chunked(columns).forEach { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                row.forEach { shortcut ->
                                    DrawerAppearanceShortcut(
                                        stacked = stacked,
                                        icon = shortcut.icon,
                                        label = stringResource(shortcut.labelRes),
                                        onClick = shortcut.onClick,
                                        badge = shortcut.badge,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            val hiddenShortcuts = !drawerLayout.shortcutsVisible
            var moreOpen by remember { mutableStateOf(false) }
            if (overflowScreens.isNotEmpty() || hiddenShortcuts) {
                if (!hiddenShortcuts) Spacer(Modifier.height(8.dp))
                AppOutlinedButton(
                    onClick = { moreOpen = true },
                    modifier = Modifier.padding(start = 8.dp).testTag("drawer-more"),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Box {
                        Icon(Icons.Rounded.MoreHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                        if (overflowScreens.any(badgeFor) || (hiddenShortcuts && updateBadgeVisible)) {
                            UpdateBadgeDot(modifier = Modifier.align(Alignment.TopEnd))
                        }
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.main_drawer_more, overflowScreens.size + if (hiddenShortcuts) 4 else 0),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                    )
                }
            }
            if (moreOpen) {
                DrawerMoreSheet(
                    screens = overflowScreens,
                    showShortcuts = hiddenShortcuts,
                    badgeFor = badgeFor,
                    updateBadgeVisible = updateBadgeVisible,
                    onDismiss = { moreOpen = false },
                    onSelectScreen = { moreOpen = false; onSelectScreen(it) },
                    onShortcut = { action -> moreOpen = false; action() },
                    onPickThemeAccent = onPickThemeAccent,
                    onPickScheduleBackground = onPickScheduleBackground,
                    onOpenTemporaryOverrides = onOpenTemporaryOverrides,
                    onOpenUpdateCheck = onOpenUpdateCheck,
                )
            }

        }
            // Pinned to the drawer foot, like the reference; the rows above scroll on their own.
            Text(
                text = stringResource(R.string.main_drawer_version, appVersionName),
                style = MaterialTheme.typography.labelSmall,
                color = if (updateBadgeVisible) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier
                    .padding(start = 12.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onOpenUpdateCheck)
                    .heightIn(min = 48.dp)
                    .wrapContentHeight()
                    .padding(horizontal = 12.dp),
            )
        }
    }
}

@Composable
private fun DrawerDivider() {
    HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun DrawerMenuRow(
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    badge: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    NavigationDrawerItem(
        modifier = modifier.height(48.dp),
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        icon = { Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp)) },
        badge = if (badge) { { UpdateBadgeDot() } } else null,
        selected = selected,
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = NavigationDrawerItemDefaults.colors(
            selectedContainerColor = colors.primaryContainer,
            unselectedContainerColor = Color.Transparent,
            selectedTextColor = colors.onPrimaryContainer,
            selectedIconColor = colors.onPrimaryContainer,
            unselectedTextColor = colors.onSurface,
            unselectedIconColor = colors.onSurfaceVariant,
        ),
    )
}

/** Sidebar items and shortcuts the user hid; they stay one tap away. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DrawerMoreSheet(
    screens: List<MainActivity.AppScreen>,
    showShortcuts: Boolean,
    badgeFor: (MainActivity.AppScreen) -> Boolean,
    updateBadgeVisible: Boolean,
    onDismiss: () -> Unit,
    onSelectScreen: (MainActivity.AppScreen) -> Unit,
    onShortcut: (() -> Unit) -> Unit,
    onPickThemeAccent: () -> Unit,
    onPickScheduleBackground: () -> Unit,
    onOpenTemporaryOverrides: () -> Unit,
    onOpenUpdateCheck: () -> Unit,
) {
    // Open fully so the last row is never left under the half-expanded edge or the gesture bar.
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    AppModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, bottom = 24.dp)
                .testTag("drawer-more-sheet"),
        ) {
            Text(
                text = stringResource(R.string.main_drawer_more_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 8.dp, bottom = 8.dp),
            )
            screens.forEach { screen ->
                DrawerMenuRow(
                    label = stringResource(screen.labelRes),
                    icon = screen.outlinedIcon,
                    badge = badgeFor(screen),
                    onClick = { onSelectScreen(screen) },
                )
            }
            if (showShortcuts) {
                if (screens.isNotEmpty()) DrawerDivider()
                listOf(
                    Triple(Icons.Rounded.Style, R.string.main_drawer_theme_shortcut, onPickThemeAccent),
                    Triple(Icons.Rounded.Wallpaper, R.string.main_drawer_background_shortcut, onPickScheduleBackground),
                    Triple(Icons.Rounded.SwapHoriz, R.string.main_drawer_overrides_shortcut, onOpenTemporaryOverrides),
                    Triple(Icons.Rounded.SystemUpdate, R.string.main_drawer_update_shortcut, onOpenUpdateCheck),
                ).forEach { (icon, label, action) ->
                    DrawerMenuRow(
                        label = stringResource(label),
                        icon = icon,
                        badge = updateBadgeVisible && label == R.string.main_drawer_update_shortcut,
                        onClick = { onShortcut(action) },
                    )
                }
            }
        }
    }
}

@Composable
private fun DrawerAppearanceShortcut(
    icon: ImageVector,
    label: String,
    stacked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badge: Boolean = false,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        val symbol = @Composable {
            Box {
                Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
                if (badge) UpdateBadgeDot(Modifier.align(Alignment.TopEnd).offset(x = 3.dp, y = (-2).dp))
            }
        }
        if (stacked) {
            Column(
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
            ) {
                symbol()
                AppAtomicText(label, style = MaterialTheme.typography.labelMedium)
            }
        } else {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                symbol()
                Spacer(Modifier.width(6.dp))
                Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Drawer appearance shortcut rendered as a filled chip. */
private data class DrawerShortcut(
    val icon: ImageVector,
    val labelRes: Int,
    val onClick: () -> Unit,
    val badge: Boolean,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TermStartDatePicker(
    initial: LocalDate?,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate) -> Unit,
    showHint: Boolean = false,
) {
    val zone = LocalAppZone.current
    var selectedDate by rememberSaveable(initial) { mutableStateOf(initial ?: LocalDate.now(zone)) }
    AppAlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            AppDialogPrimaryButton(onClick = { onConfirm(selectedDate) }) {
                Text(stringResource(R.string.main_confirm))
            }
        },
        dismissButton = {
            AppDialogSecondaryButton(onClick = onDismiss) { Text(stringResource(R.string.main_cancel)) }
        },
        icon = { Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(22.dp)) },
        title = { Text(stringResource(R.string.main_pick_term_start)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (showHint) {
                    Text(
                        text = stringResource(R.string.main_term_start_prompt),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }
                CalendarMonthPicker(
                    selected = selectedDate,
                    onSelect = { selectedDate = it },
                    headline = {
                        val datePattern = stringResource(R.string.main_date_pattern)
                        val locale = LocalConfiguration.current.locales[0]
                        val format = remember(datePattern, locale) { DateTimeFormatter.ofPattern(datePattern, locale) }
                        Text(
                            text = selectedDate.format(format),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    },
                )
            }
        },
    )
}

@Composable
private fun CurrentWeekDialog(
    initialWeek: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    var weekText by rememberSaveable(initialWeek) { mutableStateOf(initialWeek.coerceAtLeast(1).toString()) }
    val parsedWeek = weekText.toIntOrNull()
    val weekValid = parsedWeek != null && parsedWeek >= 1
    AppAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.EventAvailable, contentDescription = null, modifier = Modifier.size(22.dp)) },
        title = { Text(stringResource(R.string.main_set_current_week_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.main_set_current_week_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                AppOutlinedTextField(
                    value = weekText,
                    onValueChange = { weekText = it.filter(Char::isDigit).take(3) },
                    label = { Text(stringResource(R.string.main_current_week_label)) },
                    singleLine = true,
                    isError = weekText.isNotBlank() && !weekValid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    supportingText = {
                        if (weekText.isNotBlank() && !weekValid) {
                            Text(stringResource(R.string.main_week_must_be_positive))
                        }
                    },
                )
            }
        },
        confirmButton = {
            AppDialogPrimaryButton(
                onClick = { parsedWeek?.let(onConfirm) },
                enabled = weekValid,
            ) { Text(stringResource(R.string.main_set)) }
        },
        dismissButton = {
            AppDialogSecondaryButton(onClick = onDismiss) { Text(stringResource(R.string.main_cancel)) }
        },
    )
}

@Composable
private fun ThemeModeDialog(
    current: ThemeMode,
    onDismiss: () -> Unit,
    onSelect: (ThemeMode) -> Unit,
) {
    AppAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Palette, contentDescription = null, modifier = Modifier.size(22.dp)) },
        title = { Text(stringResource(R.string.main_appearance)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ThemeMode.entries.forEach { mode ->
                    val label = when (mode) {
                        ThemeMode.System -> stringResource(R.string.main_theme_system)
                        ThemeMode.Light -> stringResource(R.string.main_theme_light)
                        ThemeMode.Dark -> stringResource(R.string.main_theme_dark)
                    }
                    SettingsRadioRow(
                        title = label,
                        subtitle = null,
                        selected = mode == current,
                        onSelect = { onSelect(mode) },
                    )
                }
            }
        },
        confirmButton = {
            AppDialogPrimaryButton(onClick = onDismiss) { Text(stringResource(R.string.main_close)) }
        },
    )
}

private data class ThemeAccentOption(
    val accent: ThemeAccent,
    val labelRes: Int,
    val swatch: androidx.compose.ui.graphics.Color,
)

private val themeAccentOptions = listOf(
    ThemeAccentOption(ThemeAccent.Green, R.string.main_accent_green, androidx.compose.ui.graphics.Color(0xFF26805A)),
    ThemeAccentOption(ThemeAccent.Blue, R.string.main_accent_blue, androidx.compose.ui.graphics.Color(0xFF2563A8)),
    ThemeAccentOption(ThemeAccent.Purple, R.string.main_accent_purple, androidx.compose.ui.graphics.Color(0xFF7A4FC4)),
    ThemeAccentOption(ThemeAccent.Orange, R.string.main_accent_orange, androidx.compose.ui.graphics.Color(0xFFC2410C)),
    ThemeAccentOption(ThemeAccent.Pink, R.string.main_accent_pink, androidx.compose.ui.graphics.Color(0xFFC25B7D)),
)

@Composable
private fun themeAccentLabel(accent: ThemeAccent, customArgb: Int): String =
    if (accent == ThemeAccent.Custom) {
        stringResource(R.string.main_accent_custom_value, formatRgbHex(customArgb))
    } else {
        themeAccentOptions.firstOrNull { it.accent == accent }?.let { stringResource(it.labelRes) }
            ?: accent.name
    }

@Composable
private fun AppLanguageDialog(
    current: AppLanguage,
    onDismiss: () -> Unit,
    onSelect: (AppLanguage) -> Unit,
) {
    AppAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Translate, contentDescription = null, modifier = Modifier.size(22.dp)) },
        title = { Text(stringResource(R.string.main_language)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AppLanguage.entries.forEach { language ->
                    SettingsRadioRow(
                        title = appLanguageLabel(language),
                        subtitle = null,
                        selected = language == current,
                        onSelect = { onSelect(language) },
                    )
                }
            }
        },
        confirmButton = {
            AppDialogPrimaryButton(onClick = onDismiss) { Text(stringResource(R.string.main_cancel)) }
        },
    )
}

@Composable
private fun ThemeAccentDialog(
    current: ThemeAccent,
    customArgb: Int,
    onDismiss: () -> Unit,
    onSelect: (ThemeAccent) -> Unit,
    onSelectCustom: (Int) -> Unit,
    followAppSelected: Boolean = false,
    onSelectFollowApp: (() -> Unit)? = null,
) {
    var pickingCustom by rememberSaveable { mutableStateOf(false) }
    AppAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Palette, contentDescription = null, modifier = Modifier.size(22.dp)) },
        title = { Text(stringResource(R.string.main_theme)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (onSelectFollowApp != null) {
                    SettingsRadioRow(
                        title = stringResource(R.string.settings_accent_follow_app),
                        subtitle = null,
                        selected = followAppSelected,
                        onSelect = { onSelectFollowApp() },
                    )
                }
                themeAccentOptions.forEach { option ->
                    SettingsRadioRow(
                        title = stringResource(option.labelRes),
                        subtitle = null,
                        selected = option.accent == current && !followAppSelected,
                        onSelect = { onSelect(option.accent) },
                        trailing = { AccentSwatch(option.swatch) },
                    )
                }
                SettingsRadioRow(
                    title = stringResource(R.string.main_accent_custom),
                    subtitle = formatRgbHex(customArgb),
                    selected = current == ThemeAccent.Custom && !followAppSelected,
                    onSelect = { pickingCustom = true },
                    trailing = { AccentSwatch(androidx.compose.ui.graphics.Color(customArgb)) },
                )
            }
        },
        confirmButton = {
            AppDialogPrimaryButton(onClick = onDismiss) { Text(stringResource(R.string.main_close)) }
        },
    )
    if (pickingCustom) {
        ThemeColorPickerDialog(
            initialArgb = customArgb,
            onDismiss = { pickingCustom = false },
            onConfirm = {
                pickingCustom = false
                onSelectCustom(it)
            },
        )
    }
}

/** Small round colour preview at the end of an accent option row. */
@Composable
private fun AccentSwatch(color: androidx.compose.ui.graphics.Color) {
    Box(
        modifier = Modifier
            .size(18.dp)
            .clip(CircleShape)
            .background(color)
            .border(
                0.5.dp,
                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f),
                CircleShape,
            ),
    )
}

@Composable
private fun formatTermLabel(termStart: LocalDate?): String {
    if (termStart == null) return ""
    val month = termStart.monthValue
    val year = termStart.year
    return if (month >= 7) {
        stringResource(R.string.main_term_first, year, year + 1)
    } else {
        stringResource(R.string.main_term_second, year - 1, year)
    }
}

internal fun resolveDayOffsetForSelectedWeek(
    today: LocalDate,
    currentDayOffset: Int,
    selectedWeek: Int,
    termStart: LocalDate?,
    currentWeek: Int,
    previewWeekStart: WeekStartDay = WeekStartDay.Monday,
): Int {
    val currentTargetDate = today.plusDays(currentDayOffset.toLong())
    if (termStart == null) {
        val currentPageStart = displayWeekStartOf(currentTargetDate, previewWeekStart)
        val targetPageStart = displayWeekStartOf(today, previewWeekStart)
            .plusWeeks((selectedWeek - currentWeek).toLong())
        return ChronoUnit.DAYS.between(
            today, targetPageStart.plusDays(ChronoUnit.DAYS.between(currentPageStart, currentTargetDate)),
        ).toInt()
    }
    val currentTargetMonday = currentTargetDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val targetWeek = selectedWeek.coerceAtLeast(1)
    val targetMonday = termStart.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        .plusWeeks((targetWeek - 1).toLong())
    val weekdayOffset = ChronoUnit.DAYS.between(currentTargetMonday, currentTargetDate)
    val targetDate = targetMonday.plusDays(weekdayOffset)
    return ChronoUnit.DAYS.between(today, targetDate).toInt()
}


/** Which appearance shortcut opened the chooser: theme (colour or schedule style) or background. */
internal enum class DrawerAppearance { Theme, Background }

/**
 * First step of the drawer's appearance shortcuts: pick what to change before opening its editor.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DrawerAppearanceChooser(
    kind: DrawerAppearance,
    onDismiss: () -> Unit,
    themeMode: ThemeMode,
    onThemeMode: (ThemeMode) -> Unit,
    themeAccent: ThemeAccent,
    themeCustomArgb: Int,
    onThemeAccent: (ThemeAccent) -> Unit,
    onThemeColor: () -> Unit,
    onScheduleStyle: () -> Unit,
    onScheduleBackground: () -> Unit,
    onWidgetBackground: () -> Unit,
) {
    AppModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(
                    if (kind == DrawerAppearance.Theme) R.string.drawer_chooser_theme_title else R.string.drawer_chooser_background_title,
                ),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            if (kind == DrawerAppearance.Theme) {
                // Light/dark and the accent apply on tap and the sheet stays open, so the result shows behind it.
                DrawerChooserSectionLabel(stringResource(R.string.drawer_chooser_light_dark))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        SettingsOptionChip(
                            text = stringResource(
                                when (mode) {
                                    ThemeMode.System -> R.string.main_theme_system
                                    ThemeMode.Light -> R.string.main_theme_light
                                    ThemeMode.Dark -> R.string.main_theme_dark
                                },
                            ),
                            selected = mode == themeMode,
                            onClick = { onThemeMode(mode) },
                        )
                    }
                }
                DrawerChooserSectionLabel(stringResource(R.string.drawer_chooser_theme_color))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    themeAccentOptions.forEach { option ->
                        val chosen = option.accent == themeAccent
                        val label = stringResource(option.labelRes)
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .clickable(role = androidx.compose.ui.semantics.Role.RadioButton) { onThemeAccent(option.accent) }
                                .semantics { contentDescription = label; selected = chosen },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(option.swatch)
                                    .then(
                                        if (chosen) Modifier.border(3.dp, MaterialTheme.colorScheme.surface, CircleShape)
                                            .border(5.dp, option.swatch, CircleShape)
                                        else Modifier,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (chosen) Icon(Icons.Rounded.Check, contentDescription = null, tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    // Custom colours need the full picker, so this swatch hands over to the existing dialog.
                    val customChosen = themeAccent == ThemeAccent.Custom
                    val customLabel = stringResource(R.string.main_accent_custom)
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onThemeColor)
                            .semantics { contentDescription = customLabel; selected = customChosen },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(if (customChosen) androidx.compose.ui.graphics.Color(themeCustomArgb) else MaterialTheme.colorScheme.surfaceVariant)
                                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.MoreHoriz,
                                contentDescription = null,
                                tint = if (customChosen) androidx.compose.ui.graphics.Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
                DrawerChooserRow(
                    icon = Icons.Rounded.Style,
                    title = stringResource(R.string.settings_dest_schedule_style),
                    subtitle = stringResource(R.string.drawer_chooser_schedule_style_hint),
                    onClick = onScheduleStyle,
                )
            } else {
                DrawerChooserRow(
                    icon = Icons.Rounded.Wallpaper,
                    title = stringResource(R.string.settings_schedule_background),
                    subtitle = stringResource(R.string.drawer_chooser_schedule_background_hint),
                    onClick = onScheduleBackground,
                )
                DrawerChooserRow(
                    icon = Icons.Rounded.Widgets,
                    title = stringResource(R.string.settings_dest_widget_background),
                    subtitle = stringResource(R.string.drawer_chooser_widget_background_hint),
                    onClick = onWidgetBackground,
                )
            }
        }
    }
}

@Composable
private fun DrawerChooserSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 4.dp),
    )
}

@Composable
private fun DrawerChooserRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Top-bar legend entry that explains the round end-of-course badge drawn on timetable cards. */
@Composable
private fun EndWarningLegendEntry(final: Boolean, near: Boolean) {
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalAlignment = Alignment.Start,
    ) {
        if (final) EndWarningLegendRow(
            color = MaterialTheme.colorScheme.error,
            label = stringResource(R.string.main_end_legend_final_short),
        )
        if (near) EndWarningLegendRow(
            color = MaterialTheme.colorScheme.tertiary,
            label = stringResource(R.string.main_end_legend_near_short),
        )
    }
}

@Composable
private fun EndWarningLegendRow(color: Color, label: String) {
    Row(
        modifier = Modifier.heightIn(min = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}
