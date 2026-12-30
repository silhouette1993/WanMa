package com.dsh.nascache;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Pattern;

/** Live selections must refer to the current share AND the selected library, including nested bases. */
final class Selection {
    static final int MAX=2*1024*1024, LIMIT=2048;
    static final String BAD="该缓存不在当前游戏库内或不符合安全清理条件";
    static String prefix()throws IOException {
        Hub h=Hub.current;
        need(h!=null&&h.login!=null&&Plan200.part(h.login.share)&&h.base!=null&&Plan200.folder(h.base),BAD);
        return h.login.share+"/"+h.base+"/";
    }
    static final Pattern ROM=Pattern.compile("(?i).+\\.(gba|gbc|gb|nds|3ds|cci|nes|sfc|smc|n64|z64|v64|gen|gcm|rvz|xci|nsp|cso)$");
    static final Pattern SAVE=Pattern.compile("(?iu)(?:^|[\\s._()\\[\\]-])(?:sav\\d*|saves?\\w*|sram|ram|srm|dsv|dss|rtc|ss\\d*|st\\d*|slot\\d*|state\\w*|auto|bak\\d*|backups?|bkp|tmp|part|partial|trash|exports?|bios|sgm|mcr|memcard|battery|snapshots?|quick\\w*)(?:$|[\\s._()\\[\\]-])|存档|備份|备份|导出|回收站|存檔");
    static void need(boolean b,String reason)throws IOException{if(!b)throw new IOException(reason);}
    static boolean extended(String s) {
        String prefix;
        try{prefix=prefix();}catch(IOException invalid){return false;}
        if(s==null||!s.startsWith(prefix))return false;
        String[] p=s.substring(prefix.length()).split("/",-1);
        if(p.length<2)return false;
        String leaf=p[p.length-1].toLowerCase(Locale.ROOT);
        switch(p[0].toUpperCase(Locale.ROOT)){
            case "GBA":case "NDS":return leaf.endsWith(".zip");
            case "PSP":return leaf.endsWith(".iso")||leaf.endsWith(".chd");
            case "PS1":return leaf.endsWith(".chd");
            default:return false;
        }
    }
    static void path(String s)throws IOException{path(s,false);}
    static void path(String s,boolean live)throws IOException{
        need(s!=null&&s.length()>0&&s.length()<=4096&&StandardCharsets.UTF_8.newEncoder().canEncode(s)
              &&s.getBytes(StandardCharsets.UTF_8).length<=3800,BAD);
        String[] parts=s.split("/",-1);
        String prefix=prefix();
        need(parts.length<=64&&s.startsWith(prefix)&&s.indexOf('/',prefix.length())>prefix.length(),BAD);
        for(String p:parts){
            need(!p.isEmpty()&&!p.startsWith(".")&&!p.endsWith(".")&&p.equals(p.trim())&&
                p.getBytes(StandardCharsets.UTF_8).length<=255&&!SAVE.matcher(p).find(),BAD);
            for(int i=0;i<p.length();){
                int c=p.codePointAt(i);
                need(!Character.isISOControl(c)&&Character.getType(c)!=Character.FORMAT
                    &&c!=0x2028&&c!=0x2029&&":\\*?\"<>|".indexOf(c)<0,BAD);
                i+=Character.charCount(c);
            }
        }
        need(ROM.matcher(parts[parts.length-1]).matches()||(live&&extended(s)),BAD);
    }
}
