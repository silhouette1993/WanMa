package com.dsh.nascache;

import android.app.Activity;
import android.app.Dialog;
import android.content.DialogInterface;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.view.*;
import android.widget.*;

/** A local, secure dialog on the same display as its owning control activity. */
final class Dialog211 {
 private final Activity owner;
 private final float density;
 private final boolean dark;
 private final int ink,accent,edge,panel,pressed;
 private String title="",message="",positive,negative;
 private String[] choices;
 private DialogInterface.OnClickListener yes,no,pick;
 private Dialog box;
 private boolean used;

 Dialog211(Activity activity){
  owner=activity;
  density=owner.getResources().getDisplayMetrics().density;
  dark=(owner.getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES;
  ink=dark?0xfff2f1ff:0xff21223b;accent=dark?0xffc2b2ff:0xff6248d6;
  edge=dark?0xff575478:0xffd4d0ed;panel=dark?0xff282941:Color.WHITE;
  pressed=dark?0xff403862:0xffece8ff;
 }
 Dialog211 setTitle(String value){title=value;return this;}
 Dialog211 setMessage(String value){message=value;return this;}
 Dialog211 setItems(String[] labels,DialogInterface.OnClickListener listener){choices=labels.clone();pick=listener;return this;}
 Dialog211 setPositiveButton(String label,DialogInterface.OnClickListener listener){positive=label;yes=listener;return this;}
 Dialog211 setNegativeButton(String label,DialogInterface.OnClickListener listener){negative=label;no=listener;return this;}
 private int dp(int value){return Math.round(value*density);}
 private TextView text(String value,int size,boolean bold){
  TextView t=new TextView(owner);
  t.setText(value);t.setTextSize(size);t.setTextColor(ink);t.setSaveEnabled(false);
  t.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);t.setLineSpacing(dp(1),1.05f);
  if(bold)t.setTypeface(Typeface.DEFAULT_BOLD);
  return t;
 }
 private void commit(DialogInterface.OnClickListener action,int index){
  if(used||!box.isShowing()||owner.isFinishing()||owner.isDestroyed())return;
  used=true;box.dismiss();
  if(action!=null)action.onClick(box,index);
 }
 private Button button(String label,boolean primary,DialogInterface.OnClickListener action,int index){
  Button b=new Button(owner);b.setAllCaps(false);b.setText(label);b.setTextSize(16);
  b.setSaveEnabled(false);b.setFocusable(true);b.setFilterTouchesWhenObscured(true);
  b.setTypeface(Typeface.DEFAULT_BOLD);b.setGravity(Gravity.CENTER);
  b.setMinHeight(dp(48));b.setMinWidth(0);b.setPadding(dp(12),dp(8),dp(12),dp(8));
  b.setTextColor(primary?Color.WHITE:accent);
  b.setBackground(Style206.control(owner,primary?0xff6245c8:panel,primary?0xff6245c8:edge,primary?0xff4732ac:pressed));
  b.setOnClickListener(v->commit(action,index));return b;
 }
 private int icon(){
  if(title.contains("文件夹")||title.contains("层"))return Style206.FOLDER;
  if(title.contains("账号")||title.contains("密码")||title.contains("登录"))return Style206.ACCOUNT;
  if(title.contains("连接"))return Style206.REMOTE;
  return Style206.DRIVE;
 }
 void show(){
  if(box!=null||owner.isDestroyed()||owner.isFinishing())return;
  box=new Dialog(owner);
  box.requestWindowFeature(Window.FEATURE_NO_TITLE);box.setOwnerActivity(owner);
  box.setCancelable(true);box.setCanceledOnTouchOutside(true);
  Window window=box.getWindow();
  window.addFlags(WindowManager.LayoutParams.FLAG_SECURE|WindowManager.LayoutParams.FLAG_DIM_BEHIND);
  window.setDimAmount(.43f);window.setGravity(Gravity.CENTER);
  // Avoid a second window zoom on top of the two control-display transitions.
  if(DisplayPair100.duo(Build.MODEL))window.setWindowAnimations(0);
  window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
  window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN|WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
  View host=owner.getWindow().getDecorView();
  int w=host.getWidth(),h=host.getHeight();
  if(w<=0)w=owner.getResources().getDisplayMetrics().widthPixels;
  if(h<=0)h=owner.getResources().getDisplayMetrics().heightPixels;
  int width=Math.min(dp(550),Math.round(w*.92f));
  int limit=Math.max(1,Math.round(h*.90f));
  boolean compact=limit<dp(285)*Math.max(1f,owner.getResources().getConfiguration().fontScale);
  LinearLayout frame=new LinearLayout(owner){
   protected void onMeasure(int ws,int hs){
    int available=MeasureSpec.getMode(hs)==MeasureSpec.UNSPECIFIED?limit:Math.min(limit,MeasureSpec.getSize(hs));
    super.onMeasure(ws,MeasureSpec.makeMeasureSpec(available,MeasureSpec.AT_MOST));
   }
  };
  frame.setOrientation(LinearLayout.VERTICAL);frame.setPadding(dp(15),dp(12),dp(15),dp(14));
  frame.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
  if(Build.VERSION.SDK_INT>=29)frame.setImportantForContentCapture(View.IMPORTANT_FOR_CONTENT_CAPTURE_NO_EXCLUDE_DESCENDANTS);
  frame.setFilterTouchesWhenObscured(true);
  FrameLayout shell=new FrameLayout(owner);
  shell.setBackground(Style206.rect(density,panel,edge,1));shell.setClipToOutline(true);
  shell.setPadding(dp(1),dp(1),dp(1),dp(1));
  frame.setBackground(Style206.paper(dark));
  shell.addView(frame,-1,-2);
  ScrollView scroll=new ScrollView(owner);scroll.setVerticalScrollBarEnabled(true);
  LinearLayout content=new LinearLayout(owner);content.setOrientation(LinearLayout.VERTICAL);
  scroll.addView(content,-1,-2);
  TextView header=text(title,20,true);header.setPadding(dp(3),dp(2),dp(3),dp(10));
  Style206.icon(header,icon(),accent,25);
  if(Build.VERSION.SDK_INT>=28)header.setAccessibilityHeading(true);
  (compact?content:frame).addView(header,-1,-2);
  frame.addView(scroll,new LinearLayout.LayoutParams(-1,-2,1));
  if(!message.isEmpty()||choices!=null&&choices.length==0){
   TextView info=text(message.isEmpty()?"未找到可用的共享文件夹，请返回检查权限。":message,16,false);
   info.setLineSpacing(dp(2),1.12f);info.setPadding(dp(15),dp(13),dp(15),dp(13));
   info.setBackground(Style206.rect(density,panel,edge,1));content.addView(info,-1,-2);
  }
  View first=null;
  if(choices!=null){
   boolean connection=title.equals("选择连接方式");
   for(int i=0;i<choices.length;i++){
    Button option=button(choices[i],false,pick,i);
    option.setTextColor(ink);option.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);option.setMinHeight(dp(53));
    Style206.icon(option,connection?(i==0?Style206.HOME:Style206.REMOTE):Style206.FOLDER,accent,22);
    LinearLayout.LayoutParams row=new LinearLayout.LayoutParams(-1,-2);
    if(i>0)row.topMargin=dp(7);
    content.addView(option,row);if(i==0)first=option;
   }
  }
  LinearLayout actions=new LinearLayout(owner);actions.setBaselineAligned(false);actions.setGravity(Gravity.CENTER_VERTICAL);
  actions.setPadding(0,dp(12),0,0);
  if(choices!=null&&negative==null)negative="返回";
  boolean stack=negative!=null&&positive!=null&&width<dp(274)*owner.getResources().getConfiguration().fontScale;
  actions.setOrientation(stack?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
  if(negative!=null){
   Button cancel=button(negative,false,no,DialogInterface.BUTTON_NEGATIVE);
   actions.addView(cancel,new LinearLayout.LayoutParams(stack?-1:0,-2,stack?0:1));if(first==null)first=cancel;
  }
  if(positive!=null){
   Button ok=button(positive,true,yes,DialogInterface.BUTTON_POSITIVE);
   LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(stack?-1:0,-2,stack?0:1);
   if(negative!=null){if(stack)lp.topMargin=dp(8);else lp.setMarginStart(dp(10));}
   actions.addView(ok,lp);if(first==null)first=ok;
  }
  (compact?content:frame).addView(actions,-1,-2);
  box.setContentView(shell);
  box.setOnKeyListener(new DialogInterface.OnKeyListener(){
   View armed;
   public boolean onKey(DialogInterface dialog,int key,KeyEvent event){
    if(key==KeyEvent.KEYCODE_BUTTON_B){
     if(event.getAction()==KeyEvent.ACTION_UP&&!event.isCanceled())box.cancel();
     return true;
    }
    if(key!=KeyEvent.KEYCODE_BUTTON_A)return false;
    if(event.getAction()==KeyEvent.ACTION_DOWN){
     if(event.getRepeatCount()==0){armed=box.getCurrentFocus();if(armed!=null)armed.setPressed(true);}
    }else if(event.getAction()==KeyEvent.ACTION_UP){
     View target=armed;armed=null;
     if(target!=null){target.setPressed(false);if(!event.isCanceled()&&target==box.getCurrentFocus())target.performClick();}
    }
    return true;
   }
  });
  window.setLayout(width,WindowManager.LayoutParams.WRAP_CONTENT);
  if(first!=null&&!compact&&!host.isInTouchMode())first.requestFocus();
  box.show();if(DisplayPair100.duo(Build.MODEL))Motion217.enter(shell,2);
 }
}
