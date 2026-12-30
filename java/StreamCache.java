package com.dsh.nascache;

import android.content.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import java.io.*;
import android.system.Os;

import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.CRC32;

// An open SMB handle owns its own ring. Never reuse stale data across ROM versions.
final class StreamCache implements Closeable {
 static final int BLOCK=262144, SLOTS=256;
 static final String KEY="streamTree", RECORDS="sessionCache";
 static final Set<String> active=new HashSet<>();
 static final AtomicInteger errors=new AtomicInteger();
 static final class Slot {long start,check;int size;}
 final Slot[] slots=new Slot[SLOTS];
 final Context c;
 final String tree;
 int head;
 Uri uri;
 ParcelFileDescriptor fd;
 FileDescriptor channel;
 boolean failed;
 StreamCache(Context ctx){c=ctx;tree=Hub.prefs(c).getString(KEY,"");}
 static Uri root(String tree)throws IOException{
  Uri u=Uri.parse(tree);
  if(!"content".equals(u.getScheme())||!"com.android.externalstorage.documents".equals(u.getAuthority())||!DocumentsContract.isTreeUri(u))throw new IOException();
  String id=DocumentsContract.getTreeDocumentId(u);
  if(id.toLowerCase(Locale.ROOT).matches("primary:(nas|wanma)(/.*)?")||id.endsWith(":"))throw new IOException();
  return DocumentsContract.buildDocumentUriUsingTree(u,id);
 }
 static SharedPreferences index(Context c){return c.getSharedPreferences(RECORDS,0);}
 static boolean matches(String tree,Uri u)throws IOException{
  Uri parent=root(tree);
  String id=DocumentsContract.getDocumentId(parent);
  String prefix=id+(id.endsWith(":")?"":"/");
  String file=DocumentsContract.getDocumentId(u);
  return file.startsWith(prefix)&&file.substring(prefix.length()).matches("YDCache-[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}[.]tmp")&&u.equals(DocumentsContract.buildDocumentUriUsingTree(parent,file));
 }
 void open()throws IOException{
  String name="YDCache-"+UUID.randomUUID()+".tmp";
  Uri parent=root(tree);
  Uri plan=DocumentsContract.buildDocumentUriUsingTree(parent,DocumentsContract.getDocumentId(parent)+"/"+name);
  String key=plan.toString();
  String marker=UUID.randomUUID().toString();
  // Persist the planned local document before its marker can reach the card.
  // Recovery still requires the exact URI and all 36 bytes of the marker.
  synchronized(active){
   if(!active.add(key))throw new IOException();
  }
  try{
   if(!index(c).edit().putString(key,marker+tree).commit())throw new IOException();
   Uri created=DocumentsContract.createDocument(c.getContentResolver(),parent,"application/octet-stream",name);
   if(!plan.equals(created)||!matches(tree,created))throw new IOException();
   uri=created;
   fd=c.getContentResolver().openFileDescriptor(uri,"rw");
   if(fd==null||fd.getStatSize()!=0)throw new IOException();
   channel=fd.getFileDescriptor();
   try{
    byte[] tag=marker.getBytes("UTF-8");for(int a=0;a<36;){int k=Os.pwrite(channel,tag,a,36-a,a);if(k<=0)throw new IOException();a+=k;}
   }catch(android.system.ErrnoException ex){throw new IOException(ex);}
  }catch(IOException|RuntimeException failure){
   synchronized(active){
    active.remove(key);
    // Never clean an unverified document or a provider-renamed sibling.
    index(c).edit().remove(key).apply();
   }
   throw failure;
  }
 }
 static boolean owned(Context c,Uri u)throws Exception{
  String record=index(c).getString(u.toString(),"");
  if(record.length()<=36||!matches(record.substring(36),u))return false;
  try(ParcelFileDescriptor f=c.getContentResolver().openFileDescriptor(u,"r")){
   if(f==null||f.getStatSize()<36||f.getStatSize()>36L+BLOCK*SLOTS)return false;
   byte[] b=new byte[36];
   for(int a=0;a<36;){int k=Os.pread(f.getFileDescriptor(),b,a,36-a,a);if(k<=0)return false;a+=k;}
   return record.substring(0,36).equals(new String(b,"UTF-8"));
  }
 }
 static long crc(byte[] b,int n){CRC32 z=new CRC32();z.update(b,0,n);return z.getValue();}
 synchronized int read(long x,byte[] b){
  if(failed||channel==null)return 0;
  try{
   for(int i=0;i<SLOTS;i++){
    Slot s=slots[i];if(s==null||x<s.start||x-s.start>=s.size)continue;
    for(int a=0;a<s.size;){int k=Os.pread(channel,b,a,s.size-a,36L+(long)i*BLOCK+a);if(k<=0)throw new IOException();a+=k;}
    if(crc(b,s.size)!=s.check)throw new IOException();
    int delta=(int)(x-s.start);System.arraycopy(b,delta,b,0,s.size-delta);return s.size-delta;
   }
  }catch(Exception e){disable();}
  return 0;
 }
 synchronized void write(long x,byte[] b,int n){
  if(failed||tree.isEmpty())return;
  try{
   if(channel==null)open();
   int i=head++&(SLOTS-1);slots[i]=null;
   for(int a=0;a<n;){int k=Os.pwrite(channel,b,a,n-a,36L+(long)i*BLOCK+a);if(k<=0)throw new IOException();a+=k;}
   Slot s=new Slot();s.start=x;s.size=n;s.check=crc(b,n);slots[i]=s;
  }catch(Exception e){disable();}
 }
 void disable(){errors.incrementAndGet();close();}
 public synchronized void close(){
  failed=true;
  if(fd!=null)try{fd.close();}catch(Exception ignored){}
  if(uri!=null)synchronized(active){
   String key=uri.toString();
   if(active.remove(key))try{if(owned(c,uri)&&DocumentsContract.deleteDocument(c.getContentResolver(),uri))index(c).edit().remove(key).apply();}catch(Exception ignored){}
  }
 }
 static int cleanup(Context c){
  int n=0;
  for(String key:index(c).getAll().keySet())synchronized(active){
   if(active.contains(key))continue;
   try{
    Uri u=Uri.parse(key);
    if(owned(c,u)&&DocumentsContract.deleteDocument(c.getContentResolver(),u)){index(c).edit().remove(key).apply();n++;}
   }catch(Exception ignored){}
  }
  return n;
 }
}
