package com.dsh.nascache;

import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructStat;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;

/** Read-only snapshot of the active profile's private cache. Never opens the FUSE mount. */
public final class LocalCache {
    private LocalCache() {}
    private static final int LIMIT = 65536;
    private static final int META_LIMIT = 4 * 1024 * 1024;
    private static final LinkOption NOFOLLOW = LinkOption.NOFOLLOW_LINKS;

    public static final class Item {
        public final String name, platform, relativePath, reason;
        public final File file;
        public final long size, downloaded;
        /** Allocated bytes (st_blocks in 512-byte units), or -1 if unavailable. */
        public final long allocated;
        public final boolean ready;
        final Proof proof;
        /** Only the intersection of rclone Rs and any known disk extents. -1 means unknown. */
        Item(File data, String relative, long bytes, long count, boolean full, String why, long allocation) {
            this(data,relative,bytes,count,full,why,allocation,null);
        }
        private Item(File data,String relative,long bytes,long count,boolean full,String why,long allocation,Proof proof) {
            this.proof=proof;
            file=data; name=data.getName(); platform=platform(relative); relativePath=relative;
            size=bytes; downloaded=count; ready=full; reason=why; allocated=allocation;
        }
    }

    public static final class Result {
        public final List<Item> items;
        public final String warning;
        public final int readyCount;
        public final long totalBytes, downloadedBytes, allocatedBytes;
        private Result(List<Item> list, String message) {
            this(list,message,false);
        }
        private Result(List<Item> list, String message, boolean complete) {
            Collections.sort(list, (a,b)->a.relativePath.compareToIgnoreCase(b.relativePath));
            items=Collections.unmodifiableList(list); warning=message;
            int count=0; long total=0, have=0, used=complete?0:-1;
            for (Item item : list) {
                if (item.ready) count++;
                total=add(total,item.size);
                if (item.downloaded>=0) have=add(have,item.downloaded);
                if (used>=0) used=item.allocated<0||item.allocated>Long.MAX_VALUE-used ? -1 : used+item.allocated;
            }
            readyCount=count; totalBytes=total; downloadedBytes=have; allocatedBytes=used;
        }
        private static long add(long a,long b){ return b>Long.MAX_VALUE-a?Long.MAX_VALUE:a+b; }
    }

    static final String FAST="yd";
    static File root()throws IOException {
        Hub h=Hub.current;
        require(h!=null&&h.id!=null&&!h.id.isEmpty());
        File folder=Portable208.cacheRoot();
        try{
            require(new File("/data/local","wanma-cache-"+Plan200.key(h.id)).equals(folder));
        }catch(IOException e){throw e;}catch(Exception e){throw new IOException(CHANGED,e);}
        StructStat owner=stat(folder);
        require(dir(folder.getParentFile())&&dir(folder)&&owner.st_uid==0&&owner.st_gid==Os.getuid()
            &&(owner.st_mode&07777)==0750&&h==Hub.current);
        return folder;
    }
    static String instance(Item item)throws IOException {
        Hub h=Hub.current;
        require(item!=null&&item.file!=null&&item.relativePath!=null&&item.relativePath.startsWith(Selection.prefix())
             &&Plan200.folder(item.relativePath)&&new File(root(),"vfs/"+FAST+"/"+item.relativePath).equals(item.file)
             &&h==Hub.current);
        return FAST;
    }
    public static Result scan(){
        Hub h=Hub.current;
        try{
            File root=root();
            Result result=scan(root,new AndroidDisk(),Selection.prefix());
            require(h==Hub.current&&root.equals(root()));
            return result;
        }catch(IOException|RuntimeException invalid){
            return new Result(new ArrayList<>(),"请检查当前游戏库的挂载或读取授权");
        }
    }

