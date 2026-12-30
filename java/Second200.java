package com.dsh.nascache;
import android.app.*;
import android.content.Context;
import android.graphics.*;
import android.hardware.display.DisplayManager;
import android.os.*;
import android.view.*;

// Only non-sensitive progress is mirrored. Credentials and folder names stay on the control display.
final class Second200 implements DisplayManager.DisplayListener {
 final Setup200 owner;
 final DisplayManager manager;
 Panel panel;
 Upper204 upper;
 boolean started;
 Second200(Setup200 a){owner=a;manager=(DisplayManager)a.getSystemService(Context.DISPLAY_SERVICE);}
 void start(){
  if(manager!=null&&!started){started=true;manager.registerDisplayListener(this,new Handler(Looper.getMainLooper()));sync();}
 }
 void stop(){
  if(started){manager.unregisterDisplayListener(this);started=false;}
  dismiss();
 }
 void dismiss(){Upper204.close(this);Panel p=panel;panel=null;if(p!=null)try{p.dismiss();}catch(RuntimeException ignored){}}
 public void onDisplayAdded(int id){sync();}
 public void onDisplayRemoved(int id){sync();}
 public void onDisplayChanged(int id){sync();}
 void sync(){
  if(!started||owner.isFinishing()||owner.isDestroyed())return;
  try{
   Display here=owner.getWindowManager().getDefaultDisplay(),other=null;
   Point a=new Point(),b=new Point();here.getRealSize(a);
   for(Display d:manager.getDisplays()){
    if(here.getDisplayId()==d.getDisplayId()||!d.isValid()||d.getState()==Display.STATE_OFF||
       !DisplayPair100.allowed(d.getName(),d.toString()))continue;
    boolean duo=DisplayPair100.duo(Build.MODEL);
    if(!duo&&(d.getFlags()&Display.FLAG_PRESENTATION)==0)continue;
    d.getRealSize(b);
    if(b.x==0||b.y==0)continue;
    if(other==null||DisplayPair100.upper(b.x,b.y,a.x,a.y,duo,d.getDisplayId()==0))other=d;
   }
   if(other==null){dismiss();return;}
   if(other.getDisplayId()==0&&DisplayPair100.duo(Build.MODEL)&&(other.getFlags()&Display.FLAG_PRESENTATION)==0){
    if(panel!=null)dismiss();
    Upper204.update(this);return;
   }
   if(upper!=null)Upper204.close(this);
   if(panel!=null&&panel.getDisplay().getDisplayId()==other.getDisplayId()&&panel.isShowing()){panel.refresh();return;}
   dismiss();panel=new Panel(owner,other);panel.show();panel.refresh();
  }catch(RuntimeException unavailable){dismiss();}
 }
 static final class Panel extends Presentation {
  final Setup200 host;
  Board board;
  Panel(Setup200 a,Display d){super(a,d);host=a;}
  protected void onCreate(Bundle b){
   super.onCreate(b);
   getWindow().addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE|WindowManager.LayoutParams.FLAG_SECURE);
   board=new Board(getContext(),host);setContentView(board);
  }
  void refresh(){if(board!=null)board.invalidate();}
 }
 static final class Board extends View {
   final Setup200 host;
   int link;
   final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
   boolean darkPaper=night();
   android.graphics.drawable.Drawable paper=Style206.paper(darkPaper);
   boolean night(){return (getResources().getConfiguration().uiMode&48)==32;}
   protected void onConfigurationChanged(android.content.res.Configuration config){
    super.onConfigurationChanged(config);
    if(darkPaper!=night()){darkPaper=night();paper=Style206.paper(darkPaper);invalidate();}
   }
   Board(Context c,Setup200 who){super(c);host=who;}
   void text(Canvas c,String s,float x,float y,int size,int color,boolean center){
    p.setColor(color);p.setTextSize(size);p.setTextAlign(center?Paint.Align.CENTER:Paint.Align.LEFT);
    p.setTypeface(size>=24?Typeface.DEFAULT_BOLD:Typeface.create("sans-serif-medium",Typeface.NORMAL));
    Paint.FontMetrics fm=p.getFontMetrics();
    c.drawText(s,x,y-(fm.ascent+fm.descent)*.5f,p);
   }
   void rect(Canvas c,float x,float y,float w,float h,float radius,int tone){
    p.setColor(tone);c.drawRoundRect(x,y,x+w,y+h,radius,radius,p);
   }
   void dot(Canvas c,float x,float y,float r,int tone){p.setColor(tone);c.drawCircle(x,y,r,p);}
   // The two-bay drive and tilted cartridge from 1.5.4 ConsoleArt, with a live status lamp.
   void cartridge(Canvas c,String code,boolean ready){
    c.save();c.translate(223,7);c.scale(.365f,.365f);
    p.setColor(0x5c09192f);c.drawOval(30,185,277,216,p);
    c.save();c.rotate(-8,142,112);
    for(int i=0;i<2;i++){
     int y=124-i*57;
     rect(c,36,y,209,70,20,0xff4b319d);rect(c,36,y-7,209,66,20,0xff7958e9);
     rect(c,36,y-11,207,60,18,0xfffafaff);rect(c,44,y-5,191,48,14,0xffcec7fb);
     rect(c,57,y+10,92,17,8,0xff534090);rect(c,62,y+13,80,4,2,0xff281a5c);
     dot(c,192,y+18,6,0xff735cce);dot(c,212,y+18,6,ready?0xff00b18a:0xfff6a557);
    }
    c.restore();c.save();c.rotate(12,208,81);
    rect(c,162,17,94,112,10,0xff403476);rect(c,157,12,94,112,10,0xff6545ce);rect(c,161,14,86,103,8,0xff8e72ff);
    rect(c,169,26,70,62,6,0xffedeaff);rect(c,173,30,62,54,4,0xff2e265a);
    text(c,code,204,57,21,Color.WHITE,true);
    for(int x=179;x<=231;x+=9)rect(c,x,96,5,14,1,0xffffd68a);
    c.restore();c.restore();
   }
   // A fixed pixel-art skyline inspired by the front end's Art.scene banner.
   void landscape(Canvas c,String code,boolean ready){
    c.save();c.translate(36,92);
    Path frame=new Path();frame.addRoundRect(0,0,888,254,24,24,Path.Direction.CW);c.clipPath(frame);
    c.scale(888f/336,254f/96);
    int sky=0xff36c6b7;
    p.setColor(Color.WHITE);p.setShader(new LinearGradient(0,0,0,76,0xff26396a,sky,Shader.TileMode.CLAMP));
    c.drawRect(0,0,336,96,p);p.setShader(null);
    java.util.Random rnd=new java.util.Random(206);
    for(int i=0;i<69;i++){
     int x=125+rnd.nextInt(211),y=rnd.nextInt(49);rect(c,x,y,1,1,0,0xaaffffff);
     if(i%9==0){rect(c,x-1,y,3,1,0,0xccffffff);rect(c,x,y-1,1,3,0,0xccffffff);}
    }
    dot(c,209,33,24,0x2bffffe9);dot(c,209,33,19,0xfffbe6a1);
    for(int i=0;i<5;i++)rect(c,189,34+i*4,40,.5f+i*.33f,0,sky);
    int[] hills={0x74402464,0xaf122949,0xff102038};
    for(int level=0;level<3;level++){
     for(int x=0;x<336;x+=2){
      int y=2*(int)((54+level*13+8*Math.sin((x+level*14)*.077)+3*Math.sin(x*.24+level)+rnd.nextInt(3))/2);
      rect(c,x,y,2.2f,96-y,0,hills[level]);
      if(level==2&&x%10==0){int h=6+rnd.nextInt(12);for(int j=0;j<h;j+=2)rect(c,x-j/4,y+j-h,2+j/2,2,0,hills[level]);}
     }
    }
    rect(c,130,68,206,3,0,0xff09192f);
    for(int x=135;x<336;x+=3){
     int y=(int)(34+24*Math.abs(Math.sin((x-169)*Math.PI/100)));
     rect(c,x,y,3,1.4f,0,0xff112743);if(x%9==0)rect(c,x,y,1,68-y,0,0xff112743);
    }
    for(int x:new int[]{169,269}){rect(c,x-2,29,5,67,0,0xff09192f);rect(c,x-1,27,3,3,0,0xfffbe6a1);}
    for(int x=140;x<336;x+=10)rect(c,x,66,1.5f,1.5f,0,0xffffeead);
    p.setColor(Color.WHITE);p.setShader(new LinearGradient(0,0,204,0,new int[]{0xff122d40,0xf2153447,0x00112743},new float[]{0,.63f,1},Shader.TileMode.CLAMP));
    c.drawRect(0,0,336,96,p);p.setShader(null);cartridge(c,code,ready);c.restore();
   }
   protected void onDraw(Canvas c){
    super.onDraw(c);paper.setBounds(0,0,getWidth(),getHeight());paper.draw(c);
    float r=Math.min(getWidth()/960f,getHeight()/540f);
    c.translate((getWidth()-960*r)/2,(getHeight()-540*r)/2);c.scale(r,r);
    boolean dark=night();
    int ink=dark?0xfff2f1ff:0xff21223b,sub=dark?0xffbbb9dc:0xff626580,violet=dark?0xffc2b2ff:0xff6248d6;
    Style206.glyph(c,p,Style206.PAD,36,26,46,violet);text(c,"玩吗",95,49,31,ink,false);
    text(c,host==null?"远程连接":"我的游戏库",861,49,23,violet,true);
    String title,hint;String[] keys,values;
    if(host==null){
     title=new String[]{"登录皎月连","选择网络硬盘","准备连接","正在连接","硬盘服务可达","检查硬盘服务","正在处理"}[link];
     hint=new String[]{"请在下屏输入皎月连账号。","请在下屏选择自己的 NAS。","在下屏点连接 NAS，并确认系统授权。","请保持网络连接。","返回玩吗，选择游戏文件夹。","请检查硬盘的文件共享和 445 端口。","请在下屏查看进度，不要重复提交。"}[link];
     keys=new String[]{"远程登录","网络硬盘","文件共享"};
     values=new String[]{link==0?"待登录":link==6?"处理中":link==2?"待确认":"已登录",link==4||link==5?"已连接":link==3?"连接中":link==2?"已选择":"待选择",link==4?"可访问":link==5?"待检查":"待连接"};
    }else{
     boolean saved=Hub.current!=null,live=host.confirmed;
     title=new String[]{"想在哪儿玩？","连接网络硬盘","选择游戏文件夹","刷新游戏平台"}[host.state];
     if(saved&&host.state==0)title=live?"游戏库已连接":"游戏库已保存";
     if(host.state==2&&!host.pickingFolder)title="浏览游戏库";
     hint=new String[]{saved?(live?"在游戏前端里添加本地目录 WanMa。":"连接网络后，运行保存好的启动脚本。"):"在家直接连，出门用皎月连。","请在下屏填写硬盘地址和账号。",host.pickingFolder?"选择包含各个平台的文件夹。":"在下屏查看游戏目录。","刷新后在游戏前端里重新扫描。"}[host.state];
     keys=new String[]{"网络硬盘","游戏文件夹","本地目录"};
     values=new String[]{live||host.state==2?"已连接":host.state==1?"填写中":saved?"已保存":"待连接",host.pickingFolder?"选择中":host.state==1?"待选择":saved?"已选择":"待选择",live?"已就绪":"待检查"};
    }
    boolean online=host==null?link==4:host.confirmed;
    String tag=host==null?"皎月连":new String[]{"网络硬盘","文件共享  ·  SMB","游戏目录","平台管理"}[host.state];
    String code=host==null?"VPN":host.state==1?"SMB":host.state==2?"ROM":host.state==3?"SYNC":"NAS";
    landscape(c,code,online);
    text(c,tag,73,146,21,0xff9aefea,false);text(c,title,71,206,43,Color.WHITE,false);
    p.setTypeface(Typeface.DEFAULT);p.setTextSize(21);
    int size=Math.min(21,(int)(21*420/Math.max(1,p.measureText(hint))));
    text(c,hint,73,278,size,0xfff0f4ff,false);
    int[] icons=host==null?new int[]{Style206.ACCOUNT,Style206.DRIVE,Style206.FOLDER}:new int[]{Style206.DRIVE,Style206.FOLDER,Style206.PAD};
    for(int i=0;i<3;i++){
     int x=72+i*306;
     boolean done=values[i].startsWith("已")||values[i].equals("可访问");
     int tone=done?(dark?0xff65e3c9:0xff00755f):violet;
     dot(c,x,410,32,dark?0xff393454:0xffffffff);
     Style206.glyph(c,p,icons[i],x-18,392,36,tone);
     text(c,keys[i],x+49,390,19,sub,false);text(c,values[i],x+49,426,27,done?tone:ink,false);
     if(i<2){
      int edge=dark?0xff665e88:0xffc3bce1;
      rect(c,x+170,409,71,3,1,edge);dot(c,x+241,410,4,edge);
     }
    }
    rect(c,36,467,888,1,0,dark?0xff474361:0xffd4cfe8);
    String foot=host==null?"皎月连负责连回家，访问共享文件夹还需要硬盘账号。":
      host.state==1?"默认端口 445，登录后从共享列表选择文件夹。":
      host.state==3?"刷新只更新目录，不会改动硬盘上的游戏。":
      "内部存储 / WanMa   ·   游戏目录只读，请把存档保存在本机。";
    text(c,foot,38,500,19,sub,false);
   }
  }
}
