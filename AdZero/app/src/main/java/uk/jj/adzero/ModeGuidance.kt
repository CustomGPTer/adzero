// SPDX-License-Identifier: GPL-3.0-only
// AdZero – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.adzero

/** A detected system resolver is not proof of ad filtering. */
internal object ModeGuidance {
    const val PRIVATE_WARNING = "Your downloaded blocklists, personal rules, app exclusions and live AdZero statistics do not work in Private DNS mode. Only the Android DNS provider decides what to block."
    const val SWITCH_WARNING = "Local VPN uses your downloaded filters and provides live activity. Starting it may disconnect an existing VPN. If you need that VPN, stay in Private DNS mode."
    fun matches(selected:String,actual:String?):Boolean = actual!=null && actual!="Automatic" && selected.trim().trimEnd('.').equals(actual.trim().trimEnd('.'),ignoreCase=true)
    fun status(selected:String,actual:String?):String = when {
        actual==null -> "Private DNS not detected"
        matches(selected,actual) -> "Private DNS configured"
        actual=="Automatic" -> "Automatic DNS detected"
        else -> "Different DNS provider detected"
    }
    fun detail(selected:String,actual:String?):String = if(matches(selected,actual)) "Android reports $actual. AdZero cannot verify that every app uses it or that adverts are blocked." else "Expected: $selected. Android reports: ${actual?:"not detected"}. Review Android Private DNS settings."
    fun probeResult(addresses:List<ByteArray>?):String = when {
        addresses.isNullOrEmpty() -> "No address returned (may be blocked; lookup failure is also possible)"
        addresses.all { a -> a.all { it==0.toByte() } || (a.size==4 && a[0]==127.toByte()) || (a.size==16 && a.dropLast(1).all { it==0.toByte() } && a.last()==1.toByte()) } -> "Sinkhole/loopback address returned (consistent with DNS blocking)"
        else -> "A non-loopback address was returned; this sample does not confirm blocking"
    }
}
