package com.dsh.nascache;
import java.io.*;
import android.system.*;
import static com.dsh.nascache.LocalCache.*;
import java.util.*;

final class Partial32 {
    static boolean proven(Item i){
        return i!=null&&i.proof!=null&&i.downloaded>0&&i.proof.data.st_uid==0&&i.proof.meta.st_uid==0
            &&i.proof.data.st_nlink==1&&i.proof.meta.st_nlink==1&&i.proof.data.st_dev==i.proof.meta.st_dev
            &&i.proof.data.st_ino!=i.proof.meta.st_ino&&i.file.canRead();
    }
    static final class CompareFile implements Closeable {
        final Item item;final FileDescriptor fd; final Partial32.Compare compare;
        CompareFile(Item i)throws IOException{
            item=i;stable(i);
            try{fd=Os.open(i.file.getAbsolutePath(),OsConstants.O_RDONLY|OsConstants.O_NOFOLLOW|OsConstants.O_NONBLOCK,0);}
            catch(ErrnoException e){throw new IOException(CHANGED,e);}
            try{
                check();
                compare=new Partial32.Compare(i.proof.ranges,i.size,i.downloaded,(pos,b,n)->{
                    try{return Os.pread(fd,b,0,n,pos);}catch(ErrnoException e){throw new IOException(CHANGED,e);}
                });
            }catch(IOException|RuntimeException e){close();throw e;}
        }
        private void check()throws IOException{
            stable(item);
            try{if(!same(item.proof.data,Os.fstat(fd)))throw new IOException(CHANGED);}catch(ErrnoException e){throw new IOException(CHANGED,e);}
            Item current=exact(item.relativePath,item.size);
            if(!(current!=null&&current.downloaded==item.downloaded&&same(item.proof.data,current.proof.data)
                &&same(item.proof.meta,current.proof.meta)&&Arrays.equals(item.proof.digest,current.proof.digest)))throw new IOException(CHANGED);
        }
        boolean matches(){
            try{check();return compare.complete();}catch(IOException|RuntimeException changed){return false;}
        }
        public void close(){try{Os.close(fd);}catch(ErrnoException ignored){}}
    }
    static CompareFile compareFile(Item i){
        try{return new CompareFile(i);}catch(IOException|RuntimeException changed){return null;}
    }
 private Partial32(){}
 static Item lookup(String rel,long size){
  try{Selection.path(rel,true);return exact(rel,size);}catch(IOException|RuntimeException bad){return null;}
 }

 static boolean server(Transfer.Login l){
  return l!=null&&Hub.current!=null&&Hub.current.login==l&&l.port>0&&l.port<=65535&&l.host!=null&&!l.host.isEmpty();
 }
 static boolean match(Transfer.Login l,String remote,String name,long size,LocalCache.Item item){
  try{
   Selection.path(item.relativePath,true);
   return server(l)&&remote!=null&&remote.startsWith(Hub.current.base+"/")&&item!=null&&item.size==size&&size>0&&
     item.name.equals(name)&&(l.share+"/"+remote).equals(LegacyRemoval.checked(item,LocalCache.FAST,true))
     &&proven(item);
  }catch(IOException|RuntimeException failure){return false;}
 }
 static boolean eligible(Transfer.Job j,Transfer.Login login){
  return j.review!=null&&j.offline&&(j.item!=null?j.review==j.item:
   j.mounted==null&&match(login,j.source,j.name,j.size,j.review));
 }
 static void current(List<Transfer.Job> jobs,Transfer.Login login)throws IOException{
  for(Transfer.Job j:jobs){
   if(!eligible(j,login))throw new IOException();
   if(j.item==null){
    Hub h=Hub.current;
    if(h==null||h.login!=login||!h.base.isEmpty()&&!j.source.startsWith(h.base+"/"))throw new IOException();
    stable(j.review);
   }
  }
 }
 interface Read {int read(long pos,byte[] buffer,int n)throws IOException;}
 /** Compare every declared cached byte, never a sparse gap. Invocation order must cover the whole export. */
 static final class Compare implements Exports.Readback {
  final List<long[]> rs;final Read reader;final long size,expected;
  final byte[] scratch=new byte[65536];
  long next,matched;int cursor;boolean valid=true;
  Compare(List<long[]> ranges,long size,long count,Read read)throws IOException{
   this.size=size;expected=count;reader=read;rs=ranges;
   long end=0,n=0;
   for(long[] r:rs){
    if(r.length!=2||r[0]<end||r[1]<=r[0]||r[1]>size)throw new IOException();
    end=r[1];n+=end-r[0];
   }
   if(n<=0||n!=count)throw new IOException();
  }
  public void part(long pos,byte[] buf,int n){
   if(!valid)return;
   if(pos!=next||n<=0||n>buf.length||n>size-pos){valid=false;return;}
   next+=n;
   try{
    while(cursor<rs.size()){
     long[] r=rs.get(cursor);
     if(r[0]>=next)break;
     long p=Math.max(pos,r[0]),end=Math.min(next,r[1]);
     while(p<end){
      int ask=(int)Math.min(end-p,scratch.length);
      int got=reader.read(p,scratch,ask);
      if(got<=0||got>ask){valid=false;return;}
      for(int k=0;k<got;k++)if(scratch[k]!=buf[(int)(p-pos)+k]){valid=false;return;}
      matched+=got;p+=got;
     }
     if(r[1]>next)break;
     cursor++;
    }
   }catch(IOException|RuntimeException failed){valid=false;}
  }
  boolean complete(){return valid&&next==size&&cursor==rs.size()&&matched==expected;}
 }
}
