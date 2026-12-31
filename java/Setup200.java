package com.dsh.nascache;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.Executors;

public final class Setup200 extends Activity {
 int BG=0xfff6f6fb,INK=0xff21223b,MUTE=0xff626580,TEAL=0xff6248d6,EDGE=0xffd4d0ed,WHITE=0xffffffff,SOFT=0xfff5f4fc;
 boolean dark,confirmed,pickingFolder;
 Second200 second;
 final Motion217 surface217=new Motion217();
 protected void onStart(){super.onStart();if(second==null)second=new Second200(this);second.start();}
 protected void onStop(){if(second!=null)second.stop();confirmed=false;super.onStop();}
 // A system script picker can run entirely on the other display.
 // Recheck the local mount on return, without discarding a form in progress.
 @Override public void onWindowFocusChanged(boolean focused){
  super.onWindowFocusChanged(focused);
  if(focused&&state==0&&!busy&&linkButton!=null&&page!=null&&!isFinishing()&&!isDestroyed()){
   Hub h=Hub.current;
   if(h!=null&&mapped217!=MountAccess.consistent(this,h))home();
  }
 }
 void setReady(boolean ready){confirmed=ready;if(second!=null)second.sync();}
 boolean remote,prime217,hasScript217,mapped217,lite220;
 LinearLayout page,body;
 TextView note;
 EditText host,share,user,pass;
 CheckBox remember;
 boolean vpn,busy;
 int state;
 byte[] script;
 Hub candidate,exportTarget;
 boolean exportReplace;
 String previousId;
 Button linkButton,save211;
 @Override public void dump(String prefix,FileDescriptor fd,PrintWriter writer,String[] args){
  writer.println("PAGE="+state+" READY="+confirmed);
  if(state==0&&!busy)Portable208.position(writer,"SCRIPT",save211);
  if(state==0&&linkButton!=null&&linkButton.isShown()){
   Rect rect=new Rect();
   if(linkButton.getGlobalVisibleRect(rect)&&rect.height()>=dp(30)){
    int[] point=new int[2];linkButton.getLocationOnScreen(point);
    writer.println("REMOTE_BUTTON="+(point[0]+linkButton.getWidth()/2)+","+(point[1]+linkButton.getHeight()/2));
   }
  }
 }
 long installedAt(){
  try{return getPackageManager().getPackageInfo(getPackageName(),0).lastUpdateTime;}catch(Exception e){return 0;}
 }
 void commitExport(Hub target,boolean replace,String oldId,String location)throws Exception{
  guard(target);
  Hub.TASK_LOCK.lock();
  try{
   Portable208.changing=true;
   if(Transfer.running||NasProvider.reading())throw new Path204.Problem("文件正在使用中，请稍后重新保存");
   synchronized(Hub.class){
   if(isDestroyed()||Thread.currentThread().isInterrupted()||replace&&Mounted.live())throw new IOException();
   Hub old=Hub.get(this);
   if(!oldId.equals(old==null?"":old.id)||!replace&&!target.id.equals(oldId))throw new Path204.Problem("设置已变化，新脚本未启用，请重新导出。");
   SharedPreferences prefs=Hub.prefs(this);
   SharedPreferences.Editor edit=prefs.edit();
   if(replace)edit.putString("profile",Hub.encodeProfile(this,target));
   boolean hadProfile=prefs.contains("profile"),hadFile=prefs.contains("lastScript");
   boolean hadVersion=prefs.contains("scriptVersion"),hadInstall=prefs.contains("scriptInstall");
   String before=prefs.getString("profile",""),oldFile=prefs.getString("lastScript","");
   int oldVersion=prefs.getInt("scriptVersion",0);long oldInstall=prefs.getLong("scriptInstall",0);
   if(!edit.putString("lastScript",location).putInt("scriptVersion",Tools200.VERSION).putLong("scriptInstall",installedAt()).commit()){
    SharedPreferences.Editor rollback=prefs.edit();
    if(hadProfile)rollback.putString("profile",before);else rollback.remove("profile");
    if(hadFile)rollback.putString("lastScript",oldFile);else rollback.remove("lastScript");
    if(hadVersion)rollback.putInt("scriptVersion",oldVersion);else rollback.remove("scriptVersion");
    if(hadInstall)rollback.putLong("scriptInstall",oldInstall);else rollback.remove("scriptInstall");
    if(!rollback.commit())throw new Path204.Problem("存储异常，无法确认原设置。请勿运行脚本，请检查本机剩余空间。");
    throw new Path204.Problem("本机设置未保存，新脚本未启用。");
   }
   if(replace)Hub.install(this,target);
   }
  }finally{Portable208.changing=false;Hub.TASK_LOCK.unlock();}
 }
 final java.util.concurrent.ExecutorService io=Executors.newSingleThreadExecutor();
 int dp(int n){return Math.round(getResources().getDisplayMetrics().density*n);}
 boolean wide(){return getResources().getConfiguration().screenWidthDp>=640;}
 GradientDrawable box(int col,int edge){
  GradientDrawable d=new GradientDrawable();d.setColor(col);d.setCornerRadius(dp(19));d.setStroke(dp(1),edge);return d;
 }
 <T extends View>T put(LinearLayout l,T v,int margin){
  LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(margin);l.addView(v,p);return v;
 }
 TextView text(LinearLayout l,String s,int size,int col,boolean bold){
  TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(col);v.setLineSpacing(dp(1),1.06f);
  if(bold)v.setTypeface(Typeface.DEFAULT_BOLD);return put(l,v,5);
 }
 LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
 LinearLayout row(LinearLayout p){LinearLayout l=column();l.setOrientation(LinearLayout.HORIZONTAL);return put(p,l,0);}
 LinearLayout card(String title){
  LinearLayout l=column();l.setBackground(box(WHITE,EDGE));int pad=dp(16);l.setPadding(pad,dp(9),pad,pad);
  int kind=state==3?Style206.REFRESH:state==2?Style206.FOLDER:state==1?(body.getChildCount()==0?Style206.DRIVE:Style206.ACCOUNT):
   title.equals("在家玩")?Style206.HOME:title.equals("在外玩")?Style206.REMOTE:body.getChildCount()==0?Style206.DRIVE:Style206.FOLDER;
  TextView heading=text(l,title.replaceFirst("^0[12] +",""),18,INK,true);
  Style206.icon(heading,kind,TEAL,23);heading.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
  l.setElevation(dp(2));put(body,l,12);
  if(wide()&&body.getOrientation()==LinearLayout.HORIZONTAL){
   LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.topMargin=dp(10);if(body.getChildCount()>1)lp.leftMargin=dp(14);l.setLayoutParams(lp);
  }
  return l;
 }
 Button button(LinearLayout l,String title,boolean primary,Runnable action){
  Button b=new Button(this);b.setAllCaps(false);b.setText(title);b.setTextSize(15);b.setTypeface(Typeface.DEFAULT_BOLD);b.setMinHeight(dp(48));
  b.setTextColor(primary?Color.WHITE:TEAL);b.setPadding(dp(9),dp(8),dp(9),dp(8));b.setGravity(Gravity.CENTER);
  b.setBackground(Style206.control(this,primary?0xff6245c8:SOFT,primary?0xff6245c8:EDGE,primary?0xff4c36ae:WHITE));
  b.setFocusable(true);
  b.setOnClickListener(v->{if(!busy)action.run();else say("正在处理上一步，请稍候");});put(l,b,10);
  if(l.getOrientation()==LinearLayout.HORIZONTAL){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.topMargin=dp(10);p.leftMargin=l.getChildCount()>1?dp(8):0;b.setLayoutParams(p);}
  return b;
 }
 EditText edit(LinearLayout l,String caption,String hint,boolean secret){
  text(l,caption,13,MUTE,true);EditText v=new EditText(this);v.setSingleLine();v.setSaveEnabled(false);
  v.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
  v.setInputType(InputType.TYPE_CLASS_TEXT|(secret?InputType.TYPE_TEXT_VARIATION_PASSWORD:InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS));
  v.setTextColor(INK);v.setHintTextColor(MUTE);v.setTextSize(16);v.setHint(hint);v.setPadding(dp(12),dp(10),dp(12),dp(10));v.setMinHeight(dp(48));
  v.setBackground(Style206.control(this,SOFT,EDGE,WHITE));return put(l,v,4);
 }
 void screen(int which,String title,String detail,boolean two){
  int motion=page==null?0:which==0?-1:1;
  state=which;if(which!=2)pickingFolder=false;if(second!=null)second.sync();ScrollView scroll=new ScrollView(this);scroll.setBackground(Style206.paper(dark));scroll.setFillViewport(true);
  LinearLayout container=column();container.setGravity(Gravity.CENTER_HORIZONTAL);scroll.addView(container);
  // The window decor already fits system bars. Measure within the actual control window.
  page=new LinearLayout(this){
   protected void onMeasure(int w,int h){
    int width=Math.min(MeasureSpec.getSize(w),dp(970));
    super.onMeasure(MeasureSpec.makeMeasureSpec(width,MeasureSpec.EXACTLY),h);
   }
  };
  page.setOrientation(LinearLayout.VERTICAL);container.addView(page,new LinearLayout.LayoutParams(-1,-2));
  page.setPadding(dp(18),dp(12),dp(18),dp(24));page.setFocusableInTouchMode(true);
  LinearLayout header=row(page);header.setGravity(Gravity.CENTER_VERTICAL);header.setBaselineAligned(false);
  TextView heading=text(header,title,wide()?23:22,INK,true);heading.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
  heading.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));Style206.icon(heading,Style206.PAD,TEAL,31);
  TextView brand=text(header,"玩吗",16,TEAL,true);brand.setLayoutParams(new LinearLayout.LayoutParams(-2,-2));brand.setPadding(dp(8),0,0,0);
  note=text(page,detail,14,MUTE,false);note.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
  body=new LinearLayout(this){
   protected void onMeasure(int w,int h){
    boolean split=two&&MeasureSpec.getSize(w)>=dp(604);
    int target=split?HORIZONTAL:VERTICAL;
    if(getOrientation()!=target){
     setOrientation(target);
     for(int i=0;i<getChildCount();i++){
      LinearLayout.LayoutParams lp=(LinearLayout.LayoutParams)getChildAt(i).getLayoutParams();
      lp.width=split?0:-1;lp.weight=split?1:0;lp.leftMargin=split&&i>0?dp(14):0;lp.topMargin=dp(12);
     }
    }
    super.onMeasure(w,h);
   }
  };
  body.setOrientation(wide()&&two?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);put(page,body,0);
  surface217.show(this,scroll,motion);page.requestFocus();
  LinearLayout controls=body;
  scroll.post(()->{if(controls==body&&!scroll.isInTouchMode()&&page.isFocused())controls.requestFocus(View.FOCUS_DOWN);});
 }
 void say(String s){note.setText(s);Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
 interface Work {Runnable run()throws Exception;}
 void task(String title,String fail,Work work){
  if(busy)return;busy=true;note.setText(title);
  io.submit(()->{try{Runnable done=work.run();runOnUiThread(()->{busy=false;if(!isDestroyed())done.run();});}
  catch(Exception e){runOnUiThread(()->{busy=false;if(!isDestroyed())say(Path204.explain(e,fail));});}});
 }
 protected void onCreate(Bundle s){super.onCreate(s);getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
  dark=(getResources().getConfiguration().uiMode&48)==32;
  if(dark){BG=0xff17182a;INK=0xfff2f1ff;MUTE=0xffbbb9dc;TEAL=0xffc2b2ff;EDGE=0xff575478;WHITE=0xff282941;SOFT=0xff312e50;}
  Entry204.prepareWindow(this,BG);
  getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
  if(!dark)getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
  home();
  Hub init=Hub.get(this);
  if(init!=null){
   if(getIntent().getBooleanExtra("refresh208",false))refresh(init);
   else if(getIntent().getBooleanExtra("route217",false))routes(init);
  }
 }
 protected void onDestroy(){if(pass!=null)pass.setText("");io.shutdownNow();super.onDestroy();}
 @Override public void finish(){super.finish();Entry204.afterClose(this);}
 void openLink216(){
  if(!Tunnel200.NATIVE){Tunnel200.open(this);return;}
  // Keep the existing control task and back stack when opening its child.
  Intent next=new Intent().setClassName(this,"com.dsh.nascache.Settings111").addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
  if(Entry204.controls(this)!=null)next.addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION);
  startActivity(next);
 }
 public void onBackPressed(){if(busy){say("正在处理，请稍候");return;}if(state==0)finish();else home();}
 void home(){
  if(pass!=null)pass.setText("");prime217=false;lite220=false;hasScript217=false;mapped217=false;confirmed=false;
  start220=null;candidate=null;script=null;exportTarget=null;previousId=null;linkButton=null;pass=null;host=null;share=null;user=null;
  Hub h=Hub.get(this);
  if(h==null){
   screen(0,"想在哪儿玩？","首次大规模扫描建议在家用局域网。先连接硬盘，再选择能看到各平台的那一层。",true);
   LinearLayout l=card("在家玩");
   text(l,"掌机和网络硬盘连着同一个路由器。填硬盘地址和账号，登录后从列表选文件夹。",15,MUTE,false);
   button(l,"连接家里的硬盘",true,()->{remote=false;form(null);});
   LinearLayout r=card("在外玩");
   text(r,"用皎月连连回家。选择自己的设备，等连接成功后再回来。",15,MUTE,false);
   linkButton=button(r,Tunnel200.NATIVE?"第一步   连接皎月连":"第一步   打开皎月连",true,()->{try{openLink216();}catch(Exception e){say("请先安装官方皎月连，再回来点这里");}});
   button(r,"第二步   选择游戏文件夹",false,()->{remote=true;if(Tunnel200.NATIVE&&Tunnel200.peer(this).isEmpty()){say("还没连上家里的硬盘，请先完成第一步");return;}form(null);});
   text(page,"首次使用需要开启网络硬盘的文件共享（SMB）。映射到本地需要系统支持以管理员身份运行脚本（Root）。",14,MUTE,false);
   return;
  }
  SharedPreferences paths=Hub.prefs(this);
  String last=paths.getInt("scriptVersion",0)==Tools200.VERSION&&paths.getLong("scriptInstall",-1)==installedAt()?paths.getString("lastScript",""):"";
  mapped217=MountAccess.consistent(this,h);hasScript217=!last.isEmpty();
  screen(0,"我的游戏库",mapped217?"本机已有 WanMa。首次扫描建议使用局域网，先试一个小平台。":
   hasScript217?"脚本已保存。开机先选连接方式，连好后运行一次原脚本。":"升级或重装后，请重新保存本机脚本。浏览和下载无需 Root。",true);
  LinearLayout a=card("01   连接方式");
  text(a,mode(h)+"   ·   "+h.login.share+" / "+h.base,15,INK,true);
  button(a,"切换连接方式",true,()->routes(h));
  linkButton=button(a,Tunnel200.NATIVE?"内置皎月连":"打开皎月连",false,this::openRemote);
  button(a,"更换硬盘或文件夹",false,()->{remote=Route217.remote(h);form(h);});
  button(a,"浏览游戏库",false,()->browse(h,false));
  LinearLayout b=card("02   前端读取 WanMa");
  text(b,"首次扫描可能很慢。请先用局域网，在前端选 WanMa 下的一个小平台。",14,MUTE,false);
  if(hasScript217)text(b,"当前脚本   "+last,13,TEAL,true);
  if(!hasScript217)save211=button(b,"保存启动脚本 nas.sh",true,()->build(h,false));
  button(b,mapped217?"首次扫描准备":"检查游戏目录",true,()->{if(MountAccess.consistent(this,h))platforms(h,true);else check(h);});
  LinearLayout r=row(b);button(r,"增删后刷新",false,()->refresh(h));button(r,"脚本怎么用",false,this::instructions);
  if(hasScript217)save211=button(b,"重新保存 nas.sh",false,()->build(h,false));
  button(b,"复制本地目录路径",false,()->{
   getSystemService(android.content.ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("本地目录",Path204.ABS));say("已复制 "+Path204.ABS);
  });
  button(a,"返回游戏库",false,this::finish);
  button(a,"忘记这块网络硬盘",false,()->forget());
  text(page,"WanMa 只读，存档请放在本机其他目录。浏览和下载无需运行脚本。",13,MUTE,false);
 }
 String mode(Hub h){return Route217.remote(h)?"皎月连":h.id.startsWith("lan-")&&!Tunnel200.NATIVE&&!h.id.contains("~")?"已保存地址":"局域网";}
 void instructions(){
  new Dialog211(this).setTitle("生成一次，每次开机运行一次").setMessage("① 先选局域网或皎月连。自动连接只负责联网，不会运行脚本。\n\n② 用系统 Root 入口运行当前 nas.sh。WanMa 已挂载就不用再运行。\n\n③ 升级、重装、换机、换硬盘或根目录、脚本丢失时重新保存。在线切换同一库成功，或只增删游戏，都不用重做。\n\n④ 首扫建议在局域网分平台进行。若已添加整个 WanMa，请勿再重复添加子目录。").setPositiveButton("知道了",null).show();
 }
 void openRemote(){try{openLink216();}catch(Exception e){say("请先安装官方皎月连客户端");}}
 void routes(Hub h){
  mapped217=MountAccess.consistent(this,h);
  screen(4,"切换连接方式","当前使用"+mode(h)+"。更换另一块硬盘或游戏根目录，请返回连接设置。",true);
  LinearLayout a=card("在家玩");
  text(a,"掌机和硬盘连同一个路由器，使用硬盘的局域网 IP。首扫大库推荐。",15,MUTE,false);
  button(a,"使用局域网",true,()->chooseRoute(h,false));
  LinearLayout b=card("在外玩");
  text(b,"先连好皎月连，再切到同一台硬盘。自动连接不等于自动挂载。",15,MUTE,false);
  button(b,Tunnel200.NATIVE?"管理皎月连":"打开皎月连",false,this::openRemote);
  button(b,"使用皎月连",true,()->chooseRoute(h,true));
  text(page,mapped217&&!Tunnel200.NATIVE?"外部 VPN 的路由由系统管理。换到外部 VPN 请在运行脚本前操作。":mapped217?"在线切换前请退出游戏、扫描和下载，保持原连接可用。核对为同一硬盘和目录后，原脚本、缓存与目录继续用。":"还没挂载时可直接改选，重新验证硬盘并生成新脚本。请使用最新保存的那份。",14,MUTE,false);
  button(page,"返回连接设置",false,this::home);
 }
 void chooseRoute(Hub h,boolean out){
  remote=out;
  if(out&&Tunnel200.NATIVE&&Tunnel200.peer(this).isEmpty()){say("请先点「管理皎月连」，连接已保存的 NAS 后返回。");return;}
  if(!Mounted.live()){if(Route217.remote(h)==out&&(Tunnel200.NATIVE||out)&&(!out||!Tunnel200.NATIVE||Tunnel200.matches(this,h.id,h.login.host))){home();say("当前已经选择此连接方式。需要改地址，请选「更换硬盘或文件夹」。");return;}form(h);return;}
  if(!MountAccess.consistent(this,h)){say("无法确认当前挂载，请先检查游戏目录。");return;}
  if(out&&!Tunnel200.NATIVE){say("外部 VPN 的路由由系统管理，请在运行脚本前切换，或使用内置版。");return;}
  screen(4,out?"切换到皎月连":"切换到局域网","仅限同一台硬盘、同一账号和原文件夹。请保留当前连接。",false);
  LinearLayout a=card("核对目标地址");
  final EditText addr=edit(a,"目标硬盘 IP（默认端口 445）","填写自己确认的局域网 IP",false);
  if(out){addr.setText(Tunnel200.peer(this)+":445");addr.setEnabled(false);}
  text(a,"退出游戏和扫描，确认地址可信后继续。无需重启或重跑脚本。",14,MUTE,false);
  button(a,"核对并切换",true,()->{
   try{
    String dest=Path204.resolve(addr.getText().toString(),"");
    if(dest.contains("/")||!Route217.privateIp(dest.split(":")[0])){say("请只填写内网 IP 和可选端口");return;}
    if(dest.split(":")[0].equals(h.login.host)){say("已经是这个地址，不需要切换。");return;}
    new Dialog211(this).setTitle("确认是同一台硬盘？").setMessage("目标   "+dest+"\n将使用已保存的硬盘登录验证此地址。请先确认地址可信，核对通过后同时更改本次和下次连接。")
    .setNegativeButton("取消",null).setPositiveButton("确认切换",(d,w)->task("正在核对硬盘和文件夹…","未能切换，请检查原连接和新地址",()->{
     Route217.change(this,h,dest,out);
     return ()->{home();say("已切换。前端目录不变，不用重跑脚本。");};
    })).show();
   }catch(Exception e){say(Path204.explain(e,"请检查 IP 和端口"));}
  });
  button(a,"返回",false,()->routes(h));
 }
 void forget(){
  if(Mounted.live()){say("请在下次开机运行脚本前清除设置");return;}
  new Dialog211(this).setTitle("忘记这块网络硬盘？").setMessage("仅清除本机保存的硬盘账号和文件夹设置。旧脚本将失效，硬盘上的游戏不会被删除。")
   .setPositiveButton("清除",(d,w)->{try{if(Transfer.running||NasProvider.reading())throw new IOException();Hub.set(this,null);Hub.prefs(this).edit().remove("lastScript").apply();home();}catch(Exception e){say("清除失败");}}).setNegativeButton("取消",null).show();
 }
 void form(Hub old){
  if(Mounted.live()){say("换另一块硬盘或根目录请在下次挂载前操作。同一台硬盘请用「切换连接方式」。");return;}
  screen(1,remote?"皎月连 · 硬盘登录":"局域网 · 硬盘登录","请填硬盘的共享账号。连接后从列表选共享，再进入能看到各平台的那一层。",true);
  LinearLayout a=card("01   共享位置");
  String peer=remote?Tunnel200.peer(this):"";
  host=edit(a,"硬盘地址","例如 192.0.2.20",false);
  text(a,"不用填共享名。登录后，点选硬盘上的共享文件夹。",14,MUTE,false);
  LinearLayout manual=column();
  button(a,"手动路径（可选）",false,()->{
   boolean hide=manual.getVisibility()==View.VISIBLE;
   if(hide)share.setText("");manual.setVisibility(hide?View.GONE:View.VISIBLE);
  });
  put(a,manual,4);manual.setVisibility(View.GONE);
  share=edit(manual,"共享名或完整路径","例如 Games 或 Games/Roms",false);
  text(manual,"支持 SMB 和 Windows 网络路径。收起后改为从列表选择。",13,MUTE,false);
  if(old!=null&&Route217.remote(old)==remote)host.setText(old.login.host+":"+old.login.port);
  if(!peer.isEmpty())host.setText(peer+":445");
  if(remote&&Tunnel200.NATIVE)text(a,peer.isEmpty()?"未检测到已握手的内置隧道。远程使用请先返回连接。":"已填入皎月连分配的 NAS 地址。",13,TEAL,false);
  if(!remote)text(a,"在硬盘管理应用的网络设置中查看地址。共享端口默认 445，改过时在地址后加 :端口。",13,MUTE,false);
  else if(!Tunnel200.NATIVE)text(a,"填写皎月连显示的组网地址。",13,MUTE,false);
  LinearLayout b=card("02   硬盘账号");
  user=edit(b,"网络硬盘用户名","建议使用只读账号",false);pass=edit(b,"网络硬盘密码","仅在本机输入",true);
  remember=new CheckBox(this);remember.setText("在这台掌机上加密记住账号和密码");remember.setTextColor(INK);styleCheck(remember);put(b,remember,6);
  button(b,"连接并选择游戏文件夹",true,this::verify);button(b,"返回",false,this::home);
 }
 void verify(){
  try{
   String server=host.getText().toString().trim(),shared=share.getText().toString().trim(),name=user.getText().toString().trim(),secret=pass.getText().toString();
   if(name.isEmpty()||name.endsWith("\\")||secret.isEmpty()){say("请填写网络硬盘的用户名和密码");return;}
   if(name.length()>256||secret.length()>1024||shared.length()>2048||server.length()>2048){say("内容过长，请检查账号和路径");return;}
   if(!remember.isChecked()){new Dialog211(this).setTitle("允许在这台掌机上记住登录？").setMessage("运行启动脚本需要读取硬盘。账号和密码仅在确认文件夹后加密保存，脚本里不含密码。以后可在连接设置中选择忘记。").setPositiveButton("同意并继续",(d,w)->{remember.setChecked(true);verify();}).setNegativeButton("返回",null).show();return;}
   String resolved=Path204.resolve(server,shared);
   boolean choose=resolved.indexOf('/')<0;
   String addr=choose?resolved+"/_":resolved;
   NetShare.Address target=NetShare.parse(addr);
   if(remote&&Tunnel200.NATIVE&&(!target.host.equals(Tunnel200.peer(this))||target.port!=445)){say("请使用远程连接成功后自动填入的地址和端口");return;}
   String id=Route217.token(this,remote);
   if(id.isEmpty()){say("连接已变化，请先重新连接选定的硬盘");return;}
   Hub h=new Hub(addr,name,secret,id,true);
   if(!choose){browse(h,true);return;}
   task("正在读取共享文件夹…","无法列出共享，请检查连接，或展开手动路径。",()->{
    guard(h);
    List<String> folders;
    try(NetShare smb=h.login.open()){folders=smb.folders204();}
    return ()->new Dialog211(this).setTitle("选择共享文件夹")
      .setItems(folders.toArray(new String[0]),(d,i)->{
       try{browse(new Hub(resolved+"/"+folders.get(i),h.user,h.pass,h.id,true),true);}
       catch(Exception e){say("此共享不可用，请重新选择");}
      }).setNegativeButton("返回",null).show();
   });
  }catch(Exception e){say(Path204.explain(e,"请检查硬盘地址、端口和路径"));}
 }
 void guard(Hub h)throws Exception{
  if(h.id.startsWith("vpn-")&&!Tunnel200.matches(this,h.id,h.login.host))
   throw new Path204.Problem("连接未就绪或目标已变化。请重新连接原硬盘，换机或旧版升级请重新选择并验证。");
 }
 void browse(Hub h,boolean picking){
  task("正在读取游戏文件夹…","读取失败，请检查网络和文件夹读取权限",()->{
   guard(h);List<NetShare.Entry> entries;
   try(NetShare s=h.login.open()){entries=s.list(h.base);}
   entries.sort((a,b)->a.directory==b.directory?a.name.compareToIgnoreCase(b.name):a.directory?-1:1);
   return ()->{if(pass!=null)pass.setText("");candidate=h;
    pickingFolder=picking;screen(2,picking?"选择游戏文件夹":"游戏库",h.login.share+"  /  "+h.base,false);
    LinearLayout l=card(picking?"选择能看到各个平台的文件夹":"目录内容  ·  "+entries.size()+" 项");
    if(picking&&h.base.isEmpty())text(l,"请进入一个子文件夹再生成脚本，例如 Roms。",14,MUTE,false);
    if(picking&&!h.base.isEmpty()){
     int count=0;for(NetShare.Entry e:entries)if(e.directory&&Plan200.part(e.name))count++;
     final int folders=count;
     text(l,folders>0?"这里有 "+folders+" 个子文件夹。看到 GB、GBA 等平台并排时就选这里，不必再进入单个平台。":"没有子文件夹。如果这里只能看到游戏文件，请返回上一级。",14,MUTE,false);
     button(l,"选这里，生成启动脚本",true,()->{
      if(folders>0){build(h,true);return;}
      new Dialog211(this).setTitle("确认选择这一层？").setMessage("这里没有平台文件夹，刷新平台列表会是空的。仍要继续吗？").setNegativeButton("重新选择",null).setPositiveButton("继续",(d,w)->build(h,true)).show();
     });
    }
    LinearLayout r=row(l);
    Hub saved=Hub.get(this);
    if(!h.base.isEmpty()&&(picking||saved!=null&&!saved.base.equals(h.base)))button(r,"上一级",false,()->go(h,h.base.substring(0,Math.max(0,h.base.lastIndexOf('/'))),picking));
    button(r,"回到首页",false,this::home);
    List<NetShare.Entry> shown=new ArrayList<>();int files=0;
    for(NetShare.Entry e:entries){
     if(e.directory&&Plan200.part(e.name))shown.add(e);
     else if(!picking&&!e.directory&&files++<100)shown.add(e);
    }
    if(files>100)text(l,"文件仅预览前 100 个",13,MUTE,false);
    directoryPage(put(l,column(),0),h,picking,shown,0);
   };
  });
 }
 void directoryPage(LinearLayout list,Hub h,boolean picking,List<NetShare.Entry> shown,int start){
  list.removeAllViews();
  if(shown.isEmpty()){text(list,picking?"没有更多子目录":"没有可显示的内容",14,MUTE,false);return;}
  final int size=24,end=Math.min(start+size,shown.size());
  if(shown.size()>size){
   text(list,"第 "+(start/size+1)+" / "+((shown.size()+size-1)/size)+" 页",14,MUTE,true);
   pageButtons(list,h,picking,shown,start,size);
  }
  for(int i=start;i<end;i++){
   NetShare.Entry e=shown.get(i);
   if(e.directory){Button item=button(list,e.name+"    ›",false,()->go(h,e.path,picking));item.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);Style206.icon(item,Style206.FOLDER,TEAL,20);}
   else text(list,e.name,14,MUTE,false);
  }
  if(shown.size()>size)pageButtons(list,h,picking,shown,start,size);
 }
 void pageButtons(LinearLayout list,Hub h,boolean picking,List<NetShare.Entry> shown,int start,int size){
  LinearLayout nav=row(list);
  if(start>0)button(nav,"上一页",false,()->turnPage(list,h,picking,shown,start-size));
  if(start+size<shown.size())button(nav,"下一页",false,()->turnPage(list,h,picking,shown,start+size));
 }
 void turnPage(LinearLayout list,Hub h,boolean picking,List<NetShare.Entry> shown,int start){
  directoryPage(list,h,picking,shown,start);
  Motion217.enter(list,2);
  list.post(()->{
   if(!list.isAttachedToWindow())return;
   if(!list.isInTouchMode())list.requestFocus(View.FOCUS_DOWN);
   list.requestRectangleOnScreen(new Rect(0,0,list.getWidth(),dp(110)),true);
  });
 }
 void go(Hub h,String path,boolean picking){try{
  if(!path.isEmpty()&&!Plan200.folder(path))throw new IOException();
  browse(new Hub(h.login.host+":"+h.login.port+"/"+h.login.share+(path.isEmpty()?"":"/"+path),h.user,h.pass,h.id,true),picking);
 }catch(Exception e){say("不支持这个目录名称");}}
 void build(Hub h,boolean save){
  Hub existing=Hub.get(this);String oldId=existing==null?"":existing.id;
  task("校验工具和游戏目录…","生成失败。请检查网络和掌机型号，或重新安装完整安装包",()->{
   guard(h);
   if(h.base.isEmpty()||!Plan200.folder(h.base)||save&&Mounted.live())throw new IOException();
   try(NetShare s=h.login.open()){s.list(h.base);}
   String abi=Build.SUPPORTED_64_BIT_ABIS[0];
   if(Tunnel200.NATIVE){
    ProcessBuilder prop=new ProcessBuilder("/system/bin/getprop","ro.product.cpu.abilist64");
    java.lang.Process r=prop.start();
    try(BufferedReader rd=new BufferedReader(new InputStreamReader(r.getInputStream()))){
     String v=rd.readLine();if(v!=null&&!v.isEmpty())abi=v.split(",")[0];
    }finally{r.destroy();}
   }
   boolean x86=abi.equals("x86_64"),bridge=x86&&Tunnel200.NATIVE;
   if(!x86&&!abi.equals("arm64-v8a"))throw new IOException();
   String pkg,tool,template;
   try(InputStream apk=new FileInputStream(getApplicationInfo().sourceDir);InputStream bin=new FileInputStream(new File(getApplicationInfo().nativeLibraryDir,bridge?"libydemu.so":"libydmount.so"));InputStream t=getAssets().open("nas.template")){
    pkg=Plan200.hash(apk);tool=Plan200.hash(bin);template=new Scanner(t,"UTF-8").useDelimiter("\\A").next();
   }
   if(!tool.equals(x86?Tools200.X:Tools200.A))throw new IOException();
   byte[] bodyBytes=Plan200.render(template,getApplicationInfo().uid,Plan200.key(h.id),pkg,tool,x86,bridge).getBytes("UTF-8");
   if(isDestroyed()||Thread.currentThread().isInterrupted())throw new IOException();
   byte[] data=bodyBytes;
   if(DisplayPair100.duo(Build.MODEL)||!new File("/system/bin/content").exists()){
    File payload=new File(getFilesDir(),Plan200.payloadName(bodyBytes));
    data=Plan200.localEntry(payload.getAbsolutePath(),bodyBytes);
    android.util.AtomicFile privateCopy=new android.util.AtomicFile(payload);
    FileOutputStream writer=privateCopy.startWrite();
    try{writer.write(bodyBytes);privateCopy.finishWrite(writer);}
    catch(Exception e){privateCopy.failWrite(writer);throw e;}
    if(!Arrays.equals(bodyBytes,privateCopy.readFully()))throw new IOException();
   }
   final byte[] finalData=data;
   String auto=null;
   if(Build.VERSION.SDK_INT>=29)try{auto=Downloads203.write(this,data);}catch(Exception unavailable){}
   if(auto!=null){
    final String file=auto;commitExport(h,save,oldId,file);
    return ()->{home();new Dialog211(this).setTitle("启动脚本已保存并校验").setMessage(file+"\n\n每次开机联网后，以 Root 身份运行一次上面的文件。平时无需重新生成。首次扫描可能很慢，请先在局域网用一个小平台测试，再分批添加。").setPositiveButton("知道了",null).show();};
   }
   return ()->{script=finalData;exportTarget=h;previousId=oldId;exportReplace=save;
    try{startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE,"nas.sh"),200);}
    catch(Exception e){home();say("系统没有可用的文件保存器");}
   };
  });
 }
 protected void onActivityResult(int code,int result,Intent data){
  super.onActivityResult(code,result,data);if(code!=200)return;
  byte[] content=script;Hub target=exportTarget;String oldId=previousId;boolean replace=exportReplace;home();
  if(result!=RESULT_OK||data==null||data.getData()==null||content==null||target==null||oldId==null){say("未导出，原设置保持不变");return;}
  Uri uri=data.getData();
  task("正在保存…","保存或回读失败，请重新导出",()->{
   try(ParcelFileDescriptor desc=getContentResolver().openFileDescriptor(uri,"r")){
    if(desc==null||desc.getStatSize()!=0)throw new Path204.Problem("请另存为新的空文件，原设置未更改。");
   }
   try(OutputStream stream=getContentResolver().openOutputStream(uri,"wt")){stream.write(content);}
   try(InputStream in=getContentResolver().openInputStream(uri)){if(!Plan200.hash(in).equals(Plan200.hash(new ByteArrayInputStream(content))))throw new IOException();}
   commitExport(target,replace,oldId,"系统文件选择器中选定的位置");
   return ()->{home();new Dialog211(this).setTitle("脚本已保存并校验").setMessage("每次开机连好硬盘，以 Root 身份运行一次当前脚本。首扫建议在局域网分批添加 WanMa 下的平台。").setPositiveButton("知道了",null).show();};
  });
 }
 void check(Hub h){
  setReady(false);task("正在检查游戏文件夹…","找不到本机游戏文件夹，请先连接硬盘并运行启动脚本",()->{
   if(MountProvider.command(h,6,null)!=0)throw new IOException();
   boolean visible=Mounted.live();return ()->{if(visible)home();setReady(visible);say(visible?"已连上游戏库，文件夹已更新":"能读取硬盘，暂时看不到本机游戏文件夹");};
  });
 }
 void styleCheck(CheckBox b){
  b.setTextSize(16);b.setMinHeight(dp(50));b.setPadding(dp(8),dp(6),dp(8),dp(6));
  b.setButtonTintList(android.content.res.ColorStateList.valueOf(TEAL));
  b.setBackground(Style206.control(this,SOFT,EDGE,WHITE));b.setFocusable(true);
 }
 void refresh(Hub h){platforms(h,false);}
 void platforms(Hub h,boolean prime){
  if(!MountAccess.consistent(this,h)){say("还没有可用的 WanMa，请先连好硬盘并运行本机脚本。");return;}
  task("正在读取平台列表…","无法读取平台，请检查网络和启动脚本",()->{
   guard(h);if(MountProvider.command(h,6,null)!=0)throw new IOException();
   List<String> dirs=new ArrayList<>();try(NetShare s=h.login.open()){for(NetShare.Entry e:s.list(h.base))if(e.directory&&Plan200.part(e.name))dirs.add(e.name);}
   Collections.sort(dirs);return ()->{
    lite220=false;prime217=prime;setReady(Mounted.live());screen(3,prime?"首次扫描准备":"增删后刷新",prime?
    "建议在局域网只勾一个较小的平台。先建立本机目录索引，完成后再到游戏前端扫描。":
    "新增、删除或改名后，勾选改过的平台，可多选。移除整个平台后请在前端复扫原来源。",false);
    LinearLayout l=card("可选平台   ·   "+dirs.size());ArrayList<String> selected=new ArrayList<>();
    if(prime){
     CheckBox toggle=new CheckBox(this);styleCheck(toggle);
     toggle.setText("省流首扫   ·   暂不加载配套图片");toggle.setTextColor(INK);put(l,toggle,5);
     text(l,"默认保留封面，建议在局域网首次扫描。勾选后暂时跳过部分天马配图，保留游戏和文字。以后可取消勾选并为同一平台恢复完整目录，但有些前端复扫也不会补图。想保留封面请勿勾选。",14,MUTE,false);
     toggle.setOnCheckedChangeListener((v,on)->{
      lite220=on;toggle.setTextColor(on?TEAL:INK);
      toggle.setText(on?"已选省流首扫   ·   部分图片暂不显示":"省流首扫   ·   暂不加载配套图片");
      if(second!=null)second.sync();
      if(start220!=null)start220.setText(label220(prime,selected.size()));
     });
    }else text(l,"勾选新增、删除或改名的平台。要恢复省流首扫跳过的图片，请到「首次扫描准备」建立完整索引。",14,MUTE,false);
    Button go=button(l,label220(prime,0),true,()->{
     if(selected.isEmpty()){say("请先勾选平台");return;}
     ArrayList<String> targets=new ArrayList<>(selected);
     if(!prime||!lite220){runRefresh(h,targets,prime,false);return;}
     new Dialog211(this).setTitle("省流首扫 · "+targets.size()+" 个平台")
      .setMessage("需要封面？请取消，使用完整索引。\n\n省流只暂时隐藏部分天马封面和预览图。游戏和文字可读，硬盘文件不会删除。\n\n"+RESTORE220)
      .setPositiveButton("确认省流首扫",(d,w)->runRefresh(h,targets,true,true)).setNegativeButton("取消",null).show();
    });start220=go;
    for(String name:dirs){
     CheckBox b=new CheckBox(this);b.setText(name);b.setTextColor(INK);styleCheck(b);put(l,b,7);
     b.setOnCheckedChangeListener((v,on)->{b.setText(on?"已选   ·   "+name:name);b.setTextColor(on?TEAL:INK);if(on)selected.add(name);else selected.remove(name);go.setText(label220(prime,selected.size()));});
    }
    if(dirs.size()>4)button(l,prime?"按上方选项建立索引":"开始刷新",true,go::performClick);
    if(!prime)button(l,"刷新全部平台",false,()->new Dialog211(this).setTitle("刷新整个游戏库？").setMessage("将逐层读取所有目录，大库可能耗时较长。建议在局域网进行。").setPositiveButton("刷新全部",(d,w)->runRefresh(h,new ArrayList<>(),false,false)).setNegativeButton("取消",null).show());
    button(l,"返回",false,this::home);
   };
  });
 }
 private Button start220;
 private static final String ART220="请在前端刷新本地素材。普通复扫可能不会补图。重建来源可能丢失收藏和资料，请先备份，切勿删除游戏文件。";
 private static final String RESTORE220="恢复时，回到「首次扫描准备」，取消省流，选同一平台，点「完整索引 / 恢复目录」。\n"+ART220;
 String label220(boolean prime,int n){
  return (prime?(lite220?"开始省流首扫":"完整索引 / 恢复目录"):"刷新选中平台")+(n>0?"  ·  "+n:"");
 }
 void runRefresh(Hub h,List<String> items,boolean prime,boolean lite){
  task(prime?"正在建立本机目录索引，请保持网络连接…":"正在更新 WanMa…","目录更新未完成，请检查连接，分批重试",()->{
   long start=SystemClock.elapsedRealtime();
   guard(h);if(!MountAccess.consistent(this,h))throw new IOException();
   int n=0;int[] stats={0,0,0,0};if(items.isEmpty()){if(prime||MountProvider.command(h,0,null)!=0)throw new IOException();}
   else{stats=Route217.batch(h,items,prime,lite);n=stats[0];}
   String tip=items.isEmpty()?"全部目录已刷新":(lite?"省流首扫 ":prime?"完整索引 ":"已刷新 ")+n+" / "+items.size()+" 个平台";
   String elapsed=(prime?"本机目录索引   ·   "+stats[1]+" 个目录，"+stats[2]+" 个文件\n":"")+String.format(Locale.ROOT,"目录耗时 %.1f 秒",(SystemClock.elapsedRealtime()-start)/1000.0);
   boolean ok=n==items.size();
   boolean canRestore=lite&&stats[3]>0;
   final String info=lite?(stats[3]==0?"未找到可跳过的天马图片，仍按完整目录显示。":"暂时跳过 "+stats[3]+" 张图片。索引约 30 分钟后按需更新，重启后不再生效。")+"\n请现在到前端扫描所选平台。\n\n"+RESTORE220:
     prime?"完整目录已就绪。请到游戏前端扫描所选平台。\n\n之前用过省流首扫？"+ART220:"现在到游戏前端复扫对应来源。硬盘上的游戏保持原样。";
   return ()->{home();setReady(ok);
    Dialog211 dialog=new Dialog211(this).setTitle(tip).setMessage(elapsed+"\n\n"+(ok?info:"部分平台没有完成，请核对网络后分批重试。"+(lite?RESTORE220:"")));
    dialog.setPositiveButton("知道了",null);
    if(canRestore)dialog.setNegativeButton("立即恢复完整目录",(d,w)->runRefresh(h,items,true,false));
    dialog.show();
   };
  });
 }
}
