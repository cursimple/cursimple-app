package com.x500x.cursimple.app

import com.x500x.cursimple.core.data.AppBackupPayload
import com.x500x.cursimple.core.data.AppBackupStores
import com.x500x.cursimple.core.data.PreferencesStoreSnapshot
import com.x500x.cursimple.core.data.memo.MemoTransferDocument
import com.x500x.cursimple.core.data.memo.MemoTransferImage
import com.x500x.cursimple.core.data.PreferencesBackupEntry
import com.x500x.cursimple.core.data.PreferencesBackupValueType
import com.x500x.cursimple.core.kernel.model.MemoImageRef
import com.x500x.cursimple.core.kernel.model.MemoNote
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import java.util.zip.ZipInputStream

class LocalBackupArchiveTest {
    private val validPngBytes = byteArrayOf(
        0x89.toByte(), 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a,
    )
    private val payload = AppBackupPayload(
        version = AppBackupPayload.CURRENT_VERSION,
        createdAt = 1750000000000L,
        stores = listOf(
            PreferencesStoreSnapshot(AppBackupStores.USER_PREFERENCES, emptyList()),
            PreferencesStoreSnapshot(AppBackupStores.MEMOS, emptyList()),
        ),
    )

    @Test
    fun `round trip keeps payload and manifest`() {
        val decoded = LocalBackupArchive.decode(LocalBackupArchive.encode(payload))

        assertEquals(payload, decoded.payload)
        assertEquals(1, decoded.manifest.formatVersion)
        assertEquals(setOf(AppBackupStores.USER_PREFERENCES, AppBackupStores.MEMOS), decoded.manifest.storeNames.toSet())
    }

    @Test
    fun `selecting stores exports only selected stores`() {
        val decoded = LocalBackupArchive.decode(
            LocalBackupArchive.encode(payload, setOf(AppBackupStores.MEMOS)),
        )

        assertEquals(listOf(AppBackupStores.MEMOS), decoded.manifest.storeNames)
        assertEquals(listOf(AppBackupStores.MEMOS), decoded.payload.stores.map { it.storeName })
    }

    @Test
    fun `memo images are stored as independent zip entries`() {
        val image = MemoTransferImage.from(validPngBytes)
        val bytes = LocalBackupArchive.encode(payload.copy(memoImages = listOf(image)))
        val names = ZipInputStream(bytes.inputStream()).use { zip ->
            buildList {
                while (true) {
                    val entry = zip.nextEntry ?: break
                    add(entry.name)
                }
            }
        }

        assertTrue("${LocalBackupArchive.MEMO_IMAGE_PREFIX}${image.id}" in names)
        val decoded = LocalBackupArchive.decode(bytes)
        assertEquals(listOf(image), decoded.payload.memoImages)
    }

    @Test
    fun `invalid independent image is skipped and its note reference is removed`() {
        val image = MemoTransferImage.from(validPngBytes)
        val note = MemoNote("note", body = MemoImageRef.markdown(image.id, "broken"))
        val notesJson = Json.encodeToString(ListSerializer(MemoNote.serializer()), listOf(note))
        val source = payload.copy(
            stores = listOf(
                PreferencesStoreSnapshot(
                    AppBackupStores.MEMOS,
                    listOf(PreferencesBackupEntry("memo_notes_json", PreferencesBackupValueType.String, stringValue = notesJson)),
                ),
            ),
            memoImages = listOf(image),
        )
        val encoded = LocalBackupArchive.encode(source)
        val rebuilt = ByteArrayOutputStream().also { output ->
            ZipInputStream(encoded.inputStream()).use { input ->
                ZipOutputStream(output).use { outputZip ->
                    while (true) {
                        val entry = input.nextEntry ?: break
                        outputZip.putNextEntry(ZipEntry(entry.name))
                        if (entry.name == "${LocalBackupArchive.MEMO_IMAGE_PREFIX}${image.id}") {
                            outputZip.write(byteArrayOf(1, 2, 3))
                        } else {
                            input.copyTo(outputZip)
                        }
                        outputZip.closeEntry()
                    }
                }
            }
        }.toByteArray()

        val decoded = LocalBackupArchive.decode(rebuilt)
        assertTrue(decoded.payload.memoImages.isEmpty())
        val restoredNotes = Json.decodeFromString<List<MemoNote>>(
            decoded.payload.store(AppBackupStores.MEMOS)!!.entries.single().stringValue!!,
        )
        assertEquals("", restoredNotes.single().body)
    }

