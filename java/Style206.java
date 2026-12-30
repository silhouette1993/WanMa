package com.dsh.nascache;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;
import android.widget.TextView;

final class Style206 {
 // Match ConsoleStyle's day/night surface and focus ring without depending on the front end.
 static Drawable paper(boolean dark){
  return new Drawable(){
   final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
   @Override protected void onBoundsChange(Rect b){
    if(!b.isEmpty())p.setShader(new LinearGradient(0,0,b.width(),b.height(),dark?
      new int[]{0xff1c263f,0xff17182c,0xff302344}:new int[]{0xffeef1ff,0xfff7f7fc,0xffefecff},null,Shader.TileMode.CLAMP));
   }
   public void draw(Canvas c){
    Rect b=getBounds();if(b.isEmpty())return;
    Shader shader=p.getShader();p.setColor(Color.WHITE);c.drawRect(b,p);p.setShader(null);
    p.setColor(dark?0x1bcabdff:0x1662509c);float step=Math.max(16,b.width()/44f);
    for(float y=step/2;y<b.height();y+=step)for(float x=step/2;x<b.width();x+=step)c.drawCircle(x,y,step*.053f,p);
    p.setShader(shader);
   }
   public void setAlpha(int a){}public void setColorFilter(ColorFilter f){}public int getOpacity(){return PixelFormat.OPAQUE;}
  };
 }
 static final int PAD=0,HOME=1,REMOTE=2,DRIVE=3,FOLDER=4,ACCOUNT=5,REFRESH=6;
 static void icon(TextView v,int kind,int color,int size){
  int side=Math.round(v.getResources().getDisplayMetrics().density*size);
  Drawable icon=new Drawable(){
   final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
   public void draw(Canvas c){Rect r=getBounds();glyph(c,p,kind,r.left,r.top,r.width(),color);}
   public void setAlpha(int a){}public void setColorFilter(ColorFilter f){}public int getOpacity(){return PixelFormat.TRANSLUCENT;}
  };
  icon.setBounds(0,0,side,side);v.setCompoundDrawablesRelative(icon,null,null,null);v.setCompoundDrawablePadding(side*2/5);
 }
 static void glyph(Canvas c,Paint p,int kind,float x,float y,float side,int color){
  c.save();c.translate(x,y);c.scale(side/24f,side/24f);
  p.setColor(color);p.setStrokeWidth(1.85f);p.setStrokeJoin(Paint.Join.ROUND);p.setStrokeCap(Paint.Cap.ROUND);p.setStyle(Paint.Style.STROKE);
  Path b=new Path();
  switch(kind){
   case PAD:
    c.drawRoundRect(1.5f,5,22.5f,19,5,5,p);c.drawLine(5,12,10,12,p);c.drawLine(7.5f,9.5f,7.5f,14.5f,p);
    p.setStrokeWidth(2.7f);c.drawPoint(15,13.5f,p);c.drawPoint(18.5f,10.5f,p);break;
   case HOME:
    b.moveTo(2,11);b.lineTo(12,3);b.lineTo(22,11);b.moveTo(5,9);b.lineTo(5,21);b.lineTo(19,21);b.lineTo(19,9);
    b.moveTo(10,21);b.lineTo(10,15);b.lineTo(14,15);b.lineTo(14,21);break;
   case REMOTE:
    c.drawCircle(12,12,9,p);c.drawOval(8,3,16,21,p);c.drawLine(3,12,21,12,p);break;
   case DRIVE:
    for(int top:new int[]{4,13}){c.drawRoundRect(2,top,22,top+7,2,2,p);c.drawLine(6,top+3.5f,11,top+3.5f,p);c.drawPoint(18,top+3.5f,p);}break;
   case ACCOUNT:
    c.drawCircle(12,7.5f,4.5f,p);c.drawArc(4,15,20,26,180,180,false,p);break;
   case REFRESH:
    c.drawArc(4,4,20,20,-142,285,false,p);b.moveTo(5,3);b.lineTo(5,8);b.lineTo(10,8);break;
   default:
    b.moveTo(3,19);b.lineTo(3,5);b.lineTo(10,5);b.lineTo(13,8);b.lineTo(21,8);b.lineTo(21,19);b.close();c.drawLine(3,11,21,11,p);
  }
  c.drawPath(b,p);p.setStyle(Paint.Style.FILL);c.restore();
 }
 static Drawable face(float density,int fill,int edge,boolean focused){
  boolean primary=fill==0xff6245c8||fill==0xff6248d6;
  GradientDrawable face=primary?new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff795de1,0xff6245c8}):rect(density,fill,edge,1);
  face.setCornerRadius(15*density);
  if(!focused)return face;
  GradientDrawable ring=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff50befb,0xff8862ff,0xffe289cd});
  ring.setCornerRadius(18*density);
  LayerDrawable framed=new LayerDrawable(new Drawable[]{ring,face});
  int k=Math.max(2,Math.round(density*3));framed.setLayerInset(1,k,k,k,k);return framed;
 }
 static StateListDrawable control(Context c,int fill,int edge,int pressed){
  float density=c.getResources().getDisplayMetrics().density;
  StateListDrawable s=new StateListDrawable();
  s.addState(new int[]{android.R.attr.state_pressed},rect(density,pressed,0xff967ada,2));
  s.addState(new int[]{android.R.attr.state_focused},face(density,fill,edge,true));
  s.addState(new int[]{android.R.attr.state_checked},rect(density,pressed,0xff967ada,2));
  s.addState(new int[]{},face(density,fill,edge,false));return s;
 }
 static GradientDrawable rect(float density,int fill,int edge,int thickness){
  GradientDrawable d=new GradientDrawable();d.setColor(fill);d.setCornerRadius(14*density);
  d.setStroke(Math.max(1,Math.round(thickness*density)),edge);return d;
 }
}
