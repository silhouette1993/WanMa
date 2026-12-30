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
 protected void onStart(){super.onStart();if(second==null)second=new Second200(this);second.start();}
 protected void onStop(){if(second!=null)second.stop();confirmed=false;super.onStop();}
 void setReady(boolean ready){confirmed=ready;if(second!=null)second.sync();}
 boolean remote;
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
  setContentView(scroll);page.requestFocus();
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
  if(getIntent().getBooleanExtra("refresh208",false)&&Hub.get(this)!=null)refresh(Hub.get(this));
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
  candidate=null;script=null;exportTarget=null;previousId=null;linkButton=null;pass=null;host=null;share=null;user=null;
  Hub h=Hub.get(this);
  if(h==null){
   screen(0,"想在哪儿玩？","把网络硬盘的 SMB 共享映射成本地目录，供各类游戏前端读取。",true);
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
  screen(0,"我的游戏库","直接下载或打开游戏，无需运行脚本。使用 WanMa 映射才需要 Root。",true);
  LinearLayout a=card("01   游戏存放位置");
  text(a,Tunnel200.NATIVE?"在外玩先连接皎月连，看到连接成功后再返回。":"远程访问请先通过官方皎月连连接 NAS。局域网可跳过。",14,MUTE,false);
  linkButton=button(a,Tunnel200.NATIVE?"内置皎月连":"打开皎月连",false,()->{try{openLink216();}catch(Exception e){say("请先安装官方皎月连客户端");}});
  text(a,h.login.share+"  /  "+h.base,16,INK,true);button(a,"浏览游戏库",true,()->browse(h,false));
  button(a,"更换硬盘或文件夹",false,()->new Dialog211(this).setTitle("选择连接方式").setItems(new String[]{"在家玩 · 同一个路由器","在外玩 · 先连好皎月连"},(dialog,which)->{remote=which==1;if(remote&&Tunnel200.NATIVE&&Tunnel200.peer(this).isEmpty()){say("请先连接皎月连");return;}form(h);}).show());
  LinearLayout b=card("02   在前端添加本地目录");
  text(b,"开机后先连好网络，再用系统的 Root 脚本入口运行 nas.sh。第一次使用，请在常用的游戏前端里添加内部存储下的 WanMa。",14,MUTE,false);
  {   SharedPreferences paths=Hub.prefs(this);
   String last=paths.getInt("scriptVersion",0)==Tools200.VERSION&&paths.getLong("scriptInstall",-1)==installedAt()?paths.getString("lastScript",""):"";
   if(last.isEmpty())text(b,"还没有本版本的下载记录。升级后请重新保存脚本。",14,MUTE,false);
   if(!last.isEmpty())text(b,"启动脚本位置\n"+last,14,TEAL,true);
   save211=button(b,"保存启动脚本 nas.sh",true,()->build(h,false));
   LinearLayout r=row(b);button(r,"检查游戏目录",false,()->check(h));button(r,"刷新平台",false,()->refresh(h));
   button(b,"复制本地目录路径",false,()->{
    getSystemService(android.content.ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("本地目录",Path204.ABS));say("已复制 "+Path204.ABS);
   });
   button(b,"忘记这块网络硬盘",false,()->forget());
  }
  button(a,"返回游戏库",false,this::finish);
  text(page,"WanMa 只读，请把存档放在模拟器的本地文件夹。升级、更换目录或重装后请重新保存脚本。",13,MUTE,false);
 }
 void forget(){
  if(Mounted.live()){say("请在下次开机运行脚本前清除设置");return;}
  new Dialog211(this).setTitle("忘记这块网络硬盘？").setMessage("仅清除本机保存的硬盘账号和文件夹设置。旧脚本将失效，硬盘上的游戏不会被删除。")
   .setPositiveButton("清除",(d,w)->{try{if(Transfer.running||NasProvider.reading())throw new IOException();Hub.set(this,null);Hub.prefs(this).edit().remove("lastScript").apply();home();}catch(Exception e){say("清除失败");}}).setNegativeButton("取消",null).show();
 }
 void form(Hub old){
  if(Mounted.live()){say("当前正在使用游戏库，请下次开机在运行脚本前更改");return;}
  screen(1,"连接网络硬盘","仅连接你信任的服务器。下一步将读取共享目录。",true);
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
  if(old!=null&&old.id.startsWith("vpn-")==remote)host.setText(old.login.host+":"+old.login.port);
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
   String id=remote&&Tunnel200.NATIVE?Tunnel200.profileId(this):"lan-"+UUID.randomUUID();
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
     text(l,folders>0?"当前有 "+folders+" 个子文件夹。请确认这里能看到各个平台。":"没有子文件夹。如果这里只能看到游戏文件，请返回上一级。",14,MUTE,false);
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
    return ()->{home();new Dialog211(this).setTitle("启动脚本已保存并校验").setMessage(file+"\n\n下载或直接打开游戏，请点「返回游戏库」。需要映射时，再用系统的 Root 脚本入口运行上面的文件，在前端添加内部存储下的 WanMa。存档请选择机身目录。").setPositiveButton("知道了",null).show();};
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
   return ()->{home();new Dialog211(this).setTitle("脚本已保存并校验").setMessage("连上硬盘后，在系统中选择以 Root 身份运行刚保存的脚本。在游戏前端首次添加来源请选择内部存储下的 WanMa。存档请放在本机。").setPositiveButton("知道了",null).show();};
  });
 }
 void check(Hub h){
  setReady(false);task("正在检查游戏文件夹…","找不到本机游戏文件夹，请先连接硬盘并运行启动脚本",()->{
   if(MountProvider.command(h,6,null)!=0)throw new IOException();
   boolean visible=Mounted.live();return ()->{setReady(visible);say(visible?"已连上游戏库，文件夹已更新":"能读取硬盘，暂时看不到本机游戏文件夹");};
  });
 }
 void styleCheck(CheckBox b){
  b.setTextSize(16);b.setMinHeight(dp(50));b.setPadding(dp(8),dp(6),dp(8),dp(6));
  b.setButtonTintList(android.content.res.ColorStateList.valueOf(TEAL));
  b.setBackground(Style206.control(this,SOFT,EDGE,WHITE));b.setFocusable(true);
 }
 void refresh(Hub h){
  task("读取平台目录…","无法读取平台，请检查网络并确认已运行启动脚本",()->{
   guard(h);if(MountProvider.command(h,6,null)!=0)throw new IOException();
   List<String> dirs=new ArrayList<>();try(NetShare s=h.login.open()){for(NetShare.Entry e:s.list(h.base))if(e.directory)dirs.add(e.name);}
   Collections.sort(dirs);return ()->{
    setReady(Mounted.live());screen(3,"刷新平台","只更新勾选的平台。完成后在游戏前端重新扫描对应来源。",false);
    LinearLayout l=card("已发现 "+dirs.size()+" 个平台");ArrayList<String> selected=new ArrayList<>();
    for(String name:dirs){
      CheckBox b=new CheckBox(this);b.setText(name);b.setTextColor(INK);styleCheck(b);put(l,b,7);
     b.setOnCheckedChangeListener((v,on)->{if(on)selected.add(name);else selected.remove(name);});
    }
    button(l,"刷新选中平台",true,()->{if(selected.isEmpty())say("请先选择平台");else runRefresh(h,new ArrayList<>(selected));});
    button(l,"刷新全部平台",false,()->runRefresh(h,new ArrayList<>()));button(l,"返回",false,this::home);
   };
  });
 }
 void runRefresh(Hub h,List<String> items){
  task("正在刷新挂载目录…","刷新未完成，请检查网络和游戏文件夹",()->{
   int n=0;if(items.isEmpty()){if(MountProvider.command(h,0,null)!=0)throw new IOException();}
   else for(String item:items)if(MountProvider.command(h,7,item)==0)n++;
   String tip=items.isEmpty()?"全部目录刷新完成":"已刷新 "+n+" / "+items.size()+" 个平台";
   return ()->{home();say(tip+"，请在游戏前端重新扫描");};
  });
 }
}
