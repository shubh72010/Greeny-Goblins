/*
 * JusPlayer (2026)
 * © Følius — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package moe.rukamori.archivetune.wear.playback

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import java.io.EOFException
import java.io.File
import java.io.InputStream
import java.io.RandomAccessFile
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.thread
import kotlin.concurrent.withLock

/**
 * Progressive, seekable cache-backed [DataSource] fed asynchronously by a
 * Play Services Wearable [ChannelClient] audio stream from the phone.
 */
@OptIn(UnstableApi::class)
class ChannelStreamSession(
    private val cacheFile: File,
    private val sourceStream: InputStream,
    private val onFinished: () -> Unit,
) {
    private val lock = ReentrantLock()
    private val dataAvailable = lock.newCondition()
    private val writerRaf = RandomAccessFile(cacheFile, "rw")
    @Volatile
    private var bytesWritten = 0L
    @Volatile
    private var eofReached = false
    @Volatile
    private var streamError: Exception? = null
    @Volatile
    private var closed = false

    private val readerThread =
        thread(isDaemon = true, name = "WearAudioPipe") {
            val buf = ByteArray(16 * 1024)
            try {
                while (!closed) {
                    val read = sourceStream.read(buf)
                    if (read < 0) break
                    if (read > 0) {
                        lock.withLock {
                            writerRaf.seek(bytesWritten)
                            writerRaf.write(buf, 0, read)
                            bytesWritten += read
                            dataAvailable.signalAll()
                        }
                    }
                }
            } catch (e: Exception) {
                if (!closed) streamError = e
            } finally {
                lock.withLock {
                    eofReached = true
                    dataAvailable.signalAll()
                }
                runCatching { sourceStream.close() }
                onFinished()
            }
        }

    fun readAt(
        offset: Long,
        target: ByteArray,
        targetOffset: Int,
        length: Int,
    ): Int {
        if (length == 0) return 0
        lock.withLock {
            while (!closed && offset >= bytesWritten && !eofReached) {
                val err = streamError
                if (err != null) throw err
                dataAvailable.await(250L, TimeUnit.MILLISECONDS)
            }
            if (closed) return C.RESULT_END_OF_INPUT
            val err = streamError
            if (err != null && offset >= bytesWritten) throw err
            if (offset >= bytesWritten && eofReached) return C.RESULT_END_OF_INPUT

            writerRaf.seek(offset)
            val available = (bytesWritten - offset).coerceAtMost(length.toLong()).toInt()
            return writerRaf.read(target, targetOffset, available).let { if (it <= 0 && eofReached) C.RESULT_END_OF_INPUT else it }
        }
    }

    fun awaitTotalLengthIfKnown(timeoutMs: Long = 100L): Long {
        lock.withLock {
            if (!eofReached && timeoutMs > 0) {
                dataAvailable.await(timeoutMs, TimeUnit.MILLISECONDS)
            }
            return if (eofReached) bytesWritten else C.LENGTH_UNSET.toLong()
        }
    }

    fun close() {
        closed = true
        runCatching { sourceStream.close() }
        lock.withLock {
            dataAvailable.signalAll()
            runCatching { writerRaf.close() }
        }
        runCatching { readerThread.interrupt() }
        runCatching { cacheFile.delete() }
    }
}

@OptIn(UnstableApi::class)
class PhoneStreamDataSource(
    private val session: ChannelStreamSession,
) : BaseDataSource(/* isNetwork = */ false) {
    private var uri: Uri? = null
    private var readOffset = 0L
    private var remaining = C.LENGTH_UNSET.toLong()
    private var opened = false

    override fun open(dataSpec: DataSpec): Long {
        uri = dataSpec.uri
        readOffset = dataSpec.position
        transferInitializing(dataSpec)
        val total = session.awaitTotalLengthIfKnown(0L)
        val unresolved =
            if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
                dataSpec.length
            } else if (total != C.LENGTH_UNSET.toLong()) {
                (total - readOffset).coerceAtLeast(0L)
            } else {
                C.LENGTH_UNSET.toLong()
            }
        remaining = unresolved
        opened = true
        transferStarted(dataSpec)
        return remaining
    }

    override fun read(
        buffer: ByteArray,
        offset: Int,
        length: Int,
    ): Int {
        if (length == 0) return 0
        if (remaining == 0L) return C.RESULT_END_OF_INPUT
        val toRead =
            if (remaining != C.LENGTH_UNSET.toLong()) {
                minOf(length.toLong(), remaining).toInt()
            } else {
                length
            }
        val read = session.readAt(readOffset, buffer, offset, toRead)
        if (read == C.RESULT_END_OF_INPUT) {
            if (remaining != C.LENGTH_UNSET.toLong() && remaining > 0L) {
                throw EOFException()
            }
            return C.RESULT_END_OF_INPUT
        }
        if (read > 0) {
            readOffset += read
            if (remaining != C.LENGTH_UNSET.toLong()) {
                remaining -= read
            }
            bytesTransferred(read)
        }
        return read
    }

    override fun getUri(): Uri? = uri

    override fun close() {
        uri = null
        if (opened) {
            opened = false
            transferEnded()
        }
    }

    class Factory(
        private val session: ChannelStreamSession,
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource = PhoneStreamDataSource(session)
    }
}
