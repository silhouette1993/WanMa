package com.dsh.nascache;

import com.hierynomus.msfscc.fileinformation.FileAllInformation;
import com.hierynomus.msfscc.fileinformation.FileIdBothDirectoryInformation;
import com.hierynomus.msdtyp.AccessMask;
import com.hierynomus.mssmb2.SMB2CreateDisposition;
import com.hierynomus.mssmb2.SMB2CreateOptions;
import com.hierynomus.mssmb2.SMB2ShareAccess;
import com.hierynomus.mssmb2.SMBApiException;
import com.hierynomus.smbj.SMBClient;
import com.hierynomus.smbj.SmbConfig;
import com.hierynomus.smbj.auth.AuthenticationContext;
import com.hierynomus.smbj.share.Directory;
import com.hierynomus.smbj.share.DiskShare;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import javax.net.SocketFactory;

/** One read-only SMB2/3 session per worker. Only cancel() is meant for the UI thread.
 * The caller owns the output stream and must discard partial output on any failure. */
public final class NetShare implements Closeable {
    public interface Progress { void update(long done, long total); }
    public static final class Address {
        public final String host, share, path;
        public final int port;
        private Address(String h,int p,String s,String dir){host=h;port=p;share=s;path=dir;}
    }
    public static final class Entry {
        public final String name, path;
        public final boolean directory;
        public final long size, modified;
        Entry(String n,String p,boolean dir,long bytes,long ms){
            name=n;path=p;directory=dir;size=bytes;modified=ms;
        }
    }
    private final String host, share, user, domain;
    private final int port;
    private final char[] password;
    private volatile boolean stopped;
    private volatile Socket socket;
    private SMBClient client;
    private DiskShare disk;

