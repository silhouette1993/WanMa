package com.dsh.nascache;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.provider.MediaStore;
import java.io.*;
import java.util.UUID;

/** Each export owns one new directory. Never truncate an existing document. */
final class Downloads203 {
 static String write(Context c,byte[] data)throws Exception {
  ContentResolver r=c.getContentResolver();
  ContentValues v=new ContentValues();
  String dir="Download/WanMa/"+UUID.randomUUID().toString().substring(0,8)+"/";
  v.put(MediaStore.MediaColumns.RELATIVE_PATH,dir);
  v.put(MediaStore.MediaColumns.DISPLAY_NAME,"nas.sh");
  v.put(MediaStore.MediaColumns.MIME_TYPE,"application/x-sh");
  v.put(MediaStore.MediaColumns.IS_PENDING,1);
  Uri u=r.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,v);
  if(u==null)throw new IOException();
  boolean keep=false;
  try{
   try(OutputStream out=r.openOutputStream(u,"w")){if(out==null)throw new IOException();out.write(data);}
   try(InputStream in=r.openInputStream(u)){if(in==null||!Plan200.hash(in).equals(Plan200.hash(new ByteArrayInputStream(data))))throw new IOException();}
   try(Cursor q=r.query(u,new String[]{"relative_path","_display_name"},null,null,null)){
    if(q==null||!q.moveToFirst()||!dir.equals(q.getString(0))||!"nas.sh".equals(q.getString(1)))throw new IOException();
   }
   v.clear();v.put(MediaStore.MediaColumns.IS_PENDING,0);if(r.update(u,v,null,null)!=1)throw new IOException();
   keep=true;return dir+"nas.sh";
  }finally{if(!keep)try{r.delete(u,null,null);}catch(Exception ignored){}}
 }
}