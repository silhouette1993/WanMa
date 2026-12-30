package com.dsh.nascache;
import android.content.*;
import android.provider.DocumentsContract;
import android.security.keystore.*;
import android.util.Base64;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import java.io.*;
import java.security.KeyStore;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.locks.ReentrantLock;
final class Hub {
 static final String AUTH="com.dsh.nascache.portable.documents",KEY="duo.connection.v1";
 static final ReentrantLock TASK_LOCK=new ReentrantLock();
 final String address,user,pass,id,base;final boolean remember;
 final Transfer.Login login;
 static volatile Hub current;
 static final class ConfigSnapshot {
  final String profile,vpn,lan;final boolean hasVpn,hasLan;
  ConfigSnapshot(String profile,String vpn,String lan,boolean hasVpn,boolean hasLan){
   this.profile=profile==null?"":profile;this.vpn=vpn==null?"":vpn;this.lan=lan==null?"":lan;
   this.hasVpn=hasVpn;this.hasLan=hasLan;
  }
  @Override public boolean equals(Object o){
   if(this==o)return true;
   if(!(o instanceof ConfigSnapshot))return false;
   ConfigSnapshot s=(ConfigSnapshot)o;
   return hasVpn==s.hasVpn&&hasLan==s.hasLan&&profile.equals(s.profile)&&vpn.equals(s.vpn)&&lan.equals(s.lan);
  }
  @Override public int hashCode(){return Objects.hash(profile,vpn,lan,hasVpn,hasLan);}
 }
 Hub(String addr,String u,String p,String token,boolean save)throws IOException{
  NetShare.Address a=NetShare.parse(addr);base=a.path;login=new Transfer.Login(a,u,p);
  address=addr;user=u;pass=p;id=token;remember=save;
 }
 String remote(String path){return base.isEmpty()?path:path.isEmpty()?base:base+"/"+path;}
 static SharedPreferences prefs(Context c){return c.getSharedPreferences("library",0);}
 static SecretKey key(boolean create)throws Exception{
  KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
  if(ks.containsAlias(KEY))return (SecretKey)ks.getKey(KEY,null);
  if(!create)throw new IOException();
  KeyGenerator g=KeyGenerator.getInstance("AES","AndroidKeyStore");
  g.init(new KeyGenParameterSpec.Builder(KEY,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
    .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
  return g.generateKey();
 }
 static synchronized Hub get(Context c){
  if(current!=null)return current;
  try{
   SharedPreferences p=prefs(c);String v=p.getString("profile","");
   if(v.isEmpty())return null;
   String[] pair=v.split(":");Cipher ci=Cipher.getInstance("AES/GCM/NoPadding");
   ci.init(Cipher.DECRYPT_MODE,key(false),new GCMParameterSpec(128,Base64.decode(pair[0],0)));
   DataInputStream in=new DataInputStream(new ByteArrayInputStream(ci.doFinal(Base64.decode(pair[1],0))));
   current=new Hub(in.readUTF(),in.readUTF(),in.readUTF(),in.readUTF(),true);
  }catch(Exception e){return null;}
  return current;
 }
 static synchronized Hub stored(Context c)throws Exception{
  String v=prefs(c).getString("profile","");
  if(v.isEmpty())return null;
  String[] pair=v.split(":");
  if(pair.length!=2)throw new IOException("已保存连接无法读取");
  Cipher ci=Cipher.getInstance("AES/GCM/NoPadding");
  ci.init(Cipher.DECRYPT_MODE,key(false),new GCMParameterSpec(128,Base64.decode(pair[0],0)));
  DataInputStream in=new DataInputStream(new ByteArrayInputStream(ci.doFinal(Base64.decode(pair[1],0))));
  return new Hub(in.readUTF(),in.readUTF(),in.readUTF(),in.readUTF(),true);
 }
 static Hub make(Context c,String a,String u,String p,boolean save)throws IOException{
  Hub old=get(c);
  String token=old!=null&&old.address.equals(a)&&old.user.equals(u)?old.id:UUID.randomUUID().toString();
  return new Hub(a,u,p,token,save);
 }
 static synchronized String encodeProfile(Context c,Hub h)throws Exception{
  String value="";
  if(h!=null&&h.remember){
   Cipher ci=Cipher.getInstance("AES/GCM/NoPadding");ci.init(Cipher.ENCRYPT_MODE,key(true));
   ByteArrayOutputStream bytes=new ByteArrayOutputStream();DataOutputStream out=new DataOutputStream(bytes);
   for(String s:new String[]{h.address,h.user,h.pass,h.id})out.writeUTF(s);
   value=Base64.encodeToString(ci.getIV(),2)+":"+Base64.encodeToString(ci.doFinal(bytes.toByteArray()),2);
  }
  return value;
 }
 static synchronized void commitProfile(Context c,String value)throws IOException{
  if(!prefs(c).edit().putString("profile",value).commit())throw new IOException("无法保存连接");
 }
 static synchronized void install(Context c,Hub h){
  current=h;NasProvider.reset();
  c.getContentResolver().notifyChange(DocumentsContract.buildRootsUri(AUTH),null);
 }
 static synchronized ConfigSnapshot snapshotConfig(Context c){
  SharedPreferences p=prefs(c);
  return new ConfigSnapshot(p.getString("profile",""),p.getString("vpn",""),p.getString("lan",""),
    p.contains("vpn"),p.contains("lan"));
 }
 static synchronized void writeConfig(Context c,ConfigSnapshot s)throws IOException{
  SharedPreferences.Editor e=prefs(c).edit().putString("profile",s.profile);
  if(s.hasVpn)e.putString("vpn",s.vpn);else e.remove("vpn");
  if(s.hasLan)e.putString("lan",s.lan);else e.remove("lan");
  if(!e.commit())throw new IOException("无法保存连接");
 }
 static synchronized boolean profileMatches(Context c,Hub expected,String host,int port)throws Exception{
  if(expected==null||!expected.login.host.equals(host)||expected.login.port!=port)return false;
  String raw=prefs(c).getString("profile","");
  if(!expected.remember)return raw.isEmpty();
  Hub saved=stored(c);
  return saved!=null&&saved.address.equals(expected.address)&&saved.user.equals(expected.user)
    &&saved.login.host.equals(host)&&saved.login.port==port;
 }
 static synchronized void set(Context c,Hub h)throws Exception{
  commitProfile(c,encodeProfile(c,h));
  install(c,h);
 }
}