    public NetShare(String host,int port,String share,String user,String password,String domain){
        this.host=trim(host);this.port=port;this.share=trim(share);
        this.user=trim(user);this.domain=trim(domain);
        this.password=(password==null?"":password).toCharArray();
    }
    private static String trim(String s){return s==null?"":s.trim();}
    private static void require(boolean ok)throws IOException{
        if(!ok)throw new IOException("请核对主机、端口、共享名和相对路径，地址中不能包含账号或密码");
    }
    private static String hostName(String value)throws IOException{
        String h=value;
        if(h.startsWith("[")&&h.endsWith("]")&&h.length()>2)h=h.substring(1,h.length()-1);
        if(h.contains(":")){
            try{require(new URI("smb://["+h+"]").getHost()!=null&&h.matches("[a-fA-F0-9:.]+"));}
            catch(URISyntaxException bad){require(false);}
        }else require(h.length()<=253&&h.matches("[\\p{L}\\p{N}_-]+(?:\\.[\\p{L}\\p{N}_-]+)*\\.?"));
        return h;
    }
    private static boolean validName(String s){
        if(s==null||s.isEmpty()||s.endsWith(".")||s.endsWith(" "))return false;
        for(int k=0;k<s.length();k++)
            if(Character.isISOControl(s.charAt(k))||"/\\:*?\"<>|".indexOf(s.charAt(k))>=0)return false;
        return true;
    }
    private static String relative(String s,boolean root)throws IOException{
        require(s!=null);
        if(root&&s.isEmpty())return "";
        for(String component:s.split("/",-1))require(validName(component));
        return s.replace('/','\\');
    }
    /** Parse an address without resolving it. UNC uses literal names; SMB URLs use UTF-8 escapes. */
    public static Address parse(String input)throws IOException{
        String text=trim(input);
        boolean url=text.regionMatches(true,0,"smb://",0,6);
        if(url)text=text.substring(6);
        else{
            text=text.replace('\\','/');
            if(text.startsWith("//"))text=text.substring(2);
        }
        int split=text.indexOf('/');
        require(split>0);
        String server=text.substring(0,split),rest=text.substring(split+1);
        require(server.indexOf('@')<0);
        String h=server;int p=445;
        int colon=server.lastIndexOf(':');
        if(colon>=0&&colon>server.lastIndexOf(']')){
            h=server.substring(0,colon);
            String n=server.substring(colon+1);
            require(n.matches("[0-9]{1,5}")&&(!h.contains(":")||h.startsWith("[")&&h.endsWith("]")));
            p=Integer.parseInt(n);require(p>=1&&p<=65535);
        }
        h=hostName(h);
        if(rest.endsWith("/"))rest=rest.substring(0,rest.length()-1);
        String[] parts=rest.split("/",-1);
        for(int k=0;k<parts.length;k++){
            if(url){
                require(!parts[k].contains("#"));
                try{parts[k]=URLDecoder.decode(parts[k].replace("+","%2B"),"UTF-8");}
                catch(IllegalArgumentException bad){require(false);}
                require(parts[k].indexOf('\ufffd')<0);
            }
            require(validName(parts[k]));
        }
        return new Address(h,p,parts[0],String.join("/",Arrays.copyOfRange(parts,1,parts.length)));
    }
    private void check()throws InterruptedIOException{
        if(stopped||Thread.currentThread().isInterrupted())throw new InterruptedIOException("操作已取消");
    }
    // Publish the socket before connect so cancellation can interrupt blocking I/O.
    private final class Sockets extends SocketFactory {
        public Socket createSocket()throws IOException{
            check();
            Socket s=new Socket(Proxy.NO_PROXY);socket=s;
            try{check();return s;}catch(IOException e){s.close();throw e;}
        }
        private Socket connect(String name,InetAddress ip,int port,InetAddress local,int localPort)throws IOException{
            Socket s=createSocket();
            try{
                if(local!=null||localPort!=0)s.bind(new InetSocketAddress(local,localPort));
                InetSocketAddress target=ip==null?new InetSocketAddress(name,port):new InetSocketAddress(ip,port);
                check();s.connect(target,8000);check();return s;
            }catch(IOException|RuntimeException e){s.close();throw e;}
        }
        public Socket createSocket(String h,int p)throws IOException{return connect(h,null,p,null,0);}
        public Socket createSocket(String h,int p,InetAddress a,int n)throws IOException{return connect(h,null,p,a,n);}
        public Socket createSocket(InetAddress h,int p)throws IOException{return connect(null,h,p,null,0);}
        public Socket createSocket(InetAddress h,int p,InetAddress a,int n)throws IOException{return connect(null,h,p,a,n);}
    }
    synchronized List<String> folders204()throws IOException{
        check();
        String h=hostName(host);
        require(port>=1&&port<=65535&&!user.isEmpty()&&password.length!=0);
        client=new SMBClient(SmbConfig.builder().withDfsEnabled(false).withSocketFactory(new Sockets())
                .withTimeout(10,TimeUnit.SECONDS).withSoTimeout(12,TimeUnit.SECONDS).build());
        AuthenticationContext auth=new AuthenticationContext(user,password,domain);
        try{
            com.hierynomus.smbj.session.Session session;
            try{
                session=client.connect(h,port).authenticate(auth);
            }catch(SMBApiException denied){
                throw new IOException("登录失败，请检查账号、密码及域");
            }catch(Exception unavailable){
                throw new IOException("无法连接 NAS，请检查网络和端口");
            }
            check();
            try{
                List<String> results=ShareList204.read(session);
                if(results.isEmpty())throw new IOException();
                return results;
            }catch(Exception|LinkageError unavailable){
                throw new Path204.Problem("硬盘已登录，未能列出共享。请展开手动路径，粘贴文件管理器中的 SMB 路径。");
            }
        }finally{Arrays.fill(auth.getPassword(),'\0');}
    }

