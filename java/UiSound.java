package com.dsh.nascache;

import android.app.NotificationManager;
import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.SoundPool;
import android.os.SystemClock;
import java.io.IOException;

/** Sounds194 input debounce and ConsoleSfx296 single-stream playback.
 * Local synthesized switch sounds only. Never change volume or take focus. */
final class UiSound {
 static final int MOVE=0,PICK=1,BACK=2;
 private static final String FILE="uiSounds194",KEY="feedback";
 private static final String[] CLIPS={"move","pick","back"};
 private static final float[] GAIN={.31f,.46f,.41f};
 private static UiSound active;
 private final Context app;
 private final SoundPool pool;
 private final int[] ids=new int[3];
 private final boolean[] ready=new boolean[3];
 private int waiting=-1,stream,previous=-1;
 private long latest=-1000;

 static boolean enabled(Context c){return c.getSharedPreferences(FILE,0).getBoolean(KEY,true);}
 static synchronized void toggle(Context c){
  boolean on=!enabled(c);
  c.getSharedPreferences(FILE,0).edit().putBoolean(KEY,on).apply();
  if(on)play(c,PICK);else reset();
 }
 static synchronized void dropPending(){
  if(active!=null&&active.waiting>=0){active.waiting=-1;active.latest=-1000;active.previous=-1;}
 }
 static synchronized void reset(){
  UiSound old=active;active=null;
  if(old!=null)old.pool.release();
 }
 private static boolean audible(Context c){
  if(!enabled(c))return false;
  AudioManager am=c.getSystemService(AudioManager.class);
  if(am==null||am.getRingerMode()!=AudioManager.RINGER_MODE_NORMAL||
     am.isStreamMute(AudioManager.STREAM_MUSIC)||am.getStreamVolume(AudioManager.STREAM_MUSIC)<=0)return false;
  NotificationManager nm=c.getSystemService(NotificationManager.class);
  return nm==null||nm.getCurrentInterruptionFilter()==NotificationManager.INTERRUPTION_FILTER_ALL;
 }
 private UiSound(Context c)throws IOException{
  app=c.getApplicationContext();
  AudioAttributes attr=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();
  pool=new SoundPool.Builder().setMaxStreams(1).setAudioAttributes(attr).build();
  try{
   pool.setOnLoadCompleteListener((source,id,status)->loaded(id,status));
   for(int i=0;i<ids.length;i++){
    try(AssetFileDescriptor fd=app.getAssets().openFd("ui/"+CLIPS[i]+".wav")){
     ids[i]=pool.load(fd,1);
     if(ids[i]==0)throw new IOException("UI sound unavailable");
    }
   }
  }catch(IOException|RuntimeException e){pool.release();throw e;}
 }
 static synchronized void play(Context c,int which){
  if(which<MOVE||which>BACK)return;
  long now=SystemClock.uptimeMillis();
  try{
   if(active!=null&&now-active.latest<(which==MOVE?115:active.previous==which?78:42))return;
   if(!audible(c)){if(active!=null)active.waiting=-1;return;}
   if(active==null)active=new UiSound(c);
   active.latest=now;active.waiting=active.previous=which;
   if(active.ready[which])active.emit(which);
  }catch(IOException|RuntimeException e){reset();}
 }
 private void loaded(int id,int status){
  synchronized(UiSound.class){
   if(active!=this)return;
   if(status!=0){reset();return;}
   for(int i=0;i<ids.length;i++)if(ids[i]==id){
    ready[i]=true;
    if(waiting==i&&SystemClock.uptimeMillis()-latest<=350){
     try{if(audible(app))emit(i);}catch(RuntimeException e){reset();}
    }
    break;
   }
  }
 }
 private void emit(int action){
  waiting=-1;
  if(stream!=0)pool.stop(stream);
  stream=pool.play(ids[action],GAIN[action],GAIN[action],1,0,1f);
 }
}
