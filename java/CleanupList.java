package com.dsh.nascache;
import android.content.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import java.security.*;

// This is a selection aid, never authorization to delete.
final class CleanupList {
 static final String KEY="review.cache.instances";
 static String key(LocalCache.Item i){
  try{
   byte[] bytes=MessageDigest.getInstance("SHA-256").digest((i.size+"\n"+i.file.getAbsolutePath()).getBytes(StandardCharsets.UTF_8));
   return android.util.Base64.encodeToString(bytes,android.util.Base64.NO_WRAP);
  }catch(NoSuchAlgorithmException ex){throw new IllegalStateException(ex);}
 }
 static Set<String> read(Context c){return new HashSet<>(Hub.prefs(c).getStringSet(KEY,Collections.emptySet()));}
 static synchronized void change(Context c,List<LocalCache.Item> rows,boolean add){
  Set<String> s=read(c);for(LocalCache.Item i:rows)if(add)s.add(key(i));else s.remove(key(i));
  Hub.prefs(c).edit().putStringSet(KEY,s).apply();
 }
}
