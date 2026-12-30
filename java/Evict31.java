package com.dsh.nascache;

import android.content.Context;
import java.io.*;
import java.util.*;

/** One fresh local request. Never publish, enqueue, reconnect or retry. */
final class Evict31 {
 private Evict31(){}
 static final int UNAVAILABLE=-4,INVALID=-5,UNKNOWN=-3;
 static volatile String last="本次打开应用后尚未请求清理";
 interface Commit { void check()throws IOException; }
 static int grant(Context c){
  try{
   Hub profile=Hub.current;
   if(profile==null||c==null||android.os.Process.myUid()!=c.getApplicationInfo().uid)return INVALID;
   int count=0;
   if(MountAccess.consistent(c,profile)&&profile==Hub.current)count=Portable208.grant(c);
   return profile==Hub.current&&LocalCache.root().canRead()?count:UNAVAILABLE;
  }catch(IOException|RuntimeException e){return UNAVAILABLE;}
 }
 static String describe(int code,int total){
  switch(code){
   case UNAVAILABLE:return "当前挂载未提供可信清理服务，未执行。请确认本次开机已运行新版 nas.sh。";
   case INVALID:return "清理已撤销或缓存发生变化，未执行。";
   case -1:return "挂载服务拒绝本批清理，未执行。";
   case -2:return "缓存正在使用，未执行。";
   case UNKNOWN:return "清理结果未确认，可能已部分完成。请刷新核对，系统不会重试。";
   default:return code==total?"已清理 "+total+" 项本机缓存。":
     "已清理 "+code+" / "+total+" 项本机缓存。请刷新核对剩余项，系统不会重试。";
  }
 }
 static boolean same(byte[] start,byte[] end){
  if(start==null||end==null||start.length!=end.length)return false;
  int stamp=6+LocalCache.FAST.length(); // NCM3 magic + ASCII writeUTF(instance)
  if(start.length<=stamp+12)return false;
  for(int i=0;i<start.length;i++)if((i<stamp||i>=stamp+8)&&start[i]!=end[i])return false;
  return true;
 }
 static void target(Context c)throws IOException{
  Hub profile=Hub.current;
  if(profile==null||c==null||android.os.Process.myUid()!=c.getApplicationInfo().uid||
     !MountAccess.consistent(c,profile)||profile!=Hub.current)throw new IOException(LocalCache.CHANGED);
  LocalCache.root();
 }
 // The caller holds Maintenance. Recheck proof and initial identity before the single submission.
 static String submit(Context c,List<LocalCache.Item> rows,byte[] body,long ticket,Commit commit){
  int result;
  boolean sent=false;
  List<LocalCache.Item> items=Collections.emptyList();
  try{
   Hub profile=Hub.current;
   target(c);Maintenance.ensureCurrent(ticket);
   if(rows==null||rows.isEmpty()||rows.size()>Selection.LIMIT||commit==null)throw new IOException();
   items=Collections.unmodifiableList(new ArrayList<>(rows));
   for(LocalCache.Item item:items){
    if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
    LocalCache.revalidate(item);
   }
   if(!same(body,Maintenance.encode(items,true,true)))throw new IOException();
   target(c);Maintenance.ensureCurrent(ticket);
   if(profile!=Hub.current||Thread.currentThread().isInterrupted())throw new IOException();
   commit.check();
   sent=true;
   result=Portable208.evict(c,items);
   if(result<UNAVAILABLE||result>items.size())result=UNKNOWN;
   if(result>0&&profile==Hub.current)try{CleanupList.change(c,items.subList(0,result),false);}catch(RuntimeException ignored){}
  }catch(IOException|RuntimeException stale){result=sent?UNKNOWN:INVALID;}
  return last=describe(result,items.size());
 }
}
