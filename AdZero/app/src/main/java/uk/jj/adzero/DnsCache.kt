// SPDX-License-Identifier: GPL-3.0-only
// AdZero – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.adzero

import java.util.LinkedHashMap

/** Bounded, memory-only positive response cache; preserves and decrements DNS TTLs. */
class DnsCache(private val capacity:Int=512,private val now:()->Long={System.nanoTime()/1_000_000L}) {
    private data class Entry(val bytes:ByteArray,val ttlFields:List<Int>,val stored:Long,val expiry:Long)
    private val items=object:LinkedHashMap<String,Entry>(128,.75f,true){override fun removeEldestEntry(eldest:MutableMap.MutableEntry<String,Entry>?)=size>capacity}
    @Volatile var hits=0L;private set
    private fun key(scope:String,request:ByteArray):String=scope+":"+java.util.Base64.getEncoder().encodeToString(request.copyOfRange(2,request.size))
    @Synchronized fun clear(){items.clear()}
    @Synchronized fun get(scope:String,request:ByteArray):ByteArray?{if(request.size<12)return null;val k=key(scope,request);val e=items[k]?:return null;val time=now();if(time>=e.expiry){items.remove(k);return null};val elapsed=((time-e.stored).coerceAtLeast(0)/1000);val b=e.bytes.copyOf();Dns.put16(b,0,Dns.u16(request,0));for(i in e.ttlFields)Dns.put32(b,i,(Dns.u32(b,i)-elapsed).coerceAtLeast(0));hits++;return b}
    @Synchronized fun put(scope:String,request:ByteArray,response:ByteArray){if(request.size>4096||!Dns.validResponse(request,response)||Dns.u16(response,2) and 0x020f!=0||Dns.u16(response,6)==0||response.size>8192)return;val fields=ttlFields(response)?:return;if(fields.isEmpty())return;val min=fields.minOf{Dns.u32(response,it)}.coerceAtMost(300);if(min<=0)return;val time=now();items[key(scope,request)]=Entry(response.copyOf(),fields,time,time+min*1000)}
    private fun ttlFields(b:ByteArray):List<Int>?=try{val question=Dns.question(b)?:error("Invalid question");var p=question.end;val out=mutableListOf<Int>();val count=Dns.u16(b,6)+Dns.u16(b,8)+Dns.u16(b,10);require(count<4096);repeat(count){while(true){val n=b[p++].toInt() and 255;if(n==0)break;if(n and 0xc0==0xc0){require(p<b.size);p++;break};require(n in 1..63);p+=n;require(p<b.size)};require(p+10<=b.size);val type=Dns.u16(b,p);if(type!=41)out.add(p+4);val len=Dns.u16(b,p+8);p+=10+len;require(p<=b.size)};out}catch(_:Exception){null}
}
