// SPDX-License-Identifier: GPL-3.0-only
// AdZero – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.adzero

import java.net.IDN
import java.util.Locale

/** DNS wire format and isolated TUN datagram codec. */
object Dns {
    data class Question(val name:String,val type:Int,val end:Int,val dnsClass:Int)
    fun u16(b:ByteArray,i:Int) = ((b[i].toInt() and 255) shl 8) or (b[i+1].toInt() and 255)
    fun put16(b:ByteArray,i:Int,n:Int) { b[i]=(n ushr 8).toByte(); b[i+1]=n.toByte() }
    fun u32(b:ByteArray,i:Int):Long=(u16(b,i).toLong() shl 16) or u16(b,i+2).toLong()
    fun put32(b:ByteArray,i:Int,n:Long){put16(b,i,(n ushr 16).toInt());put16(b,i+2,n.toInt())}
    fun normal(s:String):String? = try {
        IDN.toASCII(s.trim().trimEnd('.'),IDN.USE_STD3_ASCII_RULES).lowercase(Locale.ROOT).takeIf { it.length in 3..253 && '.' in it && it.split('.').all { p->p.length in 1..63 } && it.any { c->c.isLetter() } }
    } catch(_:Exception){null}
    fun question(b:ByteArray):Question? = try {
        if(b.size<17 || u16(b,4)!=1) null else {
            var p=12; val labels=ArrayList<String>()
            while(p<b.size && b[p].toInt()!=0){ val n=b[p++].toInt() and 255; require(n in 1..63 && p+n<=b.size && labels.size<128); labels.add(String(b,p,n,Charsets.US_ASCII));p+=n }
            require(p+5<=b.size);p++; Question(labels.joinToString(".").lowercase(Locale.ROOT),u16(b,p),p+4,u16(b,p+2))
        }
    } catch(_:Exception){null}
    fun error(b:ByteArray,q:Question,rcode:Int):ByteArray {
        val out=b.copyOf(q.end);put16(out,2,0x8080 or (u16(b,2) and 0x0110) or rcode);put16(out,6,0);put16(out,8,0);put16(out,10,0);return out
    }
    fun truncated(b:ByteArray,q:Question,response:ByteArray):ByteArray{val out=error(b,q,u16(response,2) and 15);put16(out,2,u16(out,2) or 0x0200);return out}
    fun udpLimit(b:ByteArray,q:Question):Int{if(u16(b,10)==0)return 512;return try{var p=q.end;for(i in 0 until u16(b,10)){while(true){val l=b[p++].toInt() and 255;if(l==0)break;if(l and 0xC0==0xC0){p++;break};require(l in 1..63);p+=l};require(p+10<=b.size);val type=u16(b,p);val size=u16(b,p+2);val rd=u16(b,p+8);if(type==41)return size.coerceIn(512,4096);p+=10+rd};512}catch(_:Exception){512}}
    fun query(name:String,type:Int=1):ByteArray {
        val parts=name.split('.');val b=ByteArray(12+parts.sumOf{it.length+1}+5);put16(b,0,(Math.random()*65535).toInt());put16(b,2,256);put16(b,4,1);var p=12
        for(x in parts){b[p++]=x.length.toByte();x.toByteArray(Charsets.US_ASCII).copyInto(b,p);p+=x.length};p++;put16(b,p,type);put16(b,p+2,1);return b
    }
    fun validResponse(request:ByteArray,response:ByteArray):Boolean {
        if(response.size<12 || u16(request,0)!=u16(response,0) || u16(response,2) and 0x8000==0)return false
        val q=question(request)?:return false;val r=question(response)?:return false
        return q.name==r.name && q.type==r.type && q.dnsClass==r.dnsClass
    }
    /** Read the answer's CNAME chain only; unrelated resource records never become block targets. */
    fun cnameTargets(request:ByteArray,response:ByteArray):List<String> = try {
        if(!validResponse(request,response)||u16(response,2) and 15!=0)emptyList() else {
            fun name(at:Int):Pair<String,Int>{var p=at;var end=-1;val labels=ArrayList<String>();val visited=HashSet<Int>();var total=0;while(true){require(p in response.indices&&visited.add(p)&&visited.size<=128);val len=response[p++].toInt() and 255;if(len==0){if(end<0)end=p;break};if(len and 0xc0==0xc0){require(p<response.size);val target=((len and 63) shl 8) or (response[p++].toInt() and 255);if(end<0)end=p;require(target<response.size);p=target;continue};require(len in 1..63&&p+len<=response.size);total+=len+1;require(total<=254);labels.add(String(response,p,len,Charsets.US_ASCII));p+=len};return labels.joinToString(".").lowercase(Locale.ROOT) to end}
            val q=question(response)?:error("Invalid DNS question");var p=q.end;val aliases=HashMap<String,String>();val count=u16(response,6);require(count<=4096);repeat(count){val (owner,after)=name(p);p=after;require(p+10<=response.size);val type=u16(response,p);val cls=u16(response,p+2);val length=u16(response,p+8);p+=10;require(p+length<=response.size);if(type==5&&cls==1){val (target,end)=name(p);if(end==p+length&&normal(target)!=null)aliases[owner]=target};p+=length};val targets=ArrayList<String>();var current=q.name;repeat(32){val next=aliases[current]?:return targets;if(next==q.name||next in targets)return targets;targets.add(next);current=next};targets
        }
    }catch(_:Exception){emptyList()}
    data class Datagram(val version:Int,val source:ByteArray,val target:ByteArray,val port:Int,val dns:ByteArray)
    fun parse(packet:ByteArray,len:Int):Datagram? = try {
        require(len>=28); val version=(packet[0].toInt() and 255) ushr 4
        val h:Int;val src:ByteArray;val dst:ByteArray
        if(version==4){h=(packet[0].toInt() and 15)*4;require(h>=20 && len>=h+8 && packet[9].toInt()==17 && u16(packet,6) and 0x3fff==0 && u16(packet,2) in h+8..len);src=packet.copyOfRange(12,16);dst=packet.copyOfRange(16,20)}
        else {require(version==6 && len>=48 && packet[6].toInt()==17 && 40+u16(packet,4)<=len);h=40;src=packet.copyOfRange(8,24);dst=packet.copyOfRange(24,40)}
        require(u16(packet,h+2)==53);val n=u16(packet,h+4);require(n>=20 && h+n<=len)
        Datagram(version,src,dst,u16(packet,h),packet.copyOfRange(h+8,h+n))
    }catch(_:Exception){null}
    private fun sum(b:ByteArray,start:Int,end:Int,initial:Long=0):Long {var s=initial;var i=start;while(i+1<end){s+=u16(b,i);i+=2};if(i<end)s+=(b[i].toInt() and 255) shl 8;return s}
    private fun checksum(n:Long):Int{var s=n;while(s ushr 16!=0L)s=(s and 65535)+(s ushr 16);return s.toInt().inv() and 65535}
    fun reply(d:Datagram,dns:ByteArray):ByteArray {
        val h=if(d.version==4)20 else 40;val n=8+dns.size;val out=ByteArray(h+n)
        if(d.version==4){out[0]=0x45;put16(out,2,out.size);out[8]=64;out[9]=17;d.target.copyInto(out,12);d.source.copyInto(out,16);put16(out,10,checksum(sum(out,0,20)))}
        else {out[0]=0x60;put16(out,4,n);out[6]=17;out[7]=64;d.target.copyInto(out,8);d.source.copyInto(out,24)}
        put16(out,h,53);put16(out,h+2,d.port);put16(out,h+4,n);dns.copyInto(out,h+8)
        val ps=sum(d.source,0,d.source.size)+sum(d.target,0,d.target.size)+17+n
        val c=checksum(sum(out,h,out.size,ps));put16(out,h+6,if(c==0)65535 else c);return out
    }
    data class Tcp(val version:Int,val source:ByteArray,val target:ByteArray,val port:Int,val seq:Long,val ack:Long,val flags:Int,val payload:ByteArray,val window:Int=16384){val key get()="$version:${source.joinToString(",")}:$port:${target.joinToString(",")}"}
    fun parseTcp(packet:ByteArray,len:Int):Tcp?=try{val version=(packet[0].toInt() and 255) ushr 4;val h:Int;val end:Int;val src:ByteArray;val dst:ByteArray;if(version==4){h=(packet[0].toInt() and 15)*4;end=u16(packet,2);require(h>=20&&end in h+20..len&&packet[9].toInt()==6&&u16(packet,6) and 0x3fff==0);src=packet.copyOfRange(12,16);dst=packet.copyOfRange(16,20)}else{require(version==6&&len>=60&&packet[6].toInt()==6);h=40;end=40+u16(packet,4);require(end in 60..len);src=packet.copyOfRange(8,24);dst=packet.copyOfRange(24,40)};require(u16(packet,h+2)==53);val th=((packet[h+12].toInt() and 255) ushr 4)*4;require(th>=20&&h+th<=end);Tcp(version,src,dst,u16(packet,h),u32(packet,h+4),u32(packet,h+8),packet[h+13].toInt() and 63,packet.copyOfRange(h+th,end),u16(packet,h+14))}catch(_:Exception){null}
    fun tcpReply(d:Tcp,sequence:Long,ack:Long,flags:Int,data:ByteArray=byteArrayOf()):ByteArray{val h=if(d.version==4)20 else 40;val th=if(flags and 2!=0)24 else 20;val len=th+data.size;val out=ByteArray(h+len);if(d.version==4){out[0]=0x45;put16(out,2,out.size);out[8]=64;out[9]=6;d.target.copyInto(out,12);d.source.copyInto(out,16);put16(out,10,checksum(sum(out,0,20)))}else{out[0]=0x60;put16(out,4,len);out[6]=6;out[7]=64;d.target.copyInto(out,8);d.source.copyInto(out,24)};put16(out,h,53);put16(out,h+2,d.port);put32(out,h+4,sequence);put32(out,h+8,ack);out[h+12]=((th/4) shl 4).toByte();out[h+13]=flags.toByte();put16(out,h+14,16384);if(th==24){out[h+20]=2;out[h+21]=4;put16(out,h+22,1200)};data.copyInto(out,h+th);val pseudo=sum(d.source,0,d.source.size)+sum(d.target,0,d.target.size)+6+len;put16(out,h+16,checksum(sum(out,h,out.size,pseudo)));return out}
}