    private static BasicFileAttributes info(File f) throws IOException {
        return Files.readAttributes(f.toPath(), BasicFileAttributes.class, NOFOLLOW);
    }
    private static boolean unchanged(BasicFileAttributes a, BasicFileAttributes b) {
        return b.isRegularFile() && a.size()==b.size() && a.lastModifiedTime().equals(b.lastModifiedTime())
                && Objects.equals(a.fileKey(), b.fileKey());
    }
    private static boolean dir(File f) { return Files.isDirectory(f.toPath(),NOFOLLOW); }

    private static Result scan(File root,Disk disk,String prefix){
        String instanceId=FAST;
        ArrayList<Item> items=new ArrayList<>();
        final String inaccessible="无法读取当前挂载缓存，请检查授权或挂载地址";
        int skipped=0, unknown=0;
        try {
            if (root==null || !dir(root)) return new Result(items,inaccessible);
            File vfs=new File(root,"vfs"), base=new File(vfs,instanceId);
            if (!dir(vfs) || !dir(base)) return new Result(items,inaccessible);
            File meta=new File(root,"vfsMeta");
            boolean hasMeta=dir(meta)&&dir(new File(meta,instanceId));
            ArrayDeque<File> pending=new ArrayDeque<>();
            File library=base;
            for(String part:prefix.split("/")){
                library=new File(library,part);
                if(!dir(library)){
                    if(Files.notExists(library.toPath(),NOFOLLOW))return new Result(items,"",true);
                    return new Result(items,inaccessible);
                }
            }
            pending.add(library);
            while (!pending.isEmpty()) {
                if (Thread.currentThread().isInterrupted()) return new Result(items,"已停止盘点");
                File folder=pending.removeFirst();
                File[] files=dir(folder)?folder.listFiles():null;
                if (files==null) {
                    if (folder.equals(library)) return new Result(items,inaccessible);
                    skipped++;continue;
                }
                for (File f:files) {
                    if (Thread.currentThread().isInterrupted()) return new Result(items,"已停止盘点");
                    try {
                        String relative=base.toPath().relativize(f.toPath()).toString().replace(File.separatorChar,'/');
                        if (relative.indexOf('\\')>=0 || relative.indexOf('\n')>=0 || relative.indexOf('\r')>=0) {skipped++;continue;}
                        BasicFileAttributes attr=info(f);
                        if (attr.isDirectory()) {pending.add(f);continue;}
                        if (!attr.isRegularFile()) {skipped++;continue;}
                        Item item=inspect(f,relative,attr,hasMeta?new File(meta,instanceId):null,disk);
                        if (item.downloaded<0) unknown++;
                        items.add(item);
                    } catch (IOException | SecurityException e) { skipped++; }
                }
            }
        } catch (SecurityException e) {return new Result(items,inaccessible);}
        String warning=unknown>0?unknown+" 项缓存范围未核实":"";
        if (skipped>0) warning+=(warning.isEmpty()?"":"，")+skipped+" 项不可读或非普通文件";
        return new Result(items,warning,skipped==0);
    }

    static String platform(String relative) {
        try{
            String prefix=Selection.prefix();
            if(relative.startsWith(prefix))relative=relative.substring(prefix.length());
        }catch(IOException ignored){}
        String[] parts=relative.split("/");
        for (int i=0;i<parts.length-1;i++) {
            switch (parts[i].trim().toLowerCase(Locale.ROOT)) {
                case "3ds":case "n3ds":case "nintendo 3ds":return "3DS";
                case "gba":case "game boy advance":case "gameboy advance":return "GBA";
                case "nds":case "nintendo ds":case "ds":return "NDS";
                case "psp":return "PSP";
                case "switch":case "ns":return "Switch";
                case "sfc":case "snes":return "SFC";
                case "fc":case "nes":return "FC";
                case "ps":case "ps1":case "psx":return "PS1";
                case "ps2":return "PS2";
                case "gb":case "gbc":case "n64":case "md":case "dc":case "wii":return parts[i].trim().toUpperCase(Locale.ROOT);
            }
        }
        String n=parts[parts.length-1].toLowerCase(Locale.ROOT);
        if(n.endsWith(".zip")||n.endsWith(".7z")) n=n.substring(0,n.lastIndexOf('.'));
        switch(n.substring(n.lastIndexOf('.')+1)){
            case "3ds":case "cci":case "cia":case "cxi":return "3DS";
            case "gba":return "GBA";
            case "nds":return "NDS";
            case "cso":case "pbp":return "PSP";
            case "xci":case "nsp":return "Switch";
            case "gbc":return "GBC";
            case "gb":return "GB";
            case "nes":return "FC";
            case "sfc":case "smc":return "SFC";
            default:return "其他";
        }
    }

