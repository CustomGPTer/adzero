// SPDX-License-Identifier: GPL-3.0-only
// AdZero – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.adzero

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.time.LocalDate
import androidx.core.database.sqlite.transaction
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

class Stats private constructor(c:Context):SQLiteOpenHelper(c,"activity.db",null,2){
    private val prefs=Prefs.of(c)
    data class Count(val blocked:Long,val allowed:Long,val errors:Long)
    data class Entry(val time:Long,val domain:String,val outcome:String,val reason:String,val category:String)
    data class Day(val name:String,val blocked:Long,val allowed:Long)
    private data class Pending(val entry:Entry,val day:String)
    private val pending=ArrayList<Pending>()
    private val writer=Executors.newSingleThreadScheduledExecutor()
    private var wake:ScheduledFuture<*>?=null
    @Volatile private var lastCleanup=0L
    override fun onConfigure(db:SQLiteDatabase){super.onConfigure(db);db.rawQuery("PRAGMA secure_delete=ON",null).use{it.moveToFirst()}}
    override fun onCreate(db:SQLiteDatabase){db.execSQL("CREATE TABLE daily(day TEXT PRIMARY KEY,blocked INTEGER NOT NULL,allowed INTEGER NOT NULL,errors INTEGER NOT NULL)");db.execSQL("CREATE TABLE history(id INTEGER PRIMARY KEY,time INTEGER NOT NULL,domain TEXT NOT NULL,outcome TEXT NOT NULL,reason TEXT NOT NULL,category TEXT NOT NULL DEFAULT '')");db.execSQL("CREATE INDEX history_time ON history(time DESC)");createCategories(db)}
    private fun createCategories(db:SQLiteDatabase){db.execSQL("CREATE TABLE IF NOT EXISTS category_daily(day TEXT NOT NULL,category TEXT NOT NULL,blocked INTEGER NOT NULL,PRIMARY KEY(day,category))")}
    override fun onUpgrade(db:SQLiteDatabase,oldVersion:Int,newVersion:Int){if(oldVersion<2){db.execSQL("ALTER TABLE history ADD COLUMN category TEXT NOT NULL DEFAULT ''");createCategories(db);db.execSQL("INSERT INTO category_daily(day,category,blocked) SELECT day,'Combined / other',blocked FROM daily WHERE blocked>0")}}
    /** DNS replies need not wait for a disk transaction. Flush on a bounded timer or batch threshold. */
    @Synchronized fun record(domain:String,outcome:String,reason:String,category:String=""){if(pending.size>=4096)runCatching{flush()};if(pending.size>=4096)return;pending.add(Pending(Entry(System.currentTimeMillis(),domain,outcome,reason,category),LocalDate.now().toString()));if(pending.size==64){wake?.cancel(false);wake=writer.schedule({runCatching{flush()}},0,TimeUnit.MILLISECONDS)}else if(wake==null||wake?.isDone==true){wake=writer.schedule({runCatching{flush()}},if(pending.size>=64)0 else 400,TimeUnit.MILLISECONDS)}}
    @Synchronized fun flush(){wake?.cancel(false);wake=null;if(pending.isEmpty())return;val batch=pending.toList();val db=writableDatabase;val days=prefs.getInt("history_days",7);val cutoff=System.currentTimeMillis()-days*86400000L
        db.transaction{
            for((day,records) in batch.groupBy{it.day}){val blocked=records.count{it.entry.outcome=="Blocked"};val allowed=records.count{it.entry.outcome=="Allowed"};val errors=records.size-blocked-allowed;db.execSQL("INSERT OR IGNORE INTO daily VALUES(?,0,0,0)",arrayOf(day));db.execSQL("UPDATE daily SET blocked=blocked+?,allowed=allowed+?,errors=errors+? WHERE day=?",arrayOf<Any>(blocked,allowed,errors,day));for((cat,group) in records.filter{it.entry.outcome=="Blocked"}.groupBy{it.entry.category.ifBlank{"Combined / other"}}){db.execSQL("INSERT OR IGNORE INTO category_daily VALUES(?,?,0)",arrayOf(day,cat));db.execSQL("UPDATE category_daily SET blocked=blocked+? WHERE day=? AND category=?",arrayOf<Any>(group.size,day,cat))}}
            if(days>0)for(item in batch){val e=item.entry;if(e.time>=cutoff)db.insertOrThrow("history",null,ContentValues().apply{put("time",e.time);put("domain",e.domain);put("outcome",e.outcome);put("reason",e.reason);put("category",e.category)})}
            if(System.currentTimeMillis()-lastCleanup>60000){purge(db,System.currentTimeMillis(),days);lastCleanup=System.currentTimeMillis()}
        };pending.subList(0,batch.size).clear()
    }
    fun totals(days:Int=0):Count{flush();val where=if(days>0)" WHERE day>=?"else"";val args=if(days>0)arrayOf(LocalDate.now().minusDays(days.toLong()-1).toString())else null;readableDatabase.rawQuery("SELECT COALESCE(SUM(blocked),0),COALESCE(SUM(allowed),0),COALESCE(SUM(errors),0) FROM daily$where",args).use{it.moveToFirst();return Count(it.getLong(0),it.getLong(1),it.getLong(2))}}
    fun days(n:Int):List<Day>{flush();val out=mutableListOf<Day>();readableDatabase.rawQuery("SELECT day,blocked,allowed FROM daily WHERE day>=? ORDER BY day",arrayOf(LocalDate.now().minusDays(n.toLong()-1).toString())).use{while(it.moveToNext())out.add(Day(it.getString(0),it.getLong(1),it.getLong(2)))};return out}
    private fun purge(db:SQLiteDatabase,now:Long,days:Int){if(days<=0)db.delete("history",null,null)else{db.delete("history","time < ?",arrayOf((now-days*86400000L).toString()));db.execSQL("DELETE FROM history WHERE id IN (SELECT id FROM history ORDER BY id DESC LIMIT -1 OFFSET 50000)")}}
    @Synchronized fun purgeExpired(){flush();purge(writableDatabase,System.currentTimeMillis(),prefs.getInt("history_days",7));lastCleanup=System.currentTimeMillis()}
    fun categories(days:Int=0):Map<String,Long>{flush();val where=if(days>0)" WHERE day>=?"else"";val args=if(days>0)arrayOf(LocalDate.now().minusDays(days.toLong()-1).toString())else null;val result=linkedMapOf<String,Long>();readableDatabase.rawQuery("SELECT category,SUM(blocked) FROM category_daily$where GROUP BY category",args).use{while(it.moveToNext())result[it.getString(0)]=it.getLong(1)};return result}
    fun history(search:String="",kind:String="All"):List<Entry>{flush();val days=prefs.getInt("history_days",7);if(days<=0)return emptyList();if(System.currentTimeMillis()-lastCleanup>60000)purgeExpired();val args=mutableListOf("%$search%",(System.currentTimeMillis()-days*86400000L).toString());var sql="SELECT time,domain,outcome,reason,category FROM history WHERE domain LIKE ? AND time>=?";if(kind!="All"){sql+=" AND outcome=?";args.add(kind)};val out=mutableListOf<Entry>();readableDatabase.rawQuery("$sql ORDER BY id DESC LIMIT 250",args.toTypedArray()).use{while(it.moveToNext())out.add(Entry(it.getLong(0),it.getString(1),it.getString(2),it.getString(3),it.getString(4)))};return out}
    @Synchronized fun clearHistory(){flush();writableDatabase.transaction{delete("history",null,null)}}
    @Synchronized fun clearAll(){wake?.cancel(false);wake=null;pending.clear();writableDatabase.transaction{delete("history",null,null);delete("daily",null,null);delete("category_daily",null,null)}}
    companion object{@Volatile private var instance:Stats?=null;fun get(c:Context)=instance?:synchronized(this){instance?:Stats(c.applicationContext).also{instance=it}}}
}
