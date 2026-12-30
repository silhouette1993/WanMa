package com.dsh.nascache;
import com.rapid7.client.dcerpc.mssrvs.ServerService;
import com.rapid7.client.dcerpc.mssrvs.dto.NetShareInfo1;
import com.rapid7.client.dcerpc.transport.SMBTransportFactories;
import com.hierynomus.smbj.session.Session;
import java.io.IOException;
import java.util.*;

/** List disk folders on the single, explicitly selected NAS after SMB login. */
public final class ShareList204 {
 public static List<String> read(Session session)throws IOException{
  ServerService server=new ServerService(SMBTransportFactories.SRVSVC.getTransport(session));
  Set<String> folders=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
  for(NetShareInfo1 item:server.getShares1()){
   String name=item.getNetName();
   if(item.getType()!=0||name==null||name.endsWith("$")||name.isEmpty()||name.length()>255||!name.trim().equals(name)||name.equals(".")||name.equals("..")||name.matches("(?s).*[\\p{Cntrl}/\\\\:].*"))continue;
   folders.add(name);
  }
  return new ArrayList<>(folders);
 }
}