    private DiskShare open()throws IOException{
        check();
        if(disk!=null)return disk;
        String h=hostName(host);
        require(port>=1&&port<=65535&&validName(share));
        if(user.isEmpty()&&password.length!=0)throw new IOException("请输入账号，匿名连接请留空密码");
        // SMBJ 0.13 defaults negotiate SMB 2.0.2 through 3.1.1. Never follow referrals.
        client=new SMBClient(SmbConfig.builder().withDfsEnabled(false).withSocketFactory(new Sockets())
                .withTimeout(10,TimeUnit.SECONDS).withSoTimeout(12,TimeUnit.SECONDS).build());
        com.hierynomus.smbj.connection.Connection connection=client.connect(h,port);
        check();
        AuthenticationContext auth=user.isEmpty()?AuthenticationContext.anonymous():new AuthenticationContext(user,password,domain);
        try{
            com.hierynomus.smbj.session.Session session=connection.authenticate(auth);
            check();
            disk=(DiskShare)session.connectShare(share);
            check();return disk;
        }finally{Arrays.fill(auth.getPassword(),'\0');}
    }
    private interface Operation<T>{T run(DiskShare d)throws IOException;}
    private synchronized <T>T execute(Operation<T> operation)throws IOException{
        try{
            check();T result=operation.run(open());check();return result;
        }catch(IOException|RuntimeException e){
            release();check();
            if(e instanceof SMBApiException){
                long status=((SMBApiException)e).getStatusCode();
                if(status==0xc000006dL||status==0xc000006aL)throw new IOException("登录失败，请检查账号、密码及域");
                if(status==0xc0000022L)throw new IOException("没有读取此共享或文件的权限");
                if(status==0xc00000ccL)throw new IOException("未找到共享，请检查共享名");
                if(status==0xc0000034L||status==0xc000003aL)throw new IOException("目录或文件不存在");
                throw new IOException("SMB 操作失败（"+Long.toHexString(status)+"）");
            }
            if(e instanceof UnknownHostException)throw new IOException("无法解析 NAS 主机名");
            if(e instanceof SocketTimeoutException)throw new IOException("NAS 响应超时");
            if(e instanceof SocketException)throw new IOException("无法连接 NAS，请检查网络和端口");
            if(e instanceof IOException)throw (IOException)e;
            throw new IOException("SMB 连接或读取失败，请检查地址、账号和权限");
        }
    }
    public void test()throws IOException{execute(d->null);}
    public List<Entry> list(String path)throws IOException{
        final String dir=relative(path,true);
        return execute(d->{
            List<Entry> entries=new ArrayList<>();
            try(Directory folder=d.openDirectory(dir,EnumSet.of(AccessMask.FILE_LIST_DIRECTORY,
                    AccessMask.FILE_READ_ATTRIBUTES,AccessMask.FILE_READ_EA),null,
                    SMB2ShareAccess.ALL,SMB2CreateDisposition.FILE_OPEN,EnumSet.of(SMB2CreateOptions.FILE_DIRECTORY_FILE))){
                for(FileIdBothDirectoryInformation item:folder){
                    check();String name=item.getFileName();
                    if(!validName(name))continue;
                    boolean sub=(item.getFileAttributes()&0x10)!=0;
                    entries.add(new Entry(name,path.isEmpty()?name:path+"/"+name,sub,
                            sub?0:item.getEndOfFile(),item.getLastWriteTime().toEpochMillis()));
                }
            }
            entries.sort((a,b)->a.directory==b.directory?a.name.compareToIgnoreCase(b.name):a.directory?-1:1);
            return entries;
        });
    }
    private static com.hierynomus.smbj.share.File readOnly(DiskShare d,String file){
        return d.openFile(file,EnumSet.of(AccessMask.GENERIC_READ),null,
                EnumSet.of(SMB2ShareAccess.FILE_SHARE_READ,SMB2ShareAccess.FILE_SHARE_DELETE),
                SMB2CreateDisposition.FILE_OPEN,EnumSet.of(SMB2CreateOptions.FILE_NON_DIRECTORY_FILE));
    }
    /** Pinned to one open handle. A lost handle must not silently switch to another file. */
    public final class RemoteFile implements Closeable {
        private final DiskShare owner;
        private final com.hierynomus.smbj.share.File handle;
        private final long length;
        private boolean closed;
        private RemoteFile(DiskShare owner,com.hierynomus.smbj.share.File handle,long length){
            this.owner=owner;this.handle=handle;this.length=length;
        }
        public long size(){return length;}
        public int read(long offset,byte[] data,int count)throws IOException{
            synchronized(NetShare.this){
                check();
                if(closed||owner!=disk)throw new IOException("读取会话已关闭");
                try{return readAt((b,p,n)->handle.read(b,p,0,n),length,offset,data,count);}
                catch(RuntimeException bad){check();throw new IOException("NAS 随机读取失败，请重新打开文件");}
            }
        }
        @Override public void close()throws IOException{
            synchronized(NetShare.this){
                if(closed)return;
                closed=true;
                if(owner==disk&&!stopped)try{handle.close();}
                catch(RuntimeException bad){throw new IOException("NAS 句柄关闭失败");}
            }
        }
    }
    public RemoteFile openRead(String path)throws IOException{
        final String file=relative(path,false);
        return execute(d->{
            com.hierynomus.smbj.share.File f=readOnly(d,file);
            boolean keep=false;
            try{
                long length=f.getFileInformation(FileAllInformation.class).getStandardInformation().getEndOfFile();
                if(length<0)throw new IOException("文件长度无效");
                check();
                RemoteFile result=new RemoteFile(d,f,length);
                keep=true;return result;
            }finally{if(!keep)f.close();}
        });
    }
    public long download(String path,OutputStream out,long expected,Progress progress)throws IOException{
        final String file=relative(path,false);
        if(out==null||expected< -1)throw new IOException("下载参数无效");
        return execute(d->{
            try(com.hierynomus.smbj.share.File f=readOnly(d,file)){
                FileAllInformation start=f.getFileInformation(FileAllInformation.class);
                long length=start.getStandardInformation().getEndOfFile();
                long copied;
                if(length<=256*1024L){
                    copied=copy((b,pos,count)->f.read(b,pos,0,count),length,expected,out,progress);
                }else{
                    // SMBJ reads the negotiated block and prefetches its successor during local writes.
                    try(InputStream stream=f.getInputStream()){
                        copied=copy((b,pos,count)->stream.read(b,0,count),length,expected,out,progress);
                    }
                }
                FileAllInformation end=f.getFileInformation(FileAllInformation.class);
                if(end.getStandardInformation().getEndOfFile()!=length||
                        start.getBasicInformation().getLastWriteTime().getWindowsTimeStamp()!=
                        end.getBasicInformation().getLastWriteTime().getWindowsTimeStamp())
                    throw new IOException("下载期间源文件发生变化，请刷新后重试");
                return copied;
            }
        });
    }
    interface Reader {int read(byte[] b,long pos,int count)throws IOException;}
    int readAt(Reader reader,long length,long offset,byte[] data,int count)throws IOException{
        check();
        if(length<0||offset<0||count<0||data==null||count>data.length)throw new IOException("读取范围无效");
        if(offset>=length||count==0)return 0;
        int want=(int)Math.min(length-offset,count);
        int n=reader.read(data,offset,want);
        check();
        if(n<=0||n>want)throw new EOFException("文件读取不完整");
        return n;
    }
    long copy(Reader reader,long length,long expected,OutputStream out,Progress progress)throws IOException{
        check();
        if(length<0||expected< -1||expected>=0&&length!=expected)throw new IOException("文件长度已变化，请刷新后重试");
        byte[] b=new byte[256*1024];
        long pos=0;
        while(pos<length){
            int n=readAt(reader,length,pos,b,b.length);
            out.write(b,0,n);
            pos+=n;
            if(progress!=null)progress.update(pos,length);
        }
        check();return pos;
    }
    public void cancel(){
        stopped=true;
        final Socket active=socket;
        if(active!=null&&!active.isClosed()){
            Thread t=new Thread(()->{try{active.close();}catch(IOException ignored){}},"SMB-cancel");
            t.setDaemon(true);t.start();
        }
    }
    private void release(){
        SMBClient old=client;client=null;disk=null;
        if(old!=null){Thread closer=new Thread(()->{try{old.close();}catch(RuntimeException ignored){}},"smb-close");closer.setDaemon(true);closer.start();}
        Socket s=socket;socket=null;
        if(s!=null)new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(()->{try{s.close();}catch(IOException ignored){}},600);
    }
    @Override public synchronized void close(){
        stopped=true;Arrays.fill(password,'\0');release();
    }
}

