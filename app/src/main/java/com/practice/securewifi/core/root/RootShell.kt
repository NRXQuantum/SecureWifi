package com.practice.securewifi.core.root

import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.util.UUID
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

data class RootResult(
    val exitCode: Int,
    val output: String,
    val timedOut: Boolean = false
) {
    val isSuccess: Boolean
        get() = !timedOut && exitCode == 0
}

/**
 * Keeps a single interactive `su` shell alive and executes commands through it.
 *
 * Opening a real root shell triggers the superuser request dialog (Magisk, KernelSU,
 * SuperSU, ...). Keeping the shell open avoids spawning a new `su` process for every
 * Wi-Fi status poll. If an interactive shell is not supported by the installed su
 * binary, commands fall back to one-shot `su -c` calls.
 */
object RootShell {

    private const val DEFAULT_TIMEOUT_MS = 15_000L
    private const val ROOT_REQUEST_TIMEOUT_MS = 60_000L
    private const val SHELL_BROKEN_EXIT = -2
    private const val EOF_MARKER = "__SECUREWIFI_ROOT_EOF__"

    private val lock = Any()
    private val commandCounter = AtomicInteger(0)

    private var process: Process? = null
    private var writer: BufferedWriter? = null
    private var lines: LinkedBlockingQueue<String>? = null

    /**
     * Requests root access and waits for the user to allow it (up to 60 seconds).
     * Must be called from a background thread.
     */
    fun requestRoot(): Boolean = synchronized(lock) {
        if (ensureShell()) {
            val result = execLocked("id", ROOT_REQUEST_TIMEOUT_MS)
            val granted = result.isSuccess && result.output.contains("uid=0")
            if (!granted) {
                // Do not retry with another su call here: if the user denied the
                // request, retrying would only show a second prompt.
                closeLocked()
            }
            return granted
        }
        val result = runOneShot("id", ROOT_REQUEST_TIMEOUT_MS)
        result.isSuccess && result.output.contains("uid=0")
    }

    /**
     * Executes a command as root and returns its exit code and combined output.
     * Must be called from a background thread. Do not pass commands containing newlines.
     */
    fun exec(command: String, timeoutMs: Long = DEFAULT_TIMEOUT_MS): RootResult {
        if (command.contains('\n') || command.contains('\r')) {
            return RootResult(-1, "Command must be a single line")
        }
        synchronized(lock) {
            if (ensureShell()) {
                val result = execLocked(command, timeoutMs)
                if (result.exitCode != SHELL_BROKEN_EXIT || result.timedOut) {
                    return result
                }
            }
            return runOneShot(command, timeoutMs)
        }
    }

    /** Closes the persistent root shell. */
    fun close() = synchronized(lock) {
        closeLocked()
    }

    /** Quotes an argument for a POSIX shell. */
    fun shellQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"

    private fun ensureShell(): Boolean {
        val existing = process
        if (existing != null && isAlive(existing)) return true
        closeLocked()
        return try {
            val newProcess = ProcessBuilder("su").redirectErrorStream(true).start()
            val newWriter = BufferedWriter(
                OutputStreamWriter(newProcess.outputStream, Charsets.UTF_8)
            )
            val queue = LinkedBlockingQueue<String>()
            val readerThread = Thread {
                try {
                    BufferedReader(
                        InputStreamReader(newProcess.inputStream, Charsets.UTF_8)
                    ).use { reader ->
                        while (true) {
                            val line = reader.readLine() ?: break
                            queue.offer(line)
                        }
                    }
                } catch (_: IOException) {
                } finally {
                    queue.offer(EOF_MARKER)
                }
            }
            readerThread.isDaemon = true
            readerThread.name = "SecureWifi-RootShell-Reader"
            readerThread.start()
            process = newProcess
            writer = newWriter
            lines = queue
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun execLocked(command: String, timeoutMs: Long): RootResult {
        val writer = writer ?: return RootResult(SHELL_BROKEN_EXIT, "Root shell is not running")
        val queue = lines ?: return RootResult(SHELL_BROKEN_EXIT, "Root shell is not running")

        val marker = "__SW_DONE_${commandCounter.incrementAndGet()}_" +
            UUID.randomUUID().toString().replace("-", "") + "__"
        try {
            writer.write(command)
            writer.write("\n")
            writer.write("echo $marker:$?\n")
            writer.flush()
        } catch (e: IOException) {
            closeLocked()
            return RootResult(SHELL_BROKEN_EXIT, e.message ?: "Failed to write to root shell")
        }

        val output = StringBuilder()
        val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs)
        while (true) {
            val remainingMs = TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime())
            if (remainingMs <= 0) {
                closeLocked()
                return RootResult(SHELL_BROKEN_EXIT, output.toString(), timedOut = true)
            }
            val line = try {
                queue.poll(remainingMs, TimeUnit.MILLISECONDS)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                closeLocked()
                return RootResult(SHELL_BROKEN_EXIT, output.toString())
            } ?: continue
            if (line == EOF_MARKER) {
                closeLocked()
                return RootResult(SHELL_BROKEN_EXIT, output.toString())
            }
            if (line.startsWith("$marker:")) {
                val code = line.substring(marker.length + 1).trim().toIntOrNull() ?: -1
                return RootResult(code, output.toString())
            }
            if (output.isNotEmpty()) output.append('\n')
            output.append(line)
        }
    }

    private fun runOneShot(command: String, timeoutMs: Long): RootResult {
        return try {
            val oneShotProcess = ProcessBuilder("su", "-c", command)
                .redirectErrorStream(true)
                .start()
            val output = StringBuilder()
            val readerThread = Thread {
                try {
                    oneShotProcess.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                        output.append(reader.readText())
                    }
                } catch (_: IOException) {
                }
            }
            readerThread.isDaemon = true
            readerThread.start()

            val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs)
            var exitCode: Int? = null
            while (System.nanoTime() < deadline) {
                try {
                    exitCode = oneShotProcess.exitValue()
                    break
                } catch (_: IllegalThreadStateException) {
                    Thread.sleep(25)
                }
            }
            if (exitCode == null) {
                oneShotProcess.destroy()
                return RootResult(-1, output.toString(), timedOut = true)
            }
            try {
                readerThread.join(500)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            }
            RootResult(exitCode, output.toString().trim())
        } catch (e: Exception) {
            RootResult(-1, e.message ?: "Unable to execute su")
        }
    }

    private fun closeLocked() {
        try {
            writer?.close()
        } catch (_: IOException) {
        }
        try {
            process?.destroy()
        } catch (_: Exception) {
        }
        writer = null
        process = null
        lines = null
    }

    private fun isAlive(target: Process): Boolean {
        return try {
            target.exitValue()
            false
        } catch (_: IllegalThreadStateException) {
            true
        }
    }
}
