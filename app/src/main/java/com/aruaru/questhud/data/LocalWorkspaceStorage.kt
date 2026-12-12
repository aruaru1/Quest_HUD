package com.aruaru.questhud.data

import android.content.Context
import android.util.AtomicFile
import com.aruaru.questhud.conversation.*
import com.aruaru.questhud.model.Quest
import com.aruaru.questhud.model.QuestSource
import java.io.*

class LocalWorkspaceCommitUnknownException : IOException("Local commit could not be verified")

data class LocalWorkspaceSnapshot(
    val review: SourceReviewState = SourceReviewState(),
    val quests: List<Quest> = emptyList(),
)

interface LocalWorkspaceStorage {
    fun read(): LocalWorkspaceSnapshot
    fun write(snapshot: LocalWorkspaceSnapshot)
}

/** One process-wide owner serializes access. No tokens, remote data, audio or backups. */
class AtomicLocalWorkspaceStorage(context: Context) : LocalWorkspaceStorage {
    private val file = AtomicFile(File(context.noBackupFilesDir, "local-workspace-v1.bin"))

    override fun read(): LocalWorkspaceSnapshot {
        val stream = try { file.openRead() } catch (error: FileNotFoundException) {
            if (file.baseFile.exists()) throw error
            return LocalWorkspaceSnapshot()
        }
        return stream.use {
            val bytes = it.readBytesBounded()
            LocalWorkspaceCodec.decode(bytes)
        }
    }

    override fun write(snapshot: LocalWorkspaceSnapshot) {
        val bytes = LocalWorkspaceCodec.encode(snapshot)
        val stream = file.startWrite()
        try {
            stream.write(bytes)
            stream.flush()
            stream.fd.sync()
            file.finishWrite(stream)
        } catch (error: Exception) {
            file.failWrite(stream)
            throw error
        }
        // AtomicFile may log a rename/close failure without throwing. Verify the committed bytes.
        try {
            val committed = file.baseFile.inputStream().use { it.readBytesBounded() }
            if (!committed.contentEquals(bytes)) throw IOException("Commit verification failed")
        } catch (_: Exception) { throw LocalWorkspaceCommitUnknownException() }
    }

    private fun InputStream.readBytesBounded(): ByteArray {
        val output = ByteArrayOutputStream()
        val chunk = ByteArray(8192)
        while (true) {
            val read = read(chunk)
            if (read < 0) break
            require(output.size() + read <= LocalWorkspaceCodec.MAX_BYTES) { "Local workspace is too large" }
            output.write(chunk, 0, read)
        }
        val bytes = output.toByteArray()
        require(bytes.size <= LocalWorkspaceCodec.MAX_BYTES) { "Local workspace is too large" }
        return bytes
    }
}

/** Explicit versioned allowlist; platform-independent for round-trip/corruption tests. */
object LocalWorkspaceCodec {
    const val MAX_BYTES = 2 * 1024 * 1024
    const val MAX_QUESTS = 1000
    private const val MAGIC = 0x51485544
    private const val VERSION = 1

    fun encode(snapshot: LocalWorkspaceSnapshot): ByteArray {
        validate(snapshot)
        val buffer = ByteArrayOutputStream()
        DataOutputStream(buffer).use { out ->
            out.writeInt(MAGIC); out.writeInt(VERSION)
            out.writeUTF(snapshot.review.input)
            out.writeInt(snapshot.review.publishedCount ?: -1)
            val session = snapshot.review.session
            out.writeBoolean(session != null)
            if (session != null) with(out) {
                writeUTF(session.id); writeLong(requireNotNull(session.startedAt)); writeLong(requireNotNull(session.endedAt))
                writeUTF(session.participant.label); writeUTF(session.sourceLanguage); writeUTF(session.targetLanguage)
                writeUTF(session.processingLocation.name); writeLong(session.sourceRevision)
                writeInt(session.utterances.size)
                session.utterances.forEach {
                    writeUTF(it.id); writeLong(it.startedAt); writeLong(it.endedAt)
                    writeUTF(it.speaker.name); writeUTF(it.transcript)
                    writeBoolean(it.id in session.sourceEditedUtteranceIds)
                }
                val candidates = requireNotNull(session.review).actionCandidates
                writeInt(candidates.size)
                candidates.forEach {
                    writeUTF(it.id); writeUTF(it.text); writeUTF(it.status.name)
                    writeInt(it.evidenceUtteranceIds.size); it.evidenceUtteranceIds.forEach(::writeUTF)
                }
            }
            out.writeInt(snapshot.quests.size)
            snapshot.quests.forEach {
                out.writeUTF(it.id); out.writeUTF(it.title); out.writeBoolean(it.completed)
                out.writeLong(requireNotNull(it.scheduledEpochDay))
            }
        }
        return buffer.toByteArray().also { require(it.size <= MAX_BYTES) }
    }

