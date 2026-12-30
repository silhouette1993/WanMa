package com.dsh.nascache;
import android.content.Context;
import android.system.*;
import android.util.AtomicFile;
import java.io.*;
import java.nio.channels.*;
import java.util.*;

final class Maintenance implements Closeable {
 private static final java.util.concurrent.atomic.AtomicLong generation=new java.util.concurrent.atomic.AtomicLong();
 static long ticket(){return generation.get();}
 static void ensureCurrent(long id)throws IOException{if(id!=ticket())throw new IOException("清理请求已经撤销");}
 private final RandomAccessFile fd;
 private final FileLock lock;
 Maintenance(Context c)throws IOException {
  fd=new RandomAccessFile(new File(c.getFilesDir(),"cache-maint-v1.lock"),"rw");
  try{
   lock=fd.getChannel().tryLock();
   if(lock==null)throw new IOException();
   if((Os.fstat(fd.getFD()).st_mode&07777)!=0600)Os.fchmod(fd.getFD(),0600);
  }catch(Exception ex){fd.close();throw new IOException("正在核验缓存，稍后再试");}
 }
 public void close(){try{lock.release();}catch(IOException ignored){}try{fd.close();}catch(IOException ignored){}}
 static AtomicFile request(Context c){return new AtomicFile(new File(c.getFilesDir(),"cache-maint-v1.bin"));}
 static byte[] encode(List<LocalCache.Item> rows)throws IOException {return encode(rows,false);}
 static byte[] encode(List<LocalCache.Item> rows,boolean clean)throws IOException {return encode(rows,clean,false);}
 static byte[] encode(List<LocalCache.Item> rows,boolean clean,boolean live)throws IOException {
  if(rows.isEmpty()||rows.size()>2048)throw new IOException();
  ByteArrayOutputStream raw=new ByteArrayOutputStream();
  Set<String> seen=new HashSet<>();
  try(DataOutputStream out=new DataOutputStream(raw)){
   String instance=LocalCache.instance(rows.get(0));
   if(clean){out.writeInt(0x4E434D33);out.writeUTF(instance);}
   else {if(!"nas".equals(instance))throw new IOException();out.writeInt(0x4E434D31);}out.writeLong(System.currentTimeMillis());out.writeInt(rows.size());
   for(LocalCache.Item item:rows){
    String path=LegacyRemoval.checked(item,instance,live);
    Selection.path(path,live);
    StructStat s;
    try{s=Os.lstat(item.file.getAbsolutePath());}catch(ErrnoException denied){throw new IOException();}
    if(!OsConstants.S_ISREG(s.st_mode)||s.st_nlink!=1||s.st_uid!=0||s.st_size!=item.size||
       !seen.add(path.toLowerCase(Locale.ROOT))||!seen.add(":"+s.st_dev+"/"+s.st_ino))throw new IOException();
    out.writeUTF(path);
    for(long n:new long[]{s.st_dev,s.st_ino,s.st_size,s.st_mtime,s.st_ctime,s.st_mtim.tv_nsec,s.st_ctim.tv_nsec})out.writeLong(n);
    if(out.size()>Selection.MAX)throw new IOException();
   }
  }
  return raw.toByteArray();
 }
 static AtomicFile approved(Context c){return new AtomicFile(new File(c.getFilesDir(),"cache-maint-v3.bin"));}
 static void revoke(Context c)throws IOException{
  generation.incrementAndGet();
  for(AtomicFile f:new AtomicFile[]{approved(c),new AtomicFile(new File(c.getFilesDir(),"cache-maint-v2.bin"))}){
  f.delete();
  if(f.getBaseFile().exists()||new File(f.getBaseFile()+".bak").exists()||new File(f.getBaseFile()+".new").exists())
   throw new IOException("旧清理清单未能撤销，请勿运行维护");}
 }
 static void stage(Context c,List<LocalCache.Item> rows)throws IOException {stage(c,rows,false);}
 static void stage(Context c,List<LocalCache.Item> rows,boolean clean)throws IOException {
  if(clean)revoke(c);
  byte[] payload=clean?encode(rows,true,false):prepare(rows,false);
  publish(c,payload,clean);
 }
 static byte[] prepare(List<LocalCache.Item> rows,boolean clean)throws IOException {
  if(!clean&&!rows.isEmpty()&&LocalCache.FAST.equals(LocalCache.instance(rows.get(0))))return null;
  return encode(rows,clean,clean);
 }
 static void publish(Context c,byte[] data,boolean clean)throws IOException {
  AtomicFile file=clean?approved(c):request(c);
  if(clean)revoke(c);else file.delete();
  if(data==null){if(clean)throw new IOException();return;}
  FileOutputStream out=file.startWrite();
  try{
   Os.fchmod(out.getFD(),0600);out.write(data);out.getFD().sync();
  }catch(Exception ex){file.failWrite(out);throw new IOException();}
  file.finishWrite(out);
  try{if(!Arrays.equals(data,file.readFully()))throw new IOException();}
  catch(IOException ex){if(clean)revoke(c);throw ex;}
 }
}
