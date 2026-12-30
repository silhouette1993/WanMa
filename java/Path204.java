package com.dsh.nascache;
import java.io.IOException;

final class Path204 {
 static final String LOCAL="WanMa";
 static final String ABS="/storage/emulated/0/"+LOCAL;
 static final class Problem extends IOException{Problem(String s){super(s);}}
 static String resolve(String field,String manual)throws IOException{
  String root=field.trim().replace('\\','/'),raw=manual.trim().replace('\\','/');
  boolean url=root.regionMatches(true,0,"smb://",0,6);
  if(url)root=root.substring(6);
  else if(root.startsWith("//"))root=root.substring(2);
  int idx=root.indexOf('/');
  if(idx>=0){
   if(!raw.isEmpty())throw new Problem("地址中已经有文件夹，请清空下面的手动路径");
   raw=root.substring(idx+1);root=root.substring(0,idx);
   if(url&&!raw.isEmpty())raw="smb://"+root+"/"+raw;
  }
  if(!root.matches("[a-zA-Z0-9][a-zA-Z0-9.-]{0,252}(:[0-9]{1,5})?"))throw new Problem("请输入硬盘地址，不要在地址中附带账号或密码");
  String ip=root.split(":",2)[0];
  if(ip.matches("[0-9.]+")){
   String[] octets=ip.split("\\.",-1);
   if(octets.length!=4)throw new Problem("硬盘地址需要四组数字，例如 192.0.2.20");
   for(String part:octets)if(!part.matches("0|[1-9][0-9]{0,2}")||Integer.parseInt(part)>255)
    throw new Problem("请检查硬盘地址，每组数字应为 0 到 255，不要加前导零");
  }
  NetShare.Address trusted=NetShare.parse(root+"/_");
  if(raw.isEmpty())return root;
  boolean full=raw.startsWith("//")||raw.regionMatches(true,0,"smb://",0,6);
  if(!full&&raw.startsWith("/"))raw=raw.substring(1);
  if(raw.contains("@")||raw.contains("?")||raw.contains("#"))throw new Problem("请粘贴不含登录信息和参数的文件夹路径");
  NetShare.Address path=NetShare.parse(full?raw:root+"/"+raw);
  if(!trusted.host.equalsIgnoreCase(path.host)||trusted.port!=path.port)throw new Problem("路径里的硬盘地址或端口不一致，请核对后再连接");
  if(!Plan200.part(path.share)||!path.path.isEmpty()&&!Plan200.folder(path.path))throw new Problem("路径中有不支持的字符，请直接从列表选择");
  return root+"/"+path.share+(path.path.isEmpty()?"":"/"+path.path);
 }
 static String explain(Exception e,String fallback){
  if(e instanceof Problem)return e.getMessage();
  String msg=e.getMessage();
  if("登录失败，请检查账号、密码及域".equals(msg))return "硬盘拒绝登录。请核对硬盘账号和密码，不要填远程连接账号。";
  if("没有读取此共享或文件的权限".equals(msg))return "这个硬盘账号没有读取权限，请换一个已授权的共享文件夹";
  if("未找到共享，请检查共享名".equals(msg))return "找不到共享文件夹。清空手动路径，改为从列表选择。";
  if("目录或文件不存在".equals(msg))return "此文件夹已移动或删除。请返回上一级重新选择。";
  if("NAS 响应超时".equals(msg)||"无法连接 NAS，请检查网络和端口".equals(msg))return "硬盘没有响应，请检查网络、共享开关和端口";
  if("无法解析 NAS 主机名".equals(msg))return "找不到这台硬盘，请检查地址";
  return fallback;
 }
}