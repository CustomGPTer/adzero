// SPDX-License-Identifier: GPL-3.0-only
// AdZero – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.adzero

import java.io.*
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Version 2 streaming authenticated chunks, with an authenticated end marker. */
object BackupStream {
    val magic="ADZERO02".toByteArray(Charsets.US_ASCII)
    val legacyMagic="ADZERO01".toByteArray(Charsets.US_ASCII)
    private const val CHUNK=65536
    const val MAX_PLAIN=256_000_000L
    fun key(password:CharArray,salt:ByteArray):SecretKeySpec{val spec=PBEKeySpec(password,salt,310000,256);return try{SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded,"AES")}finally{spec.clearPassword()}}
    /** Old releases trimmed passwords; try that exact legacy normalization only for v1 files. */
    fun decryptLegacy(password:CharArray,rest:ByteArray):ByteArray{require(rest.size in 44..63_999_992);fun decode(pass:CharArray):ByteArray{val c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,key(pass,rest.copyOfRange(0,16)),GCMParameterSpec(128,rest.copyOfRange(16,28)));c.updateAAD(legacyMagic);return c.doFinal(rest.copyOfRange(28,rest.size))};try{return decode(password)}catch(e:javax.crypto.AEADBadTagException){var start=0;var end=password.size;while(start<end&&password[start].isWhitespace())start++;while(end>start&&password[end-1].isWhitespace())end--;if(start==0&&end==password.size)throw e;val trimmed=password.copyOfRange(start,end);return try{decode(trimmed)}finally{trimmed.fill('\u0000')}}}
    private fun intBytes(value:Int)=byteArrayOf((value ushr 24).toByte(),(value ushr 16).toByte(),(value ushr 8).toByte(),value.toByte())
    private fun cipher(mode:Int,key:SecretKeySpec,header:ByteArray,index:Int,len:Int):Cipher{val prefix=header.copyOfRange(24,32);val ctr=intBytes(index);return Cipher.getInstance("AES/GCM/NoPadding").apply{init(mode,key,GCMParameterSpec(128,prefix+ctr));updateAAD(header);updateAAD(ctr);updateAAD(intBytes(len))}}
    class Writer(output:OutputStream,password:CharArray):OutputStream(){
        private val out=DataOutputStream(BufferedOutputStream(output));private val header=magic+ByteArray(24).also{SecureRandom().nextBytes(it)};private val key=key(password,header.copyOfRange(8,24));private val buffer=ByteArray(CHUNK);private var used=0;private var index=0;private var count=0L;private var closed=false
        init{out.write(header)}
        private fun emit(len:Int){check(index<Int.MAX_VALUE);val bytes=cipher(Cipher.ENCRYPT_MODE,key,header,index++,len).doFinal(buffer,0,len);out.writeInt(len);out.write(bytes);used=0}
        override fun write(b:Int){val x=byteArrayOf(b.toByte());write(x,0,1)}
        override fun write(b:ByteArray,off:Int,len:Int){check(!closed);require(off>=0&&len>=0&&off<=b.size-len);count+=len;require(count<=MAX_PLAIN){"Backup exceeds 256 MB"};var p=off;var n=len;while(n>0){val copy=minOf(n,CHUNK-used);b.copyInto(buffer,used,p,p+copy);used+=copy;p+=copy;n-=copy;if(used==CHUNK)emit(used)}}
        override fun flush(){out.flush()}
        override fun close(){if(closed)return;closed=true;try{if(used>0)emit(used);emit(0);out.flush()}finally{buffer.fill(0);out.close()}}
    }
    class Reader(input:InputStream,password:CharArray,first:ByteArray=ByteArray(0)):InputStream(){
        private val inp=DataInputStream(BufferedInputStream(input));private val header=ByteArray(32);private val key:SecretKeySpec;private var index=0;private var count=0L;private var plain=byteArrayOf();private var position=0;private var ended=false
        init{require(first.size<=8);first.copyInto(header);inp.readFully(header,first.size,32-first.size);require(header.copyOfRange(0,8).contentEquals(magic)){"Not an AdZero 1.0.2 backup"};key=key(password,header.copyOfRange(8,24))}
        private fun next():Boolean{if(ended)return false;val len=inp.readInt();require(len in 0..CHUNK){"Invalid backup chunk"};count+=len;require(count<=MAX_PLAIN){"Backup exceeds 256 MB"};check(index<Int.MAX_VALUE);val enc=ByteArray(len+16);inp.readFully(enc);val data=cipher(Cipher.DECRYPT_MODE,key,header,index++,len).doFinal(enc);require(data.size==len);plain.fill(0);plain=data;position=0;if(len==0){require(inp.read()==-1){"Unexpected data after backup end"};ended=true;return false};return true}
        override fun read():Int{if(position>=plain.size&&!next())return -1;return plain[position++].toInt() and 255}
        override fun read(b:ByteArray,off:Int,len:Int):Int{require(off>=0&&len>=0&&off<=b.size-len);if(len==0)return 0;if(position>=plain.size&&!next())return -1;val n=minOf(len,plain.size-position);plain.copyInto(b,off,position,position+n);position+=n;return n}
        fun verifyEnd(){val b=ByteArray(8192);while(read(b)!=-1){};check(ended)}
        override fun close(){plain.fill(0);inp.close()}
    }
}