    fun decode(bytes: ByteArray): LocalWorkspaceSnapshot {
        require(bytes.size <= MAX_BYTES)
        return DataInputStream(ByteArrayInputStream(bytes)).use { input ->
            require(input.readInt() == MAGIC && input.readInt() == VERSION) { "Unsupported local workspace format" }
            val draft = input.readUTF()
            val count = input.readInt().also { require(it in -1..20) }.takeUnless { it == -1 }
            val session = if (!input.readBoolean()) null else with(input) {
                val id = readUTF(); val start = readLong(); val end = readLong()
                val participant = Participant(readUTF()); val source = readUTF(); val target = readUTF()
                val location = ProcessingLocation.valueOf(readUTF()); val revision = readLong()
                val edited = mutableSetOf<String>()
                val utterances = List(readCount(50)) { sequence ->
                    val utteranceId = readUTF(); val from = readLong(); val to = readLong()
                    val speaker = Speaker.valueOf(readUTF()); val text = readUTF()
                    if (readBoolean()) edited += utteranceId
                    Utterance(utteranceId, sequence, from, to, speaker, text)
                }
                val candidates = List(readCount(20)) {
                    val candidateId = readUTF(); val text = readUTF(); val status = CandidateStatus.valueOf(readUTF())
                    val evidence = List(readCount(50)) { readUTF() }
                    ActionCandidate(candidateId, text, evidenceUtteranceIds = evidence, status = status,
                        target = if (status == CandidateStatus.ACCEPTED) CandidateTarget.QUEST else null)
                }
                ConversationSession(id, start, end, ConversationStatus.REVIEW, participant, source, target, location,
                    utterances = utterances, review = ConversationReview(emptyList(), emptyList(), candidates),
                    reviewedCandidateIds = candidates.filter { it.status != CandidateStatus.SUGGESTED }.map { it.id }.toSet(),
                    approvedActionsConfirmed = count != null, sourceOnlyReview = true, sourceRevision = revision,
                    sourceEditedUtteranceIds = edited)
            }
            val quests = List(input.readCount(MAX_QUESTS)) {
                Quest(input.readUTF(), input.readUTF(), LOCAL_QUEST_LABEL, QuestSource.LOCAL,
                    completed = input.readBoolean(), scheduledEpochDay = input.readLong(), userCreated = true)
            }
            require(input.available() == 0) { "Unexpected local workspace data" }
            LocalWorkspaceSnapshot(SourceReviewState(input = draft, session = session, publishedCount = count), quests)
                .also(::validate)
        }
    }

    private fun DataInputStream.readCount(max: Int) = readInt().also { require(it in 0..max) }

    private fun validate(snapshot: LocalWorkspaceSnapshot) {
        val review = snapshot.review
        require(review.input.length <= 4000)
        require(snapshot.quests.size <= MAX_QUESTS)
        require(snapshot.quests.map { it.id }.distinct().size == snapshot.quests.size)
        require(snapshot.quests.all {
            it.source == QuestSource.LOCAL && it.userCreated && it.id.matches(Regex("conversation-local-[a-f0-9]{64}")) &&
                it.title.isNotBlank() && it.title.length <= ConversationSession.MAX_ACTION_TEXT_LENGTH && it.scheduledEpochDay != null &&
                it.remoteListId == null && it.locationLabel == null && !it.completionPending && it.completionError == null
        })
        val session = review.session
        require(session == null || (session.sourceOnlyReview && session.status == ConversationStatus.REVIEW &&
            session.id.length <= 200 && session.participant.label.length <= 200 &&
            session.sourceLanguage.length <= 40 && session.targetLanguage.length <= 40 &&
            session.utterances.all { it.id.length <= 250 } && session.review!!.actionCandidates.all { it.id.length <= 200 }))
        require(session == null || review.input.isEmpty())
        require((review.publishedCount != null) == (session?.approvedActionsConfirmed == true))
        if (review.publishedCount != null) {
            val approved = requireNotNull(session).approvedExports()
            require(review.publishedCount == approved.size)
            val expected = localQuestCandidates(session.id, approved)
            require(expected.all { candidate -> snapshot.quests.any { it.id == candidate.id && it.title == candidate.title } })
        }
    }
}

const val LOCAL_QUEST_LABEL = "기기 저장 · 앱 종료 후 유지"
