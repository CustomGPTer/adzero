// SPDX-License-Identifier: GPL-3.0-only
// AdZero – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.adzero

import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Network
import org.json.JSONArray
import java.io.File
import java.io.InputStream
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import androidx.core.content.edit

object Prefs {
    fun of(c:Context):SharedPreferences = c.getSharedPreferences("adzero",Context.MODE_PRIVATE)
    fun set(c:Context,k:String,v:String)=of(c).edit{putString(k,v)}
    fun selected(c:Context,key:String=profileKey(c)):Set<String> {val p=of(c);if(key=="mobile_profile"&&!p.contains("mobile_lists"))synchronized(this){if(!p.contains("mobile_lists"))p.edit{putStringSet("mobile_lists",p.getStringSet("lists",setOf("balanced"))!!.toSet())}};return p.getStringSet(if(key=="mobile_profile")"mobile_lists" else "lists",setOf("balanced"))!!.toSet()}
    fun mode(c:Context)=of(c).getString("mode","Local VPN")!!
    fun profileKey(c:Context,n:Network?=network(c)):String {val p=of(c);if(p.getBoolean("network_profiles",false)){val cap=n?.let{(c.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager).getNetworkCapabilities(it)};if(cap?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)==true)return "mobile_profile"};return "profile"}
    fun profile(c:Context):String=of(c).getString(profileKey(c),"Balanced")!!
    fun approvedFallback(c:Context):Boolean {val p=of(c);return p.getBoolean("failover",true)&&p.getString("approved_backup","")==p.getString("fallback","Quad9")&&p.getString("fallback","Quad9")!=p.getString("provider","Cloudflare")}
    fun network(c:Context):Network? {val cm=c.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager;val active=cm.activeNetwork;val candidates=cm.allNetworks.mapNotNull{n->cm.getNetworkCapabilities(n)?.let{cap->if(cap.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)&&cap.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN))n to cap else null}};return candidates.sortedByDescending{(n,cap)->(if(n==active)1000 else 0)+(if(cap.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED))100 else 0)+(if(cap.hasTransport(NetworkCapabilities.TRANSPORT_WIFI))10 else 0)}.firstOrNull()?.first}
    /** Normal app traffic must follow Android's default network, including an existing VPN. */
    fun trafficNetwork(c:Context):Network?=c.getSystemService(ConnectivityManager::class.java).activeNetwork
    fun wifiOnlyNetwork(c:Context,network:Network?):Boolean=network!=null&&c.getSystemService(ConnectivityManager::class.java).getNetworkCapabilities(network)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)==true
}

class DownloadToken(val automatic:Boolean=true){private val cancelled=AtomicBoolean(false);@Volatile private var connection:java.net.HttpURLConnection?=null;fun cancelled()=cancelled.get();fun check(){if(cancelled())throw java.io.InterruptedIOException("Download cancelled")};fun track(c:java.net.HttpURLConnection?){connection=c;if(cancelled()){c?.disconnect();check()}};fun cancel(){cancelled.set(true);connection?.let{conn->Thread{runCatching{conn.disconnect()}}.apply{isDaemon=true;start()}}}}

