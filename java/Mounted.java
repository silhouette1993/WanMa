package com.dsh.nascache;

import android.content.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import java.io.*;

final class Mounted {
 static final String KEY="legacySource",OWNER="legacyHubId",AUTH="com.android.externalstorage.documents";
 static final String BASE="primary:WanMa";
 static String source(BufferedReader r)throws IOException {
  String found="";
  for(String line;(line=r.readLine())!=null;){
   String[] parts=line.split(" ");
   if(parts.length<6||!"/storage/emulated/0/WanMa".equals(parts[4]))continue;
   if(!found.isEmpty()||!"/".equals(parts[3]))return "";
   int i=6;while(i<parts.length&&!parts[i].equals("-"))i++;
   if(i+3>=parts.length||!"fuse.rclone".equals(parts[i+1])||
      !parts[i+2].matches("WanMa-[0-9a-f]{64}"))return "";
   found=parts[i+2];
  }
  return found;
 }
 static String current(){
  try(BufferedReader r=new BufferedReader(new FileReader("/proc/self/mountinfo"))){return source(r);}
  catch(IOException|SecurityException ignored){return "";}
 }
 static boolean fast(){return MountAccess.consistent(null,Hub.current);}
 static boolean live(){return !current().isEmpty();}
 static String root(String share,String folder){
  return BASE;
 }
 static boolean valid(Uri tree,String expected){
  return tree!=null && BASE.equals(expected) && tree.equals(DocumentsContract.buildTreeDocumentUri(AUTH,BASE));
 }
 static boolean authorized(Context c,Hub h){
  return grant(c,h)!=null;
 }
 private static Uri grant(Context c,Hub h){
  if(h==null||!h.id.equals(Hub.prefs(c).getString(OWNER,"")))return null;
  String s=Hub.prefs(c).getString(KEY,"");if(s.isEmpty())return null;
  Uri tree=Uri.parse(s);
  if(!valid(tree,root(h.login.share,h.base)))return null;
  for(UriPermission perm:c.getContentResolver().getPersistedUriPermissions())
   if(perm.isReadPermission()&&tree.equals(perm.getUri()))return tree;
  return null;
 }
 static Uri resolve(Context c,Hub h,String path){
  Uri tree=grant(c,h);
  if(tree==null||path==null)return null;
  String expected=root(h.login.share,h.base);
  String prefix=h.login.share+"/"+h.base+"/";
  if(!path.startsWith(prefix)||!fast())return null;
  String id=BASE+"/"+path.substring(prefix.length());
  if(!valid(tree,expected)||!id.startsWith(expected+"/"))return null;
  for(String part:path.split("/",-1))if(!NasProvider.sane(part))return null;
  return DocumentsContract.buildDocumentUriUsingTree(tree,id);
 }
 interface Progress {void update(long bytes)throws IOException;}
 static long read(Context c,Uri source,long expected,OutputStream out,Progress progress)throws IOException{
  if(!live()||expected<=0)throw new IOException("本机映射不可用");
  try(ParcelFileDescriptor fd=c.getContentResolver().openFileDescriptor(source,"r")){
   if(fd==null||fd.getStatSize()!=expected)throw new IOException("挂载源大小已变化");
   try(FileInputStream in=new FileInputStream(fd.getFileDescriptor())){
    long total=0;byte[] buf=new byte[256*1024];
    while(total<expected){
     progress.update(total);
     int k=in.read(buf,0,(int)Math.min(buf.length,expected-total));if(k<=0)throw new EOFException();
     out.write(buf,0,k);total+=k;
    }
    if(fd.getStatSize()!=expected||!live())throw new IOException("挂载状态变化");
    progress.update(total);return total;
   }
  }
 }
}