    private static Item unknown(File f,String rel,long n,long used,String reason){return new Item(f,rel,n,-1,false,reason,used);}
    private static Item inspect(File file,String rel,BasicFileAttributes data,File meta,Disk disk) {
        long n=data.size();
        long used=disk.allocated(file,n);
        if (n==0) return new Item(file,rel,n,0,false,"空文件",used);
        if (meta==null) return unknown(file,rel,n,used,"缓存范围不可读");
        try {
            String[] names=rel.split("/");
            for (int i=0;i<names.length-1;i++) {
                meta=new File(meta,names[i]);
                if(!dir(meta))return unknown(file,rel,n,used,"缓存范围不可读");
            }
            meta=new File(meta,names[names.length-1]);
            BasicFileAttributes attr=info(meta);
            if(!attr.isRegularFile()||attr.size()<=0||attr.size()>META_LIMIT)return unknown(file,rel,n,used,"缓存记录异常");
            StructStat original=disk instanceof AndroidDisk?stat(file):null;
            StructStat sidecar=original==null?null:stat(meta);
            if(original!=null)require(original.st_uid==0&&sidecar.st_uid==0&&original.st_nlink==1&&sidecar.st_nlink==1
                &&original.st_dev==sidecar.st_dev&&original.st_ino!=sidecar.st_ino);
            byte[] bytes=new byte[(int)attr.size()];
            try(DataInputStream in=new DataInputStream(Files.newInputStream(meta.toPath(),NOFOLLOW))){
                in.readFully(bytes);
                if(in.read()!=-1)throw new IOException();
            }
            Record record=Record.read(new String(bytes,StandardCharsets.UTF_8),n);
            if(record.dirty)return unknown(file,rel,n,used,"缓存有未同步改动");
            List<long[]> onDisk=disk.ranges(file,n);
            if (!unchanged(data,info(file)) || !unchanged(attr,info(meta)))
                return unknown(file,rel,n,-1,"缓存正在更新");
            if(onDisk==null)return unknown(file,rel,n,used,"无法核实磁盘空洞");
            long count=intersect(record.rs,onDisk);
            if(count>0&&count==record.bytes&&original!=null){
                require(same(original,stat(file))&&same(sidecar,stat(meta))&&original.st_size==n&&sidecar.st_size==bytes.length);
                return new Item(file,rel,n,count,count==n,count==n?"可离线":"需补全",used,new Proof(original,sidecar,bytes,data.lastModifiedTime(),record.rs));
            }
            return new Item(file,rel,n,count,count==n,count==n?"可离线":count<record.bytes?"文件有空洞":"需补全",used);
        } catch (IOException | SecurityException | IllegalArgumentException | UnsupportedOperationException e) {
            return unknown(file,rel,n,used,"缓存范围缺失或不一致");
        }
    }

