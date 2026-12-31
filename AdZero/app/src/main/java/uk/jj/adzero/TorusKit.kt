// SPDX-License-Identifier: GPL-3.0-only
// AdZero – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.adzero

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.widget.Toast
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Links to TorusApps.com and the signed update check (no extra libraries). */
object TorusKit {
    const val SLUG = "adzero"
    const val HOME = "https://torusapps.com/"
    const val PAGE = "https://torusapps.com/adzero/"
    const val PRIVACY = "https://torusapps.com/privacy/"
    const val EMAIL = "hello@torusapps.com"
    const val DEVELOPER = "Developed by Jonathan Jackson"
    private const val CATALOGUE = "https://torusapps.com/catalogue.json"
    private const val KEY = "w0UBOBm/Y9AEHf0UmYVuuedWubQzc2T6RRHzhpZuSYM="

    fun open(c: Context, url: String) {
        try { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        catch (_: Exception) { Toast.makeText(c, url, Toast.LENGTH_LONG).show() }
    }
    fun openMoreApps(c: Context) = open(c, HOME)
    fun openWebsite(c: Context) = open(c, PAGE)
    fun openPrivacy(c: Context) = open(c, PRIVACY)
    fun openEmail(c: Context) {
        try { c.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$EMAIL")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        catch (_: Exception) { Toast.makeText(c, EMAIL, Toast.LENGTH_LONG).show() }
    }

    @Suppress("DEPRECATION")
    fun versionName(c: Context): String = try { c.packageManager.getPackageInfo(c.packageName, 0).versionName ?: "" } catch (_: Exception) { "" }
    @Suppress("DEPRECATION")
    fun versionCode(c: Context): Long = try {
        val p = c.packageManager.getPackageInfo(c.packageName, 0)
        if (android.os.Build.VERSION.SDK_INT >= 28) p.longVersionCode else p.versionCode.toLong()
    } catch (_: Exception) { 0L }

    /** For apps without internet access: Check for updates simply opens this app's page. */
    fun checkOffline(a: Activity) = open(a, PAGE)

    /** Reads the signed catalogue on TorusApps.com (only when the person taps Check for updates). Nothing else is downloaded. */
    fun checkForUpdate(a: Activity) {
        Toast.makeText(a, Str.t(R.string.checking_torusapps_com), Toast.LENGTH_SHORT).show()
        Thread({
            var latest: String? = null; var code = 0L; var ok = false
            try {
                val body = fetch(CATALOGUE)
                val sig = Base64.decode(String(fetch("$CATALOGUE.sig"), Charsets.US_ASCII).trim(), Base64.DEFAULT)
                if (Ed.verify(Base64.decode(KEY, Base64.DEFAULT), body, sig)) {
                    val apps = JSONObject(String(body, Charsets.UTF_8)).getJSONArray("apps")
                    for (i in 0 until apps.length()) {
                        val o = apps.getJSONObject(i)
                        if (o.optString("id") == SLUG || o.optString("package") == a.packageName) {
                            latest = o.optString("version"); code = o.optLong("version_code", 0); ok = true; break
                        }
                    }
                }
            } catch (_: Throwable) { }
            Handler(Looper.getMainLooper()).post {
                if (a.isFinishing) return@post
                val b = AlertDialog.Builder(a)
                when {
                    !ok -> b.setTitle(Str.t(R.string.couldnt_check)).setMessage(Str.t(R.string.torusapps_com_couldnt_be_reached_you))
                        .setPositiveButton(Str.t(R.string.open_page)) { _, _ -> open(a, PAGE) }.setNegativeButton(Str.t(R.string.close), null)
                    code > versionCode(a) -> b.setTitle(Str.t(R.string.update_available)).setMessage(Str.f(R.string.version_is_available_you_have, latest, versionName(a)))
                        .setPositiveButton(Str.t(R.string.get_update)) { _, _ -> open(a, PAGE) }.setNegativeButton(Str.t(R.string.later), null)
                    else -> b.setTitle(Str.t(R.string.youre_up_to_date)).setMessage(Str.f(R.string.you_have_the_latest_version, versionName(a))).setPositiveButton(Str.t(R.string.ok), null)
                }
                try { b.show() } catch (_: Exception) { }
            }
        }, "torus-update").start()
    }

    private fun fetch(url: String): ByteArray {
        val h = URL(url).openConnection() as HttpURLConnection
        h.connectTimeout = 10000; h.readTimeout = 15000; h.setRequestProperty("Cache-Control", "no-cache")
        try {
            h.inputStream.use { inp ->
                val out = ByteArrayOutputStream(); val buf = ByteArray(16384)
                while (true) { val n = inp.read(buf); if (n <= 0) break; out.write(buf, 0, n); check(out.size() < 8_000_000) }
                return out.toByteArray()
            }
        } finally { h.disconnect() }
    }

    /** Ed25519 signature check (RFC 8032), so a changed catalogue is never trusted. */
    private object Ed {
        private val P: BigInteger = BigInteger.ONE.shiftLeft(255).subtract(BigInteger.valueOf(19))
        private val L: BigInteger = BigInteger.ONE.shiftLeft(252).add(BigInteger("27742317777372353535851937790883648493"))
        private val D: BigInteger = BigInteger.valueOf(-121665).multiply(BigInteger.valueOf(121666).modInverse(P)).mod(P)
        private val I: BigInteger = BigInteger.valueOf(2).modPow(P.subtract(BigInteger.ONE).shiftRight(2), P)
        private val B: Array<BigInteger>
        init {
            val by = BigInteger.valueOf(4).multiply(BigInteger.valueOf(5).modInverse(P)).mod(P)
            var bx = xRecover(by)!!
            if (bx.testBit(0)) bx = P.subtract(bx)
            B = arrayOf(bx, by, BigInteger.ONE, bx.multiply(by).mod(P))
        }
        private fun xRecover(y: BigInteger): BigInteger? {
            val y2 = y.multiply(y)
            val xx = y2.subtract(BigInteger.ONE).multiply(D.multiply(y2).add(BigInteger.ONE).modInverse(P)).mod(P)
            if (xx.signum() == 0) return BigInteger.ZERO
            var x = xx.modPow(P.add(BigInteger.valueOf(3)).shiftRight(3), P)
            if (x.multiply(x).subtract(xx).mod(P) != BigInteger.ZERO) x = x.multiply(I).mod(P)
            if (x.multiply(x).subtract(xx).mod(P) != BigInteger.ZERO) return null
            return x
        }
        private fun add(p: Array<BigInteger>, q: Array<BigInteger>): Array<BigInteger> {
            val a = p[1].subtract(p[0]).multiply(q[1].subtract(q[0])).mod(P)
            val b = p[1].add(p[0]).multiply(q[1].add(q[0])).mod(P)
            val c = p[3].multiply(BigInteger.valueOf(2)).multiply(D).multiply(q[3]).mod(P)
            val dd = p[2].multiply(BigInteger.valueOf(2)).multiply(q[2]).mod(P)
            val e = b.subtract(a); val f = dd.subtract(c); val g = dd.add(c); val h = b.add(a)
            return arrayOf(e.multiply(f).mod(P), g.multiply(h).mod(P), f.multiply(g).mod(P), e.multiply(h).mod(P))
        }
        private fun mul(s: BigInteger, pt: Array<BigInteger>): Array<BigInteger> {
            var q = arrayOf(BigInteger.ZERO, BigInteger.ONE, BigInteger.ONE, BigInteger.ZERO)
            for (i in s.bitLength() - 1 downTo 0) { q = add(q, q); if (s.testBit(i)) q = add(q, pt) }
            return q
        }
        private fun same(p: Array<BigInteger>, q: Array<BigInteger>) =
            p[0].multiply(q[2]).subtract(q[0].multiply(p[2])).mod(P).signum() == 0 &&
            p[1].multiply(q[2]).subtract(q[1].multiply(p[2])).mod(P).signum() == 0
        private fun le(b: ByteArray, off: Int, len: Int): BigInteger { val r = ByteArray(len) { b[off + len - 1 - it] }; return BigInteger(1, r) }
        private fun decode(s: ByteArray, off: Int): Array<BigInteger>? {
            val c = s.copyOfRange(off, off + 32)
            val sign = (c[31].toInt() and 0x80) != 0
            c[31] = (c[31].toInt() and 0x7f).toByte()
            val y = le(c, 0, 32)
            if (y >= P) return null
            var x = xRecover(y) ?: return null
            if (x.testBit(0) != sign) { if (x.signum() == 0) return null; x = P.subtract(x) }
            return arrayOf(x, y, BigInteger.ONE, x.multiply(y).mod(P))
        }
        fun verify(pub: ByteArray, msg: ByteArray, sig: ByteArray): Boolean = try {
            if (pub.size != 32 || sig.size != 64) false else {
                val a = decode(pub, 0); val r = decode(sig, 0)
                if (a == null || r == null) false else {
                    val s = le(sig, 32, 32)
                    if (s >= L) false else {
                        val md = MessageDigest.getInstance("SHA-512")
                        md.update(sig, 0, 32); md.update(pub); md.update(msg)
                        val h = le(md.digest(), 0, 64).mod(L)
                        same(mul(s, B), add(r, mul(h, a)))
                    }
                }
            }
        } catch (_: Exception) { false }
    }
}
