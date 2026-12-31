package com.dsh.nascache;
import java.io.*;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;

final class Plan200 {
 static String hash(InputStream in)throws Exception{
  MessageDigest md=MessageDigest.getInstance("SHA-256");
  byte[] buf=new byte[65536];
  for(int n;(n=in.read(buf))!=-1;)md.update(buf,0,n);
  StringBuilder b=new StringBuilder();
  for(byte v:md.digest())b.append(Integer.toHexString(256+(v&255)).substring(1));
  return b.toString();
 }
 static String key(String id)throws Exception{
  if(id.matches("(?:vpn-206-[a-f0-9]{64}-[a-f0-9]{32}|lan-[a-f0-9-]{36})~[a-f0-9]{64}"))return id.substring(id.length()-64);
  return hash(new ByteArrayInputStream(id.getBytes(StandardCharsets.UTF_8)));
 }
 static String render(String template,int uid,String profile,String apk,String tool,boolean x86)throws IOException{
  return render(template,uid,profile,apk,tool,x86,false);
 }
 static String render(String template,int uid,String profile,String apk,String tool,boolean x86,boolean bridge)throws IOException{
  if(bridge&&!x86)throw new IOException();
  if(uid<10000||uid>19999||!template.startsWith("#!/system/bin/sh\n"))throw new IOException();
  for(String v:new String[]{profile,apk,tool})if(v==null||!v.matches("[0-9a-f]{64}"))throw new IOException();
  String result=template.replace("@ABI@",x86?"x86_64":"arm64-v8a").replace("@LIB@",bridge?"arm64":x86?"x86_64":"arm64").replace("libydmount.so",bridge?"libydemu.so":"libydmount.so").replace("@UID@",Integer.toString(uid)).replace("@PROFILE@",profile).replace("@APK@",apk).replace("@TOOL@",tool);
  if(result.contains("@")||result.contains("\r"))throw new IOException();
  return result;
 }
 static String payloadName(byte[] body)throws Exception{
  if(body.length<200||body.length>8192||body[body.length-1]!=10)throw new IOException();
  return hash(new ByteArrayInputStream(body));
 }
 static byte[] localEntry(String file,byte[] body)throws Exception{
  String expected=payloadName(body);
  String prefix="/data/user/0/com.dsh.nascache.portable/files/";
  if(!(prefix+expected).equals(file))throw new IOException();
  // Keep the whole launcher under 190 bytes. The private file is named
  // after the exact body digest, so a later export cannot change its meaning.
  String command="h="+expected+";s=$(cat "+prefix+"$h);printf \"%s\\n\" \"$s\"|sha256sum|grep -q ^$h&&printf \"%s\\n\" \"$s\"|sh\n";
  byte[] shortEntry=command.getBytes(StandardCharsets.US_ASCII);
  if(shortEntry.length>189)throw new IOException();
  return shortEntry;
 }
 static boolean part(String s){
  return s!=null&&!s.isEmpty()&&s.equals(s.trim())&&!s.equals(".")&&!s.equals("..")&&!s.matches("(?s).*[\\p{Cntrl}/\\\\:].*");
 }
 static boolean folder(String s){
  if(s==null)return false;
  for(String p:s.split("/",-1))if(!part(p))return false;
  return true;
 }
}