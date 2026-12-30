package com.dsh.nascache;
import android.content.*;
final class Tunnel200 {
 static final boolean NATIVE=false;
 static String peer(Context c){return "";}
 static String profileId(Context c){return "";}
 static boolean matches(Context c,String id,String host){return false;}
 static void open(Context c){
  Intent i=c.getPackageManager().getLaunchIntentForPackage("com.example.appui");
  if(i==null)throw new IllegalStateException();c.startActivity(i);
 }
}