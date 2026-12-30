package com.dsh.nascache;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
/** Only file names in the current directory, scoped to the current connection. */
final class LibraryDelta {
 final String key;
 final Set<String> previous,current=new HashSet<>();
 final MessageDigest md;
 LibraryDelta(String hub,String dir,Set<String> before){
  try{md=MessageDigest.getInstance("SHA-256");}catch(NoSuchAlgorithmException e){throw new IllegalStateException(e);}
  key="delta."+id(hub+"\n"+dir);previous=before;
 }
 String id(String value){
  byte[] sum=md.digest(value.getBytes(StandardCharsets.UTF_8));
  return Base64.getUrlEncoder().withoutPadding().encodeToString(Arrays.copyOf(sum,16));
 }
 boolean add(String name){
  String token=id(key+"\n"+name);
  current.add(token);
  return previous!=null&&!previous.contains(token);
 }
}
