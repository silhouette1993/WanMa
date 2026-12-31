package com.dsh.nascache;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.view.*;
import android.widget.FrameLayout;
import android.view.animation.PathInterpolator;

// One durable root per window. Never keep a snapshot, outgoing focus target or login form.
final class Motion217 {
 private static final PathInterpolator OUT=new PathInterpolator(.18f,.72f,.22f,1f);
 private FrameLayout frame;
 private View child;
 private boolean attachedTo(Object token){return frame!=null&&frame.getTag()==token;}
 void show(Activity a,View view,int direction){
  if(!attachedTo(a)){frame=new FrameLayout(a);frame.setTag(a);a.setContentView(frame);}
  swap(view,direction);
 }
 void panel(Panels panels,Activity a,View view,boolean external,int direction){
  Object token=external?panels.other:a;
  if(!attachedTo(token)||frame.getParent()==null){
   frame=new FrameLayout(view.getContext());frame.setTag(token);panels.move(frame,external);
  }
  swap(view,direction);
 }
 private void swap(View next,int direction){
  if(child!=null)child.animate().cancel();
  frame.removeAllViews();frame.addView(next,-1,-1);
  child=next;
  if(direction!=0)enter(next,direction);
 }
 static void enter(View view,int direction){
  if(!ValueAnimator.areAnimatorsEnabled())return;
  float dp=view.getResources().getDisplayMetrics().density;
  view.animate().cancel();
  // Keep the whole surface opaque to avoid an extra full-screen blend.
  if(direction==2)view.setTranslationY(dp*6f);
  else view.setTranslationX(dp*8f*direction);
  view.animate().translationX(0).translationY(0).setDuration(direction==2?145:180).setInterpolator(OUT).start();
 }
}
