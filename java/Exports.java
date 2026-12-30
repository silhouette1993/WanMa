package com.dsh.nascache;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import java.io.*;
import java.util.*;
import org.json.JSONObject;

/** Worker-thread exports. No access to the source cache or unrelated files. */
final class Exports {
    interface Writer { long write(OutputStream out) throws IOException; }
    static final class Entry {
        final String name,platform;
        final long size;
        final Uri uri;
        Entry(String n,String p,long s,Uri u){name=n;platform=p;size=s;uri=u;}
    }
    private static final String NAME=OpenableColumns.DISPLAY_NAME, SIZE=OpenableColumns.SIZE;
    private static final String TYPE="application/octet-stream", INDEX="publishedExports";
    private static final java.util.regex.Pattern PROTECTED_NAME=java.util.regex.Pattern.compile(".*[.](sav[0-9]*|srm|dsv|rtc|state[0-9]*|bak|backup|tmp|part)([.].*)?");
    private static final java.util.regex.Pattern GAME_NAME=java.util.regex.Pattern.compile(".+[.](3ds|cci|cxi|zcci|zcxi|cia|nds|dsi|srl|gba|gb|gbc|sgb|nes|fds|unf|unif|sfc|smc|fig|md|smd|gen|n64|z64|v64|iso|cso|zso|chd|pbp|bin|cue|m3u|img|ccd|sub|gcm|rvz|wbfs|wad|xci|nsp|nsz|xcz|zip|7z|rar)");
    static boolean gameFile(String name){
        if(name==null||name.contains("存档备份"))return false;
        String normalized=name.toLowerCase(Locale.ROOT);
        return !PROTECTED_NAME.matcher(normalized).matches()&&GAME_NAME.matcher(normalized).matches();
    }
    private static java.security.MessageDigest digest()throws IOException{
        try{return java.security.MessageDigest.getInstance("SHA-256");}
        catch(java.security.NoSuchAlgorithmException e){throw new IOException(e);}
    }
    private static String encoded(java.security.MessageDigest d){
        return android.util.Base64.encodeToString(d.digest(),android.util.Base64.NO_WRAP);
    }
    private static void require(boolean ok,String message)throws IOException{
        if(!ok)throw new IOException(message);
    }
    private static void check()throws IOException{
        if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("导出已取消");
    }
    private static void leaf(String value)throws IOException{
        require(value!=null&&!value.isEmpty()&&value.equals(value.trim())&&!value.endsWith(".")
            &&!value.startsWith(".")&&!value.matches("(?s).*[\\\\/:*?\"<>|\\p{Cntrl}].*")
            &&value.getBytes("UTF-8").length<=240,"名称不可用，请调整平台或文件名");
    }
    private static Uri treeRoot(String tree)throws IOException{
        if(tree==null||tree.isEmpty())return null;
        Uri u=Uri.parse(tree);
        require("content".equals(u.getScheme())&&u.getAuthority()!=null&&DocumentsContract.isTreeUri(u),
            "请选择可写的导出目录");
        return DocumentsContract.buildDocumentUriUsingTree(u,DocumentsContract.getTreeDocumentId(u));
    }
    private static String path(String platform){
        return Environment.DIRECTORY_DOWNLOADS+"/玩吗游戏库/"+platform+"/";
    }
    private static Cursor query(ContentResolver r,Uri u,String[] columns,String where,String[] args)throws IOException{
        Cursor c=r.query(u,columns,where,args,null);
        require(c!=null,"无法检查目标目录");
        if(c.getExtras()!=null&&c.getExtras().getBoolean(DocumentsContract.EXTRA_LOADING,false)){
            c.close();throw new IOException("目标目录尚未加载，请稍后重试");
        }
        return c;
    }
    // Only the two immediate levels needed for the requested destination.
    private static Uri child(ContentResolver r,Uri parent,String name,boolean folder)throws IOException{
        Uri children=DocumentsContract.buildChildDocumentsUriUsingTree(parent,DocumentsContract.getDocumentId(parent));
        Uri found=null;
        try(Cursor c=query(r,children,new String[]{Document.COLUMN_DOCUMENT_ID,NAME,Document.COLUMN_MIME_TYPE},null,null)){
            while(c.moveToNext()){
                check();
                if(!name.equalsIgnoreCase(c.getString(1)))continue;
                require(folder&&found==null&&Document.MIME_TYPE_DIR.equals(c.getString(2)),
                    "目标已有同名文件，未覆盖");
                found=DocumentsContract.buildDocumentUriUsingTree(parent,c.getString(0));
            }
        }
        return found;
    }
    private static Uri platformDir(ContentResolver r,Uri root,String platform)throws IOException{
        Uri existing=child(r,root,platform,true);
        if(existing!=null)return existing;
        Uri created=DocumentsContract.createDocument(r,root,Document.MIME_TYPE_DIR,platform);
        require(created!=null&&created.equals(child(r,root,platform,true)),"无法创建平台目录");
        return created;
    }
    private static boolean named(ContentResolver r,Uri u,String name)throws IOException{
        try(Cursor c=query(r,u,new String[]{NAME},null,null)){
            return c.moveToFirst()&&name.equals(c.getString(0));
        }
    }
    private static final class Counter extends FilterOutputStream {
        final long limit;
        long count;
        Counter(OutputStream out,long limit){super(out);this.limit=limit;}
        public void write(int b)throws IOException{
            check();require(count<limit,"写入超过预期长度");out.write(b);count++;
        }
        public void write(byte[] bytes,int off,int len)throws IOException{
            check();require(len>=0&&len<=limit-count,"写入超过预期长度");
            out.write(bytes,off,len);count+=len;
        }
    }
    private static String copy(ContentResolver r,Uri u,long size,Writer writer)throws IOException{
        OutputStream stream=r.openOutputStream(u,"w");
        require(stream!=null,"无法打开导出文件");
        java.security.MessageDigest md=digest();
        try(Counter out=new Counter(new java.security.DigestOutputStream(new BufferedOutputStream(stream,256*1024),md),size)){
            long reported=writer.write(out);
            out.flush();check();
            require(reported==size&&out.count==size,"文件未完整写入");
        }
        long actual=-1;
        try(ParcelFileDescriptor fd=r.openFileDescriptor(u,"r")){
            if(fd!=null)actual=fd.getStatSize();
        }
        if(actual<0)try(Cursor c=query(r,u,new String[]{SIZE},null,null)){
            if(c.moveToFirst()&&!c.isNull(0))actual=c.getLong(0);
        }
        require(actual==size,"目标文件大小不符或无法核验");return encoded(md);
    }
    private static Uri pending(ContentResolver r,String platform,String name)throws IOException{
        require(Build.VERSION.SDK_INT>=29,"请先选择导出目录");
        Uri downloads=MediaStore.Downloads.EXTERNAL_CONTENT_URI;
        try(Cursor c=query(r,downloads,new String[]{NAME},"relative_path=? AND _display_name=?",
                new String[]{path(platform),name})){
            require(!c.moveToFirst(),"目标已有同名文件，未覆盖");
        }
        ContentValues v=new ContentValues();
        v.put(NAME,name);v.put("mime_type",TYPE);v.put("relative_path",path(platform));v.put("is_pending",1);
        Uri created=r.insert(downloads,v);
        require(created!=null,"无法创建下载文件");
        return created;
    }
    static synchronized Uri write(Context c,String tree,String platform,String name,long size,java.util.function.BooleanSupplier cancelled,Writer writer)throws IOException{
        check();leaf(platform);leaf(name);require(gameFile(name),"受保护的文件类型");require(size>0&&writer!=null,"无效的导出内容");
        ContentResolver r=c.getContentResolver();
        Uri temp=null,parent=null;
        boolean submitted=false,published=false,saf=tree!=null&&!tree.isEmpty();
        try{
            Uri root=treeRoot(tree);
            String tempName=name;
            if(saf){
                localGrant(c,r,Uri.parse(tree));
                parent=platformDir(r,root,platform);
                child(r,parent,name,false);
                tempName="nas-"+UUID.randomUUID()+".part";
                temp=DocumentsContract.createDocument(r,parent,TYPE,tempName);
            }else temp=pending(r,platform,name);
            require(temp!=null,"无法创建临时文件");
            require(named(r,temp,tempName),"存在同名文件或目标目录不支持该文件名");
            String hash=copy(r,temp,size,writer);
            if(cancelled.getAsBoolean())throw new InterruptedIOException();
            check();
            Uri result=temp;
            if(saf){
                child(r,parent,name,false);
                require(named(r,temp,tempName),"临时文件已变更");
                check();
                if(cancelled.getAsBoolean())throw new InterruptedIOException();
                submitted=true;
                result=DocumentsContract.renameDocument(r,temp,name);
                require(result!=null,"目录不支持安全重命名，请更换导出位置");
            }else{
                ContentValues done=new ContentValues();done.put("is_pending",0);
                if(cancelled.getAsBoolean())throw new InterruptedIOException();
                submitted=true;
                require(r.update(temp,done,null,null)==1,"无法发布下载文件");
            }
            published=true;
            require(named(r,result,name),"目标已更名，请在导出目录确认，原缓存保留");
            JSONObject record=new JSONObject().put("sha256",hash).put("name",name).put("platform",platform)
                .put("size",size).put("uri",result.toString()).put("tree",saf?tree:"");
            require(c.getSharedPreferences(INDEX,0).edit().putString(result.toString(),record.toString()).commit(),
                "文件已导出，记录保存失败，原缓存保留");
            return result;
        }catch(Exception ex){
            if(submitted&&!published)throw new IOException("文件已请求发布，结果未知，请核对导出目录",ex);
            if(ex instanceof IOException&&(!published||String.valueOf(ex.getMessage()).startsWith("文件已")))
                throw (IOException)ex;
            throw new IOException(published?"文件已发布，请核对导出目录":"无法导出，请检查目录授权和剩余空间",ex);
        }
        finally{
            // A failed provider reply can follow a committed rename or update.
            // The temporary URI may now identify the user's completed file.
            if(temp!=null&&!submitted)try{
                if(saf)DocumentsContract.deleteDocument(r,temp);else r.delete(temp,null,null);
            }catch(Exception ignored){}
        }
    }
    private static final String CHANGED="导出记录或文件已变化，请刷新后重试";
    private static final String LOCAL="仅支持本机下载目录和已授权的内部存储或 TF 卡目录";
    private static final String MATCH="_display_name=? AND _size=? AND relative_path=? AND "+
        "owner_package_name=? AND volume_name=? AND is_pending=0";

