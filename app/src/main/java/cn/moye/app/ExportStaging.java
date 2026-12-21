package cn.moye.app;
import android.util.AtomicFile;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** Picker recreation carries an ID only; a multi-megabyte manuscript never enters Bundle. */
final class ExportStaging {
 static String stage(File directory,String content)throws IOException{String id=UUID.randomUUID().toString();AtomicFile file=new AtomicFile(file(directory,id));FileOutputStream out=null;try{out=file.startWrite();out.write(content.getBytes(StandardCharsets.UTF_8));file.finishWrite(out);return id;}catch(IOException e){if(out!=null)file.failWrite(out);throw e;}}
 static File file(File directory,String id){if(id==null||!id.matches("[a-f0-9-]{36}"))throw new IllegalArgumentException("导出任务标识无效");return new File(directory,"pending-export-"+id+".txt");}
 static void write(File directory,String id,OutputStream target)throws IOException{try(InputStream input=new AtomicFile(file(directory,id)).openRead()){byte[] buffer=new byte[8192];int n;while((n=input.read(buffer))!=-1)target.write(buffer,0,n);target.flush();}}
 static void clear(File directory,String id){if(id!=null&&!id.isEmpty())new AtomicFile(file(directory,id)).delete();}
 private ExportStaging(){}
}