    static final String CHANGED="离线缓存已变化或无法核实，请刷新后重试";
    private static void require(boolean ok)throws IOException{if(!ok)throw new IOException(CHANGED);}
    private static StructStat stat(File f)throws IOException {
        try{return Os.lstat(f.getAbsolutePath());}catch(ErrnoException e){throw new IOException(CHANGED,e);}
    }
    static boolean same(StructStat a,StructStat b){
        return a.st_uid==0&&b.st_uid==0&&a.st_nlink==1&&b.st_nlink==1&&OsConstants.S_ISREG(a.st_mode)&&OsConstants.S_ISREG(b.st_mode)
            &&a.st_dev==b.st_dev&&a.st_ino==b.st_ino&&a.st_size==b.st_size&&a.st_blocks==b.st_blocks
            &&a.st_ctime==b.st_ctime&&a.st_mtime==b.st_mtime
            &&(android.os.Build.VERSION.SDK_INT<27||Nanos.sameTimes(a,b));
    }
    private static final class Nanos {
        static boolean sameTimes(StructStat a,StructStat b){
            return a.st_mtim.tv_nsec==b.st_mtim.tv_nsec&&a.st_ctim.tv_nsec==b.st_ctim.tv_nsec;
        }
    }
    static final class Proof {
        final StructStat data,meta;
        final List<long[]> ranges;
        final byte[] digest;
        final java.nio.file.attribute.FileTime modified;
        Proof(StructStat data,StructStat meta,byte[] bytes,java.nio.file.attribute.FileTime modified,List<long[]> ranges)throws IOException{
            this.ranges=ranges;
            this.data=data;this.meta=meta;
            this.modified=modified;
            try{digest=java.security.MessageDigest.getInstance("SHA-256").digest(bytes);}
            catch(java.security.NoSuchAlgorithmException e){throw new IOException(CHANGED,e);}
        }
    }
    private static File checkedPath(Item item)throws IOException {
        File data=new File(root(),"vfs/"+instance(item)),meta=new File(root(),"vfsMeta/"+instance(item));
        require(dir(root())&&dir(data.getParentFile())&&dir(meta.getParentFile())&&dir(data)&&dir(meta));
        String[] parts=item.relativePath.split("/",-1);
        for(int i=0;i<parts.length;i++){
            String p=parts[i];require(!p.isEmpty()&&!p.equals(".")&&!p.equals("..")&&!p.contains("\\"));
            data=new File(data,p);
            if(i+1<parts.length)require(dir(data));
        }
        require(data.equals(item.file)&&same(item.proof.data,stat(data)));
        return data;
    }
    private static void verify(Item item,FileDescriptor fd)throws IOException,ErrnoException {
        require(same(item.proof.data,Os.fstat(fd)));
        File data=checkedPath(item);
        Item current=inspect(data,item.relativePath,info(data),new File(root(),"vfsMeta/"+instance(item)),new AndroidDisk());
        require(current.ready&&current.proof!=null&&same(item.proof.data,current.proof.data)
            &&item.proof.modified.equals(current.proof.modified)
            &&same(item.proof.meta,current.proof.meta)&&Arrays.equals(item.proof.digest,current.proof.digest)
            &&same(item.proof.data,Os.fstat(fd)));
    }
    // Exact one-file lookup only. Never search by leaf name or conflate shares.
    static Item exact(String rel,long size){
        try{
            Hub h=Hub.current;
            require(rel!=null&&rel.startsWith(Selection.prefix())&&Plan200.folder(rel));
            File data=new File(root(),"vfs/"+FAST),meta=new File(root(),"vfsMeta/"+FAST);
            require(dir(root())&&dir(data.getParentFile())&&dir(meta.getParentFile())&&dir(data)&&dir(meta));
            String[] parts=rel.split("/",-1);
            for(int k=0;k<parts.length;k++){
                require(!parts[k].isEmpty()&&!parts[k].startsWith(".")&&!parts[k].contains("\\")&&!parts[k].contains(":"));
                data=new File(data,parts[k]);
                if(k+1<parts.length)require(dir(data));
            }
            BasicFileAttributes st=info(data);
            require(st.isRegularFile()&&st.size()==size);
            Item item=inspect(data,rel,st,meta,new AndroidDisk());
            return item.proof!=null&&h==Hub.current&&FAST.equals(instance(item))?item:null;
        }catch(IOException|RuntimeException invalid){return null;}
    }
    static void revalidate(Item item)throws IOException{
        stable(item);
        Item current=exact(item.relativePath,item.size);
        require(current!=null&&item.file.equals(current.file)&&item.downloaded==current.downloaded&&
            same(item.proof.data,current.proof.data)&&same(item.proof.meta,current.proof.meta)&&
            Arrays.equals(item.proof.digest,current.proof.digest));
    }
    static void stable(Item item)throws IOException{
        require(item!=null&&item.proof!=null&&FAST.equals(instance(item)));
        File meta=new File(root(),"vfsMeta/"+FAST);
        checkedPath(item);
        String[] parts=item.relativePath.split("/",-1);
        for(int i=0;i<parts.length;i++){
            meta=new File(meta,parts[i]);
            if(i+1<parts.length)require(dir(meta));
        }
        require(same(item.proof.meta,stat(meta)));
    }
    interface Progress {void update(long bytes)throws IOException;}
    static long copy(Item item,long size,OutputStream out,Progress progress)throws IOException{
        require(item!=null&&item.ready&&item.proof!=null&&item.size==size&&size>0
            &&new File(root(),"vfs/"+instance(item)+"/"+item.relativePath).equals(item.file));
        FileDescriptor fd=null;
        try{
            fd=Os.open(checkedPath(item).getAbsolutePath(),OsConstants.O_RDONLY|OsConstants.O_NOFOLLOW|OsConstants.O_NONBLOCK,0);
            verify(item,fd);
            byte[] buf=new byte[262144];long n=0;
            while(n<size){
                progress.update(n);
                int k=Os.pread(fd,buf,0,(int)Math.min(size-n,buf.length),n);
                require(k>0&&k<=size-n);out.write(buf,0,k);n+=k;
            }
            progress.update(n);
            verify(item,fd);
            return n;
        }catch(ErrnoException e){throw new IOException(CHANGED,e);}
        finally{if(fd!=null)try{Os.close(fd);}catch(ErrnoException ignored){}}
    }

