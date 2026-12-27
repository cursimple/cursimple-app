package com.x500x.cursimple.app.ai

import android.app.Application
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.x500x.cursimple.app.mcp.TimetableContent
import com.x500x.cursimple.core.kernel.model.CourseItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.lang.ref.WeakReference

internal class AiChatHistoryModel(application: Application) : AndroidViewModel(application) {
    val chats = AiChatSessions(AiChatStore(File(application.noBackupFilesDir, "ai-chats-v1")), viewModelScope)
}

internal data class PendingAiMessage(
    val prompt: String,
    val attachmentKeys: List<String>,
    val replacingId: Long?,
    val startedAt: Long,
    val model: String,
    val fromChoice: Boolean = false,
    val replyTo: Long? = null,
    val batch: AiAttachmentPosition? = null,
    val preserveDraft: Boolean = false,
)

internal data class FailedAiMessage(val submitted: PendingAiMessage, val upstream: AiUpstreamException?)
internal data class ReviewedImport(
    val target: TimetableContent,
    val items: List<CourseItem>,
    val newName: String?,
    val hasDuplicates: Boolean,
)

internal class AiChatSession(
    initial: AiChatRecord = AiChatRecord(),
    private val store: AiChatStore? = null,
) {
    var record by mutableStateOf(initial)
        private set
    val id = initial.id
    val title get() = record.name.ifBlank {
        (history.firstOrNull()?.prompt ?: pending?.prompt ?: message).trim().lineSequence().first().take(60)
    }
    val empty get() = !record.hasContent && pending == null && !loadingImage
    val listState = LazyListState()
    var followLatestReply by mutableStateOf(true)
    var history: List<AiScheduleTurn>
        get() = record.turns
        set(value) { record = record.copy(turns = value, updated = System.currentTimeMillis()) }
    var message: String
        get() = record.draft
        set(value) { record = record.copy(draft = value, updated = System.currentTimeMillis()) }
    var attachmentKeys: List<String>
        get() = record.attachmentKeys
        set(value) {
            record = record.copy(attachment = value.firstOrNull(), extraAttachments = value.drop(1),
                pausedBatch = emptyList(), updated = System.currentTimeMillis())
        }
    var replyTo: Long?
        get() = record.replyTo
        set(value) { record = record.copy(replyTo = value) }
    var selection: Set<String>
        get() = record.selection
        set(value) { record = record.copy(selection = value) }
    var draftNewTerm: Boolean
        get() = record.newTerm
        set(value) { record = record.copy(newTerm = value) }
    var editingId: Long?
        get() = record.editing
        set(value) { record = record.copy(editing = value) }
    var draftBeforeEdit: Pair<String, List<String>>?
        get() = record.beforeEdit?.let { it.first to (listOfNotNull(it.second) + record.beforeEditExtras) }
        set(value) {
            record = record.copy(beforeEdit = value?.let { it.first to it.second.firstOrNull() },
                beforeEditExtras = value?.second?.drop(1).orEmpty())
        }
    var chosenOptions: Set<String>
        get() = record.answers
        set(value) { record = record.copy(answers = value) }
    val currentDraft get() = history.lastOrNull { it.updatesDraft && (record.reviewId == null || it.id == record.reviewId) }
    val draftTarget get() = currentDraft?.targetTermId

    fun keepRemaining(keys: List<String>, positions: List<AiAttachmentPosition>) {
        record = record.copy(attachment = keys.firstOrNull(), extraAttachments = keys.drop(1), pausedBatch = positions,
            updated = System.currentTimeMillis())
    }

    fun selectDraft(turn: AiScheduleTurn?, previous: AiScheduleTurn? = currentDraft) {
        if (turn?.id == previous?.id && turn != null) return
        val available = history.filter { it.batch != null && it.updatesDraft }.mapTo(hashSetOf()) { it.id }
        val selections = record.otherSelections.filterKeys { it in available }.toMutableMap()
        val newTerms = record.otherNewTerms.filterTo(hashSetOf()) { it in available }
        if (previous?.batch != null && previous.id in available) {
            selections[previous.id] = selection
            if (draftNewTerm) newTerms.add(previous.id) else newTerms.remove(previous.id)
        }
        record = record.copy(
            reviewId = turn?.id,
            selection = selections.remove(turn?.id) ?: turn?.courses.orEmpty().mapTo(hashSetOf(), CourseItem::id),
            newTerm = turn != null && newTerms.remove(turn.id),
            otherSelections = selections, otherNewTerms = newTerms,
        )
    }
    var nextId = (initial.turns.lastOrNull()?.id ?: 0L) + 1
    var settingsPrompt by mutableStateOf<AiSetting?>(null)
    var loadingImage by mutableStateOf(false)
    var request by mutableStateOf<Job?>(null)
    var approval by mutableStateOf<PendingAction?>(null)
    var pending by mutableStateOf<PendingAiMessage?>(null)
    var interruptedReceipt by mutableStateOf<AiReplyReceipt?>(null)
    var reviewing by mutableStateOf(false)
    var preview by mutableStateOf<AiChatPreviewRequest?>(null)
    var failedRequest by mutableStateOf<FailedAiMessage?>(null)
    var stream by mutableStateOf(AiChatStreamUpdate())
    var reviewed by mutableStateOf<ReviewedImport?>(null)
    var saving by mutableStateOf(false)
    var sharing by mutableStateOf(false)
    var notice by mutableStateOf<String?>(null)
    var error by mutableStateOf<String?>(null)

    private val images = mutableMapOf<String, PreparedAiScheduleImage>()
    private val previewLock = Mutex()
    private var lastPreview: WeakReference<PreparedAiScheduleImage>? = null

    fun rename(name: String) { record = record.copy(name = name.trim()) }
    fun togglePin() { record = record.copy(pinned = !record.pinned) }
    fun select() { record = record.copy(opened = System.currentTimeMillis(), unread = false) }
    fun markUnread() { record = record.copy(unread = true) }
    fun recordImport(receipt: AiImportReceipt) {
        record = record.copy(imports = record.imports + receipt, updated = receipt.savedAt)
    }

    fun attach(image: PreparedAiScheduleImage) {
        images[image.key] = image
        attachmentKeys = attachmentKeys + image.key
    }

    suspend fun thumbnail(key: String): PreparedAiScheduleImage = previewLock.withLock {
        val item = image(key, preview = false)
        withContext(Dispatchers.Default) {
            val bitmap = item.preview?.scaleDown(360) ?: item.withPreview(360).preview
            item.copy(dataUrl = "", preview = bitmap, documentText = null, extraImageUrls = emptyList())
        }
    }

    suspend fun image(key: String, preview: Boolean = true): PreparedAiScheduleImage {
        val loaded = images[key]
        if (!preview) return loaded ?: checkNotNull(store).image(id, key, false)
        return previewLock.withLock {
            lastPreview?.get()?.takeIf { it.key == key } ?: run {
                val result = if (loaded != null) withContext(Dispatchers.Default) { loaded.withPreview() }
                    else checkNotNull(store).image(id, key, true)
                lastPreview = WeakReference(result)
                result
            }
        }
    }

    suspend fun save(value: AiChatRecord, previous: AiChatRecord?) {
        val writing = images.values.toList()
        checkNotNull(store).save(value, writing, previous)
        if (writing.isNotEmpty()) {
            val persisted = value.files
            val current = record.files
            writing.filter { it.key in persisted || it.key !in current }.forEach { images.remove(it.key) }
        }
    }
}

