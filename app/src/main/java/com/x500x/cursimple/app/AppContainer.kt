package com.x500x.cursimple.app

import com.x500x.cursimple.core.plugin.install.pluginHostVersion

import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationManagerCompat
import com.x500x.cursimple.BuildConfig
import com.x500x.cursimple.app.download.DownloadPurpose
import com.x500x.cursimple.app.download.DownloadRequest
import com.x500x.cursimple.app.download.MirrorDownloadResult
import com.x500x.cursimple.app.download.MirrorDownloader
import com.x500x.cursimple.app.download.mirrorDownloaderLabels
import com.x500x.cursimple.app.download.SharedPrefsMirrorPreferenceStore
import com.x500x.cursimple.app.term.resolveCanonicalTermStart
import com.x500x.cursimple.core.data.DataStoreManualCourseRepository
import com.x500x.cursimple.core.data.DataStoreScheduleRepository
import com.x500x.cursimple.core.data.DataStoreUserPreferencesRepository
import com.x500x.cursimple.core.data.ManualCourseRepository
import com.x500x.cursimple.core.data.ScheduleImportStore
import com.x500x.cursimple.core.data.visibleTimetableCourses
import com.x500x.cursimple.core.data.ScheduleRepository
import com.x500x.cursimple.core.data.UserPreferencesRepository
import com.x500x.cursimple.core.data.toReminderAlarmSettings
import com.x500x.cursimple.core.data.AppBackupPayload
import com.x500x.cursimple.core.data.AppBackupStores
import com.x500x.cursimple.core.data.plugin.DataStorePluginComponentRepository
import com.x500x.cursimple.core.data.plugin.DataStorePluginRegistryRepository
import com.x500x.cursimple.core.data.reminder.DataStoreReminderRepository
import com.x500x.cursimple.core.data.reminderDayPolicy
import com.x500x.cursimple.core.data.term.DataStoreTermProfileRepository
import com.x500x.cursimple.core.data.term.TermProfile
import com.x500x.cursimple.core.data.term.TermProfileRepository
import com.x500x.cursimple.core.data.widget.DataStoreWidgetPreferencesRepository
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.allCoursesWith
import com.x500x.cursimple.core.kernel.model.TermSchedule
import com.x500x.cursimple.core.kernel.model.TermTimingProfile
import com.x500x.cursimple.core.kernel.model.termStartLocalDate
import com.x500x.cursimple.core.plugin.PluginManager
import com.x500x.cursimple.core.plugin.component.PluginComponentInstaller
import com.x500x.cursimple.core.plugin.market.MarketIndexRepository
import com.x500x.cursimple.core.plugin.market.github.GitHubRegistryRepository
import com.x500x.cursimple.core.reminder.ReminderCoordinator
import com.x500x.cursimple.core.reminder.ReminderSyncWindows
import com.x500x.cursimple.core.reminder.mergeManualCoursesForReminders
import com.x500x.cursimple.core.reminder.model.ReminderSyncReason
import com.x500x.cursimple.core.reminder.model.SystemAlarmSyncSummary
import com.x500x.cursimple.app.reminder.SystemAlarmCheckScheduler
import com.x500x.cursimple.app.notice.ClassNoticeGateway
import com.x500x.cursimple.feature.widget.ScheduleWidgetUpdater
import com.x500x.cursimple.feature.widget.ScheduleWidgetWorkScheduler
import com.x500x.cursimple.core.reminder.logging.ReminderLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.net.URI
import java.time.LocalDate
import com.x500x.cursimple.core.data.event.DataStoreScheduleEventRepository
import com.x500x.cursimple.core.data.event.ScheduleEventRepository
import com.x500x.cursimple.core.data.memo.DataStoreMemoRepository
import com.x500x.cursimple.core.data.memo.MemoRepository
import com.x500x.cursimple.core.data.note.CourseNoteRepository
import com.x500x.cursimple.core.data.note.DataStoreCourseNoteRepository
import com.x500x.cursimple.R
import com.x500x.cursimple.app.mcp.ScheduleMcpServer
import com.x500x.cursimple.app.mcp.ScheduleMcpTools
import com.x500x.cursimple.app.util.AppDiagnosticsLogger
import com.x500x.cursimple.feature.schedule.courseReminderCandidateScope
import com.x500x.cursimple.feature.schedule.examReminderCandidateScope
import com.x500x.cursimple.feature.schedule.isCourseReminderRule
import com.x500x.cursimple.feature.schedule.isExamReminderRule

