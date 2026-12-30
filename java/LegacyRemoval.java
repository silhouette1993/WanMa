package com.dsh.nascache;

import java.io.IOException;
import java.util.List;

/** Retains the selection contract. The app never unlinks files in the mounted cache. */
public final class LegacyRemoval {
    private LegacyRemoval(){}
    static String checked(LocalCache.Item item)throws IOException{return checked(item,LocalCache.FAST,false);}
    static String checked(LocalCache.Item item,String instance)throws IOException{return checked(item,instance,false);}
    static String checked(LocalCache.Item item,String instance,boolean live)throws IOException{
        if(!LocalCache.FAST.equals(instance)||item==null||item.file==null||item.size<=0||
           item.proof==null||item.downloaded<=0||!instance.equals(LocalCache.instance(item)))
            throw new IOException(LocalCache.CHANGED);
        Selection.path(item.relativePath,live);
        if(!item.name.equals(item.relativePath.substring(item.relativePath.lastIndexOf('/')+1)))
            throw new IOException(LocalCache.CHANGED);
        LocalCache.stable(item);
        return item.relativePath;
    }
    public static int remove(List<LocalCache.Item> items)throws IOException{
        throw new IOException("请在本机缓存页确认所选文件，由当前挂载服务核验清理");
    }
}