    static long intersect(List<long[]> a,List<long[]> b) {
        long total=0; int i=0,j=0;
        while(i<a.size()&&j<b.size()){
            long[] x=a.get(i),y=b.get(j);
            total+=Math.max(0L,Math.min(x[1],y[1])-Math.max(x[0],y[0]));
            if(x[1]<y[1])i++;else j++;
        }
        return total;
    }

    interface Disk {
        List<long[]> ranges(File f,long size) throws IOException;
        default long allocated(File file,long size){return -1;}
    }
    static long blockBytes(long blocks){
        return blocks<0||blocks>Long.MAX_VALUE/512 ? -1 : blocks*512;
    }
    private static final class AndroidDisk implements Disk {
        public long allocated(File file,long size) {
            try {
                StructStat st=Os.lstat(file.getAbsolutePath());
                return OsConstants.S_ISREG(st.st_mode)&&st.st_size==size ? blockBytes(st.st_blocks) : -1;
            } catch(ErrnoException | SecurityException e){return -1;}
        }
        // Linux whence values. Android's public OsConstants omits these constants.
        static final int DATA=3,HOLE=4;
        public List<long[]> ranges(File f,long n) throws IOException {
            FileDescriptor fd=null;
            try {
                fd=Os.open(f.getPath(),OsConstants.O_RDONLY|OsConstants.O_NOFOLLOW|OsConstants.O_NONBLOCK,0);
                StructStat st=Os.fstat(fd);
                if(!OsConstants.S_ISREG(st.st_mode)||st.st_size!=n)return null;
                ArrayList<long[]> ranges=new ArrayList<>();
                long pos=0, reported=0;
                while(pos<n) {
                    if(ranges.size()>=LIMIT || Thread.currentThread().isInterrupted())return null;
                    long start;
                    try{start=Os.lseek(fd,pos,DATA);}
                    catch(ErrnoException e){if(e.errno==OsConstants.ENXIO)break;throw e;}
                    if(start<pos||start>=n)return null;
                    pos=Os.lseek(fd,start,HOLE);
                    if(pos<=start||pos>n)return null;
                    reported+=pos-start;ranges.add(new long[]{start,pos});
                }
                // Some filesystems advertise [0,EOF) even on sparse files.
                if (reported>0 && st.st_blocks < (reported-1)/512+1) return null;
                return ranges;
            } catch(ErrnoException e){throw new IOException(e);}
            finally{if(fd!=null)try{Os.close(fd);}catch(ErrnoException ignored){}}
        }
    }