object Rules {
    data class ListInfo(val id:String,val title:String,val url:String,val description:String)
    private fun hg(id:String)= "https://raw.githubusercontent.com/hagezi/dns-blocklists/main/adblock/$id.txt"
    val catalogue=listOf(
        ListInfo("light","HaGeZi Light",hg("light"),"Lightweight ads and trackers"),
        ListInfo("balanced","HaGeZi Normal",hg("multi"),"Recommended everyday coverage"),
        ListInfo("pro","HaGeZi Pro",hg("pro"),"More aggressive blocking"),
        ListInfo("proplus","HaGeZi Pro++",hg("pro.plus"),"Increased privacy coverage"),
        ListInfo("ultimate","HaGeZi Ultimate",hg("ultimate"),"Aggressive; more likely to break sites"),
        ListInfo("threat","HaGeZi Threat Intelligence",hg("tif.mini"),"Known malicious and phishing domains"),
        ListInfo("adult","StevenBlack adult", "https://raw.githubusercontent.com/StevenBlack/hosts/master/alternates/porn/hosts","Adult content and ads"),
        ListInfo("gambling","StevenBlack gambling", "https://raw.githubusercontent.com/StevenBlack/hosts/master/alternates/gambling/hosts","Gambling sites and ads"),
        ListInfo("social","StevenBlack social", "https://raw.githubusercontent.com/StevenBlack/hosts/master/alternates/social/hosts","Social media; restrictive"),
        ListInfo("steven","StevenBlack unified", "https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts","Hosts-format advertisement and tracking list")
    )
    private val starterAds=setOf("doubleclick.net","googlesyndication.com","googleadservices.com","adservice.google.com","adnxs.com","adform.net","adsrvr.org","advertising.com","ads.pubmatic.com","rubiconproject.com","openx.net","criteo.com","criteo.net","taboola.com","outbrain.com","scorecardresearch.com","moatads.com","adcolony.com","applovin.com","unityads.unity3d.com","inmobi.com","chartboost.com","tapjoy.com","vungle.com","mopub.com","adtechus.com","adroll.com","bidvertiser.com","media.net","bidswitch.net","smartadserver.com")
    private val starterTrack=setOf("google-analytics.com","analytics.google.com","app-measurement.com","segment.com","segment.io","mixpanel.com","amplitude.com","hotjar.com","clarity.ms","branch.io","adjust.com","appsflyer.com","quantserve.com","newrelic.com","nr-data.net","sentry.io","bugsnag.com","matomo.cloud","optimizely.com","fullstory.com")
    data class Match(val source:String,val category:String)
    val categories=listOf("Advertising","Trackers","Malware / phishing","Adult content","Gambling / social","Custom rules","Combined / other")
    private data class Snapshot(val allow:Set<String>,val custom:Set<String>,val lists:Map<String,Match>,val profile:String,val key:String,val loaded:Long,val selectedIds:Set<String>,val sources:Set<String>)
    @Volatile private var snapshot=Snapshot(emptySet(),emptySet(),emptyMap(),"Not loaded","",0,emptySet(),emptySet())
    @Volatile private var loadError=""
    private val exec=Executors.newSingleThreadExecutor();val updating=AtomicBoolean(false);@Volatile private var activeToken:DownloadToken?=null
    @Volatile var updateMessage=""
    @Volatile var updateProgress:Float?=null
        private set
    fun activeDescription():String{val s=snapshot;return "${s.profile} · ${if(s.key=="mobile_profile")"Mobile"else"Wi-Fi/default"} · ${s.lists.size} list domains"}
    fun activeSources()=snapshot.sources.joinToString(", ").ifBlank{"No list sources loaded"}
    fun activeMatches(c:Context):Boolean {val s=snapshot;val k=Prefs.profileKey(c);val p=Prefs.of(c);val profile=p.getString(k,"Balanced")!!;return s.loaded>0&&s.key==k&&s.profile==profile&&s.selectedIds==idsFor(c,profile,k)&&s.allow==p.getStringSet("allow",emptySet())&&s.custom==p.getStringSet("block",emptySet())}
    fun manualDownloadRunning()=activeToken?.automatic==false
    fun cancelManual(){activeToken?.takeUnless{it.automatic}?.cancel()}
    private fun maxActiveDomains()=(Runtime.getRuntime().maxMemory()/420).coerceIn(180000L,1000000L).toInt()
    private fun file(c:Context,id:String)=File(c.filesDir,"list_$id.txt")
    private fun last(p:SharedPreferences,id:String)=p.getLong("last_list_$id",0)
    private val spaces=Regex("\\s+")
    private fun parseLine(s:String):String? {
        val t=s.substringBefore('#').trim();if(t.isEmpty()||t.startsWith('!')||t.startsWith('[')||t.startsWith("@@"))return null
        val parts=t.split(spaces);val raw=when { t.startsWith("||") && t.endsWith('^')->t.substring(2,t.length-1);parts.size>=2 && parts[0] in setOf("0.0.0.0","127.0.0.1","::","::1")->parts[1];parts.size==1->parts[0];else->return null};return Dns.normal(raw)?.takeUnless{it=="localhost.localdomain"||it.endsWith(".local")}
    }
    data class ParseReport(val domains:Set<String>,val duplicate:Int,val unsupported:Int,val rejected:Int,val ignored:Int){fun summary()="${domains.size} imported · $duplicate duplicates · $unsupported unsupported · $rejected rejected · $ignored comments/blank"}
    fun parse(input:InputStream,limit:Int=650000):Set<String> = parseReport(input,limit).domains
    fun parseReport(input:InputStream,limit:Int=650000):ParseReport{
        val result=HashSet<String>();var duplicates=0;var unsupported=0;var rejected=0;var ignored=0
        val bounded=object:java.io.FilterInputStream(input){var count=0L;override fun read():Int{val n=super.read();if(n>=0)require(++count<=30_000_000){"Filter list exceeds 30 MB"};return n};override fun read(b:ByteArray,off:Int,len:Int):Int{val n=super.read(b,off,len);if(n>0){count+=n;require(count<=30_000_000){"Filter list exceeds 30 MB"}};return n}}
        bounded.bufferedReader().useLines{lines->for(line in lines){require(line.length<=8192){"Filter list contains an oversized line"};val t=line.substringBefore('#').trim();if(t.isEmpty()||t.startsWith('!')||t.startsWith('[')){ignored++;continue};val d=parseLine(line);if(d!=null){if(!result.add(d))duplicates++;require(result.size<=limit){"Filter list exceeds $limit unique domains"}}else if(t.startsWith("@@")||t.contains('$')||t.contains('*')||t.contains("://")||t.contains('/'))unsupported++ else rejected++}}
        return ParseReport(result,duplicates,unsupported,rejected,ignored)
    }
    internal fun idsForSelection(profile:String,selected:Set<String>,threats:Boolean,adult:Boolean):Set<String>{val active=selected.toMutableSet();active.removeAll(setOf("threat","adult"));if(profile!="Custom"){active.removeAll(setOf("light","balanced","pro","proplus","ultimate"));active.add(when(profile){"Basic"->"light";"Maximum"->"ultimate";else->"balanced"})};if(threats)active.add("threat");if(adult)active.add("adult");return active.intersect(catalogue.map{it.id}.toSet())}
    fun idsFor(c:Context,profile:String,key:String=Prefs.profileKey(c)):Set<String>{val p=Prefs.of(c);return idsForSelection(profile,Prefs.selected(c,key),p.getBoolean("threats",true),p.getBoolean("adult",false))}
    fun ids(c:Context)=idsFor(c,Prefs.profile(c),Prefs.profileKey(c))
    fun allNeeded(c:Context):Set<String>{val p=Prefs.of(c);return idsFor(c,p.getString("profile","Balanced")!!,"profile")+(if(p.getBoolean("network_profiles",false))idsFor(c,p.getString("mobile_profile","Balanced")!!,"mobile_profile")else emptySet())}
    fun missing(c:Context)=ids(c).filter{!file(c,it).isFile}
    fun incomplete(c:Context)=runCatching{!activeMatches(c)||loadError.isNotBlank()||missing(c).isNotEmpty()||CustomLists.entries(c).any{it.enabled&&!CustomLists.data(c,it.id).isFile}}.getOrDefault(true)
    fun health(c:Context):String=runCatching{if(loadError.isNotBlank())return@runCatching "$loadError · previous rules retained";if(!activeMatches(c))return@runCatching "Selected profile waiting to load";val missing=missing(c);val custom=CustomLists.entries(c).count{it.enabled&&!CustomLists.data(c,it.id).isFile};when{"threat" in missing->"Incomplete protection · threat list pending";missing.isEmpty()&&custom==0->"All selected lists available"+outdatedNotice(c);else->"Incomplete coverage · ${missing.size+custom} lists pending"}}.getOrDefault("List inventory unavailable · review filters")
    private fun outdatedNotice(c:Context):String{val p=Prefs.of(c);val cutoff=System.currentTimeMillis()-p.getInt("update_hours",24)*7200000L;val count=ids(c).count{last(p,it) in 1 until cutoff}+CustomLists.entries(c).count{it.enabled&&it.url!=null&&it.updated in 1 until cutoff};return if(count>0)" · $count outdated"else""}
    fun listStatus(c:Context,id:String):String=if(file(c,id).isFile)"Downloaded" else "Not downloaded"
    fun listDetails(c:Context,id:String):String{val p=Prefs.of(c);val time=last(p,id);val error=p.getString("last_error_$id","").orEmpty();return listStatus(c,id)+(if(time>0)" · ${java.text.SimpleDateFormat("dd MMM yyyy, HH:mm",Locale.UK).format(java.util.Date(time))}"else"")+(if(time>0&&System.currentTimeMillis()-time>p.getInt("update_hours",24)*7200000L)" · Outdated"else"")+(if(error.isNotBlank())" · $error"else"")}
    private fun category(id:String)=when(id){"threat"->categories[2];"adult"->categories[3];"gambling","social"->categories[4];else->categories[6]}
    @Synchronized fun reload(c:Context,network:Network?=Prefs.network(c)) {try{val p=Prefs.of(c);val key=Prefs.profileKey(c,network);val profile=p.getString(key,"Balanced")!!;val selected=idsFor(c,profile,key);val cap=maxActiveDomains();val map=HashMap<String,Match>();val sources=linkedSetOf<String>();fun add(domain:String,match:Match,override:Boolean=false){if(override)map[domain]=match else map.putIfAbsent(domain,match);require(map.size<=cap){"Active rule memory limit reached ($cap); disable some lists"}};if(profile!="Custom"){sources.add("Built-in advertising rules");val ads=Match("Built-in advertising list",categories[0]);val tracks=Match("Built-in tracker list",categories[1]);starterAds.forEach{add(it,ads)};if(profile!="Basic")starterTrack.forEach{add(it,tracks)}}
        for(id in selected.sortedBy{if(it=="threat")1 else 0}){val f=file(c,id);if(f.isFile){val match=Match(catalogue.firstOrNull{l->l.id==id}?.title?:id,category(id));sources.add(match.source);f.useLines{seq->seq.forEach{add(it,match,id=="threat")}}}}
        for(list in CustomLists.entries(c).filter{it.enabled}){val f=CustomLists.data(c,list.id);if(f.isFile){val match=Match(list.name,categories[5]);sources.add(match.source);f.useLines{seq->seq.forEach{add(it,match)}}}}
        snapshot=Snapshot(p.getStringSet("allow",emptySet())!!.toSet(),p.getStringSet("block",emptySet())!!.toSet(),map,profile,key,System.currentTimeMillis(),selected,sources.toSet());loadError=""
        }catch(e:Exception){loadError="Rules not reloaded · ${e.message?.take(100)?:"Unknown error"}";throw e}
    }
    private fun <T> find(domain:String, lookup:(String)->T?):T? {var d=domain;while(true){lookup(d)?.let{return it};val i=d.indexOf('.');if(i<0)break;d=d.substring(i+1)};return null}
    internal fun decisionFor(domain:String,allow:Set<String>,custom:Set<String>,lists:Map<String,Match>):Match?{if(find(domain){if(it in allow)true else null}==true)return null;if(find(domain){if(it in custom)true else null}==true)return Match("Custom rule",categories[5]);return find(domain){lists[it]}}
    fun decision(domain:String):Match? {val s=snapshot;return decisionFor(domain,s.allow,s.custom,s.lists)}
    fun isAllowed(domain:String):Boolean{val s=snapshot;return find(domain){if(it in s.allow)true else null}==true}
    fun match(domain:String):String?=decision(domain)?.source
    fun count()=snapshot.lists.size+snapshot.custom.size
    private fun stageWithReport(c:Context,input:InputStream):Pair<File,ParseReport>{val report=parseReport(input);require(report.domains.isNotEmpty()){"No supported domains in this list"};val temp=File.createTempFile("imported-",".new",c.filesDir);try{temp.bufferedWriter().use{w->report.domains.forEach{w.write(it);w.newLine()}};return temp to report}catch(e:Exception){temp.delete();throw e}}
    fun stageImport(c:Context,input:InputStream):File=stageWithReport(c,input).first
    fun import(c:Context,input:InputStream,name:String="Imported list"):String{val (stage,report)=stageWithReport(c,input);try{val entry=CustomLists.install(c,stage,name,null);return try{reload(c);report.summary()}catch(e:Exception){CustomLists.enable(c,entry.id,false);runCatching{reload(c)};report.summary()+" · Saved but disabled: "+(e.message?:"rule reload failed") }}finally{stage.delete()}}
    fun neededMissing(c:Context)=allNeeded(c).any{!file(c,it).isFile}||CustomLists.entries(c).any{it.enabled&&it.url!=null&&!CustomLists.data(c,it.id).isFile}
    fun cancelAutomatic(){activeToken?.takeIf{it.automatic}?.cancel()}
    private fun fetch(c:Context,address:String,token:DownloadToken,onReport:(ParseReport)->Unit={}):File{
        var url=URL(address);require(url.protocol=="https"&&url.host.isNotBlank()&&url.userInfo==null){"Only HTTPS list addresses are supported"}
        repeat(4){token.check();val network=Prefs.trafficNetwork(c)?:throw java.io.IOException("No active network");if(token.automatic&&Prefs.of(c).getBoolean("wifi_updates",true)&&!Prefs.wifiOnlyNetwork(c,network))throw java.io.IOException("Waiting for Wi-Fi");val conn=network.openConnection(url) as java.net.HttpURLConnection;try{token.track(conn);conn.connectTimeout=12000;conn.readTimeout=20000;conn.instanceFollowRedirects=false;val code=conn.responseCode;if(code in listOf(301,302,303,307,308)){val location=conn.getHeaderField("Location")?:error("Missing redirect");url=URL(url,location);require(url.protocol=="https"&&url.userInfo==null){"Unsafe redirect"};return@repeat};require(code==200){"HTTP $code"};val input=object:java.io.FilterInputStream(conn.inputStream){private fun verifyNetwork(){token.check();if(Prefs.trafficNetwork(c)!=network)throw java.io.IOException("Active network changed");if(token.automatic&&Prefs.of(c).getBoolean("wifi_updates",true)&&!Prefs.wifiOnlyNetwork(c,network))throw java.io.IOException("Waiting for Wi-Fi")};override fun read():Int{verifyNetwork();return super.read()};override fun read(b:ByteArray,off:Int,len:Int):Int{verifyNetwork();return super.read(b,off,len)}};val (staged,report)=input.use{stageWithReport(c,it)};onReport(report);try{token.check();return staged}catch(e:Exception){staged.delete();throw e}}finally{conn.disconnect();runCatching{token.track(null)}}};error("Too many redirects")
    }
    fun download(c:Context,force:Boolean=false,onlyMissing:Boolean=false,token:DownloadToken=DownloadToken(!force),callback:()->Unit={}){
        val app=c.applicationContext;val p=Prefs.of(app)
        if(token.cancelled()||(token.automatic&&!p.getBoolean("auto_updates",true))){callback();return}
        if(!updating.compareAndSet(false,true)){callback();return};activeToken=token;updateProgress=null;updateMessage="Updating lists…"
        exec.execute{try{
            if(token.automatic&&!p.getBoolean("auto_updates",true))token.cancel();token.check()
            if(token.automatic&&p.getBoolean("wifi_updates",true)&&!Prefs.wifiOnlyNetwork(app,Prefs.trafficNetwork(app))){updateMessage="Waiting for Wi-Fi";return@execute}
            val now=System.currentTimeMillis();val interval=p.getInt("update_hours",24)*3600000L;var good=0;var bad=0
            val selectedLists=catalogue.filter{it.id in allNeeded(app)};val customLists=CustomLists.entries(app).filter{it.enabled&&it.url!=null};val total=(selectedLists.size+customLists.size).coerceAtLeast(1);var listIndex=0
            for(list in selectedLists){listIndex++;updateProgress=(listIndex-1).toFloat()/total;updateMessage="Checking $listIndex of $total · ${list.title}"
                token.check();val exists=file(app,list.id).isFile;if(!force&&(if(onlyMissing)exists else exists&&now-last(p,list.id)<interval))continue
                if(!force&&!onlyMissing&&now-p.getLong("last_attempt_${list.id}",0)<900000)continue
                p.edit{putLong("last_attempt_${list.id}",now)}
                try{val staged=fetch(app,list.url,token);try{token.check();check(staged.length()>100){"List contains too few entries"};check(staged.renameTo(file(app,list.id))){"Unable to store list"};p.edit{putLong("last_list_${list.id}",System.currentTimeMillis());remove("last_error_${list.id}")};good++}finally{staged.delete()}}catch(e:Exception){if(token.cancelled())throw e;p.edit{putString("last_error_${list.id}",(e.message?:"Download failed").take(160))};bad++}
            }
            for(list in customLists){listIndex++;updateProgress=(listIndex-1).toFloat()/total;updateMessage="Checking $listIndex of $total · ${list.name}"
                token.check();val exists=CustomLists.data(app,list.id).isFile;if(!force&&(if(onlyMissing)exists else exists&&now-list.updated<interval))continue
                try{val stage=fetch(app,list.url!!,token);try{token.check();CustomLists.replace(app,list.id,stage);good++}finally{stage.delete()}}catch(e:Exception){if(token.cancelled())throw e;CustomLists.markError(app,list.id,e.message?:"Download failed");bad++}
            }
            if(good>0){p.edit{putLong("last_update",System.currentTimeMillis())};reload(app)};updateMessage=if(good+bad==0)"Lists current"else"$good lists updated · $bad failed"
        }catch(e:Exception){updateMessage=if(token.cancelled())"Update cancelled"else e.message?.take(160)?:"Update failed";runCatching{reload(app)}}finally{updateProgress=null;activeToken=null;updating.set(false);callback()}}
    }
    fun importUrl(c:Context,address:String,callback:(String)->Unit){val app=c.applicationContext;manualCustom("Downloading custom list",callback){token->val url=URL(address);var summary="";val staged=fetch(app,address,token){summary=it.summary()};try{token.check();val entry=CustomLists.install(app,staged,url.host+url.path.substringAfterLast('/').let{if(it.isNotBlank())" · $it"else""},address);try{reload(app);"Custom subscription added · $summary"}catch(e:Exception){CustomLists.enable(app,entry.id,false);runCatching{reload(app)};"Subscription saved but disabled · $summary · ${e.message.orEmpty()}"}}finally{staged.delete()}}}
    fun refreshCustom(c:Context,id:String,callback:(String)->Unit){val app=c.applicationContext;manualCustom("Refreshing subscription",callback){token->val list=CustomLists.entries(app).firstOrNull{it.id==id};val url=list?.url?:error("No remote source for this list");try{val stage=fetch(app,url,token);try{token.check();CustomLists.replace(app,id,stage);reload(app);"Custom list updated"}finally{stage.delete()}}catch(e:Exception){if(!token.cancelled())CustomLists.markError(app,id,e.message?:"Download failed");throw e}}}
    private fun manualCustom(message:String,callback:(String)->Unit,work:(DownloadToken)->String){if(!updating.compareAndSet(false,true)){callback("Another list update is already running");return};val token=DownloadToken(false);activeToken=token;updateProgress=null;updateMessage=message;exec.execute{val result=try{work(token)}catch(e:Exception){if(token.cancelled())"Update cancelled"else e.message?.take(160)?:"List update failed"}finally{activeToken=null;updateProgress=null;updating.set(false)};updateMessage=result;callback(result)}}
}
