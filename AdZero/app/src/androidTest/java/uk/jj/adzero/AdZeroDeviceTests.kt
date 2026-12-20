// SPDX-License-Identifier: GPL-3.0-only
// AdZero – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.adzero

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock

/** Run against a fresh test installation; no network calls or real VPN consent are needed. */
class AdZeroDeviceTests:Instrumentation(){
    override fun onCreate(arguments:Bundle?){super.onCreate(arguments);start()}
    @android.annotation.SuppressLint("ApplySharedPref","UseKtx")
    override fun onStart(){
        val output=Bundle();var activity:Activity?=null;var code=Activity.RESULT_CANCELED
        try{
            val prefs=Prefs.of(targetContext);check(!prefs.getBoolean("setup",false)){"Use a fresh test installation"}
            val probe=ProtectionProbe.start();check(ProtectionProbe.observe(probe.domain));ProtectionProbe.clear()
            check(ModeGuidance.matches("dns.adguard-dns.com","DNS.ADGUARD-DNS.COM"))
            check(ProtectionMetrics.fraction(1,2,1)==0.25f)
            check(Rules.parseReport("test.example.com\ntest.example.com".byteInputStream()).duplicate==1)
            val backupBytes=java.io.ByteArrayOutputStream();val password="instrumentation test password".toCharArray()
            try{check(prefs.edit().putStringSet("allow",setOf("backup-test.example.com")).commit());Backup.export(targetContext,password,backupBytes);check(prefs.edit().putStringSet("allow",setOf("changed.example.com")).commit());Backup.prepareRestore(targetContext,password,backupBytes.toByteArray().inputStream()).use{Backup.applyRestore(targetContext,it)};check(prefs.getStringSet("allow",emptySet())==setOf("backup-test.example.com"))}finally{password.fill('\u0000');prefs.edit().remove("allow").commit();Rules.reload(targetContext)}
            activity=startActivitySync(Intent(targetContext,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            val deadline=SystemClock.elapsedRealtime()+8000
            var rendered=false
            while(SystemClock.elapsedRealtime()<deadline){waitForIdleSync();val root=uiAutomation.rootInActiveWindow;if(root!=null){val found=root.findAccessibilityNodeInfosByText("Take back your phone");rendered=found.isNotEmpty();if(rendered)break};SystemClock.sleep(150)}
            check(rendered){"Welcome screen did not render"}
            output.putString("stream","\nPASS: mode guidance, probe state, metrics, list parser, backup round trip and actual app launch/welcome screen\n")
            code=Activity.RESULT_OK
        }catch(e:Throwable){output.putString("stream","\nFAIL: ${e.message}\n")}finally{activity?.let{a->runCatching{runOnMainSync{a.finish()}}}}
        finish(code,output)
    }
}
