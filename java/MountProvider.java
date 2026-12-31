package com.dsh.nascache;
import android.content.*;
import android.os.*;
import android.net.*;
import android.database.Cursor;
import java.io.*;
import org.json.JSONObject;

public class MountProvider extends ContentProvider {
 public boolean onCreate(){Portable208.context=getContext().getApplicationContext();return true;}
 public Cursor query(Uri u,String[] p,String s,String[] a,String o){return null;}
 public String getType(Uri u){return null;}
 public Uri insert(Uri u,ContentValues v){return null;}
 public int delete(Uri u,String s,String[] a){return 0;}
 public int update(Uri u,ContentValues v,String s,String[] a){return 0;}
 static LocalSocket connect(String name)throws IOException{
  LocalSocket s=new LocalSocket();
  try{
   s.connect(new LocalSocketAddress("com.dsh.nascache.portable."+name,LocalSocketAddress.Namespace.ABSTRACT));
   if(s.getPeerCredentials().getUid()!=0)throw new IOException();
   s.setSoTimeout(60000);return s;
  }catch(IOException|RuntimeException e){s.close();throw e;}
 }
 static int command(Hub h,int op,String path)throws Exception{
  try(LocalSocket s=connect("refresh200")){
   DataOutputStream o=new DataOutputStream(s.getOutputStream());
   o.writeBytes(Plan200.key(h.id));o.writeByte(op);
   if(op==7)o.write(java.security.MessageDigest.getInstance("SHA-256").digest(path.getBytes("UTF-8")));
   o.flush();return s.getInputStream().read();
  }
 }
 static volatile String phase="IDLE";
 // The broadcast carries no connection data. The authenticated socket supplies
 // the configuration fingerprint before the app sends the stored profile.
 public static final class Start212 extends BroadcastReceiver {
  public void onReceive(Context c, Intent i){
   if(i==null||!"com.dsh.nascache.portable.MOUNT".equals(i.getAction()))return;
   phase="WAKE";
   final PendingResult pending=goAsync();
   new Thread(()->{try{deliver(c.getApplicationContext(),null);}finally{pending.finish();}},"mount-ready").start();
  }
 }
 public Bundle call(String method,String arg,Bundle extras){
  if("check215".equals(method)||"resume215".equals(method)){
   if(Binder.getCallingUid()!=android.os.Process.myUid())throw new SecurityException();
   Bundle result=new Bundle();
   try{
    if(extras==null||arg==null||!arg.matches("[a-f0-9]{64}"))return result;
    Hub h=Hub.stored(getContext());
    // A saved native connection may be brought up alongside LAN. The LAN
    // mount stays untouched until a separate user-confirmed identity check.
    if(h!=null&&h.id.startsWith("lan-")&&!Transfer.running&&!Portable208.changing&&
       ("WanMa-"+Plan200.key(h.id)).equals(Mounted.current())&&Mounted.current().equals(extras.getString("mount"))&&
       !h.login.host.equals(extras.getString("address",""))&&Route217.running(h)){
       result.putBoolean("ready",true);return result;
    }
    if(h==null||!h.id.matches("vpn-206-[a-f0-9]{64}-[a-f0-9]{32}(~[a-f0-9]{64})?")||
       !h.id.startsWith("vpn-206-"+arg+"-")||h.login.port!=445||Transfer.running)return result;
    String expected="WanMa-"+Plan200.key(h.id);
    if(!expected.equals(extras.getString("mount"))||!expected.equals(Mounted.current()))return result;
    String address=extras.getString("address","");
    if(!address.isEmpty()&&!address.equals(h.login.host))return result;
    if("resume215".equals(method)&&(address.isEmpty()||command(h,10,null)!=0))return result;
    result.putBoolean("ready",expected.equals(Mounted.current()));
   }catch(Exception unavailable){return Bundle.EMPTY;}
   return result;
  }
  if(Binder.getCallingUid()!=0||!"mount".equals(method)||arg==null||!arg.matches("[a-f0-9]{64}"))throw new SecurityException();
  long token=Binder.clearCallingIdentity();
  try{return deliver(getContext(),arg);}finally{Binder.restoreCallingIdentity(token);}
 }
 static Bundle deliver(Context c,String arg){
  try(LocalSocket s=connect("start200")){
   phase="PEER";
   if(arg==null){
    byte[] k=new byte[64];new DataInputStream(s.getInputStream()).readFully(k);
    arg=new String(k,"US-ASCII");
   }
   phase="PROFILE";
   Hub h=Hub.stored(c);
   if(h==null||!arg.equals(Plan200.key(h.id))||!Plan200.part(h.login.share)||!Plan200.folder(h.base))return Bundle.EMPTY;
   phase="TUNNEL";
   if(h.id.startsWith("vpn-")&&(h.login.port!=445||!Tunnel200.matches(c,h.id,h.login.host)))return Bundle.EMPTY;
   int i=h.user.indexOf('\\');
   JSONObject j=new JSONObject().put("Key",arg).put("VPN",h.id.startsWith("vpn-")).put("Host",h.login.host).put("Port",h.login.port)
    .put("Share",h.login.share).put("Folder",h.base).put("User",h.user.substring(i+1))
    .put("Domain",i<0?"":h.user.substring(0,i)).put("Password",h.pass);
   s.getOutputStream().write(j.toString().getBytes("UTF-8"));s.shutdownOutput();phase="SENT";
  }catch(Exception ignored){phase="BLOCKED";}
  return Bundle.EMPTY;
 }
}