class AppContainer(
    private val app: Application,
) {
    private val containerScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    internal val forceStopCheck = containerScope.launch(Dispatchers.IO) {
        com.x500x.cursimple.app.reminder.ForceStopMonitor.onProcessStart(app)
    }

    private val termStore = DataStoreTermProfileRepository(app)
    val termProfileRepository: TermProfileRepository = termStore
    private val scheduleStore = DataStoreScheduleRepository(app, termProfileRepository)
    val scheduleRepository: ScheduleRepository = scheduleStore

    internal suspend fun createRecognizedTerm(
        name: String,
        schedule: TermSchedule,
        startDate: java.time.LocalDate?,
        timingProfileId: String?,
    ): String {
        awaitBootstrap()
        return kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
            val term = termProfileRepository.createTerm(name, startDate?.toString())
            try {
                if (timingProfileId != null) termProfileRepository.setTermTimingProfile(term.id, timingProfileId)
                scheduleStore.saveScheduleFor(term.id, schedule.copy(termId = term.id))
            } catch (failure: Exception) {
                runCatching { termProfileRepository.deleteTerm(term.id) }.onFailure(failure::addSuppressed)
                throw failure
            }
            termProfileRepository.setActiveTerm(term.id)
            syncActiveTerm()
            if (visibleTimetableCourses(schedule, emptyList()).isNotEmpty()) {
                scheduleImports.completed(term.id)
            }
            term.id
        }
    }

    internal suspend fun syncActiveTerm() {
        val id = termProfileRepository.activeTermId()
        val term = termProfileRepository.termsFlow.first().firstOrNull { it.id == id } ?: return
        userPreferencesRepository.setTermStartDate(term.termStartDate?.let(::parseIsoDate))
        applyActiveTermTimingProfile()
        refreshScheduleMcpOutputs()
    }
    val pluginRegistryRepository = DataStorePluginRegistryRepository(app)
    val reminderRepository = DataStoreReminderRepository(app)
    val widgetPreferencesRepository = DataStoreWidgetPreferencesRepository(app)
    private val userPreferencesStore = DataStoreUserPreferencesRepository(app)
    val userPreferencesRepository: UserPreferencesRepository = userPreferencesStore
    private val manualStore = DataStoreManualCourseRepository(app, termProfileRepository)
    val scheduleImports = ScheduleImportStore(termStore, scheduleStore, manualStore, userPreferencesRepository)
    val manualCourseRepository: ManualCourseRepository = manualStore
    private val courseNoteStore = DataStoreCourseNoteRepository(app, termProfileRepository)
    val courseNoteRepository: CourseNoteRepository = courseNoteStore
    private val scheduleEventStore = DataStoreScheduleEventRepository(app, termProfileRepository)
    val scheduleEventRepository: ScheduleEventRepository = scheduleEventStore
    internal val scheduleMcpTools by lazy {
        ScheduleMcpTools(this, app, manualStore, scheduleEventStore, courseNoteStore, memoStore, userPreferencesStore)
    }
    internal val scheduleMcp by lazy {
        ScheduleMcpServer(containerScope, BuildConfig.VERSION_NAME, call = scheduleMcpTools::call)
    }

    internal fun refreshScheduleMcpOutputs(course: CourseItem? = null) {
        containerScope.launch {
            runCatching {
                if (course != null) reminderRepository.getReminderRules().filter {
                    it.courseId == course.id && (it.isCourseReminderRule() || it.isExamReminderRule())
                }.forEach { rule ->
                    val candidate = if (rule.isExamReminderRule()) examReminderCandidateScope(course)
                    else courseReminderCandidateScope(course)
                    reminderCoordinator.saveRule(rule.copy(firstCourseCandidate = candidate))
                }
                refreshScheduleOutputs()
            }.onFailure { failure ->
                if (failure is kotlinx.coroutines.CancellationException) throw failure
                AppDiagnosticsLogger.warn("schedule.mcp.refresh.failed", emptyMap(), failure)
            }
        }
    }

    /** 合并学期要按学期读写，接口只暴露当前学期，这里给出具体实现。 */
    val termMerger: TermMerger by lazy {
        TermMerger(
            terms = termProfileRepository,
            store = RepositoryTermMergeStore(
                scheduleRepository = scheduleStore,
                manualCourseRepository = manualStore,
                eventRepository = scheduleEventStore,
            ),
        )
    }
    private val memoStore = DataStoreMemoRepository(app)
    val memoRepository: MemoRepository = memoStore
    private val attendanceStore = com.x500x.cursimple.core.data.attendance.DataStoreAttendanceRepository(app)
    val attendanceRepository: com.x500x.cursimple.core.data.attendance.AttendanceRepository = attendanceStore
    val notificationDeliveryCoordinator by lazy {
        com.x500x.cursimple.app.notification.NotificationDeliveryCoordinator(
            app, pluginManager, userPreferencesRepository, memoRepository, containerScope,
        )
    }
    private val sharedDownloader by lazy {
        MirrorDownloader(
            labels = app.mirrorDownloaderLabels(),
            userAgent = "CurSimple/${BuildConfig.VERSION_NAME}",
            preferenceStore = SharedPrefsMirrorPreferenceStore(app),
        )
    }
    private val marketIndexRepository = MarketIndexRepository(
        fetchText = { url -> downloadTextViaMirrors(url) },
        downloadBytes = { url -> downloadBytesViaMirrors(url) },
        downloadBytesWithProgress = { url, onProgress -> downloadBytesViaMirrors(url, onProgress) },
    )
    val gitHubAccountStore by lazy { com.x500x.cursimple.app.github.GitHubAccountStore(app) }
    val gitHubSessionKeys by lazy {
        gitHubAccountStore.revision.map { revision ->
            gitHubAccountStore.account.value?.let { "${it.login}:$revision" }
        }.stateIn(containerScope, SharingStarted.Eagerly, gitHubAccountStore.account.value?.let { "${it.login}:0" })
    }
    val gitHubRegistryRepository by lazy {
        GitHubRegistryRepository(
            fetchText = { url -> downloadTextViaMirrors(url) },
            fetchTextValidated = { url, validate -> downloadTextViaMirrors(url, validate) },
            tokenProvider = { gitHubAccountStore.token() },
        )
    }
    val marketSourceServices by lazy {
        MarketSourceServices(
            registry = gitHubRegistryRepository,
            account = gitHubAccountStore,
            oauthClientId = BuildConfig.GITHUB_OAUTH_CLIENT_ID,
        )
    }
    val pluginComponentRepository = DataStorePluginComponentRepository(app)
    val pluginComponentInstaller = PluginComponentInstaller(
        componentRoot = File(app.filesDir, "plugin-components-v1"),
        repository = pluginComponentRepository,
        hostVersion = app.pluginHostVersion(),
    )
    val pluginManager = PluginManager(
        context = app,
        registryRepository = pluginRegistryRepository,
        componentRepository = pluginComponentRepository,
        marketIndexRepository = marketIndexRepository,
    )

    val extensionCoordinator by lazy {
        com.x500x.cursimple.app.extension.ExtensionCoordinator(
            context = app,
            pluginManager = pluginManager,
            preferences = userPreferencesRepository,
            events = scheduleEventRepository,
            scope = containerScope,
        )
    }

    val reminderCoordinator = ReminderCoordinator(
        context = app,
        repository = reminderRepository,
        temporaryScheduleOverridesProvider = { userPreferencesRepository.preferencesFlow.first().temporaryScheduleOverrides },
        holidayCalendarProvider = { userPreferencesRepository.preferencesFlow.first().holidayCalendar },
        dayPolicyProvider = { userPreferencesRepository.preferencesFlow.first().reminderDayPolicy() },
        alarmSettingsProvider = { userPreferencesRepository.preferencesFlow.first().toReminderAlarmSettings() },
    )

    val bootstrapJob: Job = containerScope.launch {
        // Seed an empty term list from the legacy term start date.
        val legacyTermStart = userPreferencesRepository.preferencesFlow.first()
            .termStartDate?.toString()
        val activeTermId = termProfileRepository.ensureBootstrapped(
            defaultName = app.getString(R.string.term_default_name),
            legacyTermStartDateIso = legacyTermStart,
        )
        scheduleStore.migrateLegacyScheduleIfNeeded(activeTermId)
        manualStore.migrateLegacyManualIfNeeded(activeTermId)
        scheduleEventStore.migrateLegacyEventsIfNeeded(activeTermId)
        clearStaleAutomaticTermStart(activeTermId)
    }

    private suspend fun awaitBootstrap() = bootstrapJob.join()

    private suspend fun clearStaleAutomaticTermStart(activeTermId: String) {
        if (activeTermId.isBlank()) return
        val preferences = userPreferencesRepository.preferencesFlow.first()
        if (preferences.termStartUserDecided) return
        val stored = termProfileRepository.termsFlow.first()
            .firstOrNull { it.id == activeTermId }
            ?.termStartDate
            ?.let(::parseIsoDate)
            ?: return
        val today = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Shanghai"))
        if (resolveCanonicalTermStart(false, stored, null, today) != null) return
        termProfileRepository.setTermStartDate(activeTermId, null)
        userPreferencesRepository.setTermStartDate(null)
    }

    internal suspend fun readTermProfile(termId: String): TermProfile? {
        awaitBootstrap()
        return termProfileRepository.termsFlow.first().firstOrNull { it.id == termId }
    }

    /** One term's courses and timetable, read by term id so any term can be copied or summarized. */
    suspend fun readTermSnapshot(termId: String): TermSnapshot? =
        readTermProfile(termId)?.let { readTermSnapshot(it) }

    internal suspend fun readTermSnapshot(term: TermProfile): TermSnapshot {
        val schedule = scheduleStore.scheduleFor(term.id)
        val manual = manualStore.coursesFor(term.id)
        return TermSnapshot(
            termStart = term.termStartDate?.let { runCatching { java.time.LocalDate.parse(it) }.getOrNull() },
            courses = schedule.allCoursesWith(manual),
            schedule = schedule,
            timingProfileId = term.timingProfileId,
            extraWeeks = term.extraWeekCount,
            manualCourses = manual,
        )
    }

    /** Writes a copied term's courses under its own id; the active term is untouched. */
    suspend fun writeTermCopy(termId: String, manualCourses: List<CourseItem>, schedule: TermSchedule?) {
        awaitBootstrap()
        manualStore.replaceAllFor(termId, manualCourses)
        schedule?.let { scheduleStore.saveScheduleFor(termId, it) }
    }

    suspend fun exportAppBackup(): AppBackupPayload {
        awaitBootstrap()
        val memoSnapshot = memoStore.exportBackupSnapshot()
        val (images, documents) = withContext(Dispatchers.IO) {
            val notes = com.x500x.cursimple.core.data.memo.memoNotesInBackup(memoSnapshot)
            val attachmentBudget = 64 * 1024 * 1024
            val documents = com.x500x.cursimple.core.data.memo.MemoDocumentStore(app).exportDocuments(notes, attachmentBudget)
            val remainingBytes = attachmentBudget - documents.sumOf { it.data.length.toLong() * 3 / 4 }.toInt()
            val images = com.x500x.cursimple.core.data.memo.MemoImageStore(app)
                .exportImages(notes, maxBytes = remainingBytes.coerceAtLeast(0))
            images to documents
        }
        return AppBackupPayload(
            version = if (documents.isEmpty()) 2 else AppBackupPayload.CURRENT_VERSION,
            createdAt = System.currentTimeMillis(),
            memoImages = images,
            memoDocuments = documents,
            stores = listOf(
                userPreferencesStore.exportBackupSnapshot(),
                scheduleStore.exportBackupSnapshot(),
                manualStore.exportBackupSnapshot(),
                courseNoteStore.exportBackupSnapshot(),
                termStore.exportBackupSnapshot(),
                widgetPreferencesRepository.exportBackupSnapshot(),
                reminderRepository.exportBackupSnapshot(),
                pluginRegistryRepository.exportBackupSnapshot(),
                pluginComponentRepository.exportBackupSnapshot(),
                scheduleEventStore.exportBackupSnapshot(),
                memoSnapshot,
                attendanceStore.exportBackupSnapshot(),
            ),
        )
    }

    suspend fun restoreAppBackup(payload: AppBackupPayload) {
        awaitBootstrap()
        require(payload.version <= AppBackupPayload.CURRENT_VERSION) {
            app.getString(R.string.backup_restore_version_too_new)
        }
        require(payload.stores.any { it.storeName in AppBackupStores.ALL }) {
            app.getString(R.string.backup_restore_no_data)
        }
        require(payload.memoImages.size <= 2000 && payload.memoDocuments.size <= 2000 &&
            payload.memoImages.sumOf { it.data.length.toLong() } +
            payload.memoDocuments.sumOf { it.data.length.toLong() } <= 90L * 1024 * 1024)
        val notes = com.x500x.cursimple.core.data.memo.memoNotesInBackup(payload.store(AppBackupStores.MEMOS))
        val imageRefs = notes.flatMap { com.x500x.cursimple.core.kernel.model.MemoImageRef.ids(it.body) }.toSet()
        require(payload.memoImages.map { it.id }.toSet().containsAll(imageRefs)) { "note_images_missing" }
        val documentIds = payload.memoDocuments.map { it.id }
        require(documentIds.size == documentIds.toSet().size &&
            documentIds.toSet() == notes.flatMap { com.x500x.cursimple.core.kernel.model.MemoDocumentRef.ids(it.body) }.toSet()) {
            "note_documents_missing"
        }
        val previous = exportAppBackup()
        val beforeByTerm = scheduleImports.snapshotByTerm()
        runBackupRestoreTransaction(
            snapshot = { previous },
            apply = { incoming ->
                restoreAppBackupPayload(incoming)
                scheduleImports.restored(incoming, beforeByTerm)
            },

            rollback = { backup -> restoreAppBackupPayload(backup) },
            incoming = payload,
        )
    }

    private suspend fun restoreAppBackupPayload(payload: AppBackupPayload) {
        withContext(Dispatchers.IO) {
            com.x500x.cursimple.core.data.memo.MemoImageStore(app).install(payload.memoImages)
            com.x500x.cursimple.core.data.memo.MemoDocumentStore(app).install(payload.memoDocuments)
        }
        payload.store(AppBackupStores.USER_PREFERENCES)
            ?.let { userPreferencesStore.restoreBackupSnapshot(it) }
        payload.store(AppBackupStores.TERM_PROFILES)
            ?.let { termStore.restoreBackupSnapshot(it) }
        payload.store(AppBackupStores.SCHEDULE)
            ?.let { scheduleStore.restoreBackupSnapshot(it) }
        payload.store(AppBackupStores.MANUAL_COURSES)
            ?.let { manualStore.restoreBackupSnapshot(it) }
        payload.store(AppBackupStores.COURSE_NOTES)
            ?.let { courseNoteStore.restoreBackupSnapshot(it) }
        payload.store(AppBackupStores.WIDGET_PREFERENCES)
            ?.let { widgetPreferencesRepository.restoreBackupSnapshot(it) }
        payload.store(AppBackupStores.REMINDERS)
            ?.let { reminderRepository.restoreBackupSnapshot(it) }
        payload.store(AppBackupStores.PLUGIN_REGISTRY)
            ?.let { pluginRegistryRepository.restoreBackupSnapshot(it) }
        payload.store(AppBackupStores.PLUGIN_COMPONENTS)
            ?.let { pluginComponentRepository.restoreBackupSnapshot(it) }
        payload.store(AppBackupStores.SCHEDULE_EVENTS)
            ?.let { scheduleEventStore.restoreBackupSnapshot(it) }
        payload.store(AppBackupStores.MEMOS)
            ?.let { memoStore.restoreBackupSnapshot(it) }
        payload.store(AppBackupStores.ATTENDANCE)
            ?.let { attendanceStore.restoreBackupSnapshot(it) }
        refreshScheduleOutputs()
    }

    private suspend fun downloadTextViaMirrors(url: String, validate: (String) -> Unit = ::requireJsonLikeText): String {
        requireHttpsRemoteUrl(url)
        return when (val result = sharedDownloader.downloadText(
            request = downloadRequestFor(url),
            accept = "application/json",
            validate = validate,
        )) {
            is MirrorDownloadResult.Success -> result.value
            is MirrorDownloadResult.Failure -> throw IllegalStateException(result.message)
        }
    }

    private suspend fun downloadBytesViaMirrors(
        url: String,
        onProgress: (downloaded: Long, total: Long) -> Unit = { _, _ -> },
    ): ByteArray {
        requireHttpsRemoteUrl(url)
        if (com.x500x.cursimple.core.plugin.market.github.GitHubApiClient.isAssetApiUrl(url)) {
            return gitHubRegistryRepository.downloadAccountAsset(url, onProgress)
        }
        return when (val result = sharedDownloader.downloadBytes(
            request = downloadRequestFor(url),
            onProgress = onProgress,
        )) {
            is MirrorDownloadResult.Success -> result.value
            is MirrorDownloadResult.Failure -> throw IllegalStateException(result.message)
        }
    }

    /** Remote feeds and packages must never turn a server-controlled URL into a local file read. */
    private fun requireHttpsRemoteUrl(url: String) {
        val uri = runCatching { URI(url.trim()) }.getOrNull()
        require(
            uri != null && uri.scheme.equals("https", ignoreCase = true) &&
                !uri.host.isNullOrBlank() && uri.rawUserInfo == null,
        ) { "Remote downloads require an HTTPS URL" }
    }

    private fun downloadRequestFor(url: String): DownloadRequest {
        return DownloadRequest(
            purpose = inferDownloadPurpose(url),
            url = url,
        )
    }

    private fun inferDownloadPurpose(url: String): DownloadPurpose {
        if (url.startsWith("file:", ignoreCase = true)) return DownloadPurpose.LocalFile
        val uri = runCatching { URI(url) }.getOrNull() ?: return DownloadPurpose.DirectUrl
        val host = uri.host.orEmpty()
        val path = uri.path.orEmpty()
        val isGitHubReleaseAsset = path.contains("/releases/download/", ignoreCase = true) ||
            path.contains("/releases/latest/download/", ignoreCase = true)
        return when {
            host.equals("raw.githubusercontent.com", ignoreCase = true) -> DownloadPurpose.GithubRaw
            host.equals("github.com", ignoreCase = true) && isGitHubReleaseAsset -> DownloadPurpose.GithubRelease
            else -> DownloadPurpose.DirectUrl
        }
    }

    private fun requireJsonLikeText(text: String) {
        val first = text.firstOrNull { !it.isWhitespace() }
        require(first == '{' || first == '[') { app.getString(R.string.download_response_not_json) }
    }

    suspend fun refreshWidgets(timingProfile: TermTimingProfile? = null) {
        awaitBootstrap()
        if (timingProfile != null) {
            val manuallyEdited = widgetPreferencesRepository.timingProfileManuallyEditedFlow.first()
            val stored = if (manuallyEdited) widgetPreferencesRepository.timingProfileFlow.first() else null
            // The school's own period table wins. A hand-made one is not discarded: it is kept as a separate
            // profile first, so it can be switched back to from 节次上课时间.
            if (stored != null && stored.slotTimes.isNotEmpty() && stored.slotTimes != timingProfile.slotTimes) {
                runCatching {
                    widgetPreferencesRepository.createTimingProfile(
                        app.getString(R.string.timing_profile_manual_backup),
                        stored.slotTimes,
                    )
                }
            }
            widgetPreferencesRepository.saveTimingProfile(timingProfile)
        }
        runCatching { ClassNoticeGateway.reschedule(app) }
        scheduleSystemAlarmChecks(timingProfile)
        ScheduleWidgetUpdater.refreshAll(app)
    }

    /** Refresh widget presentation after a visual preference change without touching reminders. */
    suspend fun refreshWidgetPresentation() {
        awaitBootstrap()
        ScheduleWidgetUpdater.refreshAll(app)
    }

    suspend fun refreshScheduleOutputs(recreateAppManagedAlarms: Boolean = false) {
        awaitBootstrap()
        runCatching { com.x500x.cursimple.app.notice.ScheduleEventReminderScheduler.reschedule(app) }
        if (recreateAppManagedAlarms) {
            reminderCoordinator.recreateAppManagedAlarmsFromRegistry()
        }
        refreshWidgets()
        val schedule = reminderSchedule() ?: return
        val timingProfile = widgetPreferencesRepository.timingProfileFlow.first() ?: return
        val pluginId = scheduleRepository.lastPluginIdFlow.first()
        reminderCoordinator.syncAlarmsForWindow(
            pluginId = pluginId,
            schedule = schedule,
            timingProfile = timingProfile,
            window = ReminderSyncWindows.todayFromNow(timingProfile),
            reason = ReminderSyncReason.ScheduleChanged,
        )
        userPreferencesRepository.markAlarmPollAt(System.currentTimeMillis())
    }

    suspend fun runSystemAlarmCheck(reason: ReminderSyncReason) {
        awaitBootstrap()
        val schedule = reminderSchedule()
        val timingProfile = widgetPreferencesRepository.timingProfileFlow.first()
        val pluginId = scheduleRepository.lastPluginIdFlow.first()
        if (schedule != null && timingProfile != null) {
            userPreferencesRepository.markAlarmPollAt(System.currentTimeMillis())
            val window = when (reason) {
                ReminderSyncReason.DailyNextDay,
                ReminderSyncReason.WorkerBackgroundSync -> ReminderSyncWindows.nextDay(timingProfile)
                ReminderSyncReason.AfterClassToday,
                ReminderSyncReason.RuleCreatedToday,
                ReminderSyncReason.ScheduleChanged,
                ReminderSyncReason.WidgetRefresh,
                ReminderSyncReason.AlarmRuntime -> ReminderSyncWindows.todayFromNow(timingProfile)
            }
            reminderCoordinator.syncAlarmsForWindow(
                pluginId = pluginId,
                schedule = schedule,
                timingProfile = timingProfile,
                window = window,
                reason = reason,
            )
        }
        scheduleSystemAlarmChecks(timingProfile)
    }

    suspend fun runSharedAlarmIntegrityCheck(
        reason: ReminderSyncReason,
        includeTomorrow: Boolean,
        nowMillis: Long = System.currentTimeMillis(),
        clearExpiredRecords: Boolean = true,
        // Explicit daily maintenance bypasses the polling cooldown to schedule tomorrow's alarms.
        bypassPollClaim: Boolean = false,
    ): List<SystemAlarmSyncSummary> {
        awaitBootstrap()
        if (!bypassPollClaim) {
            val claimed = userPreferencesRepository.tryClaimAlarmPoll(
                nowMillis = nowMillis,
                minIntervalMillis = SHARED_ALARM_POLL_INTERVAL_MILLIS,
            )
            if (!claimed) return emptyList()
        }
        val schedule = reminderSchedule()
        val timingProfile = widgetPreferencesRepository.timingProfileFlow.first()
        if (schedule == null || timingProfile == null) {
            scheduleSystemAlarmChecks(timingProfile)
            return emptyList()
        }
        val pluginId = scheduleRepository.lastPluginIdFlow.first()
        val summaries = mutableListOf<SystemAlarmSyncSummary>()
        summaries += reminderCoordinator.syncAlarmsForWindow(
            pluginId = pluginId,
            schedule = schedule,
            timingProfile = timingProfile,
            window = ReminderSyncWindows.todayFromNow(timingProfile, nowMillis),
            reason = reason,
            nowMillis = nowMillis,
            clearExpiredRecords = clearExpiredRecords,
        )
        if (includeTomorrow) {
            summaries += reminderCoordinator.syncAlarmsForWindow(
                pluginId = pluginId,
                schedule = schedule,
                timingProfile = timingProfile,
                window = ReminderSyncWindows.nextDay(timingProfile, nowMillis),
                reason = ReminderSyncReason.DailyNextDay,
                nowMillis = nowMillis,
                clearExpiredRecords = clearExpiredRecords,
            )
        }
        scheduleSystemAlarmChecks(timingProfile)
        return summaries
    }

    private suspend fun scheduleSystemAlarmChecks(timingProfile: TermTimingProfile?) {
        val profile = timingProfile ?: widgetPreferencesRepository.timingProfileFlow.first() ?: return
        SystemAlarmCheckScheduler.scheduleDailyNextDayCheck(app, profile)
        SystemAlarmCheckScheduler.scheduleNextAfterClassCheck(app, profile)
    }

    suspend fun ensureAlarmRuntimeHealth() {
        awaitBootstrap()
        runCatching { ScheduleWidgetWorkScheduler.schedule(app) }
            .onFailure { ReminderLogger.warn("widget.schedule.failure", emptyMap(), it) }
        performStartupAlarmHealthCheck()
        scheduleSystemAlarmChecks(null)
        logAlarmRuntimeHealth()
    }

    /** Rebuild invalid alarm registrations at app startup. */
    private suspend fun performStartupAlarmHealthCheck() {
        try {
            ReminderLogger.info(
                "reminder.startup.health_check.begin",
                emptyMap(),
            )

            val recreateSummary = reminderCoordinator.recreateAppManagedAlarmsFromRegistry()

            // Report failed alarm registrations.
            if (recreateSummary.registryWriteFailedCount > 0) {
                ReminderLogger.warn(
                    "reminder.startup.health_check.registry_write_failed",
                    mapOf(
                        "failedCount" to recreateSummary.registryWriteFailedCount,
                    ),
                )
            }

            ReminderLogger.info(
                "reminder.startup.health_check.finish",
                mapOf(
                    "submittedCount" to recreateSummary.submittedCount,
                    "createdCount" to recreateSummary.createdCount,
                    "failedCount" to recreateSummary.failedCount,
                    "registryWriteFailedCount" to recreateSummary.registryWriteFailedCount,
                ),
            )
        } catch (e: Exception) {
            ReminderLogger.warn(
                "reminder.startup.health_check.failure",
                emptyMap(),
                e,
            )
        }
    }

    /** Activate the term's timing profile; preserve selection if its binding is missing. */
    suspend fun applyActiveTermTimingProfile() {
        awaitBootstrap()
        val activeTermId = termProfileRepository.activeTermId()
        if (activeTermId.isBlank()) return
        val boundId = termProfileRepository.termsFlow.first()
            .firstOrNull { it.id == activeTermId }
            ?.timingProfileId
            ?: return
        val library = widgetPreferencesRepository.timingProfileLibraryFlow.first()
        if (library.profiles.none { it.id == boundId }) return
        widgetPreferencesRepository.activateTimingProfile(boundId)
    }

    suspend fun normalizeTimingProfileForActiveTerm(timingProfile: TermTimingProfile?): TermTimingProfile? {
        if (timingProfile == null) {
            return null
        }
        awaitBootstrap()
        // A calendar-only import must not erase the user's existing period times.
        val profile = if (timingProfile.slotTimes.isEmpty()) {
            widgetPreferencesRepository.timingProfileFlow.first()
                ?.copy(termStartDate = timingProfile.termStartDate) ?: timingProfile
        } else timingProfile
        val activeTermId = termProfileRepository.activeTermId()
        val activeTerm = termProfileRepository.termsFlow.first()
            .firstOrNull { it.id == activeTermId }
        val activeTermStart = activeTerm?.termStartDate?.let(::parseIsoDate)
        val pluginTermStart = runCatching { profile.termStartLocalDate() }.getOrNull()
        val preferences = userPreferencesRepository.preferencesFlow.first()
        val userDecided = preferences.termStartUserDecided
        val canonicalTermStart = resolveCanonicalTermStart(
            userDecided = userDecided,
            termStart = activeTermStart,
            pluginTermStart = pluginTermStart,
            today = java.time.LocalDate.now(
                runCatching { java.time.ZoneId.of(profile.timezone) }
                    .getOrDefault(java.time.ZoneId.systemDefault()),
            ),
        )

        if (canonicalTermStart != null) {
            if (activeTermId.isNotBlank() && activeTermStart != canonicalTermStart) {
                termProfileRepository.setTermStartDate(activeTermId, canonicalTermStart.toString())
            }
            if (preferences.termStartDate != canonicalTermStart) {
                userPreferencesRepository.setTermStartDate(canonicalTermStart)
            }
            val canonicalIso = canonicalTermStart.toString()
            return if (profile.termStartDate == canonicalIso) {
                profile
            } else {
                profile.copy(termStartDate = canonicalIso)
            }
        }

        if (!userDecided && activeTermStart != null) {
            termProfileRepository.setTermStartDate(activeTermId, null)
            userPreferencesRepository.setTermStartDate(null)
        }
        return profile.copy(termStartDate = "")
    }

    private companion object {
        const val SHARED_ALARM_POLL_INTERVAL_MILLIS = 40L * 60L * 1000L
        const val ALARM_RINGING_CHANNEL_ID = "course_alarm_ringing"

        fun parseIsoDate(value: String): LocalDate? =
            runCatching { LocalDate.parse(value) }.getOrNull()
    }

    private fun logAlarmRuntimeHealth() {
        val alarmManager = app.getSystemService(AlarmManager::class.java)
        val notificationManager = app.getSystemService(NotificationManager::class.java)
        val powerManager = app.getSystemService(PowerManager::class.java)
        val exactAlarmEnabled = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            runCatching { alarmManager.canScheduleExactAlarms() }.getOrDefault(false)
        val notificationsEnabled = NotificationManagerCompat.from(app).areNotificationsEnabled()
        val fullScreenIntentEnabled = Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE ||
            runCatching { notificationManager.canUseFullScreenIntent() }.getOrDefault(false)
        val channelImportance = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            notificationManager.getNotificationChannel(ALARM_RINGING_CHANNEL_ID)?.importance ?: 0
        } else {
            NotificationManager.IMPORTANCE_HIGH
        }
        val ignoringBatteryOptimizations = runCatching {
            powerManager.isIgnoringBatteryOptimizations(app.packageName)
        }.getOrDefault(false)
        ReminderLogger.info(
            "reminder.app_alarm_clock.runtime_health",
            mapOf(
                "exactAlarmEnabled" to exactAlarmEnabled,
                "notificationsEnabled" to notificationsEnabled,
                "fullScreenIntentEnabled" to fullScreenIntentEnabled,
                "ringingChannelImportance" to channelImportance,
                "ignoringBatteryOptimizations" to ignoringBatteryOptimizations,
            ),
        )
    }

    private suspend fun reminderSchedule(): TermSchedule? {
        val schedule = scheduleRepository.scheduleFlow.first()
        val manualCourses = manualCourseRepository.manualCoursesFlow.first()
        return mergeManualCoursesForReminders(schedule, manualCourses)
    }
}