    @Test
    fun `note documents travel with the selected memo store only`() {
        val bytes = "Course handout".encodeToByteArray()
        val source = payload.copy(memoDocuments = listOf(MemoTransferDocument.from(bytes)))
        val notes = LocalBackupArchive.decode(LocalBackupArchive.encode(source, setOf(AppBackupStores.MEMOS)))
        assertTrue(notes.manifest.includesMemoDocuments)
        assertArrayEquals(bytes, notes.payload.memoDocuments.single().bytes())

        val settings = LocalBackupArchive.decode(LocalBackupArchive.encode(source, setOf(AppBackupStores.USER_PREFERENCES)))
        assertFalse(settings.manifest.includesMemoDocuments)
        assertTrue(settings.payload.memoDocuments.isEmpty())
    }

    @Test
    fun `rejects an archive with an unexpected entry`() {
        val bytes = ByteArrayOutputStream().also { output ->
            ZipOutputStream(output).use { zip ->
                zip.putNextEntry(ZipEntry("../../payload.json"))
                zip.write(byteArrayOf(1))
                zip.closeEntry()
            }
        }.toByteArray()

        assertTrue(runCatching { LocalBackupArchive.decode(bytes) }.isFailure)
    }

    @Test
    fun `rejects an archive without the backup marker`() {
        val bytes = ByteArrayOutputStream().also { output ->
            ZipOutputStream(output).use { zip ->
                zip.putNextEntry(ZipEntry(LocalBackupArchive.PAYLOAD_ENTRY))
                zip.write("{}".toByteArray())
                zip.closeEntry()
            }
        }.toByteArray()

        assertTrue(runCatching { LocalBackupArchive.decode(bytes) }.isFailure)
    }

    @Test
    fun `stream import rejects an oversized compressed manifest`() {
        val archive = ByteArrayOutputStream()
        ZipOutputStream(archive).use { zip ->
            zip.putNextEntry(ZipEntry(LocalBackupArchive.MANIFEST_ENTRY))
            zip.write((" ".repeat(70_000) + "{}").encodeToByteArray())
        }
        val error = runCatching { archive.toByteArray().inputStream().use(LocalBackupArchive::decode) }.exceptionOrNull()
        assertEquals("backup_entry_too_large", error?.message)
    }

    @Test
    fun `all selection includes every store in source order`() {
        val selection = LocalBackupSelection.all(
            listOf(AppBackupStores.MEMOS, AppBackupStores.SCHEDULE),
        )

        assertEquals(
            listOf(AppBackupStores.MEMOS, AppBackupStores.SCHEDULE),
            selection.selectedStoreNames,
        )
    }

    @Test
    fun `toggling a store removes it and toggling again restores it`() {
        val selection = LocalBackupSelection.all(listOf(AppBackupStores.MEMOS))

        assertEquals(
            emptyList<String>(),
            selection.toggle(AppBackupStores.MEMOS).selectedStoreNames,
        )
        assertEquals(
            listOf(AppBackupStores.MEMOS),
            selection.toggle(AppBackupStores.MEMOS).toggle(AppBackupStores.MEMOS)
                .selectedStoreNames,
        )
    }

    @Test
    fun `empty selection is rejected by archive export`() {
        assertTrue(
            runCatching {
                LocalBackupArchive.encode(payload, emptySet())
            }.isFailure,
        )
    }
}
