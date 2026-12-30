package com.dsh.nascache;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.*;
final class ConsoleArt extends View{
 final Paint p=new Paint(3);
 String code="NAS";
 ConsoleArt(Context c){super(c);}
 static Drawable paper(boolean upper){
  return new Drawable(){
   final Paint a=new Paint(3);
   public void draw(Canvas c){
    int w=getBounds().width(),h=getBounds().height();if(w<=0||h<=0)return;
    a.setShader(new LinearGradient(0,0,w,h,upper?new int[]{0xffe8ebff,0xfff5f3ff,0xffe5dcff}:new int[]{0xffeef1ff,0xfffaf9ff,0xffefecff},null,Shader.TileMode.CLAMP));
    c.drawRect(getBounds(),a);a.setShader(null);a.setColor(0x236047ab);
    float s=Math.max(16,w/43f);
    for(float y=s/2;y<h;y+=s)for(float x=s/2;x<w;x+=s)c.drawCircle(x,y,s*.051f,a);
   }
   public void setAlpha(int x){}public void setColorFilter(ColorFilter filter){}public int getOpacity(){return PixelFormat.OPAQUE;}
  };
 }
 void rect(Canvas c,float x,float y,float w,float h,float r,int color){
  p.setColor(color);c.drawRoundRect(x,y,x+w,y+h,r,r,p);
 }
 void dot(Canvas c,float x,float y,float r,int color){p.setColor(color);c.drawCircle(x,y,r,p);}
 void line(Canvas c,float a,float b,float x,float y,int color,float thick){
  p.setColor(color);p.setStrokeWidth(thick);p.setStrokeCap(Paint.Cap.ROUND);c.drawLine(a,b,x,y,p);
 }
 void star(Canvas c,int x,int y,int s,int k){line(c,x-s,y,x+s,y,k,3);line(c,x,y-s,x,y+s,k,3);}
 protected void onDraw(Canvas c){
  float k=Math.min(getWidth()/300f,getHeight()/232f);c.translate((getWidth()-300*k)/2,(getHeight()-232*k)/2);c.scale(k,k);
  p.setColor(0x176044ad);c.drawOval(30,177,277,218,p);
  c.save();c.rotate(-8,142,112);
  for(int i=0;i<2;i++){
   int y=124-i*57;
   rect(c,36,y,209,70,20,0xff4b319d);rect(c,36,y-7,209,66,20,0xff7958e9);
   rect(c,36,y-11,207,60,18,0xfffafaff);rect(c,44,y-5,191,48,14,0xffcec7fb);
   rect(c,57,y+10,92,17,8,0xff534090);rect(c,62,y+13,80,4,2,0xff281a5c);
   dot(c,192,y+18,6,0xff735cce);dot(c,212,y+18,6,i==0?0xff00b18a:0xfff6a557);
  }
  c.restore();
  c.save();c.rotate(12,208,81);
  rect(c,162,17,94,112,10,0xff403476);rect(c,157,12,94,112,10,0xff6545ce);rect(c,161,14,86,103,8,0xff8e72ff);
  rect(c,169,26,70,62,6,0xffedeaff);rect(c,173,30,62,54,4,0xff2e265a);
  p.setTypeface(Typeface.DEFAULT_BOLD);p.setTextAlign(Paint.Align.CENTER);p.setTextSize(18);p.setColor(0xffffffff);
  c.drawText(code.length()>4?"ROM":code,204,63,p);p.setTextAlign(Paint.Align.LEFT);
  for(int x=179;x<=231;x+=9)rect(c,x,96,5,14,1,0xffffd68a);
  c.restore();star(c,43,46,9,0xff7854f6);star(c,279,139,7,0xfffd9f40);
  dot(c,102,31,5,0xff29bbcc);dot(c,20,148,4,0xffaa8ff6);
 }
}
