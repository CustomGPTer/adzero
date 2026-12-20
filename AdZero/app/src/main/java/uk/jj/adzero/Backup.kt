// SPDX-License-Identifier: GPL-3.0-only
// AdZero – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.adzero

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject
import org.json.JSONArray
import java.io.*
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

object Backup {
    const val MAX_BYTES=64_000_000 // legacy v1 only
    private const val MAX_SETTINGS=32_000_000
    private val strings=setOf("mode","profile","mobile_profile","provider","fallback","transport","custom_url","custom_host","private_host","theme","accent","approved_backup")
    private val bools=setOf("threats","adult","auto_updates","wifi_updates","network_profiles","boot","failover","animation","hints","cname_filter")
    private val ints=setOf("history_days","update_hours")
    private val sets=setOf("lists","mobile_lists","allow","block","excluded")
    private fun settings(c:Context)=JSONObject().apply{for((k,v) in Prefs.of(c).all){if(k in strings||k in bools||k in ints)put(k,v)else if(k in sets&&v is Set<*>){require(v.size<=100000){"Too many manual rules"};put(k,JSONArray(v.toList()))}}}
    fun export(c:Context,password:CharArray,output:OutputStream){val state=settings(c).toString().toByteArray(Charsets.UTF_8);require(state.size<=MAX_SETTINGS){"Settings exceed backup limit"};val opened=mutableListOf<Pair<String,InputStream>>();try{val index=synchronized(CustomLists){val entries=CustomLists.entries(c);val metadata=CustomLists.exportIndex(c).toByteArray(Charsets.UTF_8);val files=entries.map{it to CustomLists.data(c,it.id)};require(files.all{it.second.isFile&&it.second.length()<=30_000_000}){"A custom list is missing or exceeds 30 MB; backup not written"};val total=state.size.toLong()+metadata.size+files.sumOf{it.second.length()};require(total<=BackupStream.MAX_PLAIN){"Backup exceeds the 256 MB supported size; backup not written"};for((entry,file) in files)opened.add(entry.id to file.inputStream());metadata}
        // Open file descriptors remain stable across atomic list replacement; no UI lock during streaming.
        ZipOutputStream(BackupStream.Writer(output,password)).use{zip->fun entry(name:String,write:()->Unit){zip.putNextEntry(ZipEntry(name));write();zip.closeEntry()};entry("settings.json"){zip.write(state)};entry("custom/index.json"){zip.write(index)};for((id,input) in opened)entry("custom/list_$id.txt"){input.copyTo(zip,65536)}}
        }finally{opened.forEach{runCatching{it.second.close()}}}
    }
    private fun validateString(k:String,v:String){val allowed=when(k){"mode"->listOf("Local VPN","Private DNS");"profile","mobile_profile"->listOf("Basic","Balanced","Maximum","Custom");"provider"->Upstream.providers.map{it.name}+"Custom";"fallback","approved_backup"->Upstream.providers.map{it.name}+"";"transport"->listOf("DoH","DoT");"theme"->listOf("Dark","Light","AMOLED black","Follow phone");"accent"->listOf("#05D9C7","#36BBFF","#7198FA","#FFAF61","#C58BFA");else->null};if(allowed!=null)require(v in allowed){"Unsupported setting: $k"};if(k=="custom_url"&&v.isNotBlank())require(java.net.URI(v).let{it.scheme=="https"&&it.host!=null&&it.userInfo==null});if(k in setOf("custom_host","private_host")&&v.isNotBlank())require(Dns.normal(v)!=null);require(v.length<=2048)}
    private fun applySettings(o:JSONObject,edit:SharedPreferences.Editor){for(k in strings){if(o.has(k)){val v=o.getString(k);validateString(k,v);edit.putString(k,v)}else edit.remove(k)};for(k in bools){if(o.has(k))edit.putBoolean(k,o.getBoolean(k))else edit.remove(k)};for(k in ints){if(o.has(k)){val v=o.getInt(k);require(if(k=="update_hours")v in 6..168 else v in 0..365);edit.putInt(k,v)}else edit.remove(k)};for(k in sets){if(o.has(k)){val a=o.getJSONArray(k);require(a.length()<=100000);val set=HashSet<String>();for(i in 0 until a.length()){val s=a.getString(i);require(s.length<255);if(k=="allow"||k=="block")require(Dns.normal(s)==s);if(k=="lists"||k=="mobile_lists")require(Rules.catalogue.any{it.id==s});set.add(s)};edit.putStringSet(k,set)}else edit.remove(k)}}
    private fun bounded(input:InputStream,limit:Long,output:OutputStream){val b=ByteArray(65536);var count=0L;while(true){val n=input.read(b);if(n<0)break;count+=n;require(count<=limit){"Backup entry exceeds supported size"};output.write(b,0,n)}}
    private fun read(input:InputStream,limit:Long):ByteArray=ByteArrayOutputStream().also{bounded(input,limit,it)}.toByteArray()
    private fun validateList(file:File){require(file.isFile&&file.length() in 1..30_000_000L);var count=0;file.useLines{lines->for(line in lines){require(line.length in 3..253&&Dns.normal(line)==line){"Invalid domain in restored list"};require(++count<=650000){"Too many domains in restored list"}}};require(count>0)}
    class RestorePlan internal constructor(internal val state:JSONObject,internal val stage:File):Closeable{override fun close(){stage.deleteRecursively()}}
    /** Fully authenticates and validates before the caller stops the running filter. */
    fun prepareRestore(c:Context,password:CharArray,input:InputStream):RestorePlan{val stage=File(c.filesDir,"restore_"+UUID.randomUUID());check(stage.mkdir());try{val source=DataInputStream(BufferedInputStream(input));val first=ByteArray(8);source.readFully(first);val state:JSONObject
        if(first.contentEquals(BackupStream.magic)){val reader=BackupStream.Reader(source,password,first);var settings:ByteArray?=null;var index:ByteArray?=null;val restored=HashSet<String>();var total=0L;ZipInputStream(reader).use{zip->while(true){val entry=zip.nextEntry?:break;require(!entry.isDirectory);val name=entry.name;when{ name=="settings.json"->{require(settings==null);settings=read(zip,MAX_SETTINGS.toLong());total+=settings!!.size};name=="custom/index.json"->{require(index==null);index=read(zip,200000L);total+=index!!.size};name.startsWith("custom/list_")&&name.endsWith(".txt")->{val id=name.removePrefix("custom/list_").removeSuffix(".txt");require(CustomLists.validId(id)&&restored.add(id)&&restored.size<=CustomLists.MAX_LISTS);val f=File(stage,"list_$id.txt");f.outputStream().use{bounded(zip,30_000_000,it)};validateList(f);total+=f.length()};else->error("Unknown backup entry")};require(total<=BackupStream.MAX_PLAIN){"Backup exceeds 256 MB"};zip.closeEntry()};reader.verifyEnd()};state=JSONObject(String(settings?:error("Settings missing"),Charsets.UTF_8));val entries=CustomLists.decode(String(index?:error("List index missing"),Charsets.UTF_8));require(entries.map{it.id}.toSet()==restored){"Backup list inventory is incomplete"};CustomLists.writeIndex(stage,entries)
        }else if(first.contentEquals(BackupStream.legacyMagic)){val rest=read(source,(MAX_BYTES-8).toLong());require(rest.size>=44){"Invalid legacy backup"};state=JSONObject(String(BackupStream.decryptLegacy(password,rest),Charsets.UTF_8));val entries=mutableListOf<CustomLists.Entry>();if(state.has("imported")){val temp=Rules.stageImport(c,state.getString("imported").byteInputStream());try{val id="00000000000000000000000000000001";check(temp.renameTo(File(stage,"list_$id.txt")));entries+=CustomLists.Entry(id,"Imported list (previous version)",null,true,0)}finally{temp.delete()};state.remove("imported")};CustomLists.writeIndex(stage,entries)
        }else error("Not a supported AdZero backup")
        // Constructing an editor does not change the stored preferences until commit/apply.
        applySettings(state,Prefs.of(c).edit());return RestorePlan(state,stage)
    }catch(e:Exception){stage.deleteRecursively();throw e}}
    // Synchronous commit is required to detect a failed transaction before deleting the rollback data.
    @android.annotation.SuppressLint("ApplySharedPref","UseKtx")
    fun applyRestore(c:Context,plan:RestorePlan){
        Rules.cancelAutomatic();Rules.cancelManual()
        synchronized(Rules){synchronized(CustomLists){
            recoverIfNeeded(c);CustomLists.entries(c)
            val target=CustomLists.directory(c);val old=rollbackDirectory(c);val prefs=Prefs.of(c);val journal=journal(c)
            check(!old.exists()){"Unresolved restore recovery; reopen AdZero"}
            val state=JSONObject().put("settings",settings(c)).put("wanted",prefs.getBoolean("wanted",false)).put("pause",prefs.getLong("pause_until",0))
            val edit=prefs.edit();applySettings(plan.state,edit)
            val temp=File(c.filesDir,"restore_journal.new");temp.outputStream().use{it.write(state.toString().toByteArray(Charsets.UTF_8));it.fd.sync()};check(temp.renameTo(journal)){"Unable to save restore recovery record"}
            try{
                check(target.renameTo(old)){"Unable to stage existing lists"}
                check(plan.stage.renameTo(target)){"Unable to install restored lists"}
                check(edit.putBoolean("wanted",false).putLong("pause_until",0).commit()){"Unable to commit restored settings"}
                Rules.reload(c)
                check(journal.delete()){"Unable to finish restore transaction"}
                old.deleteRecursively()
            }catch(e:Exception){recoverIfNeeded(c);runCatching{Rules.reload(c)};throw e}
        }}
        runCatching{UpdateScheduler.configure(c);if(Rules.neededMissing(c))UpdateScheduler.requestMissing(c)}
    }
    private fun journal(c:Context)=File(c.filesDir,"restore_journal.json")
    private fun rollbackDirectory(c:Context)=File(c.filesDir,"custom_restore_rollback")
    /** Recover an interrupted restore before exposing rules to the service. */
    @android.annotation.SuppressLint("ApplySharedPref","UseKtx")
    fun recoverIfNeeded(c:Context){synchronized(Rules){synchronized(CustomLists){
        val marker=journal(c);val old=rollbackDirectory(c);if(!marker.isFile){if(old.isDirectory)old.deleteRecursively();return}
        val saved=JSONObject(marker.readText());val original=saved.getJSONObject("settings");val prefs=Prefs.of(c);val target=CustomLists.directory(c)
        val edit=prefs.edit();applySettings(original,edit)
        if(old.isDirectory){val interrupted=File(c.filesDir,"custom_restore_interrupted_"+UUID.randomUUID());if(target.exists())check(target.renameTo(interrupted)){"Unable to retain interrupted restore"};if(!old.renameTo(target)){if(interrupted.exists())interrupted.renameTo(target);error("Unable to recover previous lists")};interrupted.deleteRecursively()}
        check(edit.putBoolean("wanted",saved.getBoolean("wanted")).putLong("pause_until",saved.getLong("pause")).commit()){"Unable to recover settings"}
        check(marker.delete()){"Unable to finish recovery"}
    }}}
}
