// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.removal.data

import uk.jj.removal.security.PasswordBox

/**
 * A backup file the user keeps wherever they like, locked with its own password. The mailbox password is left out on
 * purpose, so a lost backup can never open anyone's email.
 */
object Backup {
    class NotABackup : IllegalArgumentException("Not a backup file")
    const val FILE = "Delist Me backup.delistme"; const val MAX = 40_000_000
    private val MAGIC = "DELISTBK1".toByteArray(); private const val PURPOSE = "delist-backup-v1"

    fun write(s: AppState, password: CharArray): ByteArray = MAGIC + PasswordBox.seal(Codec.write(portable(s)).encodeToByteArray(), password, PURPOSE)
    /** Throws [PasswordBox.Wrong] for a wrong password and [NotABackup] for any other file. */
    fun read(b: ByteArray, password: CharArray): AppState {
        if (b.size < MAGIC.size + 57 || !b.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) throw NotABackup()
        val json = try { PasswordBox.open(b.copyOfRange(MAGIC.size, b.size), password, PURPOSE) } catch (e: PasswordBox.Wrong) { throw e } catch (e: PasswordBox.NoMemory) { throw e } catch (_: Exception) { throw NotABackup() }
        return try { portable(Codec.read(json.decodeToString())) } catch (_: Exception) { throw NotABackup() }
    }
    /** Without the mailbox's password, the app lock or replies the user hasn't read. The numbers of the emails already dealt with do go in, or they'd all come back as new. */
    private fun portable(s: AppState) = s.copy(online = false, mail = null, found = emptyList(), lastCheck = 0, phoneLock = false)
}