    /** Narrow, bounded rclone sidecar reader. Unknown shapes never confer offline status. */
    static final class Record {
        final List<long[]> rs=new ArrayList<>();
        boolean dirty;
        long bytes;
        private final String text;
        private int p;
        private Record(String s){text=s;}
        private static void require(boolean ok)throws IOException{if(!ok)throw new IOException("invalid cache metadata");}
        private boolean eat(char c){
            while(p<text.length() && " \n\t\r".indexOf(text.charAt(p))>=0)p++;
            if(p>=text.length()||text.charAt(p)!=c)return false;
            p++;return true;
        }
        private boolean word(String s){
            if(!text.startsWith(s,p))return false;
            p+=s.length();return true;
        }
        private String string(boolean key)throws IOException{
            require(eat('"'));int begin=p;
            while(p<text.length()){
                char c=text.charAt(p++);
                if(c=='"')return text.substring(begin,p-1);
                require(c>=32);
                if(c=='\\'){
                    require(!key && p<text.length());
                    char e=text.charAt(p++);
                    if(e=='u'){
                        for(int i=0;i<4;i++)require(p<text.length()&&Character.digit(text.charAt(p++),16)>=0);
                    }else require("\"\\/bfnrt".indexOf(e)>=0);
                }
            }
            throw new IOException("truncated cache metadata");
        }
        private String key()throws IOException{
            String k=string(true);require(eat(':'));return k;
        }
        private long number()throws IOException{
            require(!eat('-'));int start=p;
            while(p<text.length()&&text.charAt(p)>='0'&&text.charAt(p)<='9')p++;
            require(p>start && p-start<=19 && (p-start==1||text.charAt(start)!='0'));
            try{return Long.parseLong(text.substring(start,p));}catch(NumberFormatException e){throw new IOException(e);}
        }
        private void ranges(long n)throws IOException{
            if(!eat('[')){require(word("null"));return;}
            if(eat(']'))return;
            do{
                require(rs.size()<LIMIT && eat('{'));
                long pos=-1,len=-1;
                do{
                    String k=key();
                    if(k.equals("Pos")&&pos<0)pos=number();
                    else if(k.equals("Size")&&len<0)len=number();
                    else throw new IOException("unknown range field");
                }while(eat(','));
                require(eat('}')&&pos>=0&&len>0&&pos<=n&&len<=n-pos);
                rs.add(new long[]{pos,pos+len});
            }while(eat(','));
            require(eat(']'));
        }
        static Record read(String s,long n)throws IOException{
            Record r=new Record(s);
            require(r.eat('{')); Set<String> seen=new HashSet<>();
            do{
                String k=r.key();require(seen.add(k));
                switch(k){
                    case "Size":require(r.number()==n);break;
                    case "Dirty":
                        if(r.eat('t')){require(r.word("rue"));r.dirty=true;}
                        else require(r.word("false"));
                        break;
                    case "Rs":r.ranges(n);break;
                    case "ATime":case "ModTime":case "Fingerprint":r.string(false);break;
                    default:throw new IOException("unknown cache format");
                }
            }while(r.eat(','));
            require(r.eat('}')&&!r.eat(',')&&r.p==s.length());
            require(seen.contains("Size")&&seen.contains("Rs")&&seen.contains("Dirty"));
            Collections.sort(r.rs,(a,b)->Long.compare(a[0],b[0]));
            int count=0;
            for(long[] x:r.rs){
                long[] last=count==0?null:r.rs.get(count-1);
                if(last==null||x[0]>last[1]) r.rs.set(count++,x);
                else last[1]=Math.max(last[1],x[1]);
            }
            r.rs.subList(count,r.rs.size()).clear();
            for(long[] x:r.rs)r.bytes+=x[1]-x[0];
            return r;
        }
    }
}
