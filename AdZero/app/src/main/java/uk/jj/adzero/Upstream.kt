// SPDX-License-Identifier: GPL-3.0-only
// AdZero – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.adzero

import android.content.Context
import android.net.Network
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

object Upstream {
    data class Resolution(val response:ByteArray?,val cached:Boolean)
    private val cache=DnsCache()
    fun clearCache()=cache.clear()
    fun cacheHits()=cache.hits
    fun retryable(response:ByteArray?)=response==null||response.size<12||Dns.u16(response,2) and 15 in setOf(1,2,4,5)
    data class Provider(val name:String,val host:String,val url:String)
    val providers=listOf(Provider("Cloudflare","cloudflare-dns.com","https://cloudflare-dns.com/dns-query"),Provider("Quad9","dns.quad9.net","https://dns.quad9.net/dns-query"),Provider("AdGuard DNS","dns.adguard-dns.com","https://dns.adguard-dns.com/dns-query"),Provider("AdGuard Family","family.adguard-dns.com","https://family.adguard-dns.com/dns-query"),Provider("AdGuard Unfiltered","unfiltered.adguard-dns.com","https://unfiltered.adguard-dns.com/dns-query"))
    fun resolve(c:Context,q:ByteArray,overrideProvider:String?=null,useCache:Boolean=true,localTunnel:Boolean=false):ByteArray? = resolveTracked(c,q,overrideProvider,useCache,localTunnel).response
    fun resolveTracked(c:Context,q:ByteArray,overrideProvider:String?=null,useCache:Boolean=true,localTunnel:Boolean=false):Resolution {
        val p=Prefs.of(c);val name=overrideProvider?:p.getString("provider","Cloudflare")!!;val network=(if(localTunnel)Prefs.network(c)else Prefs.trafficNetwork(c))?:return Resolution(null,false)
        val provider=providers.firstOrNull{it.name==name}?:Provider("Custom",p.getString("custom_host","")!!,p.getString("custom_url","")!!)
        val transport=p.getString("transport","DoH")!!;val scope="${network}:${transport}:${provider.host}:${provider.url}"
        if(useCache)cache.get(scope,q)?.let{return Resolution(it,true)}
        return Resolution(try {val response=if(transport=="DoT")dot(network,provider.host,q)else doh(network,provider.url,q);response.takeIf{Dns.validResponse(q,it)}?.also{if(useCache&&!retryable(it))cache.put(scope,q,it)}}catch(_:Exception){null},false)
    }
    private fun doh(n:Network,address:String,q:ByteArray):ByteArray{val url=URL(address);require(url.protocol=="https" && url.host.isNotBlank() && url.userInfo==null);val c=n.openConnection(url) as HttpsURLConnection;try{c.requestMethod="POST";c.doOutput=true;c.connectTimeout=3500;c.readTimeout=4500;c.instanceFollowRedirects=false;c.setRequestProperty("Content-Type","application/dns-message");c.setRequestProperty("Accept","application/dns-message");c.setFixedLengthStreamingMode(q.size);c.outputStream.use{it.write(q)};require(c.responseCode==200);return c.inputStream.use{input-> val buf=ByteArray(65536);var read=0;while(read<buf.size){val m=input.read(buf,read,buf.size-read);if(m<0)break;read+=m};require(read in 12..65535);buf.copyOf(read)}}finally{c.disconnect()}}
    private fun dot(n:Network,host:String,q:ByteArray):ByteArray{
        require(Dns.normal(host)!=null);val addresses=n.getAllByName(host).distinct().take(6);val deadline=android.os.SystemClock.elapsedRealtime()+6500;var error:Exception?=null
        for(addr in addresses){val left=deadline-android.os.SystemClock.elapsedRealtime();if(left<=0)break;val raw=n.socketFactory.createSocket();try{raw.connect(InetSocketAddress(addr,853),minOf(1800L,left).toInt());raw.soTimeout=minOf(3500L,(deadline-android.os.SystemClock.elapsedRealtime()).coerceAtLeast(1)).toInt();val factory=SSLSocketFactory.getDefault() as SSLSocketFactory;val tls=factory.createSocket(raw,host,853,true) as SSLSocket;tls.use{it.sslParameters=it.sslParameters.apply{endpointIdentificationAlgorithm="HTTPS"};it.startHandshake();val output=DataOutputStream(it.outputStream);output.writeShort(q.size);output.write(q);output.flush();val input=DataInputStream(it.inputStream);val len=input.readUnsignedShort();require(len>=12);return ByteArray(len).also{b->input.readFully(b)}}}catch(e:Exception){error=e}finally{runCatching{raw.close()}}};throw error?:java.io.IOException("No reachable DNS-over-TLS address")
    }
}
