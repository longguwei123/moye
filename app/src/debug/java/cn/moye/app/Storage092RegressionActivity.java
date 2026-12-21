package cn.moye.app;

import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import org.json.*;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.UUID;

/** Explicit debug-only regression on independent databases. Never opens the author's library. */
public final class Storage092RegressionActivity extends Activity {
 @Override public void onCreate(Bundle state){super.onCreate(state);TextView status=new TextView(this);status.setText(R.string.regression_092_running);setContentView(status);new Thread(()->{JSONObject report=new JSONObject();try{report=run();}catch(Exception e){try{report.put("passed",false).put("error",e.toString());}catch(Exception ignored){}}final JSONObject result=report;try{Files.write(new File(getFilesDir(),"storage-regression-092.json").toPath(),report.toString(2).getBytes(StandardCharsets.UTF_8));}catch(Exception ignored){}runOnUiThread(()->status.setText(result.toString()));},"moye-regression").start();}
 JSONObject run()throws Exception{
  String prefix="regression-092-"+UUID.randomUUID(),name=prefix+".db";MoyeDatabase db=new MoyeDatabase(this,name);Store store=new Store(this,prefix+".json");StorageCoordinator coordinator=new StorageCoordinator(db,store);JSONArray checks=new JSONArray();
  JSONObject book=new JSONObject().put("id","book-092").put("title","合成回归作品").put("chapters",new JSONArray().put(new JSONObject().put("id","chapter-092").put("title","第一章").put("text","旧版：主角失去左手。")));StoryHistory.initialize(book);StoryState.initialize(book);JSONObject root=new JSONObject().put("schema",1).put("books",new JSONArray().put(book));
  try{
   store.write(root);coordinator.migrateAndLoad(root);coordinator.persist(root);coordinator.persist(root);require(coordinator.phase()==StorageModels.MigrationPhase.SWITCHED_TO_SQLITE,"migration switch");checks.put("migration switch");
   String old=book.getJSONArray("chapters").getJSONObject(0).getString("revisionId");StoryHistory.editChapter(book,0,"第一章","新版：主角左手重伤，可以恢复。","",false);coordinator.persist(root);
   String edited=book.getJSONArray("chapters").getJSONObject(0).getString("revisionId");require(!old.equals(edited),"immutable new revision");db.close();db=new MoyeDatabase(this,name);coordinator=new StorageCoordinator(db,store);root=coordinator.hydrateForUse(store.read());book=root.getJSONArray("books").getJSONObject(0);require(book.getJSONArray("chapters").getJSONObject(0).getString("text").startsWith("新版"),"reopen edited branch");checks.put("reopen edited branch");
   SqlRequestJournal journal=new SqlRequestJournal(db);String unknown=journal.start(book.getString("id"),book.getString("branchId"),"chapter-092",edited,"合成UNKNOWN","fixture","", "",0,1);journal.finish(unknown,StorageModels.RequestStatus.UNKNOWN,null,null,"offline fixture",null,null,null,2);
   String request=journal.start(book.getString("id"),book.getString("branchId"),"chapter-092",edited,"合成完整结果","fixture","", "",0,3);new GenerationResults(db).prepare(request,book.getString("id"),book.getString("branchId"),"chapter-092",edited,StorageModels.sha256(book.getJSONArray("chapters").getJSONObject(0).getString("text")),"",3);
   StringBuilder text=new StringBuilder();for(int i=0;i<10000;i++)text.append("完整生成结果🌙\n");journal.finish(request,StorageModels.RequestStatus.SUCCEEDED,null,text.toString(),"",null,null,null,4);require(text.toString().equals(new GenerationResults(db).content(request)),"full output > 2000");checks.put("full output > 2000");
   JSONObject backup=BackupPolicy.decode(BackupPolicy.encode(coordinator.fullExport(root),5));coordinator.replace(backup);root=coordinator.hydrateForUse(store.read());require(root.getJSONArray("books").getJSONObject(0).getJSONArray("chapters").getJSONObject(0).getString("text").startsWith("新版"),"restore edited body");require(new GenerationResults(db).content(request).equals(text.toString()),"restore full output");boolean found=false;for(SqlRequestJournal.Run run:new SqlRequestJournal(db).list(100))if(run.id.equals(unknown)&&run.status.equals("UNKNOWN")&&run.totalTokens==null)found=true;require(found,"restore unknown without usage");checks.put("backup restore bodies/results/unknown");
   boolean immutable=false;try{db.getWritableDatabase().execSQL("UPDATE revisions SET content='bad' WHERE revision_id=?",new Object[]{edited});}catch(Exception expected){immutable=true;}require(immutable,"revision cannot update");try(Cursor c=db.getReadableDatabase().rawQuery("PRAGMA foreign_key_check",null)){require(!c.moveToFirst(),"foreign keys");}checks.put("immutable and foreign keys");
   JSONObject rescue=StoryHistory.copy(root);rescue.getJSONArray("books").getJSONObject(0).getJSONArray("chapters").getJSONObject(0).put("text","尚未保存的抢救正文");JSONObject rescueExport=coordinator.fullExport(rescue);require(rescueExport.getJSONArray("books").getJSONObject(0).getJSONArray("chapters").getJSONObject(0).getString("text").equals("尚未保存的抢救正文"),"rescue export retains memory");checks.put("rescue export retains memory");
   return new JSONObject().put("passed",true).put("networkCalls",0).put("userLibraryTouched",false).put("checks",checks);
  }finally{db.close();/* Test files are retained under regression-092-* for inspection. */}
 }
 private static void require(boolean condition,String message){if(!condition)throw new IllegalStateException(message);}
}