    private static String localGrant(Context c,ContentResolver r,Uri tree)throws IOException{
        require("content".equals(tree.getScheme())&&"com.android.externalstorage.documents".equals(tree.getAuthority()),LOCAL);
        String id=DocumentsContract.getTreeDocumentId(tree);
        require(id!=null&&id.indexOf(':')>0&&tree.equals(DocumentsContract.buildTreeDocumentUri(tree.getAuthority(),id)),LOCAL);
        int split=id.indexOf(':');
        String volume=id.substring(0,split),dir=id.substring(split+1);
        require(!id.toLowerCase(Locale.ROOT).matches("primary:(nas|wanma)(/.*)?"),LOCAL);
        if(!dir.isEmpty())for(String part:dir.split("/",-1))leaf(part);
        if(!"primary".equals(volume)){
            require(volume.matches("(?i)(?:[0-9a-f]{4}-[0-9a-f]{4}|[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12})"),LOCAL);
            StorageManager sm=c.getSystemService(StorageManager.class);
            boolean mounted=false;
            if(sm!=null)for(StorageVolume v:sm.getStorageVolumes()){
                if(v.isRemovable()&&!v.isEmulated()&&volume.equalsIgnoreCase(v.getUuid())
                    &&Environment.MEDIA_MOUNTED.equals(v.getState())){mounted=true;break;}
            }
            require(mounted,"请插入原 TF 卡并确认可写");
        }
        for(UriPermission p:r.getPersistedUriPermissions()){
            if(p.getUri().equals(tree)&&p.isReadPermission()&&p.isWritePermission())return id;
        }
        throw new IOException("请重新授权本机保存目录");
    }
    interface Readback {void part(long pos,byte[] buffer,int count);}
    static synchronized void verifyPublished(Context c,String group,Uri u,java.util.function.BooleanSupplier cancelled,Readback compare)throws IOException{
        verifyRemoval(c,c.getSharedPreferences(INDEX,0),group,group.isEmpty()?null:Uri.parse(group),u,cancelled,compare);
    }
    static synchronized void verifyPublished(Context c,String group,Uri u,java.util.function.BooleanSupplier cancelled)throws IOException{
        verifyRemoval(c,c.getSharedPreferences(INDEX,0),group,group.isEmpty()?null:Uri.parse(group),u,cancelled);
    }
    private static String[] verifyRemoval(Context c,SharedPreferences index,String group,Uri tree,Uri u)throws IOException{
        return verifyRemoval(c,index,group,tree,u,()->false);
    }
    private static String[] verifyRemoval(Context c,SharedPreferences index,String group,Uri tree,Uri u,java.util.function.BooleanSupplier cancelled)throws IOException{
        return verifyRemoval(c,index,group,tree,u,cancelled,null);
    }
    private static String[] verifyRemoval(Context c,SharedPreferences index,String group,Uri tree,Uri u,java.util.function.BooleanSupplier cancelled,Readback compare)throws IOException{
        check();
        require(u!=null,CHANGED);
        String record=index.getString(u.toString(),null);
        require(record!=null,CHANGED);
        JSONObject j;
        try{j=new JSONObject(record);}catch(Exception invalid){throw new IOException(CHANGED);}
        String name=j.optString("name"),platform=j.optString("platform");
        long size=j.optLong("size",-1);
        require(size>0&&u.toString().equals(j.optString("uri"))&&group.equals(j.optString("tree",null)),CHANGED);
        leaf(name);leaf(platform);
        require(gameFile(name)&&!j.optString("sha256","").isEmpty(),"未登记内容校验或受保护文件，请用系统文件管理器核对");
        ContentResolver r=c.getContentResolver();
        String[] args=null,cols;
        if(tree!=null){
            String id=localGrant(c,r,tree);
            String target=id+(id.endsWith(":")?"":"/")+platform+"/"+name;
            require(u.equals(DocumentsContract.buildDocumentUriUsingTree(tree,target)),LOCAL);
            cols=new String[]{NAME,SIZE,Document.COLUMN_DOCUMENT_ID,Document.COLUMN_MIME_TYPE,Document.COLUMN_FLAGS};
        }else{
            require(Build.VERSION.SDK_INT>=29&&u.toString().matches("content://media/(external_primary|external)/downloads/[1-9][0-9]*"),LOCAL);
            cols=new String[]{NAME,SIZE,"relative_path","owner_package_name","volume_name","is_pending"};
            args=new String[]{name,Long.toString(size),path(platform),c.getPackageName(),"external_primary"};
        }
        try(Cursor row=query(r,u,cols,null,null)){
            require(row.moveToFirst()&&name.equals(row.getString(0))&&size==row.getLong(1),CHANGED);
            if(tree==null){
                require(args[2].equals(row.getString(2))&&args[3].equals(row.getString(3))
                    &&args[4].equals(row.getString(4))&&!row.isNull(5)&&row.getInt(5)==0,CHANGED);
            }else{
                int flags=row.getInt(4);
                require(DocumentsContract.getDocumentId(u).equals(row.getString(2))
                    &&!row.isNull(3)&&!Document.MIME_TYPE_DIR.equals(row.getString(3))
                    &&(flags&Document.FLAG_SUPPORTS_DELETE)!=0&&(flags&Document.FLAG_VIRTUAL_DOCUMENT)==0,CHANGED);
            }
            require(!row.moveToNext(),CHANGED);
        }
        try(ParcelFileDescriptor fd=r.openFileDescriptor(u,"r")){
            require(fd!=null&&fd.getStatSize()==size,CHANGED);
        }
        java.security.MessageDigest md=digest();
        try(InputStream in=r.openInputStream(u)){
            require(in!=null,CHANGED);byte[] buf=new byte[262144];long total=0;
            for(int k;(k=in.read(buf))!=-1;){check();if(cancelled.getAsBoolean())throw new InterruptedIOException();require(k>0&&k<=size-total,CHANGED);md.update(buf,0,k);if(compare!=null)compare.part(total,buf,k);total+=k;}
            require(total==size&&encoded(md).equals(j.optString("sha256","")),CHANGED);
        }
        return args;
    }
    // Worker thread only. Reject a bad batch before touching any file, then
    // revalidate each target immediately before its individual deletion.
    static synchronized int remove(Context c,String tree,List<Uri> selected)throws IOException{
        require(selected!=null,CHANGED);
        Set<Uri> targets=new LinkedHashSet<>(selected);
        if(targets.isEmpty())return 0;
        int deleted=0;
        try{
            String group=tree==null?"":tree;
            Uri root=treeRoot(group)==null?null:Uri.parse(group);
            ContentResolver r=c.getContentResolver();
            SharedPreferences index=c.getSharedPreferences(INDEX,0);
            for(Uri u:targets)verifyRemoval(c,index,group,root,u);
            for(Uri u:targets){
                String[] args=verifyRemoval(c,index,group,root,u);
                check();
                boolean ok=root==null?r.delete(u,MATCH,args)==1:DocumentsContract.deleteDocument(r,u);
                require(ok,"未能删除所选文件");
                deleted++;
                require(index.edit().remove(u.toString()).commit(),"导出记录更新失败");
            }
            return deleted;
        }catch(IOException|RuntimeException e){
            String why=e instanceof IOException?e.getMessage():"无法验证本地文件或删除权限";
            throw new IOException("已删除 "+deleted+" 个文件，"+why,e);
        }
    }
    static List<Entry> list(Context c,String tree)throws IOException{
        String group=tree==null?"":tree;
        List<Entry> result=new ArrayList<>();
        try{
            Uri root=treeRoot(group);
            ContentResolver r=c.getContentResolver();
            if(root!=null){
                localGrant(c,r,Uri.parse(group));
                try(Cursor q=query(r,root,new String[]{Document.COLUMN_MIME_TYPE},null,null)){
                    require(q.moveToFirst()&&Document.MIME_TYPE_DIR.equals(q.getString(0)),LOCAL);
                }
            }
            for(Map.Entry<String,?> row:c.getSharedPreferences(INDEX,0).getAll().entrySet()){
                check();
                if(!(row.getValue() instanceof String))continue;
                JSONObject j;
                try{j=new JSONObject((String)row.getValue());}catch(Exception invalid){continue;}
                if(!group.equals(j.optString("tree",null))||!row.getKey().equals(j.optString("uri")))continue;
                Uri u=Uri.parse(row.getKey());
                if(!"content".equals(u.getScheme()))continue;
                String name=j.optString("name"),platform=j.optString("platform");
                long size=j.optLong("size",-1);
                if(size<=0||name.isEmpty()||platform.isEmpty())continue;
                if(root!=null){
                    if(!root.getAuthority().equals(u.getAuthority())||!DocumentsContract.isTreeUri(u)
                       ||!DocumentsContract.getTreeDocumentId(root).equals(DocumentsContract.getTreeDocumentId(u)))continue;
                }else if(Build.VERSION.SDK_INT<29||!"media".equals(u.getAuthority()))continue;
                String[] cols=root==null?new String[]{NAME,SIZE,"is_pending","relative_path"}:new String[]{NAME,SIZE};
                try(Cursor cursor=query(r,u,cols,null,null)){
                    if(!cursor.moveToFirst()||!name.equals(cursor.getString(0))||size!=cursor.getLong(1))continue;
                    if(root==null&&(cursor.getInt(2)!=0||!path(platform).equals(cursor.getString(3))))continue;
                    result.add(new Entry(name,platform,size,u));
                }catch(IllegalArgumentException deleted){/* stale document URI */}
            }
        }catch(RuntimeException error){throw new IOException("无法检查已导出文件，请重新授权目录",error);}
        Collections.sort(result,(a,b)->{
            int order=a.platform.compareToIgnoreCase(b.platform);
            return order!=0?order:a.name.compareToIgnoreCase(b.name);
        });
        return result;
    }
}
