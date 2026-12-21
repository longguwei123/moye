package cn.moye.app;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.AtomicFile;
import java.io.*;
import java.lang.ref.WeakReference;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import org.json.*;

/** Process-scoped execution; never restarts a network request after process death. */
final class RequestRunner {
 interface Observer {void changed(Outcome result);}
 static final class Outcome {
  final String id,text,error;final boolean succeeded,durable,cancelled;
  Outcome(String id,String text,String error,boolean succeeded,boolean durable,boolean cancelled){this.id=id;this.text=text;this.error=error;this.succeeded=succeeded;this.durable=durable;this.cancelled=cancelled;}
 }
 private static RequestRunner instance;
 static synchronized RequestRunner get(Context context){if(instance==null)instance=new RequestRunner(context.getApplicationContext());return instance;}
 private final File filesDirectory;private final SqlRequestJournal journal;
 private final ExecutorService worker=Executors.newSingleThreadExecutor();
 private final Handler main=new Handler(Looper.getMainLooper());
 private WeakReference<Observer> observer=new WeakReference<>(null);private volatile boolean busy;private volatile Api client;
 private RequestRunner(Context context){this.filesDirectory=context.getFilesDir();journal=new SqlRequestJournal(new MoyeDatabase(context));journal.recoverRunningAsUnknown(System.currentTimeMillis());}
 boolean busy(){return busy;}
 Api client(){return client;}
 void attach(Observer observer){this.observer=new WeakReference<>(observer);observer.changed(null);}
 void detach(Observer observer){if(this.observer.get()==observer)this.observer.clear();}
 void cancel(){Api active=client;if(active!=null)active.cancel();}
 void start(String id,JSONObject cfg,String system,String input,int outputLimit,String bookId){
  if(busy)throw new IllegalStateException("已有请求进行中");busy=true;Api active=new Api();client=active;
  worker.submit(()->{
   String output="",error="";boolean success=false,durable=false;
   try{output=active.call(cfg.optString("url"),cfg.optString("key"),cfg.optString("model"),system,input,outputLimit);success=true;}
   catch(Exception e){output=active.partialOutput;error=e.getMessage()==null?"没有收到可信的最终结果":e.getMessage();}
   try{JSONObject usage=active.usage;journal.finish(id,success?StorageModels.RequestStatus.SUCCEEDED:StorageModels.RequestStatus.UNKNOWN,null,output,error,
      token(usage,"prompt_tokens"),token(usage,"completion_tokens"),token(usage,"total_tokens"),System.currentTimeMillis());durable=true;
   }catch(Exception e){error="结果入库失败："+e.getMessage();if(!output.isEmpty())try{emergency(id,output,bookId);error+="；完整内容已留在本机应急副本";}catch(Exception backup){error+="；应急副本写入失败，请立即复制结果";}}
   Outcome result=new Outcome(id,output,error,success,durable,active.cancelled);
   main.post(()->{busy=false;client=null;Observer current=observer.get();if(current!=null)current.changed(result);});
  });
 }
 private static Integer token(JSONObject usage,String key){return usage!=null&&usage.has(key)&&!usage.isNull(key)?usage.optInt(key):null;}
 private void emergency(String id,String text,String bookId)throws Exception{
  JSONObject data=new JSONObject().put("requestId",id).put("bookId",bookId).put("content",text).put("sha256",StorageModels.sha256(text));AtomicFile file=new AtomicFile(new File(filesDirectory,"generation-emergency-"+id+".json"));FileOutputStream output=null;
  try{output=file.startWrite();output.write(data.toString().getBytes(StandardCharsets.UTF_8));file.finishWrite(output);}catch(Exception e){if(output!=null)file.failWrite(output);throw e;}
 }
}
