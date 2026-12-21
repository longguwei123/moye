package cn.moye.app;
import android.content.Context;
import android.util.AtomicFile;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
final class Store {
 private final AtomicFile file;
 Store(Context c){this(c,"library.json");}
 Store(Context c,String name){file=new AtomicFile(new File(c.getFilesDir(),name));}
 JSONObject read() throws Exception {
  if(!file.getBaseFile().exists()&&!new File(file.getBaseFile()+".bak").exists()) return new JSONObject().put("schema",1).put("books",new JSONArray());
  try(InputStream in=file.openRead()){ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);return new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8));}
 }
 void write(JSONObject data) throws Exception {
  FileOutputStream out=null;
  try{out=file.startWrite();out.write(data.toString().getBytes(StandardCharsets.UTF_8));file.finishWrite(out);}
  catch(Exception e){if(out!=null)file.failWrite(out);throw e;}
 }
 void recoveryCopy(JSONObject data)throws Exception{recoveryCopyFile(data,"library-recovery-");}
 File recoveryCopyFile(JSONObject data,String prefix)throws Exception{
  AtomicFile recovery=new AtomicFile(new File(file.getBaseFile().getParentFile(),prefix+System.currentTimeMillis()+".json"));
  FileOutputStream out=null;try{out=recovery.startWrite();out.write(data.toString().getBytes(StandardCharsets.UTF_8));recovery.finishWrite(out);}catch(Exception e){if(out!=null)recovery.failWrite(out);throw e;}
  return recovery.getBaseFile();
 }
 void recoveryRaw()throws Exception{
  AtomicFile recovery=new AtomicFile(new File(file.getBaseFile().getParentFile(),"library-recovery-"+System.currentTimeMillis()+".json"));
  FileOutputStream out=null;try(InputStream in=file.openRead()){out=recovery.startWrite();byte[] buffer=new byte[8192];int n;while((n=in.read(buffer))!=-1)out.write(buffer,0,n);recovery.finishWrite(out);}catch(Exception e){if(out!=null)recovery.failWrite(out);throw e;}
 }
 static void validate(JSONObject root) throws Exception {
  LibrarySchema.validate(root);
 }
 File baseFile(){return file.getBaseFile();}
}
