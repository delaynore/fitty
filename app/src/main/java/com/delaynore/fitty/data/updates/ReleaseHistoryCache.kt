package com.delaynore.fitty.data.updates

import java.io.File
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

internal class ReleaseHistoryCache(private val directory: File) {
    fun read(channel: UpdateChannel): List<ReleaseHistoryEntry> = try {
        Files.newBufferedReader(file(channel).toPath()).use { reader ->
            parseReleaseHistory(reader.readText(), channel)
        }
    } catch (_: NoSuchFileException) {
        emptyList()
    }

    fun write(channel: UpdateChannel, entries: List<ReleaseHistoryEntry>) {
        Files.createDirectories(directory.toPath())
        val staged = File.createTempFile(channel.historyFileStem, ".tmp", directory)
        try {
            staged.writeText(encodeReleaseHistory(entries))
            Files.move(staged.toPath(), file(channel).toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
        } finally {
            staged.delete()
        }
    }

    private fun file(channel: UpdateChannel) = directory.resolve("${channel.historyFileStem}.json")
}
