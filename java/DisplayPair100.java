package com.dsh.nascache;
import java.util.Locale;
/** Orientation-independent physical dimensions, unaffected by per-display density. */
final class DisplayPair100{
 static boolean duo(String model){
  String name=model.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]","");
  return name.contains("pocketduo")||name.equals("rpduo")||name.equals("retroidduo");
 }
 static int aspect(int width,int height){return Math.max(width,height)*1000/Math.max(1,Math.min(width,height));}
 static boolean upper(int w,int h,int x,int y,boolean duo,boolean primary){
  int delta=aspect(w,h)-aspect(x,y);
  if(Math.abs(delta)>120)return delta>0;
  if(duo)return primary;
  long a=(long)w*h,b=(long)x*y;
  if(Math.abs(a-b)*10<=Math.max(a,b))return primary;
  return a>b;
 }
 static float unit(int w,int h,float density,boolean upper){
  if(w<1||h<1)return density;
  float max=Math.min(w/(upper?760f:532f),h/(upper?412f:355f));
  float min=Math.min(w/(upper?1010f:700f),h/(upper?590f:505f));
  return Math.max(.2f,Math.min(max,Math.max(min,density)));
 }
 static boolean allowed(String name,String info){
  // The public Display SDK has no hardware type getter. Diagnostics only
  // veto known non-physical endpoints; never require a specific OEM string.
  String text=(info==null?"":info).toLowerCase(Locale.ROOT);
  if(text.contains("type virtual")||text.contains("type overlay")||text.contains("type wifi")
   ||text.contains("type=virtual")||text.contains("type=overlay")||text.contains("type=wifi")
   ||text.contains("uniqueid \"virtual:")||text.contains("uniqueid \"overlay:")||text.contains("uniqueid \"wifi:"))return false;
  String title=(name==null?"":name).toLowerCase(Locale.ROOT);
  for(String exclude:new String[]{"virtual","mirror","miracast","scrcpy","chromecast","screencast","screenrecord","screen recorder","screen capture","mediaprojection","wifi display","wireless display","overlay display","投屏","镜像","鏡像","虚拟","虛擬","錄屏","录屏","无线显示","模拟显示"})
   if(title.contains(exclude))return false;
  return true;
 }
 static boolean route(int setting,int w,int h,int x,int y,boolean duo,boolean primary){
  if(setting==1)return primary;
  if(setting==2)return !primary;
  return upper(w,h,x,y,duo,primary);
 }
 static int score(int w,int h,int x,int y,boolean duo,boolean primary,int id){
  int ratio=aspect(x,y);
  if(!primary&&id==0)return 100000;
  if(duo){
   int ideal=primary?1333:1778;
   int expected=primary?1280:1920;
   return (Math.max(x,y)==expected?2000:0)-Math.abs(ideal-ratio)*3+(id==0?80:0);
  }
  return (id==0?2000:0)+(Math.abs(aspect(w,h)-ratio)>120?200:0)-Math.abs(ratio-1556)/10;
 }
}

