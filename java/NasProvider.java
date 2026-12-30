package com.dsh.nascache;
import android.content.*;
import android.database.*;
import android.os.*;
import android.os.storage.StorageManager;
import android.provider.*;
import android.provider.DocumentsContract.*;
import android.system.*;
import android.webkit.MimeTypeMap;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

/** Only exposes the folder explicitly selected in the connection form. */
public final class NasProvider extends DocumentsProvider {
 static final String[] ROOT={Root.COLUMN_ROOT_ID,Root.COLUMN_DOCUMENT_ID,Root.COLUMN_TITLE,Root.COLUMN_FLAGS,Root.COLUMN_MIME_TYPES,Root.COLUMN_SUMMARY};
 static final String[] DOC={Document.COLUMN_DOCUMENT_ID,Document.COLUMN_DISPLAY_NAME,Document.COLUMN_MIME_TYPE,Document.COLUMN_SIZE,Document.COLUMN_FLAGS,Document.COLUMN_LAST_MODIFIED};
 static final AtomicLong reads=new AtomicLong(),bytes=new AtomicLong(),dirs=new AtomicLong();
 static final DirectReadGate DIRECT=new DirectReadGate();
 static final ConcurrentHashMap<String,Page> pages=new ConcurrentHashMap<>();
 static boolean reading(){return DIRECT.busy();}
 static void releaseDirect(DirectReadGate.Lease lease){
  Hub.TASK_LOCK.lock();
  try{lease.close();}finally{Hub.TASK_LOCK.unlock();}
 }
 static final class Page{
  final long time=SystemClock.elapsedRealtime(); final List<NetShare.Entry> items;
  Page(List<NetShare.Entry> e){items=e;}
 }
 static void reset(){pages.clear();reads.set(0);bytes.set(0);dirs.set(0);}
 public boolean onCreate(){return true;}
 static void add(MatrixCursor c,String[] names,Object... values){
  Object[] row=new Object[c.getColumnCount()];
  for(int i=0;i<names.length;i++){int k=c.getColumnIndex(names[i]);if(k>=0)row[k]=values[i];}
  c.addRow(row);
 }
 public Cursor queryRoots(String[] p){
  MatrixCursor c=new MatrixCursor(p==null?ROOT:p);Hub h=Hub.get(getContext());
  if(h!=null)add(c,ROOT,h.id,h.id+":","玩吗",Root.FLAG_SUPPORTS_IS_CHILD,"*/*","网络游戏库 · 只读");
  return c;
 }
 static String path(Hub h,String id)throws FileNotFoundException{
  if(h==null||id==null||!id.startsWith(h.id+":"))throw new FileNotFoundException();
  String s=id.substring(h.id.length()+1);
  if(!s.isEmpty())for(String n:s.split("/",-1))if(!sane(n))throw new FileNotFoundException();
  return s;
 }
 static boolean sane(String s){
  if(s.isEmpty()||s.equals(".")||s.endsWith(".")||s.endsWith(" "))return false;
  for(char c:s.toCharArray())if(Character.isISOControl(c)||"/\\:*?\"<>|".indexOf(c)>=0)return false;
  return true;
 }
 public boolean isChildDocument(String parent,String child){
  try{Hub h=Hub.get(getContext());String a=path(h,parent),b=path(h,child);
   return !b.isEmpty()&&(a.isEmpty()||b.startsWith(a+"/"));
  }catch(IOException e){return false;}
 }
 static String mime(String n){
  String type=MimeTypeMap.getSingleton().getMimeTypeFromExtension(n.substring(n.lastIndexOf('.')+1).toLowerCase(Locale.ROOT));
  return type==null?"application/octet-stream":type;
 }
 void entry(MatrixCursor c,String id,NetShare.Entry e){
  boolean dir=e==null||e.directory;
  add(c,DOC,id,e==null?"NAS 游戏库":e.name,dir?Document.MIME_TYPE_DIR:mime(e.name),dir?null:e.size,0,e==null?null:e.modified);
 }
 static List<NetShare.Entry> page(Hub h,String rel)throws FileNotFoundException{
  if(Hub.current!=h)throw new FileNotFoundException();String k=h.id+":"+rel;Page p=pages.get(k);
  if(p!=null&&SystemClock.elapsedRealtime()-p.time<45000)return p.items;
  try(NetShare s=h.login.open()){
   List<NetShare.Entry> items=s.list(h.remote(rel));
   if(Hub.current!=h)throw new IOException();
   if(pages.size()>=40)pages.clear();if(items.size()<=5000)pages.put(k,new Page(items));
   dirs.incrementAndGet();return items;
  }catch(Exception e){throw new FileNotFoundException("共享目录不可用，请检查 NAS 连接");}
 }
 public Cursor queryDocument(String id,String[] p)throws FileNotFoundException{
  Hub h=Hub.get(getContext());String rel=path(h,id);MatrixCursor c=new MatrixCursor(p==null?DOC:p);
  if(rel.isEmpty()){entry(c,id,null);return c;}
  int at=rel.lastIndexOf('/');String name=rel.substring(at+1);
  for(NetShare.Entry e:page(h,at<0?"":rel.substring(0,at)))if(e.name.equals(name)){entry(c,id,e);return c;}
  throw new FileNotFoundException();
 }
 public Cursor queryChildDocuments(String id,String[] p,String order)throws FileNotFoundException{
  Hub h=Hub.get(getContext());String rel=path(h,id);MatrixCursor c=new MatrixCursor(p==null?DOC:p);
  for(NetShare.Entry e:page(h,rel))if(sane(e.name))entry(c,id+(rel.isEmpty()?"":"/")+e.name,e);
  c.setNotificationUri(getContext().getContentResolver(),DocumentsContract.buildChildDocumentsUri(Hub.AUTH,id));return c;
 }
 static final class OpenPin{
  final Hub h;final String rel;final DirectReadGate.Lease lease;
  OpenPin(Context c,String id)throws FileNotFoundException{
   Hub hh=null;String rr=null;DirectReadGate.Lease ll=null;
   Hub.TASK_LOCK.lock();
   try{
    if(Portable208.changing)throw new FileNotFoundException();
    hh=Hub.get(c);rr=path(hh,id);
    if(rr.isEmpty())throw new FileNotFoundException();
    ll=DIRECT.enter();
   }finally{Hub.TASK_LOCK.unlock();}
   h=hh;rel=rr;lease=ll;
  }
 }
 public ParcelFileDescriptor openDocument(String id,String mode,CancellationSignal signal)throws FileNotFoundException{
  if(!"r".equals(mode))throw new FileNotFoundException("只读目录");
  OpenPin pin=new OpenPin(getContext(),id);
  DirectReadGate.Lease lease=pin.lease;
  NetShare s=null;NetShare.RemoteFile f=null;HandlerThread t=null;
  try{
   s=pin.h.login.open();final NetShare hold=s;
   if(signal!=null)signal.setOnCancelListener(hold::cancel);
   f=s.openRead(pin.h.remote(pin.rel));
   if(signal!=null)signal.throwIfCanceled();
   t=new HandlerThread("nas-rom");t.start();
   Proxy proxy=new Proxy(pin.h,s,f,t,getContext(),lease);
   return getContext().getSystemService(StorageManager.class).openProxyFileDescriptor(ParcelFileDescriptor.MODE_READ_ONLY,proxy,new Handler(t.getLooper()));
  }catch(Exception e){
   if(f!=null)try{f.close();}catch(Exception ignored){}
   if(s!=null)try{s.close();}catch(Exception ignored){}
   if(t!=null)try{t.quitSafely();}catch(Exception ignored){}
   releaseDirect(lease);
   throw new FileNotFoundException("当前文件无法读取");
  }finally{if(signal!=null)signal.setOnCancelListener(null);}
 }
 static final class Proxy extends ProxyFileDescriptorCallback{
  final Hub h;final NetShare s;final NetShare.RemoteFile f;final HandlerThread t;final DirectReadGate.Lease lease;
  final byte[] buffer=new byte[256*1024];long pos=-1;int valid;volatile boolean released;
  final StreamCache cache;
  Proxy(Hub h,NetShare s,NetShare.RemoteFile f,HandlerThread t,Context ctx,DirectReadGate.Lease lease){cache=new StreamCache(ctx);this.h=h;this.s=s;this.f=f;this.t=t;this.lease=lease;}
  public long onGetSize(){return f.size();}
  public int onRead(long at,int n,byte[] data)throws ErrnoException{
   if(released||Hub.current!=h)throw new ErrnoException("closed",OsConstants.EIO);if(at<0||n<0||n>data.length)throw new ErrnoException("read",OsConstants.EINVAL);
   if(at>=f.size()||n==0)return 0;
   int wanted=(int)Math.min(f.size()-at,n),copied=0;
   try{
    while(copied<wanted){
     if(Hub.current!=h)throw new IOException();
     long x=at+copied;
     if(pos<0||x<pos||x-pos>=valid){
      pos=-1;valid=0;
      int amount=(int)Math.min(f.size()-x,Math.max(n,Math.min(buffer.length,x==0?32768:buffer.length)));
      valid=cache.read(x,buffer);boolean hit=valid>0;if(!hit)valid=f.read(x,buffer,Math.min(amount,buffer.length));
      if(released||Hub.current!=h||valid<=0)throw new EOFException();pos=x;if(!hit){bytes.addAndGet(valid);reads.incrementAndGet();cache.write(x,buffer,valid);}
     }
     int off=(int)(x-pos),take=Math.min(valid-off,wanted-copied);
     System.arraycopy(buffer,off,data,copied,take);copied+=take;
    }if(released||Hub.current!=h)throw new IOException();return copied;
   }catch(Exception e){throw new ErrnoException("SMB read",OsConstants.EIO);}
  }
  public void onRelease(){
   released=true;pos=-1;valid=0;
   try{cache.close();}catch(Exception ignored){}
   try{f.close();}catch(Exception ignored){}
   try{s.close();}catch(Exception ignored){}
   try{t.quitSafely();}catch(Exception ignored){}
   releaseDirect(lease);
  }
 }
}


