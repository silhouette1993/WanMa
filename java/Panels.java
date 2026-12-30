package com.dsh.nascache;
import android.app.*;
import android.hardware.display.DisplayManager;
import android.view.*;
import android.os.*;

final class Panels implements DisplayManager.DisplayListener {
 final Activity a;final DisplayManager dm;final Runnable update;Presentation other;
 final Handler main=new Handler(Looper.getMainLooper());final Runnable retry=this::check;
 boolean active,initialized,reverse,upper;int attempts,geometry;
 Panels(Activity a,Runnable update){this.a=a;this.update=update;dm=a.getSystemService(DisplayManager.class);}
 void start(){
  if(active){check();return;}
  active=true;attempts=0;dm.registerDisplayListener(this,main);check();
 }
 void stop(){
  initialized=false;if(active)dm.unregisterDisplayListener(this);active=false;main.removeCallbacks(retry);close();UiSound.reset();
 }
 void close(){
  Presentation p=other;if(p==null)return;
  other=null;UiSound.dropPending();p.setOnDismissListener(null);p.dismiss();
 }
 static boolean duo(){return DisplayPair100.duo(Build.MODEL);}
 static boolean seated(Display d){
  if(d==null||!d.isValid())return false;
  int s=d.getState();return s!=Display.STATE_OFF&&s!=Display.STATE_DOZE_SUSPEND&&s!=Display.STATE_ON_SUSPEND;
 }
 static final String ORDER120="panelOrder120";
 static int setting(Activity a){return a.getSharedPreferences("shelf",0).getInt(ORDER120,0);}
 static Display target(Activity a){
  Display base=a.getWindowManager().getDefaultDisplay(),best=null;
  Display.Mode m=base.getMode();int max=Integer.MIN_VALUE;
  // Enumerating all displays also finds display 0 when launched on the
  // controls display. All other candidates must be presentation-capable.
  for(Display d:a.getSystemService(DisplayManager.class).getDisplays()){
   if(!seated(d)||d.getDisplayId()==base.getDisplayId()||(d.getFlags()&Display.FLAG_PRIVATE)!=0)continue;
   if(d.getDisplayId()!=Display.DEFAULT_DISPLAY&&(d.getFlags()&Display.FLAG_PRESENTATION)==0)continue;
   String diagnostics=d.toString();
   if(!DisplayPair100.allowed(d.getName(),diagnostics))continue;
   Display.Mode n=d.getMode();
   int score=DisplayPair100.score(m.getPhysicalWidth(),m.getPhysicalHeight(),n.getPhysicalWidth(),n.getPhysicalHeight(),duo(),base.getDisplayId()==0,d.getDisplayId());
   if(diagnostics.contains("type INTERNAL"))score+=3000;
   if(score>max||score==max&&best!=null&&d.getDisplayId()<best.getDisplayId()){max=score;best=d;}
  }
  return best;
 }
 static boolean upperMain(Activity a,Display d){
  Display base=a.getWindowManager().getDefaultDisplay();
  if(d==null||!d.isValid())return duo()&&base.getDisplayId()==0;
  Display.Mode m=base.getMode(),n=d.getMode();
  return DisplayPair100.route(setting(a),m.getPhysicalWidth(),m.getPhysicalHeight(),n.getPhysicalWidth(),n.getPhysicalHeight(),duo(),base.getDisplayId()==0);
 }
 Display display120(boolean top){
  Display primary=a.getWindowManager().getDefaultDisplay();
  return other!=null&&upper!=top?other.getDisplay():primary;
 }
 void configure120(java.util.function.Consumer<AlertDialog> show){
  if(other==null||!active)return;
  int current=setting(a);
  String[] choices={"自动识别","系统主屏在上","系统主屏在下"};
  show.accept(new AlertDialog.Builder(a).setTitle("屏幕顺序").setSingleChoiceItems(choices,current,(dialog,n)->{
   dialog.dismiss();
   if(n==current||!active)return;
   a.getSharedPreferences("shelf",0).edit().putInt(ORDER120,n).apply();
   main.post(this::check);
  }).setNegativeButton("取消",null).create());
 }
 static int shape120(Display d){
  android.graphics.Point p=new android.graphics.Point();d.getRealSize(p);
  return (p.x*4096+p.y)*4+d.getRotation();
 }
 void later(int delay){main.removeCallbacks(retry);if(active)main.postDelayed(retry,delay);}
 void check(){
  if(!active||a.isFinishing()||a.isDestroyed())return;
  Display target=target(a);
  if(initialized&&other==null&&target==null)return;
  boolean next=upperMain(a,target);
  int shape=0;
  if(target!=null){
   shape=shape120(target)*31+shape120(a.getWindowManager().getDefaultDisplay());
   if(other!=null&&other.getDisplay().isValid()&&other.getDisplay().getDisplayId()==target.getDisplayId()&&other.isShowing()&&geometry==shape&&upper==next)return;
  }
  boolean redraw=!initialized||other!=null;
  initialized=true;close();upper=next;geometry=shape;
  if(target!=null)try{
   Presentation panel=new Presentation(a,target){
    public boolean dispatchKeyEvent(KeyEvent e){
     if(!active||other!=this||!isShowing())return true;
     int k=e.getKeyCode();if(k==KeyEvent.KEYCODE_BACK){if(e.getAction()==KeyEvent.ACTION_UP&&!e.isCanceled())a.onBackPressed();return true;}if(KeyEvent.isGamepadButton(k)||upper&&(k>=19&&k<=23))return a.dispatchKeyEvent(e);return super.dispatchKeyEvent(e);}
    public boolean dispatchGenericMotionEvent(MotionEvent e){
     if(!active||other!=this||!isShowing())return true;
     return a.onGenericMotionEvent(e)||super.dispatchGenericMotionEvent(e);}
   };
   other=panel;
   panel.setOnDismissListener(d->{if(active&&other==panel)later(60);});
   panel.getWindow().addFlags(1024);
   panel.getWindow().getDecorView().setSystemUiVisibility(5894);panel.show();
   attempts=0;redraw=true;
  }catch(WindowManager.InvalidDisplayException|WindowManager.BadTokenException e){
   close();if(attempts++<4)later(150*attempts);
  }
  if(redraw)update.run();
 }
 boolean swap(){return reverse^upper;}
 void move(View view,boolean external){
  if(view.getParent() instanceof ViewGroup)((ViewGroup)view.getParent()).removeView(view);
  if(external&&other!=null)other.setContentView(view);else a.setContentView(view);
 }
 public void onDisplayAdded(int id){attempts=0;later(80);}
 public void onDisplayRemoved(int id){attempts=0;check();}
 public void onDisplayChanged(int id){if(other==null||id==other.getDisplay().getDisplayId()||id==a.getWindowManager().getDefaultDisplay().getDisplayId())later(50);}
}

