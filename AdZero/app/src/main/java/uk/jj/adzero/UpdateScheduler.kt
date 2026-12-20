// SPDX-License-Identifier: GPL-3.0-only
// AdZero – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.adzero

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.net.NetworkCapabilities
import android.net.NetworkRequest

/** Persisted Android jobs keep lists current independently of VPN state. */
object UpdateScheduler {
    private const val PERIODIC=30411
    const val MISSING=30412
    private const val CLEANUP=30413
    private fun scheduler(c:Context)=c.getSystemService(JobScheduler::class.java)
    private fun base(c:Context,id:Int):JobInfo.Builder{val p=Prefs.of(c);val b=JobInfo.Builder(id,ComponentName(c,ListUpdateJob::class.java));return if(p.getBoolean("wifi_updates",true))b.setRequiredNetwork(NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build())else b.setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)}
    fun configure(c:Context){val p=Prefs.of(c);val s=scheduler(c);if(!p.getBoolean("setup",false))return;if(s.getPendingJob(CLEANUP)==null)s.schedule(JobInfo.Builder(CLEANUP,ComponentName(c,HistoryCleanupJob::class.java)).setPeriodic(3600000L).setPersisted(true).build());if(!p.getBoolean("auto_updates",true)){s.cancel(PERIODIC);s.cancel(MISSING);Rules.cancelAutomatic();return};val interval=p.getInt("update_hours",24).coerceIn(6,168)*3600000L;val wanted=base(c,PERIODIC).setPeriodic(interval).setPersisted(true).build();val existing=s.getPendingJob(PERIODIC);if(existing==null||existing.intervalMillis!=interval||(existing.requiredNetwork?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)==true)!=p.getBoolean("wifi_updates",true))s.schedule(wanted);val pending=s.getPendingJob(MISSING);if(pending!=null&&(pending.requiredNetwork?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)==true)!=p.getBoolean("wifi_updates",true)){s.cancel(MISSING);requestMissing(c)}}
    fun requestMissing(c:Context){val p=Prefs.of(c);if(!p.getBoolean("setup",false)||!p.getBoolean("auto_updates",true))return;val s=scheduler(c);if(s.getPendingJob(MISSING)==null)s.schedule(base(c,MISSING).setMinimumLatency(0).setBackoffCriteria(15*60000L,JobInfo.BACKOFF_POLICY_EXPONENTIAL).build())}
}
class ListUpdateJob:JobService(){
    private val running=HashMap<Int,DownloadToken>()
    override fun onStartJob(params:JobParameters):Boolean{val p=Prefs.of(this);if(!p.getBoolean("setup",false)||!p.getBoolean("auto_updates",true))return false;val token=DownloadToken(true);running[params.jobId]=token;Rules.download(this,onlyMissing=params.jobId==UpdateScheduler.MISSING,token=token){android.os.Handler(mainLooper).post{if(running[params.jobId]!==token)return@post;running.remove(params.jobId);jobFinished(params,params.jobId==UpdateScheduler.MISSING&&Rules.neededMissing(this)&&Prefs.of(this).getBoolean("auto_updates",true))}};return true}
    override fun onStopJob(params:JobParameters):Boolean{running.remove(params.jobId)?.cancel();return Prefs.of(this).getBoolean("auto_updates",true)}
}
class HistoryCleanupJob:JobService(){override fun onStartJob(params:JobParameters):Boolean{Thread{runCatching{Stats.get(this).purgeExpired()};android.os.Handler(mainLooper).post{jobFinished(params,false)}}.start();return true};override fun onStopJob(params:JobParameters)=true}
