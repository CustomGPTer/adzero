// SPDX-License-Identifier: GPL-3.0-only
// AdZero – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.adzero

import java.security.SecureRandom
import java.util.ArrayDeque

/** Small, bounded TCP endpoint for Android's DNS-over-TCP fallback. */
class TcpDns(private val write:(ByteArray)->Unit,private val resolve:(ByteArray,(ByteArray)->Unit)->Unit){
    private data class Sent(val sequence:Long,val end:Long,val flags:Int,val data:ByteArray,var sent:Long,var retries:Int=0)
    private data class Session(val initial:Dns.Tcp,var client:Long,var server:Long,val isn:Long,var at:Long,var pending:ByteArray=byteArrayOf(),var established:Boolean=false,var peerFinished:Boolean=false,var responseCount:Int=0,var finSent:Boolean=false,var acked:Long=isn,var window:Int=16384,val sent:ArrayDeque<Sent> = ArrayDeque(),val unsent:ArrayDeque<ByteArray> = ArrayDeque(),var buffered:Int=0)
    private val sessions=HashMap<String,Session>();private val random=SecureRandom()
    private fun plus(x:Long,n:Int)=(x+n) and 0xffffffffL
    private fun distance(a:Long,b:Long)=(b-a) and 0xffffffffL
    internal var clock:()->Long={System.nanoTime()/1_000_000L}
    private fun now()=clock()
    private fun transmit(s:Session,flags:Int,data:ByteArray){val length=data.size+(if(flags and 3!=0)1 else 0);val n=Sent(s.server,plus(s.server,length),flags,data,now());write(Dns.tcpReply(s.initial,n.sequence,s.client,flags,data));s.server=n.end;if(length>0)s.sent.addLast(n)}
    private fun acknowledge(s:Session,ack:Long){val received=distance(s.acked,ack);if(received>distance(s.acked,s.server))return;s.acked=ack;while(s.sent.isNotEmpty()&&distance(s.sent.first.end,ack)<0x80000000L)s.sent.removeFirst()}
    private fun drain(s:Session){while(s.unsent.isNotEmpty()){val available=(s.window.toLong()-distance(s.acked,s.server)).coerceAtLeast(0);if(available==0L)return;val first=s.unsent.removeFirst();val n=minOf(first.size,1000,available.toInt());val chunk=first.copyOfRange(0,n);if(n<first.size)s.unsent.addFirst(first.copyOfRange(n,first.size));s.buffered-=n;transmit(s,if(s.unsent.isEmpty())24 else 16,chunk)};if(s.peerFinished&&s.responseCount==0&&!s.finSent&&distance(s.acked,s.server)<s.window){transmit(s,17,byteArrayOf());s.finSent=true}}
    @Synchronized fun tick(){val time=now();val iter=sessions.entries.iterator();while(iter.hasNext()){val s=iter.next().value;if(time-s.at>60_000){iter.remove();continue};val first=s.sent.peekFirst()?:continue;if(time-first.sent<minOf(4000L,700L shl first.retries))continue;if(first.retries>=4){iter.remove();continue};first.retries++;first.sent=time;write(Dns.tcpReply(s.initial,first.sequence,s.client,first.flags,first.data))}}
    @Synchronized fun accept(d:Dns.Tcp){val time=now();if(d.flags and 4!=0){sessions.remove(d.key);return};if(d.flags and 2!=0){val existing=sessions[d.key];if(existing!=null){write(Dns.tcpReply(d,existing.isn,existing.client,18));return};if(sessions.size>=128)return;val isn=random.nextInt().toLong() and 0xffffffffL;val s=Session(d,plus(d.seq,1),isn,isn,time,window=d.window);sessions[d.key]=s;transmit(s,18,byteArrayOf());return};val s=sessions[d.key]?:return;s.at=time
        if(!s.established){if(d.flags and 16==0||d.ack!=s.server)return;s.established=true};if(d.flags and 16!=0){acknowledge(s,d.ack);s.window=d.window.coerceIn(0,65535)};if(s.finSent&&s.acked==s.server){sessions.remove(d.key);return}
        if(d.seq!=s.client){write(Dns.tcpReply(d,s.server,s.client,16));drain(s);return};if(d.payload.isNotEmpty()&&!s.peerFinished){if(s.pending.size+d.payload.size>65537){sessions.remove(d.key);write(Dns.tcpReply(d,s.server,s.client,20));return};s.pending+=d.payload;s.client=plus(s.client,d.payload.size);write(Dns.tcpReply(d,s.server,s.client,16));while(s.pending.size>=2){val length=Dns.u16(s.pending,0);if(length<12||s.responseCount>=16){sessions.remove(d.key);return};if(s.pending.size<length+2)break;val q=s.pending.copyOfRange(2,length+2);s.pending=s.pending.copyOfRange(length+2,s.pending.size);s.responseCount++;resolve(q){response->deliver(d.key,s,response)}}};if(d.flags and 1!=0&&!s.peerFinished){s.client=plus(s.client,1);s.peerFinished=true;write(Dns.tcpReply(d,s.server,s.client,16))};drain(s)
    }
    @Synchronized private fun deliver(key:String,s:Session,response:ByteArray){if(sessions[key]!==s)return;if(response.size<=65535){val f=ByteArray(response.size+2);Dns.put16(f,0,response.size);response.copyInto(f,2);if(s.buffered+f.size>262144){sessions.remove(key);return};s.unsent.addLast(f);s.buffered+=f.size};s.responseCount=(s.responseCount-1).coerceAtLeast(0);s.at=now();drain(s)}
}
