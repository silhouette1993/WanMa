package com.dsh.nascache;
import android.app.*;
import android.content.*;
import android.net.LocalSocket;
import android.system.StructStat;
import android.view.Display;
import android.widget.Toast;
import java.io.*;
import java.util.List;
import java.nio.charset.StandardCharsets;

final class Portable208 {
 static void position(java.io.PrintWriter out,String key,android.view.View v){
  android.graphics.Rect r=new android.graphics.Rect();
  if(v==null||!v.isShown()||!v.isEnabled()||!v.getGlobalVisibleRect(r)||r.height()<36)return;
  out.println(key+"_BUTTON="+r.centerX()+","+r.centerY());
 }
 static volatile boolean changing;
 static volatile Context context;
 static void guard(Transfer.Login login)throws IOException{
  Hub h=Hub.current;
  if(h!=null&&h.login==login&&h.id.startsWith("vpn-")&&(context==null||!Tunnel200.matches(context,h.id,h.login.host)))throw new IOException();
 }
 static void setup(Activity owner){show(owner,false);}
 static void refresh(Activity owner){show(owner,true);}
 static void link(Activity owner){
  if(!Tunnel200.NATIVE){try{Tunnel200.open(owner);}catch(Exception e){Toast.makeText(owner,"请先安装官方远程连接客户端",Toast.LENGTH_SHORT).show();}return;}
  try{open(owner,new Intent().setClassName(owner,"com.dsh.nascache.Settings111"));}
  catch(RuntimeException e){Toast.makeText(owner,"连接页无法打开，请返回后重试",Toast.LENGTH_SHORT).show();}
 }
 static void show(Activity a,boolean refresh){
  open(a,new Intent(a,Setup200.class).putExtra("refresh208",refresh));
 }
 static void open(Activity a,Intent i){
  if(a.isFinishing()||a.isDestroyed())return;
  i.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
  Display d=Entry204.controls(a);
  if(d!=null)try{
   Intent launch=new Intent(i).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_NO_ANIMATION);
   a.startActivity(launch,ActivityOptions.makeBasic().setLaunchDisplayId(d.getDisplayId()).toBundle());return;
  }
  catch(RuntimeException ignored){}
  a.startActivity(i);
 }
 static File cacheRoot(){
  try{return new File("/data/local","wanma-cache-"+Plan200.key(Hub.current.id));}
  catch(Exception noProfile){return new File("/dev/null/no-profile");}
 }
 static void stamp(DataOutputStream out,StructStat st)throws IOException{
  for(long n:new long[]{st.st_dev,st.st_ino,st.st_size,st.st_mtime,st.st_ctime,st.st_mtim.tv_nsec,st.st_ctim.tv_nsec})out.writeLong(n);
 }
 static int cache(Context c, Hub h, LocalCache.Item row)throws IOException{
  if(!MountAccess.consistent(c,h))throw new IOException();
  try(LocalSocket s=MountProvider.connect("refresh200")){
   DataOutputStream out=new DataOutputStream(s.getOutputStream());
   try{out.writeBytes(Plan200.key(h.id));}catch(Exception e){throw new IOException();}
   if(row==null)out.writeByte(8);
   else{
    LocalCache.stable(row);
    Selection.path(row.relativePath,true);
    byte[] bytes=row.relativePath.getBytes(StandardCharsets.UTF_8);
    if(row.proof==null||bytes.length>3800||Hub.current!=h)throw new IOException();
    out.writeByte(9);out.writeInt(bytes.length);out.write(bytes);
    stamp(out,row.proof.data);stamp(out,row.proof.meta);
   }
   out.flush();return new DataInputStream(s.getInputStream()).readInt();
  }
 }
 static int grant(Context c)throws IOException{return cache(c,Hub.current,null);}
 static int evict(Context c,List<LocalCache.Item> items)throws IOException{
  Hub session=Hub.current;
  int done=0;
  for(LocalCache.Item i:items){
   int n=cache(c,session,i);
   if(n!=1)return done>0?done:n<0?n:-3;
   done++;
  }
  return done;
 }
}
final class MountAccess {
 static boolean consistent(Context c,Hub h){
  if(h==null||Hub.current!=h)return false;
  try{return Mounted.current().equals("WanMa-"+Plan200.key(h.id))&&Hub.current==h;}
  catch(Exception e){return false;}
 }
}
