package com.dsh.nascache;
import android.content.*;
import android.net.LocalSocket;
import java.io.*;
import java.security.MessageDigest;
import java.util.List;
import java.util.UUID;
import org.json.JSONObject;

final class Route217 {
 static boolean remote(Hub h){return h.id.startsWith("vpn-")||h.id.startsWith("ext-");}
 static boolean privateIp(String host){
  String[] x=host.split("\\.",-1);
  if(x.length!=4)return false;
  for(String n:x)if(!n.matches("0|[1-9][0-9]{0,2}")||Integer.parseInt(n)>255)return false;
  return x[0].equals("10")||x[0].equals("192")&&x[1].equals("168")||x[0].equals("172")&&Integer.parseInt(x[1])>=16&&Integer.parseInt(x[1])<=31;
 }
 static String token(Context c,boolean remote){
  if(remote&&Tunnel200.NATIVE)return Tunnel200.profileId(c);
  return (remote?"ext-":"lan-")+UUID.randomUUID();
 }
 static int[] batch(Hub h,List<String> items,boolean prime,boolean lite)throws Exception{
  if(lite&&!prime)throw new IOException();
  if(items.isEmpty()||items.size()>512)throw new Path204.Problem("每次最多选择 512 个平台，请分批处理。");
  try(LocalSocket s=MountProvider.connect("refresh200")){
   DataOutputStream o=new DataOutputStream(s.getOutputStream());
   o.writeBytes(Plan200.key(h.id));if(prime)s.setSoTimeout(135000);o.writeByte(lite?16:prime?15:13);o.writeShort(items.size());
   MessageDigest hash=MessageDigest.getInstance("SHA-256");
   for(String n:items)o.write(hash.digest(n.getBytes("UTF-8")));
   o.flush();DataInputStream in=new DataInputStream(s.getInputStream());
   int completed=in.readUnsignedShort(),dirs=prime?in.readInt():0,files=prime?in.readInt():0;
   if(completed>items.size()||dirs<0||files<0||prime&&dirs<completed)throw new IOException();
   int skipped=lite?in.readInt():0;if(skipped<0)throw new IOException();
   return new int[]{completed,dirs,files,skipped};
  }
 }
 static void request(LocalSocket s,Hub from,Hub to)throws Exception{
  JSONObject j=new JSONObject().put("From",from.login.host).put("Port",from.login.port).put("VPN",from.id.startsWith("vpn-"));
  if(to!=null)j.put("To",to.login.host).put("Next",to.login.port).put("Bind",to.id.startsWith("vpn-"));
  byte[] data=j.toString().getBytes("UTF-8");
  DataOutputStream out=new DataOutputStream(s.getOutputStream());
  out.writeBytes(Plan200.key(from.id));out.writeByte(to==null?12:11);out.writeShort(data.length);out.write(data);out.flush();
 }
 static boolean running(Hub h)throws Exception{
  try(LocalSocket s=MountProvider.connect("refresh200")){
   s.setSoTimeout(4000);request(s,h,null);return s.getInputStream().read()==0;
  }
 }
 // The old script and cache are reusable only after the server and folder identity check.
 static void change(Context c,Hub old,String endpoint,boolean remote)throws Exception{
  String tag=token(c,remote);
  if(tag.isEmpty())throw new Path204.Problem("请先连好皎月连，再返回切换。");
  Hub next=new Hub(endpoint+"/"+old.login.share+"/"+old.base,old.user,old.pass,tag+"~"+Plan200.key(old.id),true);
  if(!privateIp(next.login.host)||!privateIp(old.login.host)||next.login.host.equals(old.login.host)
      ||!next.login.share.equals(old.login.share)||!next.base.equals(old.base)||remote&&(!Tunnel200.NATIVE||next.login.port!=445||!Tunnel200.matches(c,next.id,next.login.host)))
   throw new Path204.Problem("在线切换需要两个不同的内网 IP 和同一游戏文件夹。");
  if(!Hub.TASK_LOCK.tryLock())throw new Path204.Problem("有任务正在使用文件，请稍后切换。");
  try{
   Portable208.changing=true;
   synchronized(Hub.class){
    if(!MountAccess.consistent(c,old)||Transfer.running||NasProvider.reading()||!Hub.profileMatches(c,old,old.login.host,old.login.port))throw new IOException();
    String enc=Hub.encodeProfile(c,next),before=Hub.prefs(c).getString("profile","");
    boolean saved=false;
    try(LocalSocket s=MountProvider.connect("refresh200")){
     request(s,old,next);int result=s.getInputStream().read();
     if(result==25)throw new Path204.Problem("有游戏或文件仍在使用，请退出后再切换。");
     if(result==24)throw new Path204.Problem("未确认目标网络，请检查 Wi-Fi 或皎月连。原连接保留。");
     if(result!=1)throw new Path204.Problem("无法核对两端的硬盘和文件夹，请保持两边在线。原连接保留。");
     if(Transfer.running||NasProvider.reading()||!MountAccess.consistent(c,old))throw new IOException();
     saved=true;Hub.commitProfile(c,enc);
     s.getOutputStream().write(2);s.getOutputStream().flush();
     if(s.getInputStream().read()!=0)throw new IOException();
    }catch(Exception e){
     if(!saved)throw e;
     try{
      if(!running(next)){
       if(!running(old))throw new IOException();
       Hub.commitProfile(c,before);throw new Path204.Problem("切换未完成，已保留原连接。");
      }
     }catch(Path204.Problem ex){throw ex;}
     catch(Exception unknown){throw new Path204.Problem("无法确认当前地址，请先停止读写并重新检查。");}
    }
    Hub.install(c,next);
   }
  }finally{Portable208.changing=false;Hub.TASK_LOCK.unlock();}
 }
}
