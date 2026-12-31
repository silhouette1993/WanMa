package com.dsh.nascache;
import android.app.*;
import android.content.Intent;
import android.os.Bundle;
import android.view.*;
import java.lang.ref.WeakReference;

// Display 0 on Duo is not presentation-capable. Use a private noninteractive
// task, scoped to the visible control activity. Nothing is put into extras.
public final class Upper204 extends Activity {
 private static WeakReference<Second200> visible=new WeakReference<>(null);
 private Second200 source;
 private Second200.Board board;
 static void update(Second200 s){
  if(visible.get()==s){
   if(s.upper!=null&&s.upper.board!=null)s.upper.board.postInvalidateOnAnimation();
   return;
  }
  Second200 old=visible.get();
  if(old!=null)close(old);
  visible=new WeakReference<>(s);
  try{
   Intent show=new Intent(s.owner,Upper204.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS|Intent.FLAG_ACTIVITY_NO_ANIMATION);
   s.owner.startActivity(show,ActivityOptions.makeBasic().setLaunchDisplayId(0).toBundle());
  }catch(RuntimeException ignored){visible.clear();}
 }
 static void close(Second200 s){
  if(visible.get()==s)visible.clear();
  Upper204 a=s.upper;s.upper=null;
  if(a!=null&&!a.isFinishing()){a.finishAndRemoveTask();Entry204.afterClose(a);}
 }
 private Activity controls219(){return source!=null&&visible.get()==source?source.owner:null;}
 @Override public boolean dispatchKeyEvent(KeyEvent e){
  return Entry204.upperKey219(controls219(),e)||super.dispatchKeyEvent(e);
 }
 @Override public void onBackPressed(){
  Activity a=controls219();
  if(a!=null&&!a.isFinishing()&&!a.isDestroyed()&&a.hasWindowFocus())a.onBackPressed();
 }
 protected void onCreate(Bundle b){
  super.onCreate(b);
  Entry204.prepareWindow(this,(getResources().getConfiguration().uiMode&48)==32?0xff17182c:0xffeef1ff);
  Entry204.upperWindow219(this);
  source=visible.get();
  if(source==null||!source.started||source.owner.isFinishing()||source.owner.isDestroyed()||
    getWindowManager().getDefaultDisplay().getDisplayId()!=0){finish();return;}
  source.upper=this;
  board=new Second200.Board(this,source.owner);setContentView(board);
 }
 protected void onDestroy(){
  if(source!=null&&source.upper==this){source.upper=null;if(visible.get()==source)visible.clear();}
  super.onDestroy();
 }
}
