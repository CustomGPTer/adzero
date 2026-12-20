// SPDX-License-Identifier: GPL-3.0-only
// AdZero – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.adzero

import java.util.UUID

/** One user-initiated, temporary test. No browsing history or persistent rule is created. */
internal object ProtectionProbe {
    data class Result(val domain:String,val until:Long,val observed:Boolean=false)
    @Volatile private var current:Result?=null
    @Synchronized fun start(now:Long=System.currentTimeMillis()):Result=Result("check-${UUID.randomUUID().toString().replace("-","").take(12)}.adzero-check.invalid",now+120_000).also{current=it}
    @Synchronized fun observe(name:String,now:Long=System.currentTimeMillis()):Boolean{val test=current?:return false;if(now>test.until||name!=test.domain)return false;current=test.copy(observed=true);return true}
    fun result():Result?=current
    @Synchronized fun clear(){current=null}
}

internal object ProtectionMetrics {
    fun fraction(blocked:Long,forwarded:Long,errors:Long):Float {val total=blocked+forwarded+errors;return if(total<=0)0f else (blocked.toDouble()/total).toFloat().coerceIn(0f,1f)}
}
