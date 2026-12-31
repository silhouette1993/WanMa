package com.dsh.nascache;
import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
public final class MainActivity extends Activity{
 static final int INK=0xff21223b,SUB=0xff626580,BG=0xfff6f6fb,CARD=0xffffffff,NAV=0xff281f4c,TEAL=0xff6248d6,MINT=0xffc2b2ff;
 static final String[] TABS={"NAS 游戏","本机缓存","已下载"};
 final ExecutorService io=Executors.newFixedThreadPool(3);
 final Handler main=new Handler(Looper.getMainLooper());
 Panels panels;SharedPreferences prefs;Hub hub;String tree="",path="",status="正在读取连接",filter="";
 int tab,epoch,cacheReady;String pendingMountId;long rev,cacheBytes;
 boolean visible,loaded,selecting,splitCache;volatile boolean busy;
 boolean cacheOnline;
 final List<Row> all=new ArrayList<>(),shown=new ArrayList<>();
 final Set<Row> checked=new LinkedHashSet<>();
 TextView queue,usage;ListView list;
 private TextView selectAll216,remove216,save216,refresh216,summary216;
 private StatText chosen216;
 // Keep selection feedback in the same views on both displays. Never rebuild
 // the presentation for a checkmark, or scroll a finger-selected row.
 private void paintSelection216(Row changed){
  if(!visible||!selecting||list==null||selectAll216==null||list.getAdapter()==null){render();return;}
  int n=checked.size();
  selectAll216.setText(allSelected()?"取消全选":"全选游戏");
  if(remove216!=null){
   remove216.setText((tab==1?"删除缓存":"删除本机")+"  "+n);
   remove216.setEnabled(n>0);remove216.setAlpha(n>0?1f:.5f);
  }
  if(save216!=null)save216.setText("保存所选  "+n);
  if(chosen216!=null)chosen216.count216(n);
  int start=list.getFirstVisiblePosition();
  for(int i=0;i<list.getChildCount();i++){
   int at=start+i;
   if(at<0||at>=shown.size())continue;
   Row r=shown.get(at);
   if((changed!=null&&changed!=r)||!eligible(r))continue;
   View view=list.getChildAt(i);
   if(view.getTag()!=r||!(view instanceof LinearLayout)){list.invalidateViews();return;}
   boolean mark=checked.contains(r);
   ((TextView)((LinearLayout)view).getChildAt(2)).setText(mark?"已选":"选择");
   view.setBackground(state(view.getContext(),mark?0xffe5e0ff:CARD));
  }
 }
 static final class Row{
  long modified;
  String name,sub,path,platform;long size;boolean dir,added;File file;Uri uri;LocalCache.Item legacy;
  Row(String n,String s,String p,String pf,long z){name=n;sub=s;path=p;platform=pf;size=z;}
 }
 static String size(long n){if(n<0)return "未知";int i=0;double k=n;while(k>=1024&&i<4){k/=1024;i++;}return String.format(Locale.ROOT,i==0?"%.0f %s":"%.1f %s",k,new String[]{"B","KB","MB","GB","TB"}[i]);}
 static String platform(String p,String n){
  String pf=LocalCache.platform(p);
  if(!pf.equals("其他"))return pf;
  return n.toLowerCase(Locale.ROOT).matches(".*[.](zcci|zcxi|cxi)$")?"3DS":"其他";
 }
 int dp(Context c,int n){return Math.round(n*c.getResources().getDisplayMetrics().density);}
 GradientDrawable box(Context c,int color){
  GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(c,12));if(color==CARD)g.setStroke(dp(c,1),0xffddd9f3);return g;
 }
 LinearLayout line(Context c,boolean hor){LinearLayout l=new LinearLayout(c);l.setOrientation(hor?0:1);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
 void pad(View v,int x,int y){int a=dp(v.getContext(),x),b=dp(v.getContext(),y);v.setPadding(a,b,a,b);}
 TextView label(Context c,String s,int z,int color,boolean bold){
  TextView t=new TextView(c);t.setText(s);t.setTextSize(z);t.setTextColor(color);t.setGravity(Gravity.CENTER_VERTICAL);t.setIncludeFontPadding(false);
  if(bold)t.setTypeface(Typeface.DEFAULT_BOLD);return t;
 }
 TextView single(Context c,String s,int z,int color,boolean bold){TextView v=label(c,s,z,color,bold);v.setSingleLine();v.setEllipsize(TextUtils.TruncateAt.MIDDLE);return v;}
 void flex(LinearLayout p,View v,int h){boolean hor=p.getOrientation()==0;p.addView(v,new LinearLayout.LayoutParams(hor?0:-1,hor?dp(p.getContext(),h):0,1));}
 void gap(LinearLayout p,int n){int d=dp(p.getContext(),n);p.addView(new Space(p.getContext()),d,d);}
 Drawable state(Context c,int color){
  StateListDrawable st=new StateListDrawable();st.addState(new int[]{android.R.attr.state_pressed},box(c,0xff9680ed));
  for(int a:new int[]{android.R.attr.state_selected,android.R.attr.state_focused})st.addState(new int[]{a},box(c,color==TEAL?0xff4732ac:0xffdcd4ff));st.addState(new int[]{},box(c,color));return st;
 }
 TextView button(Context c,String s,boolean hot,Runnable f){
  TextView t=single(c,s,14,hot?CARD:INK,true);t.setGravity(Gravity.CENTER);pad(t,12,8);t.setMinHeight(dp(c,39));t.setBackground(state(c,hot?TEAL:CARD));t.setFocusable(true);t.setSoundEffectsEnabled(false);if(s.equals("更多"))icon(t,"manage",TEAL,16);if(s.equals("刷新"))icon(t,"refresh",TEAL,16);if(s.equals("搜索"))icon(t,"search",TEAL,16);if(s.equals("连接设置"))icon(t,"link",TEAL,16);t.setOnClickListener(v->{UiSound.play(this,s.equals("取消")||s.equals("上一级")?UiSound.BACK:UiSound.PICK);f.run();});return t;
 }
 protected void onCreate(Bundle b){
  super.onCreate(b);prefs=Hub.prefs(this);newestFirst=prefs.getBoolean(NAS_RECENT_KEY,false);tree=prefs.getString("tree","");panels=new Panels(this,this::render);rev=Transfer.revision;
  getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);getWindow().setNavigationBarColor(NAV);
  io.execute(()->{Hub h=Hub.get(this);main.post(()->{
   if(isDestroyed()||isFinishing())return;
   adopt(h==Hub.current?h:Hub.current);
  });});
 }
 boolean retryOnReturn,networkFailed;
 boolean readyToConfigure(){
  if(!loaded||Transfer.running||removing||findingCache||NasProvider.reading()){
   toast("请先等待文件操作结束");return false;
  }
  return true;
 }
 private TextView setup211;
 @Override public void dump(String prefix,FileDescriptor fd,PrintWriter out,String[] args){
  out.println("MOUNT_STAGE="+MountProvider.phase);
  out.println("LIBRARY_TAB="+tab+" COUNT="+all.size()+" BUSY="+busy+" ERROR="+networkFailed);
  Portable208.position(out,"SETUP",setup211);
 }
 void connect(){if(readyToConfigure()){retryOnReturn=true;Portable208.setup(this);}}
 void openVpn(){if(readyToConfigure()){retryOnReturn=true;Portable208.link(this);}}
 void switch217(){if(!readyToConfigure())return;if(hub==null){connect();return;}retryOnReturn=true;Portable208.open(this,new Intent(this,Setup200.class).putExtra("route217",true));}
 void refreshScope(){
  if(!readyToConfigure())return;
  if(hub==null){connect();return;}
  retryOnReturn=true;Portable208.refresh(this);
 }
 void adopt(Hub next){
  epoch++;hub=next;loaded=true;retryOnReturn=false;networkFailed=false;
  path="";filter="";pendingRows=null;pendingMountId=null;reviewCleanup=false;list=null;
  cacheReady=0;cacheBytes=0;cacheEstimate=false;splitCache=false;cacheOnline=false;
  for(AlertDialog d:new ArrayList<>(modals))if(d.isShowing())d.dismiss();
  NasProvider.pages.clear();reload();
 }
 protected void onStart(){super.onStart();visible=true;panels.start();main.post(tick);}
 protected void onResume(){
  super.onResume();
  if(!loaded)return;
  Hub next=Hub.get(this);
  if(next!=hub){adopt(next);return;}
  if(retryOnReturn){
   retryOnReturn=false;
   if(tab!=2){NasProvider.pages.clear();reload();}
  }
 }
 protected void onStop(){visible=false;main.removeCallbacks(tick);panels.stop();super.onStop();}
 protected void onDestroy(){UiSound.reset();epoch++;io.shutdownNow();super.onDestroy();}
 public void onConfigurationChanged(Configuration c){super.onConfigurationChanged(c);if(visible){panels.check();render();}}
 final Runnable tick=new Runnable(){public void run(){
  if(!visible)return;
  if(queue!=null)queue.setText(Transfer.status+(Transfer.running&&!Transfer.committed?"   ·   点此取消":""));
  if(usage!=null)usage.setText("下载目录   "+destination()+(NasProvider.reads.get()>0?"    ·    应用直读 "+size(NasProvider.bytes.get()):""));
  if(rev!=Transfer.revision){rev=Transfer.revision;if(tab==2||tab==1&&Transfer.lastApproved>=0)reload();if(Transfer.saved>0&&Transfer.lastTree.equals(tree)&&!isFinishing()){
    String savedTo=destination()+"/"+Transfer.lastPlatform;
    if(Transfer.lastApproved>=0){
     dialog("已保存并回读校验 "+Transfer.saved+" 项",savedTo+"\n\n"+Transfer.status);
    }else libraryDialog(Transfer.status,savedTo);
   }else toast(Transfer.status);}
  main.postDelayed(this,600);
 }};
 void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
 // Presentation has its own input window. Keep the activity dialog stack
 // across panel redraws without replacing per-dialog dismiss/key callbacks.
 final ArrayList<AlertDialog> modals=new ArrayList<>();
 int modalEpoch;
 AlertDialog topModal(){
  while(!modals.isEmpty()){
   int i=modals.size()-1;AlertDialog d=modals.get(i);
   if(d.isShowing())return d;
   modals.remove(i);shadePanel();
  }
  return null;
 }
 final Motion217 local217=new Motion217(),other217=new Motion217();
 int lastTab217=-1,move217;
 String lastPath217="";
 void movePanel(View content,boolean external){
  if(!external){local217.panel(panels,this,content,false,move217);return;}
  FrameLayout gate=new FrameLayout(content.getContext()){
   int epoch;boolean blocked;
   @Override public boolean dispatchTouchEvent(MotionEvent e){
    int action=e.getActionMasked();
    if(action==MotionEvent.ACTION_DOWN){epoch=modalEpoch;blocked=topModal()!=null;}
    // A gesture interrupted by a dialog must never finish as a click.
    if(!blocked&&epoch!=modalEpoch){
     blocked=true;
     MotionEvent cancel=MotionEvent.obtain(e);cancel.setAction(MotionEvent.ACTION_CANCEL);
     try{super.dispatchTouchEvent(cancel);}finally{cancel.recycle();}
    }
    return blocked||super.dispatchTouchEvent(e);
   }
  };
  gate.addView(content,-1,-1);other217.panel(panels,this,gate,true,move217);
  modalSurface=new java.lang.ref.WeakReference<>(gate);shadePanel();
 }
 java.lang.ref.WeakReference<FrameLayout> modalSurface;
 void shadePanel(){
  FrameLayout gate=modalSurface==null?null:modalSurface.get();
  if(gate!=null)gate.setForeground(modals.isEmpty()?null:new ColorDrawable(0x55221d3b));
 }
 void showStyled(AlertDialog dlg){
  Window w=dlg.getWindow();w.setBackgroundDrawable(box(this,BG));
  w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
  dlg.show();
  if(!modals.contains(dlg)){
   modals.add(dlg);modalEpoch++;shadePanel();
   w.getDecorView().addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
    public void onViewAttachedToWindow(View v){}
    public void onViewDetachedFromWindow(View v){modals.remove(dlg);shadePanel();v.removeOnAttachStateChangeListener(this);}
   });
   if(panels!=null&&panels.other!=null)panels.other.getWindow().getDecorView().cancelPendingInputEvents();
  }
  android.util.DisplayMetrics dm=getResources().getDisplayMetrics();
  w.setLayout(Math.min(dp(this,620),(int)(dm.widthPixels*.92)),WindowManager.LayoutParams.WRAP_CONTENT);
  w.setDimAmount(.38f);
  for(int id:new int[]{-1,-2,-3}){
   Button b=dlg.getButton(id);if(b==null||b.getVisibility()!=View.VISIBLE)continue;
   boolean primary=id==-1;
   b.setBackground(state(this,primary?TEAL:CARD));b.setTextColor(primary?CARD:INK);
   b.setTextSize(14);pad(b,15,8);b.setMinHeight(dp(this,40));b.setAllCaps(false);
   if(b.getLayoutParams() instanceof ViewGroup.MarginLayoutParams)((ViewGroup.MarginLayoutParams)b.getLayoutParams()).setMargins(dp(this,4),0,dp(this,4),dp(this,4));
  }
 }
 void dialog(String title,String text){showStyled(new AlertDialog.Builder(this).setTitle(title).setMessage(text).setPositiveButton("知道了",null).create());}
 String destination(){
  if(tree.isEmpty())return "Download/玩吗游戏库";
  try{String id=android.provider.DocumentsContract.getTreeDocumentId(Uri.parse(tree));return id.startsWith("primary:")?"内部存储/"+id.substring(8):"TF 卡/"+id.substring(id.indexOf(58)+1);}
  catch(Exception e){return "自选目录";}
 }
 void guide(){
  LinearLayout v=line(this,false);pad(v,22,12);ScrollView sc=new ScrollView(this);sc.addView(v);
  AlertDialog d=new AlertDialog.Builder(this).setTitle("如何开始游戏？").setView(sc).setNegativeButton("关闭",null).create();
  v.addView(label(this,"联网玩",17,INK,true));gap(v,5);
  v.addView(label(this,"先选局域网或皎月连，登录共享硬盘。浏览和下载无需 Root。用游戏前端时，保存本机脚本，每次开机联网后运行一次。首扫建议在局域网分平台进行。",14,SUB,false));gap(v,9);
  TextView mount=button(this,"查看挂载步骤",false,()->{d.dismiss();mountInfo();});
  icon(mount,"cloud",TEAL,19);v.addView(mount);gap(v,16);
  v.addView(label(this,"离线玩",17,INK,true));gap(v,5);
  v.addView(label(this,"在「NAS 游戏」下载游戏，或从「本机缓存」另存标有「可离线」的完整文件。保存后在「已下载」打开，也可以在游戏前端添加下载目录。",14,SUB,false));gap(v,9);
  TextView local=button(this,"查看下载目录",false,()->{d.dismiss();libraryDialog("下载目录",destination());});
  icon(local,"folder",TEAL,19);v.addView(local);showStyled(d);
 }
 void mountInfo(){
  showStyled(new AlertDialog.Builder(this).setTitle("在游戏前端添加目录")
    .setMessage("在「连接设置」选择共享文件夹，保存启动脚本。\n\n每次开机连接网络后，以 Root 身份运行一次本版本的 nas.sh。首次扫描可能很慢，建议在局域网先添加 WanMa 下的一个小平台。已添加整个 WanMa 时不要重复添加子目录。\n\n"+Path204.ABS+"\n\n此目录只读，存档请选择本机其他目录。未使用脚本时，仍可在本应用内下载或免 Root 直读。")
    .setNegativeButton("关闭",null)
    .setNeutralButton("复制目录",(d,k)->{getSystemService(android.content.ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("游戏目录",Path204.ABS));toast("已复制目录");})
    .setPositiveButton("连接设置",(d,k)->connect()).create());
 }
 String localPath(String displayed){
  if(tree.isEmpty())return Environment.getExternalStorageDirectory()+"/"+displayed;
  String id=android.provider.DocumentsContract.getTreeDocumentId(Uri.parse(tree));int sep=id.indexOf(58);
  String root=id.startsWith("primary:")?Environment.getExternalStorageDirectory().toString():"/storage/"+id.substring(0,sep);
  return root+"/"+id.substring(sep+1)+displayed.substring(destination().length());
 }
 void libraryDialog(String title,String target){
  showStyled(new AlertDialog.Builder(this).setTitle(title).setMessage("在游戏前端添加对应平台的下载文件夹，即可离线使用。\n\n"+target+"\n\n已有来源时，在前端重新扫描即可。")
  .setNegativeButton("关闭",null).setNeutralButton("复制目录",(d,i)->{getSystemService(android.content.ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("游戏目录",localPath(target)));toast("已复制目录");})
   .create());
 }
 void choose(int k){reviewCleanup=false;if(!loaded)return;tab=k;filter="";selecting=false;checked.clear();list=null;reload();}
 void render(){preview=null;chosen216=null;
  if(!visible||isFinishing()||loaded&&hub!=Hub.current)return;
  int pos=list==null?0:list.getFirstVisiblePosition();int cursor=list==null?-1:list.getSelectedItemPosition();boolean dual=panels.other!=null;
  boolean keepFocus=list!=null&&list.hasFocus();
  int focusAt=cursor>=0?cursor:pos, offset=0;
  if(list!=null&&focusAt>=pos&&focusAt<pos+list.getChildCount())
   offset=list.getChildAt(focusAt-pos).getTop()-list.getListPaddingTop();
  move217=lastTab217<0?0:tab!=lastTab217?(tab>lastTab217?1:-1):tab==0&&!path.equals(lastPath217)?(path.length()>lastPath217.length()?1:-1):0;
  lastTab217=tab;lastPath217=path;
  Context second=dual?panels.other.getContext():this;
  if(dual)movePanel(dashboard(panels.upper?this:second),!panels.upper);else usage=null;
  movePanel(browser(dual&&panels.upper?second:this,dual),dual&&panels.upper);
  if(!shown.isEmpty()&&focusAt>=0){
   if(keepFocus)list.requestFocus();
   list.setSelectionFromTop(Math.min(focusAt,shown.size()-1),offset);
  }
 }
 // Center visible glyphs, independent of the fallback font metrics for 项.
 static final class StatText extends TextView {
  final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG),unit=new Paint(Paint.ANTI_ALIAS_FLAG);
  final Rect body=new Rect(),suffix=new Rect();
  String left; final String right;
  void count216(int n){left=String.valueOf(n);setText(left+" "+right);invalidate();}
  StatText(Context c,String text,boolean value){
   super(c);
   int split=value?text.lastIndexOf(' '):-1;
   left=split<0?text:text.substring(0,split);
   right=split<0?"":text.substring(split+1);
   setText(text);setTextSize(value?21:14);setTextColor(value?INK:SUB);
   if(value)setTypeface(Typeface.DEFAULT_BOLD);
   setIncludeFontPadding(false);setMaxLines(1);setHorizontallyScrolling(false);setGravity(Gravity.CENTER);
  }
  @Override protected void onDraw(Canvas canvas){
   ink.set(getPaint());ink.setColor(getCurrentTextColor());ink.setTextAlign(Paint.Align.LEFT);
   unit.set(ink);
   ink.getTextBounds(left,0,left.length(),body);
   if(!right.isEmpty()){
    unit.getTextBounds(right,0,right.length(),suffix);
    if(suffix.height()>body.height()){
     unit.setTextSize(ink.getTextSize()*body.height()/suffix.height());
     unit.getTextBounds(right,0,right.length(),suffix);
    }
   }
   float gap=right.isEmpty()?0:ink.measureText(" ");
   float width=body.width()+gap+suffix.width();
   float scale=Math.min(1f,Math.min((getWidth()-2f)/Math.max(1f,width),
     (getHeight()-2f)/Math.max(1,Math.max(body.height(),suffix.height()))));
   if(scale<=0)return;
   canvas.save();canvas.translate(getScrollX()+getWidth()/2f,getScrollY()+getHeight()/2f);canvas.scale(scale,scale);
   canvas.drawText(left,-width/2-body.left,-body.exactCenterY(),ink);
   if(!right.isEmpty())canvas.drawText(right,width/2-suffix.right,-suffix.exactCenterY(),unit);
   canvas.restore();
  }
 }
 void card(LinearLayout cards,String a,String b){
  Context c=cards.getContext();LinearLayout v=line(c,false);v.setPadding(dp(c,16),dp(c,2),dp(c,16),0);v.setBackground(box(c,CARD));
  v.addView(new StatText(c,a,false),ViewGroup.LayoutParams.MATCH_PARENT,dp(c,22));
  StatText value=new StatText(c,b,true);
  if(selecting&&"已选游戏".equals(a))chosen216=value;
  v.addView(value,ViewGroup.LayoutParams.MATCH_PARENT,dp(c,26));
  flex(cards,v,72);
 }
 ConsoleArt art;TextView preview,detail;
 void icon(TextView v,String name,int color,int s){
  Context c=v.getContext();int id=c.getResources().getIdentifier("ic_"+name,"drawable",getPackageName());if(id==0)return;
  Drawable d=c.getDrawable(id).mutate();d.setTint(color);int n=dp(c,s);d.setBounds(0,0,n,n);v.setCompoundDrawables(d,null,null,null);v.setCompoundDrawablePadding(dp(c,7));
 }
 void setHero(Row r){
  if(preview==null)return;
  String tag=path.isEmpty()?"NAS":path.substring(path.lastIndexOf('/')+1);
  preview.setText(r!=null?r.name:tab==0?(path.isEmpty()?"我的游戏库":tag):tab==1?"临时游戏文件":"离线游戏");
  detail.setText(r!=null?r.sub:(tab==0&&hub==null?"连接 NAS，选择要玩的游戏":tab==0?(hub.id.startsWith("vpn-")?"皎月连":"局域网")+"    /    只读共享":tab==1?"仅显示当前游戏库的本机缓存":"已完整保存到机身或 TF 卡，可离线使用"));
  art.code=r!=null?(r.dir?r.name:r.platform):tag;art.invalidate();
 }
 int shownReady(){int ready=0;for(Row item:shown)if(item.file!=null)ready++;return ready;}
 View dashboard(Context c){
  LinearLayout v=line(c,false);v.setBackground(ConsoleArt.paper(true));pad(v,26,17);
  LinearLayout head=line(c,true);TextView title=label(c,"玩吗",21,INK,true);icon(title,"library",TEAL,24);flex(head,title,45);
  TextView chip=single(c,hub==null?"NAS 未配置":busy&&tab==0?"正在读取 NAS":networkFailed?"NAS 连接异常":tab!=0?"本机文件":status.startsWith("已连接")?(hub.id.startsWith("vpn-")?"皎月连  ·  NAS 已连接":"SMB  ·  NAS 已连接"):"NAS 已配置",14,TEAL,true);
  icon(chip,"cloud",TEAL,18);head.addView(chip);v.addView(head);gap(v,12);
  LinearLayout hero=line(c,true);hero.setBackground(box(c,0xeaffffff));pad(hero,20,6);
  LinearLayout desc=line(c,false);pad(desc,7,0);
  TextView tag=label(c,TABS[tab],14,TEAL,true);desc.addView(tag);gap(desc,10);
  preview=label(c,"",27,INK,true);preview.setMaxLines(2);preview.setEllipsize(TextUtils.TruncateAt.END);desc.addView(preview);gap(desc,10);
  detail=single(c,"",14,SUB,false);desc.addView(detail);gap(desc,15);
  TextView hint=label(c,tab==1?"完整缓存可以另存，临时文件会自动清理。":tab==2?"下载文件会保留，不受缓存清理影响。":hub==null?"在游戏库选择「连接 NAS」开始。":"选择游戏可以直接读取，离线玩请先下载。",14,TEAL,true);
  hint.setMaxLines(2);desc.addView(hint);
  hero.addView(desc,new LinearLayout.LayoutParams(0,-2,1.36f));art=new ConsoleArt(c);hero.addView(art,new LinearLayout.LayoutParams(0,-1,1));flex(v,hero,0);gap(v,12);
  LinearLayout cards=line(c,true);card(cards,!filter.isEmpty()?"搜索结果":tab==1?(splitCache?"挂载缓存":"缓存文件"):"当前列表",shown.size()+" 项");gap(cards,10);card(cards,tab==1&&!selecting?(filter.isEmpty()?"完整缓存":"结果中可离线"):"已选游戏",(tab==1&&!selecting?shownReady():checked.size())+" 项");gap(cards,10);card(cards,"本机可用空间",size(getFilesDir().getUsableSpace()));v.addView(cards);gap(v,9);
  usage=single(c,"保存到  /  "+(tree.isEmpty()?"Download / 玩吗游戏库":"自选文件夹"),13,SUB,false);v.addView(usage);setHero(shown.size()==1?shown.get(0):null);return v;
 }
 public boolean dispatchKeyEvent(KeyEvent e){
  AlertDialog modal=topModal();
  if(modal!=null){
   if(!modal.dispatchKeyEvent(e)&&e.getKeyCode()==KeyEvent.KEYCODE_BUTTON_B&&
     e.getAction()==KeyEvent.ACTION_UP&&!e.isCanceled()&&modal==topModal())modal.onBackPressed();
   return true;
  }
  int key=e.getKeyCode();if(e.getAction()==KeyEvent.ACTION_DOWN&&key>=19&&key<=22)UiSound.play(this,UiSound.MOVE);
  if(key==KeyEvent.KEYCODE_BUTTON_B){if(e.getAction()==KeyEvent.ACTION_UP&&!e.isCanceled())onBackPressed();return true;}
  if(key==KeyEvent.KEYCODE_BUTTON_L1||key==KeyEvent.KEYCODE_BUTTON_R1){
   if(e.getAction()==KeyEvent.ACTION_DOWN&&e.getRepeatCount()==0){UiSound.play(this,UiSound.MOVE);choose((tab+(key==KeyEvent.KEYCODE_BUTTON_R1?1:2))%3);}return true;}
  if(key==KeyEvent.KEYCODE_BUTTON_THUMBL&&tab==0&&newCount>0){
   if(e.getAction()==KeyEvent.ACTION_DOWN&&e.getRepeatCount()==0)toggleNew();return true;
  }
  if(key==KeyEvent.KEYCODE_BUTTON_THUMBR&&tab==0&&!all.isEmpty()){
   if(e.getAction()==KeyEvent.ACTION_DOWN&&e.getRepeatCount()==0&&!e.isCanceled()){
    UiSound.play(this,UiSound.PICK);toggleNasOrder();
   }
   return true;
  }
  if(key==KeyEvent.KEYCODE_BUTTON_X||key==KeyEvent.KEYCODE_BUTTON_Y||key==KeyEvent.KEYCODE_BUTTON_START||key==KeyEvent.KEYCODE_BUTTON_SELECT){
   if(e.getAction()==KeyEvent.ACTION_DOWN&&e.getRepeatCount()==0){
    if(key==KeyEvent.KEYCODE_BUTTON_X)toggleSelection();
    else if(key==KeyEvent.KEYCODE_BUTTON_Y){if(selecting)toggleAll();else search();}
    else if(!selecting){if(Transfer.running)cancelTransfer();else more();}
    else if(tab==2||tab==1&&key==KeyEvent.KEYCODE_BUTTON_SELECT)confirmRemove();
    else save(new ArrayList<>(checked));
   }return true;
  }
  if(list!=null&&visible&&tab>=0&&panels.other!=null&&panels.upper&&!shown.isEmpty()&&(key>=19&&key<=22||key==96||key==23)){
   if(e.getAction()==KeyEvent.ACTION_DOWN){
    int i=list.getSelectedItemPosition();
    if(key==96||key==23){if(e.getRepeatCount()==0){if(i<0)i=list.getFirstVisiblePosition();if(i>=0&&i<shown.size()){UiSound.play(this,UiSound.PICK);open(shown.get(i));}}}
    else list.setSelection(Math.max(0,Math.min(shown.size()-1,i<0?list.getFirstVisiblePosition():i+((key==19||key==21)?-1:1))));
   }return true;
  }
  return super.dispatchKeyEvent(e);
 }
 void direct(Row r,Hub source){
  if(hub!=source||Hub.current!=source||tab!=0||!all.contains(r)||r.dir){toast("游戏来源已变化");return;}

  Uri u=android.provider.DocumentsContract.buildDocumentUri(Hub.AUTH,source.id+":"+r.path);
  Intent intent=new Intent(Intent.ACTION_VIEW).setDataAndType(u,GameFile208.mime(r.name)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
  intent.setClipData(ClipData.newRawUri(r.name,u));
  try{startActivity(Intent.createChooser(intent,"选择支持网络文件的模拟器"));}catch(ActivityNotFoundException|SecurityException ex){toast("未找到兼容的读取应用");}
 }
 static final java.util.concurrent.atomic.AtomicBoolean checkingPath=new java.util.concurrent.atomic.AtomicBoolean();
 void inspectPath(AlertDialog owner,TextView info,Hub source,Row r){
  if(!checkingPath.compareAndSet(false,true)){info.setText("上一次检查还没结束，请稍后再试");return;}
  info.setText("正在核对挂载文件大小，未读取游戏内容…");
  Runnable slow=()->{if(owner.isShowing()&&hub==source)info.setText("挂载响应慢，可关闭此窗口。请先检查连接，暂缓复扫。");};
  main.postDelayed(slow,4500);
  io.execute(()->{
   String result="无法确认，请检查连接与目录授权";
   try{
    if(!MountAccess.consistent(this,source)){
     result="无法确认当前连接与运行挂载一致，请核对挂载地址";
    }else{
    Uri u=Mounted.resolve(this,source,source.login.share+"/"+source.remote(r.path));
    if(u==null)result="请在更多中重新授权挂载游戏目录";
    else if(!Mounted.live())result="未检测到挂载，请先检查启动脚本";
    else try(android.database.Cursor cursor=getContentResolver().query(u,new String[]{android.provider.OpenableColumns.SIZE},null,null,null)){
     if(cursor==null)result="挂载暂时找不到文件或无权读取。请在「更多 → 刷新平台」查看刷新步骤。";
     else if(!cursor.moveToFirst())result="挂载暂未列出文件。请在「更多 → 刷新平台」查看刷新步骤。";
     else if(!cursor.isNull(0)&&r.size>0)result=cursor.getLong(0)==r.size?"挂载路径和大小一致，可在游戏前端重新扫描。":"挂载文件大小不同，请等待目录更新后再复扫";
    }
    }
   }catch(SecurityException denied){result="目录授权失效，请在更多中重新选择";}
   catch(IllegalArgumentException missing){result="系统暂无法确认挂载路径。请先刷新对应平台的挂载目录，再点此重查。";}
   catch(RuntimeException ignored){}
   finally{checkingPath.set(false);main.removeCallbacks(slow);}
   String message=result;
   main.post(()->{if(owner.isShowing()&&hub==source)info.setText(message);});
  });
 }
 void choices(Row r){
  final Hub source=hub;if(source==null)return;
  setHero(r);Context c=this;
  LinearLayout content=line(c,false);pad(content,20,12);
  TextView name=label(c,r.name,19,INK,true);name.setMaxLines(3);content.addView(name);gap(content,6);
  content.addView(label(c,r.platform+"    /    "+size(r.size),14,SUB,false));gap(content,14);

  ScrollView sc=new ScrollView(this);sc.addView(content);
  AlertDialog a=new AlertDialog.Builder(this).setView(sc).setNegativeButton("取消",null).create();
  TextView mounted=button(c,"在游戏前端添加目录",true,()->{a.dismiss();mountInfo();});icon(mounted,"library",CARD,20);content.addView(mounted);gap(content,8);
  if(Mounted.authorized(this,source)){
   TextView info=label(c,"检查挂载路径是否已更新  ›",14,TEAL,true);
   pad(info,6,9);info.setOnClickListener(v->inspectPath(a,info,source,r));info.setFocusable(true);content.addView(info);gap(content,5);
  }
  TextView open=button(c,"免 Root 直读    ·    选择应用",false,()->{a.dismiss();direct(r,source);});icon(open,"cloud",TEAL,20);content.addView(open);
  gap(content,5);content.addView(label(c,"按需提供只读文件。外部模拟器可能不支持或自行复制。",13,SUB,false));
  gap(content,14);TextView save=button(c,"下载    ·    保存到本机",false,()->{a.dismiss();if(hub==source)save(Collections.singletonList(r));});icon(save,"download",TEAL,20);content.addView(save);gap(content,5);content.addView(label(c,tree.isEmpty()?"保存到  Download / 玩吗游戏库 / "+r.platform:"保存到选定目录，完成后可在游戏前端扫描。",13,SUB,false));showStyled(a);
 }
 TextView centeredLabel(Context c,String s,int z,int color,boolean bold){
  TextView t=label(c,s,z,color,bold);t.setGravity(Gravity.CENTER);return t;
 }
 View browser(Context c,boolean dual){
  selectAll216=remove216=save216=summary216=null;
  LinearLayout v=line(c,false);v.setBackground(ConsoleArt.paper(false));pad(v,14,10);
  LinearLayout nav=line(c,true);flex(nav,single(c,dual?"游戏库":"玩吗",20,INK,true),43);
  if(hub!=null&&c.getResources().getConfiguration().screenWidthDp>=500){nav.addView(button(c,"切换连接方式",false,this::switch217));gap(nav,6);}
  nav.addView(setup211=button(c,hub==null?"连接 NAS":"连接设置",hub==null,this::connect));gap(nav,6);nav.addView(button(c,"更多",false,this::more));v.addView(nav);gap(v,7);
  LinearLayout tabs=line(c,true);for(int n=0;n<3;n++){int k=n;if(n>0)gap(tabs,6);TextView tabBtn=button(c,TABS[n],tab==n,()->choose(k));icon(tabBtn,new String[]{"cloud","clock","library"}[k],tab==n?CARD:TEAL,18);flex(tabs,tabBtn,42);}v.addView(tabs);gap(v,8);
  LinearLayout row=line(c,true);
  if(tab==0&&!path.isEmpty()){row.addView(button(c,"上一级",false,this::up));gap(row,6);}
  String x=!filter.isEmpty()?"搜索  "+filter:tab==0?(hub==null?"未连接":hub.remote(path).isEmpty()?"共享根目录":hub.remote(path)):tab==1?(splitCache?"挂载缓存  ":"")+(cacheEstimate?"至少占用  ":"已占用  ")+size(cacheBytes):tree.isEmpty()?"Download / 玩吗游戏库":"自选目录";
  flex(row,single(c,x,13,SUB,true),41);
  if(!all.isEmpty()){row.addView(button(c,filter.isEmpty()?"搜索":"清除",false,()->{if(filter.isEmpty())search();else{filter="";apply();}}));gap(row,6);}
  if(selecting||hasFiles()){row.addView(button(c,selecting?"取消":"多选",false,this::toggleSelection));gap(row,6);}
  row.addView(refresh216=button(c,busy?"停止等待":"刷新",false,()->{if(busy){epoch++;busy=false;status="已停止";render();}else{NasProvider.pages.clear();reload(true);}}));v.addView(row);gap(v,6);
  if(!status.isEmpty()&&!busy){
   if(tab==0&&!all.isEmpty()){
    LinearLayout info=line(c,true);
    TextView summary=summary216=single(c,status,13,SUB,false);flex(info,summary,35);gap(info,6);
    if(newCount>0){TextView fresh=button(c,onlyNew?"全部":"新增 "+newCount,!onlyNew,this::toggleNew);fresh.setTextSize(13);fresh.setMinHeight(dp(c,35));pad(fresh,9,5);info.addView(fresh);gap(info,5);}
    TextView order=button(c,(newestFirst?"最新优先":"按名称")+(c.getResources().getConfiguration().screenWidthDp>=420?"  R3":""),false,this::toggleNasOrder);
    order.setContentDescription(newestFirst?"当前按最新修改时间优先，切换为按名称":"当前按名称，切换为最新修改优先");
    icon(order,"sort",TEAL,15);order.setTextSize(13);order.setMinHeight(dp(c,35));pad(order,9,5);
    info.addView(order);v.addView(info);
   }else{
    TextView t=centeredLabel(c,tab==1&&!filter.isEmpty()&&!all.isEmpty()?"当前结果 "+shown.size()+" 项  ·  可离线 "+shownReady()+" 项":status,13,SUB,false);t.setMaxLines(2);v.addView(t);
   }
   gap(v,5);
  }
  list=new ListView(c);list.setDivider(new android.graphics.drawable.ColorDrawable(BG));list.setDividerHeight(dp(c,5));list.setSelector(android.R.color.transparent);
  list.setAdapter(new BaseAdapter(){
   public int getCount(){return shown.size();}
   public Row getItem(int i){return shown.get(i);}
   public long getItemId(int i){return i;}
   public View getView(int i,View old,ViewGroup p){
    Row r=getItem(i);LinearLayout item=old instanceof LinearLayout?(LinearLayout)old:line(c,true);
    if(old==null){pad(item,12,9);LinearLayout lines=line(c,false);
     lines.addView(single(c,"",15,INK,true));gap(lines,4);lines.addView(single(c,"",12,SUB,false));item.addView(lines,new LinearLayout.LayoutParams(0,-2,1));gap(item,6);item.addView(label(c,"",14,TEAL,true));}
    LinearLayout lines=(LinearLayout)item.getChildAt(0);((TextView)lines.getChildAt(0)).setText(r.name);icon((TextView)lines.getChildAt(0),r.dir?"folder":"game",TEAL,18);((TextView)lines.getChildAt(2)).setText(nasDetail(r));
    boolean sel=checked.contains(r);((TextView)item.getChildAt(2)).setText(r.dir?"进入  ›":tab==2&&!selecting?"查看":!eligible(r)?(selecting?"不可选":"详情"):selecting?(sel?"已选":"选择"):tab==0?"直读 / 下载":r.file!=null?"另存":"下载");
    item.setTag(r);item.setBackground(state(c,sel?0xffe5e0ff:CARD));return item;
   }
  });
  list.setSoundEffectsEnabled(false);list.setOnItemClickListener((p,t,i,k)->{UiSound.play(this,UiSound.PICK);open(shown.get(i));});list.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> a,View t,int i,long k){if(i>=0&&i<shown.size())setHero(shown.get(i));}public void onNothingSelected(AdapterView<?> a){}});
  if(!shown.isEmpty())flex(v,list,0);
  else{
   LinearLayout empty=line(c,false);empty.setGravity(Gravity.CENTER);empty.setBackground(box(c,CARD));
   boolean initial=tab==0&&hub==null&&!busy;
   boolean addressBlocked=tab==1&&!busy&&cacheIssue==CacheIssue.ADDRESS;
   boolean cacheBlocked=tab==1&&!busy&&cacheIssue!=CacheIssue.NONE;
   boolean fail=cacheBlocked||!busy&&(status.startsWith("连接失败")||status.startsWith("无法读取目录")||status.equals("已停止"));
   empty.addView(centeredLabel(c,initial?"从 NAS 添加游戏目录":busy?"正在读取…":fail?(status.equals("已停止")?"已停止等待":addressBlocked?"请先核对挂载地址":cacheBlocked?"请检查挂载和缓存授权":tab==0?"无法连接 NAS":"无法打开本地目录"):!filter.isEmpty()?"没有匹配的文件":tab==2?"此目录还没有保存的游戏":tab==1?"未发现可读取的本机缓存":"当前目录没有可显示的内容",18,INK,true));if(initial||tab==2&&!busy)gap(empty,9);
   if(fail&&tab!=2){
    gap(empty,14);LinearLayout actions=line(c,true);
    if(addressBlocked)actions.addView(button(c,"连接设置",true,this::connect));
    else if(tab==0&&hub!=null&&hub.id.startsWith("vpn-")&&!status.equals("已停止"))actions.addView(button(c,Tunnel200.NATIVE?"内置皎月连":"打开皎月连",true,this::openVpn));
    else actions.addView(button(c,"重新读取",true,()->{NasProvider.pages.clear();reload();}));
    empty.addView(actions,new LinearLayout.LayoutParams(-2,-2));
   }
   if(initial){
    empty.addView(centeredLabel(c,"在家连局域网，在外先连皎月连。首次大库扫描建议在家分批进行。",14,SUB,false));gap(empty,14);
    empty.addView(button(c,"连接我的硬盘",true,this::connect),new LinearLayout.LayoutParams(-2,-2));
   }
   if(tab==2&&!busy&&filter.isEmpty())empty.addView(button(c,fail?"重新选择下载目录":"选择下载目录",fail,this::folder));flex(v,empty,0);
  }
  gap(v,7);
  LinearLayout bar=line(c,true);v.addView(bar);
  if(selecting){
   flex(bar,selectAll216=button(c,allSelected()?"取消全选":"全选游戏",false,this::toggleAll),41);
   if(tab!=0){
    gap(bar,6);TextView del=remove216=button(c,(tab==1?"删除缓存":"删除本机")+"  "+checked.size(),false,this::confirmRemove);
    del.setTextColor(0xffb02e48);del.setEnabled(!checked.isEmpty());del.setAlpha(del.isEnabled()?1f:.5f);flex(bar,del,41);
   }
   if(tab!=2){gap(bar,6);flex(bar,save216=button(c,"保存所选  "+checked.size(),true,()->save(new ArrayList<>(checked))),41);}
   queue=null;
  }else{
   queue=single(c,Transfer.status,13,INK,true);queue.setOnClickListener(a->{if(Transfer.running)cancelTransfer();});flex(bar,queue,37);bar.addView(button(c,"连接帮助",false,this::guide));gap(bar,6);bar.addView(button(c,Mounted.live()?"刷新平台":"连接设置",true,Mounted.live()?this::refreshScope:this::connect));
  }
  return v;
 }
 volatile boolean removing;
 boolean eligible(Row r){return !r.dir&&r.size>0&&Exports.gameFile(r.name)&&!r.sub.contains("未同步改动");}
 boolean hasFiles(){for(Row r:shown)if(eligible(r))return true;return false;}
 boolean allSelected(){for(Row r:shown)if(eligible(r)&&!checked.contains(r))return false;return !checked.isEmpty();}
 void toggleSelection(){
  if(busy)return;
  if(!selecting&&(Transfer.running||removing||!hasFiles())){toast(Transfer.running?"请先完成或取消保存":"当前没有可选文件");return;}
  selecting=!selecting;checked.clear();render();
 }
 void toggleAll(){if(busy||!selecting)return;if(allSelected())checked.clear();else for(Row r:shown)if(eligible(r))checked.add(r);paintSelection216(null);}
 static boolean cleanupEligible(LocalCache.Item item){
  try{
   if(item==null||!LocalCache.FAST.equals(LocalCache.instance(item)))return false;
   Selection.path(LegacyRemoval.checked(item,LocalCache.FAST,true),true);
   return true;
  }catch(IOException invalid){return false;}
 }
 void legacyHelp(String why,int count){
  AlertDialog.Builder b=new AlertDialog.Builder(this).setTitle("选择清理方式")
   .setMessage("已选 "+count+" 项，尚未删除。\n\n"+why+"\n\n「记住选择」仅便于下次勾选。确认清理后将立即请求当前挂载服务。")
   .setNegativeButton("返回",null);
  ArrayList<LocalCache.Item> selectedItems=new ArrayList<>();
  for(Row r:checked)if(r.legacy!=null)selectedItems.add(r.legacy);
  b.setNeutralButton("记住选择",(a,k)->{
   CleanupList.change(this,selectedItems,true);
   toast("已记住选择，未删除缓存");
  });
  ArrayList<LocalCache.Item> allowed=new ArrayList<>();
  for(LocalCache.Item i:selectedItems)if(cleanupEligible(i))allowed.add(i);
  if(count>0&&allowed.size()==count){confirmCacheRemoval(allowed);return;}
  if(allowed.size()!=count)b.setMessage("已选 "+count+" 项，其中 "+allowed.size()+" 项可申请清理。其余格式不支持或无法核实的项目将保留。记住选择不会删除文件。");
  if(!allowed.isEmpty())b.setPositiveButton("清理缓存 "+allowed.size()+" 项…",(a,k)->confirmCacheRemoval(allowed));
  showStyled(b.create());
 }
 void confirmCacheRemoval(ArrayList<LocalCache.Item> selected){
  StringBuilder summary=new StringBuilder();
  for(int i=0;i<Math.min(4,selected.size());i++)summary.append("\n").append(selected.get(i).name);
  final int version=epoch;
  if(selected.size()>4)summary.append("\n另有 ").append(selected.size()-4).append(" 项");
  final long ticket=Maintenance.ticket();
  showStyled(new AlertDialog.Builder(this).setNeutralButton("记住选择",(a,k)->{CleanupList.change(this,selected,true);toast("已记住选择，未删除缓存");}).setTitle("立即清理 "+selected.size()+" 项缓存？")
   .setMessage("只删除本机缓存，保留 NAS 原件和已下载的游戏。正在使用或未同步的文件会保留。清理后无法撤销。"+summary)
   .setNegativeButton("返回",null).setPositiveButton("确认清理",(d,k)->{
    if(Transfer.running||removing||busy||tab!=1||version!=epoch||isFinishing()||isDestroyed()){toast("状态已改变，请刷新选择");return;}
    removing=true;status="正在核对缓存…";render();
    io.execute(()->{
     String result;
     try(Maintenance guard=new Maintenance(this)){
      Maintenance.ensureCurrent(ticket);Evict31.target(this);
      if(Transfer.running)throw new IOException();
      Maintenance.revoke(this);
      long active=Maintenance.ticket();
      byte[] body=Maintenance.prepare(selected,true);
      result=Evict31.submit(this,selected,body,active,()->{
       if(Transfer.running||Thread.currentThread().isInterrupted())throw new IOException();
      });
     }catch(Exception failure){result="未提交本次清理，请检查待处理授权和缓存状态。";}
     final String message=result;
     main.post(()->{
      removing=false;if(isDestroyed()||isFinishing())return;
      if(tab==1)reload();else render();
      if(visible)dialog("本次清理",message);else toast(message);
     });
    });
   }).create());
 }
 void confirmRemove(){
  if(tab==0||!selecting||checked.isEmpty()){toast("请先选择文件");return;}
  if(removing||Transfer.running||busy){toast("请等待当前任务结束");return;}
  final int page=tab,seq=epoch;final String dest=tree;
  if(page==1){
   for(Row r:checked)if(!shown.contains(r)||!eligible(r)||r.legacy==null){toast("列表已变化，请刷新");return;}
   if(!cacheOnline){toast("当前未确认挂载，只能另存可离线的完整缓存");return;}
   legacyHelp("可清理未被占用的本机游戏缓存。",checked.size());return;
  }
  ArrayList<Uri> local=new ArrayList<>();ArrayList<LocalCache.Item> old=new ArrayList<>();
  StringBuilder names=new StringBuilder();int count=0;
  for(Row r:checked){
   if(!shown.contains(r)||!eligible(r)||(page==1?r.legacy==null:r.uri==null)){toast("列表已变化，请刷新");return;}
   if(count++<4)names.append("\n").append(r.platform).append(" / ").append(r.name);
   if(page==1)old.add(r.legacy);else local.add(r.uri);
  }
  if(count>4)names.append("\n… 共 ").append(count).append(" 项");
  String kind=page==1?"本机缓存":"已下载游戏";
  showStyled(new AlertDialog.Builder(this).setTitle("删除 "+count+" 项"+kind+"？")
   .setMessage("仅删除所选"+kind+"，不会删除 NAS 原件。删除后无法撤销。"+(page==1?"\n正在使用或未同步的缓存会保留。":"")+ "\n"+names)
   .setNegativeButton("取消",null).setPositiveButton("确认删除",(a,k)->{
    if(removing||Transfer.running||busy||tab!=page||epoch!=seq||!dest.equals(tree)){toast("状态已变化，请重试");return;}
    removing=true;status="正在核对所选文件…";render();
    io.execute(()->{
     String result;boolean ok=false;
     try{int n=page==1?LegacyRemoval.remove(old):Exports.remove(this,dest,local);if(page==1)CleanupList.change(this,old,false);result="已删除 "+n+" 项"+kind;ok=true;}
     catch(IOException ex){result=ex.getMessage();}catch(RuntimeException ex){result="无法核验文件，请检查本机权限";}
     String msg=result;boolean done=ok;
     main.post(()->{removing=false;if(isDestroyed()||isFinishing())return;
      if(done&&!Transfer.running)Transfer.status=msg;if(tab==page)reload();if(done||!visible)toast(msg);else dialog("清理未完成",msg);
     });
    });
   }).create());
 }
 void up(){int i=path.lastIndexOf('/');path=i<0?"":path.substring(0,i);choose(0);}
 public void onBackPressed(){UiSound.play(this,UiSound.BACK);
  AlertDialog modal=topModal();if(modal!=null){modal.onBackPressed();return;}
  if(selecting){selecting=false;checked.clear();render();}
  else if(!filter.isEmpty()){filter="";apply();}else if(onlyNew)toggleNew();else if(tab==0&&!path.isEmpty())up();else super.onBackPressed();
 }
 private static final String NAS_RECENT_KEY="nasNewestFirst";
 boolean cacheEstimate;boolean newestFirst,onlyNew;int newCount;
 final java.text.DateFormat nasTime=new java.text.SimpleDateFormat("yy-MM-dd HH:mm",Locale.ROOT);
 static int compareNas(Row a,Row b,boolean newest){
  if(a.dir!=b.dir)return a.dir?-1:1;
  if(newest){
   int d=Long.compare(Math.max(0L,b.modified),Math.max(0L,a.modified));
   if(d!=0)return d;
  }
  int d=a.name.compareToIgnoreCase(b.name);
  return d!=0?d:a.name.compareTo(b.name);
 }
 void orderNas(){
  if(tab==0)shown.sort((a,b)->compareNas(a,b,newestFirst));
 }
 String nasDetail(Row r){
  return tab==0&&newestFirst?r.sub+"  ·  "+(r.modified>0?nasTime.format(new Date(r.modified)):"修改时间未知"):r.sub;
 }
 void toggleNasOrder(){
  if(tab!=0||busy||!loaded||all.isEmpty())return;
  int cursor=list==null?-1:list.getSelectedItemPosition();
  Row anchor=cursor>=0&&cursor<shown.size()&&(cursor>0||list!=null&&list.hasFocus()||checked.contains(shown.get(cursor)))?shown.get(cursor):null;
  newestFirst=!newestFirst;
  prefs.edit().putBoolean(NAS_RECENT_KEY,newestFirst).apply();
  orderNas();
  list=null;render();
  if(anchor!=null&&list!=null)list.setSelection(shown.indexOf(anchor));
 }
 void toggleNew(){if(tab!=0||busy||newCount==0)return;onlyNew=!onlyNew;list=null;apply();}
 boolean reviewCleanup;
 void apply(){
  shown.clear();for(Row r:all)if((!onlyNew||r.added)&&(r.name+" "+r.sub).toLowerCase(Locale.ROOT).contains(filter.toLowerCase(Locale.ROOT)))shown.add(r);orderNas();checked.retainAll(shown);if(!hasFiles())selecting=false;render();
 }
 void search(){
  EditText e=field("游戏名、平台或状态",filter);
  LinearLayout inset=line(this,false);pad(inset,20,9);inset.addView(e);
  showStyled(new AlertDialog.Builder(this).setTitle("在当前列表搜索").setView(inset).setNegativeButton("取消",null).setPositiveButton("搜索",(d,k)->{filter=e.getText().toString().trim();apply();}).create());
 }

 void open(Row r){
  if(r==null||busy||!all.contains(r))return;
  if(!r.dir&&r.sub.contains("未同步改动")){dialog("保留本地改动","原缓存尚未同步，暂不允许覆盖或导出。");return;}
  if(r.dir){
   if(selecting){toast("仅可选择文件，请先退出多选");return;}
   if(tab==0&&hub!=null){path=r.path;choose(0);}
   return;
  }
  if(r.uri!=null&&!selecting){
   if(!Exports.gameFile(r.name)||r.size<=0||!NasProvider.sane(r.name)){toast("请选择已保存的游戏文件");return;}
   Uri playable=GameFile208.open(this,r.uri,r.name,r.size);
   Intent view=new Intent(Intent.ACTION_VIEW).setDataAndType(playable,GameFile208.mime(r.name));view.setClipData(ClipData.newRawUri(r.name,playable));view
     .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
   try{startActivity(Intent.createChooser(view,"打开 "+r.name));}
   catch(RuntimeException unavailable){dialog("已保存",r.name+"\n"+r.platform+"   ·   "+size(r.size)+"\n请在模拟器中选择保存目录打开。");}
   return;
  }
  if(selecting){
   if(!eligible(r)){toast("空文件、存档及非游戏文件不能批量操作");return;}
   if(!checked.remove(r))checked.add(r);
   paintSelection216(r);return;
  }
  if(!eligible(r)){dialog("文件详情",r.name+"\n"+r.sub+"\n\n此项不作为游戏导出。");return;}
  if(tab==0)choices(r);else save(Collections.singletonList(r));
 }

 private enum CacheIssue { NONE, ADDRESS, ACCESS }
 private CacheIssue cacheIssue=CacheIssue.NONE;
 boolean findingCache;
 void save(List<Row> rows){
  if(findingCache){toast("正在核对缓存");return;}
  final Hub source=hub;
  if(tab==1&&rows!=null&&!rows.isEmpty()){
   final int seq=epoch;
   final List<Row> batch=new ArrayList<>(rows);
   findingCache=true;
   io.execute(()->{
    boolean local=source!=null&&source==Hub.current;
    for(Row r:batch)if(r==null||r.file==null||r.legacy==null||!r.legacy.ready){local=false;break;}
    boolean ok=local||MountAccess.consistent(this,source);
    main.post(()->{
     findingCache=false;if(isFinishing()||isDestroyed()||!visible)return;
     if(!ok||epoch!=seq||tab!=1||source!=hub||source!=Hub.current){toast("挂载或连接已变化，请核对后刷新缓存");return;}
     saveChecked(batch,null);
    });
   });
   return;
  }
  if(tab!=0||busy||removing||Transfer.running||rows==null||rows.isEmpty()||rows.size()>Selection.LIMIT||
     source==null||source!=Hub.current){
   saveChecked(rows,null);return;
  }
  final int seq=epoch;
  final List<Row> copy=new ArrayList<>(rows);
  findingCache=true;
  io.execute(()->{
   ArrayList<LocalCache.Item> links=new ArrayList<>();
   if(MountAccess.consistent(this,source))for(Row r:copy){
    if(r==null||r.path==null||r.dir||Thread.currentThread().isInterrupted())break;
    String remote=source.remote(r.path);
    LocalCache.Item item=Partial32.lookup(source.login.share+"/"+remote,r.size);
    if(!Partial32.match(source.login,remote,r.name,r.size,item))break;
    links.add(item);
   }
   main.post(()->{
    findingCache=false;if(isFinishing()||isDestroyed()||!visible)return;
    if(epoch!=seq||tab!=0||source!=hub||Hub.current!=source){toast("来源已变化，请重新选择");return;}
    saveChecked(copy,links.size()==copy.size()?links:null);
   });
  });
 }
 void saveChecked(List<Row> rows,List<LocalCache.Item> links){
  if(removing||Transfer.running){toast("请等待当前任务结束");return;}
  if(busy||rows==null||rows.isEmpty()){toast("请先选择文件");return;}
  final String dest=tree==null?"":tree;
  if(dest.isEmpty()&&Build.VERSION.SDK_INT<29){toast("请先选择保存目录");pickFor(rows);return;}
  final Hub source=hub;
  final int which=tab,stamp=epoch;
  final ArrayList<Transfer.Job> jobs=new ArrayList<>();
  final HashSet<String> names=new HashSet<>();
  long total=0;int remote=0,viaMount=0;
  boolean liveMount=which==1&&Mounted.authorized(this,source)&&Mounted.fast();
  for(Row r:rows){
   if(r==null||!all.contains(r)||r.dir||r.uri!=null||(which!=0&&which!=1)){
    toast("列表已变化，请重新选择文件");return;
   }
   if(!Exports.gameFile(r.name)){toast("仅允许导出游戏镜像和压缩包");return;}
   if(r.size<=0||r.size>Long.MAX_VALUE-total||r.name==null||r.name.isEmpty()||r.platform==null||r.platform.isEmpty()){
    toast("无法确认文件大小或名称，请刷新后重试");return;
   }
   if(!names.add((r.platform+"/"+r.name).toLowerCase(Locale.ROOT))){
    dialog("存在同名文件","同一平台下有重名文件，请分开选择并使用不同的保存目录。");return;
   }
   String rel="";
   if(which==1&&r.file!=null){
    if(!r.name.equals(r.file.getName())){toast("缓存名称不匹配，请重新检查");return;}
   }else{
    if(source==null){dialog("请先连接 NAS","当前选择包含需要从共享读取的文件。也可只选择标有「可离线」的缓存。");return;}
    if(r.file!=null||r.path==null||r.path.isEmpty()){toast("来源无效，请刷新列表");return;}
    for(String part:r.path.split("/",-1)){
     if(part.isEmpty()||part.endsWith(".")||part.endsWith(" ")||part.matches("(?s).*[\\\\:*?\"<>|\\p{Cntrl}].*")){
      toast("文件路径无效，已停止保存");return;
     }
    }
    if(!r.name.equals(r.path.substring(r.path.lastIndexOf('/')+1))){toast("文件名称与路径不一致");return;}
    if(which==0){
     if(!r.path.equals(path.isEmpty()?r.name:path+"/"+r.name)){toast("目录已变化，请重新选择");return;}
     rel=source.remote(r.path);
    }else{
     if(source!=Hub.current){
      dialog("连接与缓存不匹配","请先切换回原服务器，或在 NAS 游戏页重新选择下载。");return;
     }
     String share=source.login.share+"/";
     if(!r.path.startsWith(share)){
      dialog("共享不匹配","缓存来自其他共享，请连接原共享，或仅选择可离线缓存。");return;
     }
     rel=r.path.substring(share.length());
     if(!source.base.isEmpty()&&!rel.startsWith(source.base+"/")){
      dialog("目录不匹配","该缓存不在当前连接的目录内，请核对原共享和子目录。");return;
     }
    }
    remote++;
   }
   Uri mounted=liveMount&&r.file==null?Mounted.resolve(this,source,r.path):null;
   if(mounted!=null)viaMount++;
   jobs.add(new Transfer.Job(r.name,r.platform,r.size,r.file==null?null:r.legacy,rel,mounted));total+=r.size;
  }
  final Transfer.Login login=remote==viaMount?null:source.login;
  String target=dest.isEmpty()?"下载 / 玩吗游戏库 / "+(jobs.size()==1?jobs.get(0).platform:"各平台"):"所选目录 / 各平台";
  String msg=(jobs.size()==1?jobs.get(0).name:jobs.size()+" 个文件")+"   ·   "+size(total)+"\n保存到"+target+
    (remote==0?"\n仅复制本机完整缓存。":which==1?"\n挂载按需补全 "+viaMount+" 项，SMB 整份读取 "+(remote-viaMount)+" 项。请确认挂载与当前 NAS 一致。":"\n从当前 NAS 只读复制。")+
    "\n保留源文件和缓存，遇到同名文件将停止，已保存的文件保留。";
  final boolean usingMount=viaMount>0,localOnly=remote==0;
  CheckBox verify=new CheckBox(this);
  verify.setText("保存后重新读取文件，核对内容是否完整。");
  verify.setTextColor(INK);verify.setTextSize(14);
  AlertDialog.Builder confirmation=new AlertDialog.Builder(this).setTitle("确认保存").setMessage(msg);
  CheckBox clean=new CheckBox(this);
  List<LocalCache.Item> reviews=new ArrayList<>();
  if(which==1)for(Row r:rows)reviews.add(r.legacy);
  else if(links!=null)reviews.addAll(links);
  boolean paired=reviews.size()==jobs.size()&&jobs.size()<=Selection.LIMIT;
  for(int i=0;paired&&i<jobs.size();i++){
   Transfer.Job j=jobs.get(i);LocalCache.Item item=reviews.get(i);
   paired=cleanupEligible(item)&&(j.item!=null?item==j.item:
     source!=null&&Partial32.match(source.login,j.source,j.name,j.size,item));
  }
  final boolean supported=paired&&(which!=1||cacheOnline);
  if(which==1||supported){
   LinearLayout options=line(this,false);pad(options,16,5);options.addView(verify);
   if(!supported)options.addView(label(this,"部分缓存无法证明匹配或受保护。本批可保存并校验，不生成删除授权。",14,SUB,false));
   if(supported){
    clean.setText((remote>0?"已匹配本机缓存。勾选后从 SMB 整份下载并核对所有已缓存片段。":"")+"整批回读通过后立即清理匹配的本机缓存。清理不可撤销，NAS 原件和导出文件保留。");
    clean.setTextColor(INK);clean.setTextSize(14);clean.setEnabled(false);
    verify.setOnCheckedChangeListener((v,yes)->{clean.setEnabled(yes);if(!yes)clean.setChecked(false);});
    options.addView(clean);
   }
   ScrollView details=new ScrollView(this);details.addView(options);confirmation.setView(details);
  }
  showStyled(confirmation
   .setNegativeButton("取消",null).setNeutralButton("选择目录",(d,k)->pickFor(rows))
   .setPositiveButton("保存",(d,k)->{
    if(isFinishing()||isDestroyed()||busy||removing||tab!=which||stamp!=epoch||source!=hub||!dest.equals(tree==null?"":tree)){
     toast("来源或保存目录已变化，请重新选择");return;
    }
    boolean evict=supported&&verify.isChecked()&&clean.isChecked();
    if(!evict&&usingMount&&(!Mounted.authorized(this,hub)||!Mounted.fast())){toast("挂载已变化，请重新选择");return;}
    List<Transfer.Job> confirmed=new ArrayList<>();
    Transfer.Login auth=login;
    for(int i=0;i<jobs.size();i++){
     Transfer.Job orig=jobs.get(i);
     Transfer.Job j=new Transfer.Job(orig.name,orig.platform,orig.size,orig.item,orig.source,evict?null:orig.mounted);
     if(verify.isChecked()&&reviews.size()==jobs.size())j.review=reviews.get(i);
     if(evict){
      if(j.item==null){
       if(source==null||Hub.current!=source){toast("连接已变化，请重新选择");return;}
       auth=source.login;
      }
      j.offline=true;
      if(!Partial32.eligible(j,auth)){toast("未核实缓存匹配，可取消清理后保存");return;}
     }
     confirmed.add(j);
    }
    final Transfer.Login approved=auth;
    Runnable startCopy=()->{
    if(isFinishing()||isDestroyed()||!visible||busy||removing||tab!=which||epoch!=stamp||
       hub!=source||source!=Hub.current||!dest.equals(tree==null?"":tree)){toast("来源或目录已变化，请重新选择");return;}
    if(Transfer.begin(this,confirmed,dest,approved)){
     checked.clear();selecting=false;render();
    }else toast(Transfer.running?"已有保存任务":Transfer.status);
    };
    // A verified complete local file can be copied offline. Never grant deletion this way.
    if(which==1&&localOnly&&!evict&&!usingMount){
     io.execute(()->{
      try{
       if(source==null||source!=Hub.current)throw new IOException();
       for(Transfer.Job job:confirmed){if(job.item==null||!job.item.ready)throw new IOException();LocalCache.stable(job.item);}
       main.post(startCopy);
      }catch(Exception changed){main.post(()->toast("完整缓存已变化，请刷新后重试"));}
     });
    }else if(which==1||evict||usingMount||!reviews.isEmpty()){
     io.execute(()->{
      boolean ok=MountAccess.consistent(this,source);
      main.post(()->{if(ok)startCopy.run();else toast("无法确认挂载，请核对地址后重试");});
     });
    }else startCopy.run();
   }).create());
 }

 void cancelTransfer(){
  if(!Transfer.running){toast("当前没有保存任务");return;}
  if(Transfer.committed){toast("请求已提交，无法取消，请等候结果");return;}
  if(Transfer.stop){toast("正在取消，请稍候");return;}
  final long active=Transfer.revision;
  showStyled(new AlertDialog.Builder(this).setTitle("取消保存？")
   .setMessage("停止当前传输并清理未完成的临时文件。已保存文件和原缓存将保留。")
   .setNegativeButton("继续保存",null).setPositiveButton("取消保存",(d,k)->{
    if(Transfer.running&&active==Transfer.revision){Transfer.cancel();toast(Transfer.committed?"请求已提交，无法取消，请等候结果":"正在取消");render();}
    else toast("原保存任务已结束");
   }).create());
 }

 void reload(){reload(false);}
 void reload(boolean manual){
  if(!loaded)return;
  // Only manual refresh of the same NAS page may keep the last list visible.
  // Never carry rows across accounts, destinations or directory navigation.
  boolean preserve=manual&&!busy&&visible&&tab==0&&!selecting&&!onlyNew&&hub!=null&&hub==Hub.current
    &&!networkFailed&&summary216!=null&&refresh216!=null&&list!=null&&list.isAttachedToWindow()&&!shown.isEmpty();
  cacheIssue=CacheIssue.NONE;
  int seq=++epoch;int which=tab;String rel=path,dest=tree;Hub h=hub;
  if(!preserve){all.clear();shown.clear();newCount=0;onlyNew=false;}
  checked.clear();selecting=false;busy=true;
  if(which==0&&h==null){networkFailed=false;busy=false;status="";render();return;}
  status=which==0?"正在读取共享…":"正在检查本机文件…";
  if(preserve){refresh216.setText("停止等待");summary216.setText(status);}
  else render();
  io.execute(()->{
   List<Row> items=new ArrayList<>();String note="",addressWarning=null;CacheIssue issue=CacheIssue.NONE;int nr=0;long total=0;boolean limited=false;boolean onlineCache=false;
   try{
    if(which==0){
     if(Tunnel200.NATIVE&&h.id.startsWith("vpn-")&&!Tunnel200.matches(this,h.id,h.login.host))throw new IOException();
     for(NetShare.Entry e:NasProvider.page(h,rel)){
      String sub=rel.isEmpty()?e.name:rel+"/"+e.name;
      String pf=platform(h.remote(sub),e.name);
      Row r=new Row(e.name,e.directory?"文件夹":pf+"    "+size(e.size),sub,pf,e.size);r.dir=e.directory;r.modified=e.modified;items.add(r);
     }
     note= "已连接   ·   "+items.size()+" 项   ·   只读共享";
    }else if(which==1){
     if(h==null||h!=Hub.current){
      addressWarning="需要先选择对应的网络硬盘，才能核对本机缓存";
      throw new IOException();
     }
     onlineCache=Mounted.live()&&MountAccess.consistent(this,h);
     if(onlineCache)Evict31.grant(this);
     LocalCache.Result report=LocalCache.scan();int denied=0;total=report.allocatedBytes;if(total<0&&!report.items.isEmpty()){limited=true;total=0;for(LocalCache.Item i:report.items)if(i.allocated>0)total+=i.allocated;}
     for(LocalCache.Item i:report.items){
      if(h!=Hub.current)throw new IOException();
      boolean readable=i.file.canRead();if(!readable)denied++;
      Row r=new Row(i.name,i.platform+"   ·   "+size(i.size)+"   ·   "+(i.reason.contains("未同步改动")?i.reason:!readable?"无本地读取权限":i.ready?"可离线":i.downloaded<0?"完整度未知 · 需从 NAS 读取":"已缓存 "+size(i.downloaded)+" · 还差 "+size(Math.max(0,i.size-i.downloaded))),i.relativePath,i.platform,i.size);
      r.legacy=i;if(i.ready&&readable){r.file=i.file;nr++;}items.add(r);
     }
     note=items.isEmpty()?(report.warning.isEmpty()?"暂无本机缓存":report.warning):"可离线 "+nr+" 项  ·  受权限限制 "+denied+" 项  ·  其余 "+(items.size()-nr-denied)+" 项待核实或补全";
     if(!onlineCache&&!items.isEmpty())note+="  ·  未确认挂载，仅可另存完整缓存";
    }else{
     for(Exports.Entry e:Exports.list(this,dest)){
      Row r=new Row(e.name,e.platform+"   ·   "+size(e.size),"",e.platform,e.size);r.uri=e.uri;items.add(r);
     }
     note="保存在本机。可直接打开或在游戏前端添加下载目录。";
    }
   }catch(Exception ex){
    if(which==1)issue=addressWarning==null?CacheIssue.ACCESS:CacheIssue.ADDRESS;
    note=which==0?(h!=null&&h.id.startsWith("vpn-")?"连接失败，请检查皎月连和共享权限":"连接失败，请检查网络、地址和共享权限"):which==2?"无法读取目录，请检查 TF 卡或重新授权":addressWarning!=null?addressWarning:"无法读取缓存，请核对挂载地址及授权";}
   LibraryDelta change=null;int count=0;
   if(which==0&&note.startsWith("已连接")&&items.size()<=5000){
    String key=new LibraryDelta(h.id,rel,null).key;
    change=new LibraryDelta(h.id,rel,prefs.getStringSet(key,null));
    for(Row r:items)if(!r.dir&&Exports.gameFile(r.name)){
     r.added=change.add(r.name);
     if(r.added){r.sub="新增  ·  "+r.sub;count++;}
    }
   }
   final LibraryDelta delta=change;final int added=count;
   final CacheIssue observed=issue;
   final boolean verifiedCache=onlineCache;final boolean separate=which==1&&onlineCache&&Mounted.fast();final boolean partial=limited;final String msg=note;final int ready=nr;final long bytes=total;
   main.post(()->{if(seq!=epoch||isDestroyed()||h!=hub||h!=Hub.current)return;busy=false;cacheOnline=verifiedCache;
   all.clear();newCount=0;
   if(delta!=null&&Hub.current==h){
    newCount=added;
    if(!delta.current.equals(delta.previous))prefs.edit().putStringSet(delta.key,delta.current).apply();
   }
   cacheIssue=observed;splitCache=separate;status=separate?"挂载缓存  ·  "+msg:msg;if(which==0)networkFailed=msg.startsWith("连接失败");cacheReady=ready;cacheEstimate=partial;cacheBytes=bytes;all.addAll(items);
   if(which==1&&reviewCleanup){
    reviewCleanup=false;Set<String> saved=CleanupList.read(this);
    for(Row row:items)if(row.legacy!=null&&eligible(row)&&saved.contains(CleanupList.key(row.legacy)))checked.add(row);
    selecting=!checked.isEmpty();toast("已恢复 "+checked.size()+" 项，请核对后操作");
   }
   apply();});
  });
 }
 EditText field(String hint,String value){
  EditText e=new EditText(this);e.setHint(hint);e.setTextColor(INK);e.setHintTextColor(SUB);e.setBackground(box(this,CARD));pad(e,14,11);e.setText(value);e.setTextSize(16);e.setSingleLine();e.setSaveEnabled(false);e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);return e;
 }

 void more(){
  final Context c=this;
  final ScrollView scroll=new ScrollView(c);
  scroll.setBackground(ConsoleArt.paper(false));scroll.setVerticalScrollBarEnabled(true);
  scroll.setFocusable(false);scroll.setClipToPadding(false);
  final LinearLayout content=line(c,false);pad(content,14,10);
  scroll.addView(content,new ScrollView.LayoutParams(-1,-2));
  final AlertDialog menu=new AlertDialog.Builder(c).setTitle("更多设置").setView(scroll)
   .setNegativeButton("返回",(d,k)->UiSound.play(c,UiSound.BACK)).create();
  final ArrayList<View> rows=new ArrayList<>();
  class Settings {
   LinearLayout group;
   void section(String name){
    if(group!=null)gap(content,12);
    TextView title=label(c,name,13,TEAL,true);pad(title,5,4);content.addView(title);
    group=line(c,false);group.setBackground(box(c,CARD));pad(group,4,4);content.addView(group);
   }
   void item(String glyph,String title,String value,Runnable action){
    if(group.getChildCount()>0){
     View rule=new View(c);rule.setBackgroundColor(0xffebe8f6);
     LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,Math.max(1,dp(c,1)));
     lp.leftMargin=dp(c,42);lp.rightMargin=dp(c,10);group.addView(rule,lp);
    }
    boolean sound=action==null;
    LinearLayout row=line(c,true);row.setFocusable(true);row.setClickable(true);row.setSoundEffectsEnabled(false);
    row.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
    StateListDrawable states=new StateListDrawable();
    GradientDrawable focus=box(c,0xffece8ff);focus.setStroke(Math.max(1,dp(c,2)),TEAL);
    states.addState(new int[]{android.R.attr.state_pressed},box(c,0xffd9ceff));
    states.addState(new int[]{android.R.attr.state_focused},focus);
    states.addState(new int[]{},box(c,Color.TRANSPARENT));
    row.setBackground(states);pad(row,10,8);row.setMinimumHeight(dp(c,48));
    TextView symbol=label(c,"",14,TEAL,false);icon(symbol,glyph,TEAL,19);
    row.addView(symbol,new LinearLayout.LayoutParams(dp(c,31),-2));
    LinearLayout text=line(c,false);
    TextView key=label(c,title,15,INK,true);text.addView(key);
    TextView detail=single(c,value,12,SUB,false);gap(text,3);text.addView(detail);
    row.addView(text,new LinearLayout.LayoutParams(0,-2,1));gap(row,8);
    if(sound){
     Switch toggle=new Switch(c);toggle.setClickable(false);toggle.setFocusable(false);
     toggle.setChecked(UiSound.enabled(c));toggle.setShowText(false);
     int[][] checks={{android.R.attr.state_checked},{}};
     toggle.setThumbTintList(new android.content.res.ColorStateList(checks,new int[]{TEAL,0xff9392aa}));
     toggle.setTrackTintList(new android.content.res.ColorStateList(checks,new int[]{MINT,0xffdfdeea}));
     row.addView(toggle);row.setOnClickListener(v->{
      UiSound.toggle(c);boolean on=UiSound.enabled(c);toggle.setChecked(on);
      detail.setText(on?"已开启":"已关闭");
     });
    }else{
     row.addView(label(c,"›",22,SUB,false));
     row.setOnClickListener(v->{UiSound.play(c,UiSound.PICK);menu.dismiss();action.run();});
    }
    row.setOnFocusChangeListener((v,has)->{if(has)v.post(()->{
     if(v.isFocused())v.requestRectangleOnScreen(new Rect(0,0,v.getWidth(),v.getHeight()),false);
    });});
    group.addView(row);rows.add(row);
   }
  }
  Settings ui=new Settings();
  ui.section("下载与游戏库");
  ui.item("refresh","刷新平台","仅在增删改名后勾选变动平台，再到前端复扫",this::refreshScope);
  ui.item("sort","筛选新增游戏","目录内刷新 · L3 只看新增 · R3 按时间排序",()->dialog("查找新增游戏","首次打开平台目录时记录文件名摘要。下次刷新时，可按 L3 或点击「新增」只看新文件，不读取游戏正文。再次刷新将以上次结果为准。\n\n改名视作新增，原名覆盖不算新增。单目录超过 5000 项时仅支持排序。此功能不触发游戏前端重新扫描。"));
  ui.item("folder","选择保存目录（可选 TF 卡）",destination(),this::folder);
  ui.item("download","使用默认下载目录",tree.isEmpty()?"正在使用默认目录":"Download/玩吗游戏库",()->{
   if(Transfer.running){toast("请等待保存完成");return;}
   String previous=tree;tree="";prefs.edit().remove("tree").apply();
   if(!previous.isEmpty()&&!previous.equals(prefs.getString(StreamCache.KEY,""))){
    try{getContentResolver().releasePersistableUriPermission(Uri.parse(previous),3);}catch(SecurityException ignored){}
   }
   choose(2);
  });
  ui.item("clock","只看完整缓存","查看本机缓存中已完整保存的游戏",()->{choose(1);filter="可离线";});
  ui.section("直读缓存");
  ui.item("cloud","直读缓存目录（可选 TF 卡）",cacheDestination(),this::chooseCacheFolder);
  ui.item("manage","管理直读缓存","查看临时文件与清理残留",this::manageCache);
  ui.item("refresh","恢复默认缓存位置","仅使用内存，不写入文件",this::resetCacheFolder);
  ui.section("连接与挂载");
  ui.item("link","切换连接方式","在家用局域网，在外用皎月连",this::switch217);
  ui.item("link","连接设置","更换硬盘、选择共享文件夹、检查目录和保存 nas.sh",this::connect);
  ui.item("cloud",Tunnel200.NATIVE?"内置皎月连":"打开皎月连","远程连接网络硬盘",this::openVpn);
  ui.item("library","游戏前端设置","添加只读目录 WanMa",this::mountInfo);
  ui.section("本机缓存");
  ui.item("clock","本次应用内清理","查看本次打开应用后的最近一次结果",()->dialog("应用内清理",Evict31.last));

  int pendingCount=CleanupList.read(this).size();
  if(pendingCount>0)ui.item("manage","待清理缓存  ·  "+pendingCount+" 项","恢复上次选择，不会自动删除",()->showStyled(new AlertDialog.Builder(this)
    .setTitle("待清理缓存").setMessage("按当前游戏库重新匹配，清空选择不会删除文件。")
    .setNeutralButton("清空选择",(d,k)->{
      if(Transfer.running||busy||removing){toast("请先完成当前任务");return;}
      toast(prefs.edit().remove(CleanupList.KEY).commit()?"已清空选择":"选择未能清空");
    })
    .setNegativeButton("返回",null).setPositiveButton("查看选择",(d,k)->{choose(1);reviewCleanup=true;}).create()));
  ui.item("clock","缓存保留时间和容量","10 GiB 上限目标 · 72 小时未访问回收",()->dialog("挂载缓存","当前配套脚本设置每 5 分钟检查，距最后一次访问超过 72 小时的缓存可被回收。超出 10 GiB 时先回收较久未访问的项目。正在使用的文件可能暂时超出上限。\n\n配套挂载的目录缓存为 30 分钟。更新单个平台请看「更多 → 刷新平台」。不同游戏库的缓存各自保存。NAS 新增文件可能暂时不可见。以上只适用于配套挂载，不影响完整导出、TF 卡和应用直读临时缓存。"));
  ui.item("folder","挂载检查与缓存补全",Mounted.authorized(this,hub)?"已配置 · 点此重新授权或停用":"仅当前连接有效，点击选择游戏目录",this::mountGrant);

  ui.section("屏幕与声音");
  int order=Panels.setting(this);
  ui.item("screen","屏幕顺序",panels.other==null?"当前为单屏":order==1?"系统主屏在上":order==2?"系统主屏在下":"自动识别",()->{
   if(panels.other==null)toast("当前只有一个屏幕");else panels.configure120(this::showStyled);
  });
  ui.item("media","按键音效",UiSound.enabled(c)?"已开启":"已关闭",null);
  ui.section("连接与应用");
  ui.item("link","更换或忘记硬盘","在连接设置中操作，保留已下载的文件",this::connect);
  String version="";
  try{version=getPackageManager().getPackageInfo(getPackageName(),0).versionName;}catch(Exception ignored){}
  final String build=version==null?"":version;
  ui.item("library","关于 玩吗",build.isEmpty()?"版本与开源许可":build,()->{
   AlertDialog about=new AlertDialog.Builder(c).setTitle("玩吗  "+build)
    .setMessage("SMB 2 / 3   ·   Android 文件提供程序\n只读访问，无需 Root。缓存盘点仅读取可见的本机缓存。\n\n使用 SMBJ、asn-one、SLF4J、MBassador 和 Bouncy Castle，许可文本随应用提供。")
    .setPositiveButton("知道了",null).create();
   showStyled(about);
  });
  menu.setOnKeyListener((d,key,event)->{
   boolean down=event.getAction()==KeyEvent.ACTION_DOWN;
   if(key==KeyEvent.KEYCODE_BUTTON_B){
    if(event.getAction()==KeyEvent.ACTION_UP&&!event.isCanceled()){UiSound.play(c,UiSound.BACK);menu.cancel();}
    return true;
   }
   if(key==KeyEvent.KEYCODE_DPAD_UP||key==KeyEvent.KEYCODE_DPAD_DOWN){
    if(down){
     int i=rows.indexOf(menu.getCurrentFocus());
     int next=i<0?0:Math.max(0,Math.min(rows.size()-1,i+(key==KeyEvent.KEYCODE_DPAD_UP?-1:1)));
     if(next!=i){rows.get(next).requestFocusFromTouch();UiSound.play(c,UiSound.MOVE);}
    }
    return true;
   }
   if(key==KeyEvent.KEYCODE_BUTTON_A){
    View current=menu.getCurrentFocus();
    if(!rows.contains(current)){if(down)rows.get(0).requestFocusFromTouch();return true;}
    if(down&&event.getRepeatCount()==0)current.setPressed(true);
    if(event.getAction()==KeyEvent.ACTION_UP){
     boolean armed=current.isPressed();current.setPressed(false);
     if(armed&&!event.isCanceled())current.performClick();
    }
    return true;
   }
   return false;
  });
  showStyled(menu);
  Button back=menu.getButton(DialogInterface.BUTTON_NEGATIVE);if(back!=null)rows.add(back);
  scroll.post(()->{if(menu.isShowing()&&!scroll.isInTouchMode())rows.get(0).requestFocus();});
 }
 List<Row> pendingRows;int pendingEpoch;
 void pickFor(List<Row> rows){pendingRows=new ArrayList<>(rows);pendingEpoch=epoch;openFolder();}
 String cacheDestination(){
  String t=prefs.getString(StreamCache.KEY,"");if(t.isEmpty())return "仅内存";
  try{String id=android.provider.DocumentsContract.getTreeDocumentId(Uri.parse(t));return id.startsWith("primary:")?"内部存储/"+id.substring(8):"TF 卡/"+id.substring(id.indexOf(58)+1);}catch(Exception e){return "需重新授权";}
 }
 void resetCacheFolder(){prefs.edit().remove(StreamCache.KEY).apply();toast("新直读会话仅使用内存");}
 void chooseCacheFolder(){openFolder(8);}
 void manageCache(){
  int n=StreamCache.index(this).getAll().size();
  AlertDialog.Builder b=new AlertDialog.Builder(this).setTitle("直读缓存")
   .setMessage(cacheDestination()+"\n\n已登记 "+n+" 个临时文件。自选目录时每个打开的文件最多缓存 64 MB，关闭后自动释放。仅清理本应用遗留的临时文件，不碰下载、本机缓存和正在使用的文件。\n\n本次存储异常 "+StreamCache.errors.get()+" 次，存储不可用时继续通过内存直读。")
   .setNegativeButton("返回",null).setNeutralButton("选择目录",(d,k)->chooseCacheFolder());
  if(n>0)b.setPositiveButton("清理残留",(d,k)->io.execute(()->{int done=StreamCache.cleanup(this);main.post(()->toast("清理 "+done+" 项，保留 "+StreamCache.index(this).getAll().size()+" 项"));}));
  showStyled(b.create());
 }

 void mountGrant(){
  if(hub==null){toast("请先连接对应的 NAS");return;}
  String root=Mounted.root(hub.login.share,hub.base);
  AlertDialog.Builder b=new AlertDialog.Builder(this).setTitle("补全游戏缓存")
    .setMessage("选择内部存储的 WanMa 目录。授权仅供只读检查和按需补全，不影响下载目录。")
   .setNegativeButton("返回",null).setPositiveButton("选择目录",(d,k)->{
    if(!Mounted.live()){mountInfo();return;}
    Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
    i.putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI,android.provider.DocumentsContract.buildDocumentUri(Mounted.AUTH,root));
    pendingMountId=hub.id;try{startActivityForResult(i,9);}catch(ActivityNotFoundException e){toast("系统目录选择器不可用");}
   });
  if(!prefs.getString(Mounted.KEY,"").isEmpty())b.setNeutralButton("停用",(d,k)->{
   if(Transfer.running){toast("请先完成传输");return;}
   Uri u=Uri.parse(prefs.getString(Mounted.KEY,""));
   try{getContentResolver().releasePersistableUriPermission(u,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(SecurityException ignored){}
   prefs.edit().remove(Mounted.KEY).remove(Mounted.OWNER).apply();toast("已停用挂载补全");
  });
  showStyled(b.create());
 }
 void folder(){pendingRows=null;openFolder();}
 void openFolder(){openFolder(7);}
 void openFolder(int code){
  Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
  String selected=code==7?tree:prefs.getString(StreamCache.KEY,"");
  if(!selected.isEmpty())try{i.putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI,StreamCache.root(selected));}catch(Exception ignored){}
  try{startActivityForResult(i,code);}catch(ActivityNotFoundException e){toast("没有可用的文件选择器");}
 }
 protected void onActivityResult(int req,int res,Intent data){
  super.onActivityResult(req,res,data);

  if(req==9){
   if(res!=RESULT_OK||data==null||hub==null)return;
   if(!hub.id.equals(pendingMountId)){toast("连接已变化，请重新选择挂载目录");return;}
   Uri dir=data.getData();
   if(!Mounted.valid(dir,Mounted.root(hub.login.share,hub.base))||!Mounted.live()){toast("请选择对应的本机 WanMa 挂载目录");return;}
   try{getContentResolver().takePersistableUriPermission(dir,Intent.FLAG_GRANT_READ_URI_PERMISSION);
    prefs.edit().putString(Mounted.KEY,dir.toString()).putString(Mounted.OWNER,hub.id).apply();toast("已启用挂载补全");
   }catch(SecurityException e){toast("未获得读取权限");}
   return;
  }
  if(req!=7&&req!=8)return;List<Row> resume=pendingRows;pendingRows=null;if(res!=RESULT_OK||data==null||data.getData()==null)return;
  Uri u=data.getData();
  if(!"com.android.externalstorage.documents".equals(u.getAuthority())||!android.provider.DocumentsContract.isTreeUri(u)){toast("网络目录只读，请选择本地目录");return;}
  try{
   String id=android.provider.DocumentsContract.getTreeDocumentId(u);
   if(!id.matches("(?i)(primary|[a-f0-9]{4}-[a-f0-9]{4}|[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}):.+")){toast("请选择机身或 TF 卡内的子目录");return;}
   if(id.toLowerCase(Locale.ROOT).matches("primary:(nas|wanma)(/.*)?")){toast("不能使用只读挂载目录，请选择本机或 TF 卡");return;}
   if((data.getFlags()&3)!=3){toast("请选择可读写的本地目录");return;}
   getContentResolver().takePersistableUriPermission(u,3);
   if(req==8){prefs.edit().putString(StreamCache.KEY,u.toString()).apply();toast("新直读会话缓存到 "+cacheDestination());return;}
   tree=u.toString();prefs.edit().putString("tree",tree).apply();if(resume!=null&&pendingEpoch==epoch&&all.containsAll(resume))save(resume);else choose(2);}
  catch(SecurityException e){toast("请授予目录读写权限");}
 }
}
