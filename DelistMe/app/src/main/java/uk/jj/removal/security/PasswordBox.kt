// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.removal.security

import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Locks data with a password: Argon2id, then AES-256-GCM. Used for the app lock and for backup files.
 * Layout: salt 16 | memory, passes, lanes 12 | nonce 12 | sealed data.
 */
object PasswordBox {
    class Wrong : IllegalArgumentException("Wrong password")
    class NoMemory : IOException("Not enough free memory")

    /** 64 MB and 3 passes, or 32 MB and 4 passes on a phone short of memory. */
    internal var choices = listOf(Argon2.Params(65536, 3, 1), Argon2.Params(32768, 4, 1))
    private val random = SecureRandom()

    private fun key(password: CharArray, salt: ByteArray, p: Argon2.Params): SecretKeySpec {
        val bb = Charsets.UTF_8.encode(CharBuffer.wrap(password)); val pw = ByteArray(bb.remaining()).also { bb.get(it) }
        val k = try { Argon2.hash(pw, salt, p, 32) } catch (_: OutOfMemoryError) { throw NoMemory() } finally { pw.fill(0); if (bb.hasArray()) bb.array().fill(0) }
        return try { SecretKeySpec(k, "AES") } finally { k.fill(0) }
    }
    fun seal(data: ByteArray, password: CharArray, purpose: String): ByteArray {
        val salt = ByteArray(16).also { random.nextBytes(it) }
        for (p in choices) {
            val k = try { key(password, salt, p) } catch (_: NoMemory) { System.gc(); continue }
            val head = salt + ByteBuffer.allocate(12).putInt(p.memoryKb).putInt(p.iterations).putInt(p.parallelism).array(); val iv = ByteArray(12).also { random.nextBytes(it) }
            val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, k, GCMParameterSpec(128, iv)); updateAAD(purpose.toByteArray()); updateAAD(head) }
            return head + iv + c.doFinal(data)
        }
        throw NoMemory()
    }
    fun open(box: ByteArray, password: CharArray, purpose: String): ByteArray {
        require(box.size > 56) { "Damaged" }; val head = box.copyOfRange(0, 28); val b = ByteBuffer.wrap(head, 16, 12); val m = b.int; val t = b.int; val l = b.int
        require(m in 8192..262_144 && t in 1..10 && l in 1..4) { "Unsupported settings" }
        val k = key(password, head.copyOfRange(0, 16), Argon2.Params(m, t, l))
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, k, GCMParameterSpec(128, box, 28, 12)); updateAAD(purpose.toByteArray()); updateAAD(head) }
        return try { c.doFinal(box, 40, box.size - 40) } catch (_: AEADBadTagException) { throw Wrong() }
    }
}

/**
 * Waits that grow with each wrong password. They're timed by a clock the user can't change, a restart starts the wait
 * again in full, and a missing or damaged record counts as the longest wait, so deleting it gains nothing.
 */
class WrongTries(private val file: File, private val elapsed: () -> Long, private val boot: () -> Long) {
    private data class State(val count: Int, val wait: Long, val start: Long, val boot: Long)
    private fun worst() = State(9, waitFor(9), elapsed(), boot())
    /** Used only while the phone is too full to write the record, so the waits still count. */
    private var held: State? = null
    private fun read(): State = held ?: runCatching { file.readText().split(',').map { it.toLong() }.let { State(it[0].toInt(), it[1], it[2], it[3]) } }.getOrElse { worst().also(::write) }
    private fun write(s: State) { held = try { atomicWrite(file, "${s.count},${s.wait},${s.start},${s.boot}".toByteArray()); null } catch (_: Exception) { s } }

    /** Called when a password is set, and after every correct one. */
    @Synchronized fun clear() = write(State(0, 0, 0, -1))
    @Synchronized fun delete() { held = null; file.delete() }
    /** Milliseconds still to wait, or 0. */
    @Synchronized fun left(): Long {
        val s = read(); if (s.wait <= 0) return 0; val now = elapsed(); val b = boot()
        if (b != s.boot || now < s.start) { write(s.copy(start = now, boot = b)); return s.wait }
        return (s.wait - (now - s.start)).coerceAtLeast(0)
    }
    @Synchronized fun failed() { val n = read().count + 1; write(State(n, waitFor(n), elapsed(), boot())) }

    companion object { fun waitFor(n: Int) = when { n <= 3 -> 0L; n == 4 -> 30_000L; n == 5 -> 60_000L; n == 6 -> 300_000L; n == 7 -> 900_000L; n == 8 -> 1_800_000L; else -> 3_600_000L } }
}

/** A rough guide to how hard a password is to guess, from 0 (too weak to use) to 3 (strong). */
object Strength {
    const val MIN = 8
    private val common = setOf("password", "passw0rd", "12345678", "123456789", "1234567890", "qwerty", "qwertyuiop", "letmein", "iloveyou", "welcome", "football", "liverpool", "arsenal", "chelsea", "sunshine", "princess", "superman", "whatever", "delistme", "samsung", "android")
    private val rows = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm", "01234567890", "abcdefghijklmnopqrstuvwxyz")
    fun of(pw: String): Int {
        if (pw.length < MIN) return 0; val low = pw.lowercase()
        var pool = 0; if (pw.any { it.isLowerCase() }) pool += 26; if (pw.any { it.isUpperCase() }) pool += 26; if (pw.any { it.isDigit() }) pool += 10; if (pw.any { !it.isLetterOrDigit() }) pool += 33
        var bits = pw.length * (Math.log(pool.coerceAtLeast(10).toDouble()) / Math.log(2.0)); val kinds = low.toSet().size
        if (kinds <= 2) bits = 5.0 else if (kinds < pw.length / 2) bits *= 0.6
        for (r in rows) for (n in 4..r.length) for (i in 0..r.length - n) { val run = r.substring(i, i + n); if (run in low || run.reversed() in low) bits -= n * 2.5 }
        if (low in common || low.filter { it.isLetter() } in common) bits = minOf(bits, 14.0) else for (w in common) if (w in low) bits -= w.length * 3.0
        // Whole words are far easier to guess than their length suggests, so each one counts for about 14 bits.
        val words = low.split(Regex("[^\\p{L}]+")).filter { it.length > 2 }; val vowels = low.count { it in "aeiouy" }.toDouble() / low.count { it.isLetter() }.coerceAtLeast(1)
        if (low.all { it.isLetter() || it in " -_.," } && vowels in 0.2..0.65) bits = minOf(bits, if (words.size > 1) words.size * 14.5 else maxOf(28.0, pw.length / 6 * 14.5))
        if (Regex("(19|20)\\d\\d").containsMatchIn(low)) bits -= 6
        return when { bits < 26 -> 0; bits < 40 -> 1; bits < 56 -> 2; else -> 3 }
    }
}
