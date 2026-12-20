// SPDX-License-Identifier: GPL-3.0-only
// AdZero – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.adzero

fun main(args:Array<String>){
    var assertions=0
    fun verify(ok:Boolean,description:String){check(ok){description};assertions++}
    val host="dns.adguard-dns.com"
    verify(ModeGuidance.status(host,null)=="Private DNS not detected","Inactive Private DNS identified")
    verify(ModeGuidance.status(host,"Automatic")=="Automatic DNS detected","Automatic DNS not mistaken for selected filtering provider")
    verify(ModeGuidance.status(host,"dns.google")=="Different DNS provider detected","Mismatched hostname identified")
    verify(ModeGuidance.matches(host,"DNS.ADGUARD-DNS.COM."),"Case-insensitive hostname comparison")
    verify(ModeGuidance.status(host,host)=="Private DNS configured"&&ModeGuidance.detail(host,host).contains("cannot verify"),"Matching resolver is not advertised as proven ad blocking")
    verify(ModeGuidance.probeResult(null).contains("failure"),"Failed ad test is inconclusive")
    verify(ModeGuidance.probeResult(listOf(byteArrayOf(0,0,0,0))).contains("consistent"),"IPv4 sinkhole identified")
    verify(ModeGuidance.probeResult(listOf(ByteArray(16).apply{this[15]=1})).contains("consistent"),"IPv6 loopback identified")
    verify(ModeGuidance.probeResult(listOf(byteArrayOf(127,0,0,1),byteArrayOf(192.toByte(),0,2,1))).contains("does not confirm"),"Mixed DNS answer not mistaken for blocking")
    val probe=ProtectionProbe.start(1000);verify(!ProtectionProbe.observe("example.com",1001),"Unrelated query does not trigger check");verify(ProtectionProbe.observe(probe.domain,1001)&&ProtectionProbe.result()?.observed==true,"Only exact temporary probe is observed");verify(!ProtectionProbe.observe(probe.domain,probe.until+1),"Expired probe ignored");ProtectionProbe.clear();verify(ProtectionProbe.result()==null,"Probe cleared")
    verify(ProtectionMetrics.fraction(10,5,5)==0.5f,"Block fraction includes errors")
    verify(ProtectionMetrics.fraction(0,0,0)==0f,"Zero requests do not divide by zero")
    val report=Rules.parseReport("example.com\nexample.com\n@@||example.com^\ninvalid\n# comment\n".byteInputStream());verify(report.domains==setOf("example.com")&&report.duplicate==1&&report.unsupported==1&&report.rejected==1&&report.ignored==1,"Import entry classification")
    val query=Dns.query("doubleclick.net")
    val q=Dns.question(query)!!
    verify(q.name=="doubleclick.net"&&q.type==1&&q.dnsClass==1,"Question codec")
    val nx=Dns.error(query,q,3)
    verify(Dns.validResponse(query,nx)&&Dns.u16(nx,2) and 15==3,"NXDOMAIN matches original query")
    val serv=Dns.error(query,q,2)
    verify(Dns.u16(serv,2) and 15==2,"SERVFAIL response")
    verify(!Dns.validResponse(query,nx.copyOf().apply{this[0]=(this[0]+1).toByte()}),"Reject incorrect transaction ID")
    verify(Dns.question(query.copyOf(15))==null,"Reject truncated question")
    verify(Dns.normal("Example.COM.")=="example.com","Canonical domain")
    verify(Dns.normal("https://example.com") == null,"Reject full URL as domain")
    verify(Dns.normal("bücher.example") == "xn--bcher-kva.example","IDN normalisation")
    verify(Dns.udpLimit(query,q)==512,"Classic DNS UDP limit")
    val edns=query+byteArrayOf(0,0,41,4,-48,0,0,0,0,0,0)
    Dns.put16(edns,10,1)
    verify(Dns.udpLimit(edns,Dns.question(edns)!!)==1232,"EDNS UDP limit")
    verify(Dns.u16(Dns.truncated(query,q,nx),2) and 0x0200 != 0,"UDP truncation flag")
    val src=byteArrayOf(10,111,-37,1);val dst=byteArrayOf(10,111,-37,2)
    val request=Dns.reply(Dns.Datagram(4,dst,src,53,query),query)
    Dns.put16(request,20,54321)
    val datagram=Dns.parse(request,request.size)!!
    verify(datagram.port==54321&&datagram.source.contentEquals(src)&&datagram.dns.contentEquals(query),"IPv4 DNS packet extraction")
    val response=Dns.reply(datagram,nx)
    verify(Dns.u16(response,20)==53&&Dns.u16(response,22)==54321&&response.copyOfRange(12,16).contentEquals(dst),"IPv4 response addresses/ports")
    verify(Dns.u16(response,26)!=0,"IPv4 UDP checksum")
    val src6=ByteArray(16).apply{this[0]=0xfd.toByte();this[15]=1};val dst6=src6.copyOf().apply{this[15]=2}
    val req6=Dns.reply(Dns.Datagram(6,dst6,src6,53,query),query);Dns.put16(req6,40,40000)
    val d6=Dns.parse(req6,req6.size)!!
    verify(d6.version==6&&d6.port==40000,"IPv6 DNS packet extraction")
    verify(Dns.u16(Dns.reply(d6,nx),46)!=0,"IPv6 UDP checksum present")
    verify(Dns.parse(byteArrayOf(0),1)==null,"Reject malformed IP datagram")
    val output=mutableListOf<ByteArray>();val tcp=TcpDns({output.add(it)}){bytes,deliver->verify(bytes.contentEquals(query),"TCP DNS length framing");deliver(nx)}
    val syn=Dns.Tcp(4,src,dst,40000,100,0,2,byteArrayOf());tcp.accept(syn)
    val retryFrames=mutableListOf<ByteArray>();var tickTime=1000L;val retry=TcpDns({retryFrames.add(it)}){_,_->};retry.clock={tickTime};retry.accept(syn);val retrySyn=retryFrames.single();tickTime+=800;retry.tick();verify(retryFrames.size==2&&retryFrames.last().contentEquals(retrySyn),"Unacknowledged handshake retransmitted");val retryAck=(Dns.u32(retrySyn,24)+1) and 0xffffffffL;retry.accept(syn.copy(seq=101,ack=retryAck,flags=16));tickTime+=2000;retry.tick();verify(retryFrames.size==2,"Acknowledged handshake not retransmitted")
    verify(output.size==1&&output[0][33].toInt()==18,"TCP SYN-ACK")
    val server=Dns.u32(output[0],24)+1
    tcp.accept(syn.copy(seq=101,ack=server,flags=16))
    val framed=ByteArray(query.size+2);Dns.put16(framed,0,query.size);query.copyInto(framed,2)
    tcp.accept(syn.copy(seq=101,ack=server,flags=24,payload=framed))
    verify(output.size==3,"TCP acknowledges and responds")
    verify(Dns.u16(output.last(),40)==nx.size&&output.last().copyOfRange(42,output.last().size).contentEquals(nx),"TCP response length and contents")
    val parsed=Rules.parse("# comment\n0.0.0.0 ads.example.com\n||track.example.com^\nplain.example.net\n@@||allow.example.com^\nhttps://bad.example.org/x\n".byteInputStream())
    verify(parsed==setOf("ads.example.com","track.example.com","plain.example.net"),"Hosts, adblock and plain domain list parsing")
    verify(runCatching{Rules.parse("one.example.com\ntwo.example.com\n".byteInputStream(),1)}.isFailure,"Reject oversized list instead of silent truncation")
    val match=Rules.Match("Test source",Rules.categories[0]);val rules=mapOf("example.com" to match)
    verify(Rules.decisionFor("ads.example.com",emptySet(),emptySet(),rules)==match,"Subdomain rule and category")
    verify(Rules.decisionFor("ads.example.com",setOf("ads.example.com"),emptySet(),rules)==null,"Specific allow rule takes priority")
    verify(Rules.decisionFor("ads.example.com",setOf("example.com"),setOf("ads.example.com"),rules)==null,"Allowlisted suffix takes priority over block")
    verify(Rules.decisionFor("ads.example.com",emptySet(),setOf("example.com"),rules)?.category==Rules.categories[5],"Custom rule category")
    verify(Rules.decisionFor("notexample.com",emptySet(),emptySet(),rules)==null,"No false suffix match")
    fun answer(request:ByteArray,ttl:Int):ByteArray{val base=Dns.error(request,Dns.question(request)!!,0);Dns.put16(base,6,1);return base+byteArrayOf(0xc0.toByte(),12,0,1,0,1,0,0,0,0,0,4,192.toByte(),0,2,1).also{Dns.put32(it,6,ttl.toLong())}}
    var clock=0L;val cache=DnsCache(2){clock};val scope="test network / resolver"
    val req=Dns.query("example.com");val positive=answer(req,10);cache.put(scope,req,positive)
    val otherId=req.copyOf();Dns.put16(otherId,0,4321);clock=3000;val cached=cache.get(scope,otherId)!!
    verify(Dns.u16(cached,0)==4321,"Cache rewrites transaction ID")
    verify(Dns.u32(cached,Dns.question(req)!!.end+6)==7L,"Cache decrements TTL accurately")
    verify(cache.get("another network",otherId)==null,"Cache isolation by network / resolver")
    clock=10000;verify(cache.get(scope,otherId)==null,"Expired cache entry rejected")
    cache.put(scope,req,answer(req,0));verify(cache.get(scope,req)==null,"Zero TTL not cached")
    cache.put(scope,query,nx);verify(cache.get(scope,query)==null,"Negative response not cached")
    cache.put(scope,req,answer(req,500));clock+=301000;verify(cache.get(scope,req)==null,"Cache maximum bounded age")
    cache.put(scope,req,answer(req,100));cache.clear();verify(cache.get(scope,req)==null,"Cache clear")
    verify(Upstream.retryable(null)&&Upstream.retryable(serv),"Retry transport failure and SERVFAIL")
    verify(Upstream.retryable(Dns.error(query,q,5)),"Retry REFUSED")
    verify(!Upstream.retryable(nx)&&!Upstream.retryable(positive),"Do not fail over on NXDOMAIN or success")
    val splitOutput=mutableListOf<ByteArray>();var deliveries=0;val split=TcpDns({splitOutput.add(it)}){bytes,deliver->verify(bytes.contentEquals(query),"Segmented TCP preserves question");deliveries++;deliver(nx)};split.accept(syn);val splitSeq=(Dns.u32(splitOutput[0],24)+1) and 0xffffffffL;split.accept(syn.copy(seq=101,ack=splitSeq,flags=16));split.accept(syn.copy(seq=101,ack=splitSeq,flags=24,payload=framed.copyOfRange(0,3)));verify(deliveries==0,"TCP partial frame not delivered early");split.accept(syn.copy(seq=104,ack=splitSeq,flags=24,payload=framed.copyOfRange(3,framed.size)));verify(deliveries==1,"TCP segmented frame delivered once")
    val halfFrames=mutableListOf<ByteArray>();var pending:((ByteArray)->Unit)?=null;val half=TcpDns({halfFrames.add(it)}){_,deliver->pending=deliver};half.accept(syn);val halfSeq=(Dns.u32(halfFrames[0],24)+1) and 0xffffffffL;half.accept(syn.copy(seq=101,ack=halfSeq,flags=16));half.accept(syn.copy(seq=101,ack=halfSeq,flags=24,payload=framed));half.accept(syn.copy(seq=101L+framed.size,ack=halfSeq,flags=17));val beforeClose=halfFrames.size;pending!!(nx);verify(halfFrames.size==beforeClose+2,"TCP half-close retains asynchronous response and final FIN");verify(halfFrames[beforeClose].size>40&&halfFrames.last()[33].toInt() and 1==1,"TCP response precedes connection close")
    fun wireName(name:String)=name.split('.').fold(byteArrayOf()){all,label->all+label.length.toByte()+label.toByteArray()}+byteArrayOf(0)
    fun cname(owner:ByteArray,target:String):ByteArray {val value=wireName(target);val fields=ByteArray(10);Dns.put16(fields,0,5);Dns.put16(fields,2,1);Dns.put32(fields,4,60);Dns.put16(fields,8,value.size);return owner+fields+value}
    val aliasQuery=Dns.query("site.example.com");val aliasBase=Dns.error(aliasQuery,Dns.question(aliasQuery)!!,0);Dns.put16(aliasBase,6,3);val aliasAnswer=aliasBase+cname(byteArrayOf(0xc0.toByte(),12),"cdn.example.net")+cname(wireName("cdn.example.net"),"tracker.example.net")+cname(wireName("unrelated.example.org"),"unrelated.example.net")
    verify(Dns.cnameTargets(aliasQuery,aliasAnswer)==listOf("cdn.example.net","tracker.example.net"),"CNAME follows only the requested answer chain")
    verify(Dns.cnameTargets(aliasQuery,aliasAnswer.copyOf(aliasAnswer.size-2)).isEmpty(),"Truncated CNAME response rejected")
    val cycleBase=Dns.error(aliasQuery,Dns.question(aliasQuery)!!,0);Dns.put16(cycleBase,6,2);val cycle=cycleBase+cname(byteArrayOf(0xc0.toByte(),12),"cdn.example.net")+cname(wireName("cdn.example.net"),"site.example.com");verify(Dns.cnameTargets(aliasQuery,cycle)==listOf("cdn.example.net"),"CNAME cycle bounded")
    verify(Rules.idsForSelection("Custom",setOf("light","social"),true,false)==setOf("light","social","threat"),"Independent Wi-Fi selection")
    verify(Rules.idsForSelection("Custom",setOf("ultimate","gambling"),false,true)==setOf("ultimate","gambling","adult"),"Independent mobile selection")
    val cancel=DownloadToken(true);verify(!cancel.cancelled(),"Fresh download token");cancel.cancel();verify(cancel.cancelled()&&runCatching{cancel.check()}.isFailure,"Cancelled download stops further reads")
    val meta="""[{"id":"00000000000000000000000000000001","name":"Local","url":null,"enabled":true,"updated":0},{"id":"00000000000000000000000000000002","name":"Remote","url":"https://example.com/list.txt","enabled":false,"updated":123}]"""
    verify(CustomLists.decode(meta).let{it.size==2&&it[0].enabled&&!it[1].enabled&&it[1].url!=null},"Independent custom-list inventory round trip")
    verify(runCatching{CustomLists.decode(meta.replace("https://","http://"))}.isFailure,"Unsafe custom-list URL rejected")
    val pass="  example long password  ".toCharArray();val bytes=ByteArray(200123){(it*31).toByte()};val encrypted=java.io.ByteArrayOutputStream();BackupStream.Writer(encrypted,pass).use{it.write(bytes)};val envelope=encrypted.toByteArray()
    verify(BackupStream.Reader(envelope.inputStream(),pass).use{it.readBytes()}.contentEquals(bytes),"Authenticated streaming backup round trip over several chunks")
    verify(runCatching{BackupStream.Reader(envelope.inputStream(),"example long password".toCharArray()).use{it.readBytes()}}.isFailure,"Backup passwords preserve surrounding spaces")
    verify(runCatching{BackupStream.Reader(envelope.copyOf(envelope.size-10).inputStream(),pass).use{it.readBytes()}}.isFailure,"Incomplete backup rejected")
    verify(runCatching{BackupStream.Reader((envelope+byteArrayOf(1)).inputStream(),pass).use{it.readBytes()}}.isFailure,"Trailing data after authenticated backup rejected")
    val changed=envelope.copyOf().apply{this[50]=(this[50].toInt() xor 1).toByte()};verify(runCatching{BackupStream.Reader(changed.inputStream(),pass).use{it.readBytes()}}.isFailure,"Damaged backup chunk rejected")
    val zipBytes=java.io.ByteArrayOutputStream();java.util.zip.ZipOutputStream(BackupStream.Writer(zipBytes,pass)).use{zip->zip.putNextEntry(java.util.zip.ZipEntry("settings.json"));zip.write("{}".toByteArray());zip.closeEntry();zip.putNextEntry(java.util.zip.ZipEntry("custom/list_test.txt"));zip.write(bytes);zip.closeEntry()};val reader=BackupStream.Reader(zipBytes.toByteArray().inputStream(),pass);java.util.zip.ZipInputStream(reader).use{zip->verify(zip.nextEntry.name=="settings.json"&&String(zip.readBytes())=="{}","Streamed ZIP settings entry");verify(zip.nextEntry.name=="custom/list_test.txt"&&zip.readBytes().contentEquals(bytes),"Streamed ZIP list entry");verify(zip.nextEntry==null,"Streamed ZIP entries complete");reader.verifyEnd()}
    val salt=ByteArray(16){it.toByte()};val iv=ByteArray(12){(it+2).toByte()};val legacyCipher=javax.crypto.Cipher.getInstance("AES/GCM/NoPadding");legacyCipher.init(javax.crypto.Cipher.ENCRYPT_MODE,BackupStream.key("legacy password".toCharArray(),salt),javax.crypto.spec.GCMParameterSpec(128,iv));legacyCipher.updateAAD(BackupStream.legacyMagic);val oldPayload="{}".toByteArray();val legacy=salt+iv+legacyCipher.doFinal(oldPayload);verify(BackupStream.decryptLegacy("  legacy password  ".toCharArray(),legacy).contentEquals(oldPayload),"Legacy whitespace normalization remains compatible")
    val samples=(1..20000).joinToString("\n"){"||ads$it.example.net^"};val start=System.nanoTime();val sampleRules=Rules.parse(samples.byteInputStream());val parseMs=(System.nanoTime()-start)/1_000_000;verify(sampleRules.size==20000,"20,000-rule parse workload")
    val lookup=sampleRules.associateWith{match};val begin=System.nanoTime();repeat(50000){i->check(Rules.decisionFor("x.ads${i%20000+1}.example.net",emptySet(),emptySet(),lookup)==match)};val lookupMs=(System.nanoTime()-begin)/1_000_000;verify(true,"50,000 suffix-match workload completed")
    println("PASS: $assertions DNS, TCP, CNAME, cache, profiles, list metadata, cancellation, backup and mode guidance assertions")
    println("HOST WORKLOAD: 20,000 rules parsed in $parseMs ms; 50,000 suffix matches in $lookupMs ms (not a phone benchmark)")
    for(path in args){val file=java.io.File(path);val started=System.nanoTime();val entries=file.inputStream().use{Rules.parse(it)};check(entries.isNotEmpty());println("PUBLISHER LIST: ${file.name}: ${entries.size} valid domains in ${(System.nanoTime()-started)/1_000_000} ms")}
}
