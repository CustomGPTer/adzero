// SPDX-License-Identifier: GPL-3.0-only
// AdZero – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.adzero

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** App-private collection; every imported list has its own file and metadata. */
object CustomLists {
    data class Entry(val id:String,val name:String,val url:String?,val enabled:Boolean,val updated:Long,val error:String="")
    const val MAX_LISTS=20
    fun validId(id:String)=id.matches(Regex("[a-f0-9]{32}"))
    fun directory(c:Context)=File(c.filesDir,"custom_lists")
    fun data(c:Context,id:String):File {require(validId(id));return File(directory(c),"list_$id.txt")}
    fun info(c:Context)=File(directory(c),"index.json")
    private fun encode(entries:List<Entry>)=JSONArray().apply{entries.forEach{e->put(JSONObject().apply{put("id",e.id);put("name",e.name);put("url",e.url?:JSONObject.NULL);put("enabled",e.enabled);put("updated",e.updated);put("error",e.error)})}}.toString()
    fun decode(text:String):List<Entry>{val array=JSONArray(text);require(array.length()<=MAX_LISTS){"Too many custom lists"};val ids=HashSet<String>();return (0 until array.length()).map{i->val o=array.getJSONObject(i);val id=o.getString("id");require(validId(id)&&ids.add(id));val url=if(o.isNull("url"))null else o.getString("url");if(url!=null)require(java.net.URI(url).let{it.scheme=="https"&&it.host!=null&&it.userInfo==null&&url.length<=2048});val name=o.getString("name");require(name.isNotBlank()&&name.length<=100);Entry(id,name,url,o.getBoolean("enabled"),o.getLong("updated").coerceAtLeast(0),o.optString("error","").take(200))}}
    @Volatile var recoveryNotice=""
        private set
    private fun previous(c:Context)=File(directory(c),"index.previous.json")
    private fun atomic(c:Context,entries:List<Entry>){val dir=directory(c);dir.mkdirs();val encoded=encode(entries);decode(encoded);val index=info(c);val tmp=File.createTempFile("index-",".new",dir);try{if(index.isFile&&runCatching{decode(index.readText())}.isSuccess){val backup=File.createTempFile("index-backup-",".new",dir);try{index.copyTo(backup,true);check(backup.renameTo(previous(c)))}finally{backup.delete()}};tmp.writeText(encoded);check(tmp.renameTo(index)){"Unable to save list inventory"}}finally{tmp.delete()}}
    private fun recoverIndex(c:Context):List<Entry>{val dir=directory(c);val index=info(c);val decoded=runCatching{require(index.length()<=200000);decode(index.readText())}.getOrNull();if(decoded!=null)return decoded;val backup=runCatching{require(previous(c).length()<=200000);decode(previous(c).readText())}.getOrNull();val candidates=dir.listFiles()?.filter{it.isFile&&it.name.startsWith("list_")&&it.name.endsWith(".txt")}.orEmpty().mapNotNull{f->val id=f.name.removePrefix("list_").removeSuffix(".txt");if(validId(id))Entry(id,"Recovered list ${id.take(8)}",null,false,f.lastModified(),"Review recovered list before enabling")else null};val restored=(backup.orEmpty()+candidates.filter{f->backup.orEmpty().none{it.id==f.id}}).take(MAX_LISTS);if(index.exists()){recoveryNotice="Recovered damaged custom-list inventory. Review recovered entries.";runCatching{index.copyTo(File(dir,"index.damaged.json"),true)}}else if(restored.isNotEmpty())recoveryNotice="Recovered custom lists; review entries.";if(restored.isNotEmpty()||index.exists())runCatching{atomic(c,restored)}.onFailure{recoveryNotice="Recovered inventory cannot yet be saved; review storage space."};return restored}
    @Synchronized fun entries(c:Context):List<Entry>{val dir=directory(c);dir.mkdirs();val existing=recoverIndex(c);for(e in existing){val target=data(c,e.id);val old=File(dir,"rollback_${e.id}.txt");if(!target.exists()&&old.isFile){if(old.renameTo(target))recoveryNotice="Recovered interrupted custom-list refresh"}};val old=File(c.filesDir,"imported.txt");if(!old.isFile)return existing;val id="00000000000000000000000000000001";if(existing.any{it.id==id}){old.delete();return existing};if(existing.size>=MAX_LISTS)return existing;val target=data(c,id);old.copyTo(target,true);val next=existing+Entry(id,"Imported list (previous version)",null,true,old.lastModified());try{atomic(c,next);old.delete();return next}catch(e:Exception){target.delete();throw e}}
    @Synchronized fun install(c:Context,stage:File,name:String,url:String?):Entry{val existing=entries(c);require(existing.size<MAX_LISTS){"Maximum of $MAX_LISTS custom lists reached"};val id=UUID.randomUUID().toString().replace("-","");val entry=Entry(id,name.trim().take(100).ifBlank{"Custom list"},url,true,System.currentTimeMillis());val target=data(c,id);check(stage.renameTo(target)){"Unable to store custom list"};try{atomic(c,existing+entry)}catch(e:Exception){target.delete();throw e};return entry}
    @Synchronized fun enable(c:Context,id:String,enabled:Boolean){atomic(c,entries(c).map{if(it.id==id)it.copy(enabled=enabled)else it})}
    @Synchronized fun remove(c:Context,id:String){val current=entries(c);require(current.any{it.id==id});atomic(c,current.filterNot{it.id==id});data(c,id).delete()}
    @Synchronized fun replace(c:Context,id:String,staged:File){val current=entries(c);if(current.none{it.id==id})return;val target=data(c,id);val old=File(directory(c),"rollback_$id.txt");if(old.exists())old.delete();if(target.exists())check(target.renameTo(old));try{check(staged.renameTo(target)){"Unable to replace custom list"};atomic(c,current.map{if(it.id==id)it.copy(updated=System.currentTimeMillis(),error="")else it});old.delete()}catch(e:Exception){target.delete();if(old.exists())old.renameTo(target);throw e}}
    @Synchronized fun markError(c:Context,id:String,error:String){val list=entries(c);if(list.any{it.id==id})atomic(c,list.map{if(it.id==id)it.copy(error=error.take(200))else it})}
    fun exportIndex(c:Context):String=encode(entries(c))
    fun writeIndex(dir:File,entries:List<Entry>){dir.mkdirs();File(dir,"index.json").writeText(encode(entries))}
}
