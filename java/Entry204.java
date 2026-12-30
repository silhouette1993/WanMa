package com.dsh.nascache;
import android.app.*;
import android.content.Intent;
import android.graphics.Point;
import android.hardware.display.DisplayManager;
import android.os.*;
import android.view.*;

public final class Entry204 extends Activity {
 // Both private windows on Duo should change at once. Leave system prompts
 // and the normal single-screen activity transitions alone.
 static void prepareWindow(Activity a,int color){
  a.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(color));
  if(Build.VERSION.SDK_INT>=34&&DisplayPair100.duo(Build.MODEL)){
   a.overrideActivityTransition(Activity.OVERRIDE_TRANSITION_OPEN,0,0);
   a.overrideActivityTransition(Activity.OVERRIDE_TRANSITION_CLOSE,0,0);
  }
 }
 static void afterClose(Activity a){
  if(Build.VERSION.SDK_INT<34&&DisplayPair100.duo(Build.MODEL))a.overridePendingTransition(0,0);
 }
 static Display controls(Activity owner){
  if(!DisplayPair100.duo(Build.MODEL))return null;
  DisplayManager dm=owner.getSystemService(DisplayManager.class);
  if(dm==null)return null;
  Display top=dm.getDisplay(0);
  if(top==null||!top.isValid()||top.getState()!=Display.STATE_ON)return null;
  for(Display d:dm.getDisplays()){
   if(d.getDisplayId()==0||!d.isValid()||d.getState()!=Display.STATE_ON||
      (d.getFlags()&Display.FLAG_PRIVATE)!=0||(d.getFlags()&Display.FLAG_PRESENTATION)==0||
      !DisplayPair100.allowed(d.getName(),d.toString()))continue;
   Point p=new Point();d.getRealSize(p);
   if(Math.max(p.x,p.y)==1280&&Math.min(p.x,p.y)==960)return d;
  }
  return null;
 }
 protected void onCreate(Bundle saved){
  super.onCreate(saved);
  Intent open=new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP);
  try{
   Display lower=controls(this);
   if(lower!=null){
    startActivity(open.addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION),ActivityOptions.makeBasic().setLaunchDisplayId(0).toBundle());
    finish();return;
   }
  }catch(RuntimeException ignored){}
  startActivity(open);finish();
 }
}