internal class AiChatSessions(
    private val store: AiChatStore? = null,
    private val scope: CoroutineScope? = null,
) {
    var active by mutableStateOf(AiChatSession(store = store))
        private set
    var all by mutableStateOf(listOf(active))
        private set
    var showingHistory by mutableStateOf(false)
    var loading by mutableStateOf(store != null)
        private set
    private var unavailable by mutableStateOf(emptySet<String>())
    private var storageFailed by mutableStateOf(false)
    val partiallyLoaded get() = unavailable.isNotEmpty() && !storageFailed
    val failed get() = storageFailed || unavailable.isNotEmpty()
    private var retry by mutableIntStateOf(0)

    init {
        if (store != null) restore(store)
    }

    private fun restore(disk: AiChatStore) {
        storageFailed = false
        checkNotNull(scope).launch {
            val saved = try {
                disk.read().toMutableMap()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                storageFailed = true
                return@launch
            }
            unavailable = saved.filterValues { it == null }.keys
            val restored = saved.values.filterNotNull()
            if (restored.isNotEmpty()) {
                all = restored.map { AiChatSession(it, disk) }
                active = all.maxBy { it.record.opened }
            }
            loading = false
            var lastRetry = retry
            snapshotFlow { retry to all.map { it.record } }.conflate().collect {
                val attempt = retry
                val records = all.filter { it.record.hasContent }.associateWith { it.record }
                var failedWrite = false
                suspend fun persist(operation: suspend () -> Unit) {
                    try {
                        operation()
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        failedWrite = true
                    }
                }
                val ids = records.values.mapTo(hashSetOf()) { it.id }
                for (id in saved.keys - ids - unavailable) {
                    persist {
                        disk.remove(id)
                        saved.remove(id)
                    }
                }
                for ((chat, record) in records) {
                    if (saved[chat.id] == record) continue
                    saved.putIfAbsent(chat.id, null)
                    persist {
                        chat.save(record, saved[chat.id])
                        saved[chat.id] = record
                    }
                }
                storageFailed = failedWrite
                if (attempt != lastRetry && unavailable.isNotEmpty()) {
                    val recovered = try {
                        disk.read(unavailable).values.filterNotNull().filter { it.id in unavailable }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        emptyList()
                    }
                    if (recovered.isNotEmpty()) {
                        recovered.forEach { saved[it.id] = it }
                        unavailable = unavailable - recovered.map { it.id }.toSet()
                        all = all + recovered.map { AiChatSession(it, disk) }
                    }
                }
                lastRetry = attempt
                delay(200)
            }
        }
    }

    fun retry() {
        if (!loading) retry++ else if (storageFailed) restore(checkNotNull(store))
    }

    fun open(chat: AiChatSession) {
        if (chat !in all) return
        active = chat
        chat.select()
        all = all.filter { it === chat || !it.empty }
        showingHistory = false
    }

    fun create() {
        if (!active.empty) {
            val chat = AiChatSession(store = store)
            all = all + chat
            open(chat)
        }
        showingHistory = false
    }

    fun remove(chat: AiChatSession?) {
        if (chat == null && unavailable.isNotEmpty()) {
            unavailable = emptySet()
            retry++
        }
        val removed = all.filter { chat == null || it === chat }
        removed.forEach { it.request?.cancel() }
        all = (all - removed.toSet()).ifEmpty { listOf(AiChatSession(store = store)) }
        if (active in removed) {
            active = all.maxBy { it.record.opened }
            active.select()
        }
    }
}
