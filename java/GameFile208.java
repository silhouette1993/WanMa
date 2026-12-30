package com.dsh.nascache;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import android.database.*;
import java.io.*;
import java.util.*;

/** Temporary read grant for one published game. Never resolve paths supplied by a caller. */
public final class GameFile208 extends ContentProvider {
 private static final Map<Uri,Entry> active=Collections.synchronizedMap(new LinkedHashMap<Uri,Entry>(){
  protected boolean removeEldestEntry(Map.Entry<Uri,GameFile208.Entry> e){return size()>32;}
 });
 private static final class Entry {
  final Uri file; final String name; final long size;
  Entry(Uri f,String n,long s){file=f;name=n;size=s;}
 }
 static String mime(String name){
  String ext=name.substring(name.lastIndexOf('.')+1).toLowerCase(Locale.ROOT);
  if(ext.equals("zip"))return "application/zip";
  if(ext.equals("7z"))return "application/x-7z-compressed";
  if(ext.equals("rar"))return "application/vnd.rar";
  return Exports.gameFile(name)?"application/x-"+ext+"-rom":"application/x-game-rom";
 }
 static Uri open(Context c, Uri file,String name,long bytes){
  if(!Exports.gameFile(name)||bytes<=0||!NasProvider.sane(name)||!"content".equals(file.getScheme()))throw new IllegalArgumentException();
  Uri grant=new Uri.Builder().scheme("content").authority(c.getPackageName()+".game").appendPath(UUID.randomUUID().toString()).appendPath(name).build();
  active.put(grant,new Entry(file,name,bytes));return grant;
 }
 public boolean onCreate(){return true;}
 public String getType(Uri u){Entry e=active.get(u);return e==null?null:mime(e.name);}
 public Cursor query(Uri u,String[] cols,String a,String[] b,String order){
  Entry e=active.get(u);if(e==null)return null;
  if(cols==null)cols=new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE};
  MatrixCursor q=new MatrixCursor(cols);MatrixCursor.RowBuilder r=q.newRow();
  for(String k:cols){if(OpenableColumns.DISPLAY_NAME.equals(k))r.add(e.name);else if(OpenableColumns.SIZE.equals(k))r.add(e.size);else if("mime_type".equals(k))r.add(mime(e.name));else r.add(null);}
  return q;
 }
 public ParcelFileDescriptor openFile(Uri u,String mode)throws FileNotFoundException{
  Entry e=active.get(u);if(e==null||!"r".equals(mode))throw new FileNotFoundException();
  long id=Binder.clearCallingIdentity();
  try{
   ParcelFileDescriptor fd=getContext().getContentResolver().openFileDescriptor(e.file,"r");
   if(fd==null)throw new FileNotFoundException();
   if(fd.getStatSize()!=e.size){try{fd.close();}catch(IOException ignored){}throw new FileNotFoundException();}
   return fd;
  }finally{Binder.restoreCallingIdentity(id);}
 }
 public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
 public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
 public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
}