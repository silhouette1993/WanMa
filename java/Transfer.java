package com.dsh.nascache;
import android.app.*;
import android.content.*;
import android.os.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

public final class Transfer extends Service {
 static final String CHANNEL="copy", STOP="com.dsh.nascache.portable.STOP";
 static final int ID=41;
 static volatile boolean running,stop,committed;
 static volatile long lastApproved=-1;
 static volatile String status="暂无传输";
 static volatile int percent,saved;static volatile String lastTree="",lastPlatform="";
 static volatile long revision;
 static volatile NetShare remote;
 static final class Job {
  final String name,platform,source;
  final LocalCache.Item item;LocalCache.Item review;boolean offline;
  final long size;
  final android.net.Uri mounted;Job(String n,String p,long z,LocalCache.Item f,String s,android.net.Uri m){mounted=m;name=n;platform=p;size=z;item=f;source=s;}
 }
 static final class Login {
  final String host,user,pass,share;final int port;
  Login(NetShare.Address a,String u,String p){host=a.host;port=a.port;share=a.share;user=u;pass=p;}
  NetShare open() throws IOException {
   Portable208.guard(this);int i=user.indexOf('\\');
   return new NetShare(host,port,share,i<0?user:user.substring(i+1),pass,i<0?"":user.substring(0,i));
  }
 }
 static final class Batch{
  final List<Job> jobs;final String tree;final Login login;
  final Hub session=Hub.current;
  final long approvalTicket;
  Batch(List<Job> j,String t,Login l,long token){approvalTicket=token;jobs=new ArrayList<>(j);tree=t;login=l;}
 }
 static volatile Batch pending;
 static synchronized boolean begin(Context c,List<Job> j,String tree,Login l){
  Hub.TASK_LOCK.lock();
  try{
   if(Portable208.changing||running||j.isEmpty())return false;
   long approvalTicket=-1;
   // Verification starts a new review even if no deletion was requested.
   for(Job job:j)if(job.offline||job.review!=null){
    try(Maintenance guard=new Maintenance(c)){Maintenance.revoke(c);approvalTicket=Maintenance.ticket();}
    catch(IOException|RuntimeException ex){status="无法确认撤销旧清单，请勿运行清理，保存未启动";return false;}
    break;
   }
   stop=false;committed=false;lastApproved=-1;running=true;status="等待开始";percent=0;pending=new Batch(j,tree,l,approvalTicket);
   try{c.startForegroundService(new Intent(c,Transfer.class));return true;}
   catch(RuntimeException e){running=false;pending=null;status="无法启动传输，请返回应用重试";return false;}
  }finally{Hub.TASK_LOCK.unlock();}
 }
 static synchronized void cancel(){
  if(committed)return;
  stop=true;
  NetShare s=remote;
  if(s!=null)new Thread(s::cancel).start();
 }
 public IBinder onBind(Intent i){return null;}
 NotificationManager nm;boolean active;long last;
 public void onCreate(){super.onCreate();nm=getSystemService(NotificationManager.class);
  nm.createNotificationChannel(new NotificationChannel(CHANNEL,"保存进度",NotificationManager.IMPORTANCE_LOW));}
 Notification note(){
  int flags=PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE;
  return new Notification.Builder(this,CHANNEL).setContentTitle("玩吗").setSmallIcon(android.R.drawable.stat_sys_download)
    .setContentText(status).setOngoing(true).setOnlyAlertOnce(true).setProgress(100,percent,false)
    .setContentIntent(PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),flags))
    .addAction(new Notification.Action.Builder(android.R.drawable.ic_delete,"取消",PendingIntent.getService(this,1,new Intent(this,Transfer.class).setAction(STOP),flags)).build()).build();
 }
 public int onStartCommand(Intent i,int flags,int id){
  if(i!=null&&STOP.equals(i.getAction())){cancel();if(!active)stopSelf();return START_NOT_STICKY;}
  if(active)return START_NOT_STICKY;
  Batch b=pending;pending=null;if(b==null){stopSelf();return START_NOT_STICKY;}
  active=true;startForeground(ID,note());new Thread(()->copy(b),"nas-copy").start();return START_NOT_STICKY;
 }
 void check()throws IOException{if(stop)throw new InterruptedIOException();}
 void progress(String prefix,long n,long total)throws IOException{
  check();percent=(int)Math.min(100,100.0*n/Math.max(1,total));status=prefix+"  ·  "+percent+"%";
  long now=SystemClock.elapsedRealtime();if(now-last>850){last=now;nm.notify(ID,note());}
 }
 void copy(Batch b){
  int ok=0;String error="";String platform=null;
  try(Maintenance guard=new Maintenance(this)){
   ArrayList<LocalCache.Item> verified=new ArrayList<>();
   byte[] start=null;
   boolean auto=!b.jobs.isEmpty();
   ArrayList<LocalCache.Item> requested=new ArrayList<>();
   for(Job j:b.jobs){
    auto&=Partial32.eligible(j,b.login);
    if(j.review!=null)requested.add(j.review);
   }
   if(auto)try{
    check();if(!MountAccess.consistent(this,b.session))throw new IOException();
    Maintenance.ensureCurrent(b.approvalTicket);
    Partial32.current(b.jobs,b.login);
    start=Maintenance.prepare(requested,true);
   }catch(IOException|RuntimeException invalid){start=null;}
   for(Job j:b.jobs){
    check();String label=(ok+1)+" / "+b.jobs.size()+"  "+j.name;
    progress(label,0,j.size);
    android.net.Uri published=Exports.write(this,b.tree,j.platform,j.name,j.size,()->stop,out->{
     check();
     if(((j.mounted!=null||j.item==null&&j.offline)&&!MountAccess.consistent(this,b.session))||(j.mounted!=null&&!Mounted.fast()))throw new IOException("挂载已变化，已停止补全");
     if(j.mounted!=null)return Mounted.read(this,j.mounted,j.size,out,n->progress(label,n,j.size));
     if(j.item==null){
      if(b.login==null)throw new IOException("请先连接共享");
      try(NetShare s=b.login.open()){
       remote=s;check();
       long n=s.download(j.source,out,j.size,(a,t)->{if(!stop)try{progress(label,a,t);}catch(IOException ignored){}});
       check();return n;
      }finally{remote=null;}
     }
     if(b.session==null||b.session!=Hub.current||!j.item.ready)throw new IOException();LocalCache.stable(j.item);
     long copied=LocalCache.copy(j.item,j.size,out,n->progress(label,n,j.size));
     check();return copied;
    });ok++;
    if(j.review!=null){
     check();status="正在回读校验 "+j.name;
     boolean compare=auto&&j.item==null&&start!=null;
     try(Partial32.CompareFile file=compare?Partial32.compareFile(j.review):null){
      Exports.verifyPublished(this,b.tree,published,()->stop,file==null?null:file.compare);
      if(compare&&(file==null||!file.matches()))start=null;
     }
     catch(IOException failure){throw new IOException("文件已保存，回读未通过，未加入清单");}
     check();verified.add(j.review);
    }
    platform=platform==null||platform.equals(j.platform)?j.platform:"";
   }
   if(!verified.isEmpty()&&verified.size()==b.jobs.size()){
    check();CleanupList.change(this,verified,true);
    try{
     check();
     if(auto){
      Maintenance.ensureCurrent(b.approvalTicket);
      Partial32.current(b.jobs,b.login);
      byte[] payload=Maintenance.prepare(verified,true);
      if(!Evict31.same(start,payload))throw new IOException();
      status="校验通过，正在请求清理本批缓存";
      error=Evict31.submit(this,verified,payload,b.approvalTicket,()->{
       synchronized(Transfer.class){
        check();if(b.session==null||b.session!=Hub.current)throw new IOException();
        Maintenance.ensureCurrent(b.approvalTicket);
        if(b.login!=null&&(Hub.current==null||Hub.current.login!=b.login))throw new IOException();
        committed=true;
       }
      });
      lastApproved=b.approvalTicket;
     }else{
      check();error="校验通过，已记住选择，未清理缓存";
     }
    }
    catch(IOException|RuntimeException unsupported){error=stop?"已取消，未提交清理":"回读通过，授权、缓存内容或文件身份未核实，保留整批缓存";}
   }
  }catch(Exception e){
   String message=e.getMessage();
   error=e instanceof IOException&&message!=null&&message.startsWith("文件已")?message:
      stop?"已取消":LocalCache.CHANGED.equals(message)?message:
      e instanceof SecurityException?"请重新选择保存目录":"未完成，请检查连接、空间及目录权限";
  }
  saved=ok;lastTree=b.tree;lastPlatform=platform==null?"":platform;String msg="已保存 "+ok+" / "+b.jobs.size()+" 项"+(error.isEmpty()?"":"  ·  "+error);
  new Handler(getMainLooper()).post(()->{
   Hub.TASK_LOCK.lock();
   try{status=msg;active=false;revision++;running=false;}
   finally{Hub.TASK_LOCK.unlock();}
   stopForeground(true);stopSelf();
  });
 }
 public void onDestroy(){if(active)cancel();super.onDestroy();}
}
