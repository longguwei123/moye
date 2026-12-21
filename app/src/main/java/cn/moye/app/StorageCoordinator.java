package cn.moye.app;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import org.json.*;
import java.io.IOException;
import java.util.*;

/** Bridges the legacy JSON metadata model while SQLite owns all switched chapter bodies. */
final class StorageCoordinator {
 private final MoyeDatabase helper;private final MigrationManager migration;private final Store store;
 StorageCoordinator(MoyeDatabase helper,Store store){this.helper=helper;this.store=store;this.migration=new MigrationManager(helper);}
 StorageModels.MigrationPhase phase(){return migration.state();}

 JSONObject migrateAndLoad(JSONObject legacy)throws Exception{
  migration.migrate(legacy,store);persist(legacy);if(legacy.has("generationResults")||legacy.has("requestRuns"))restoreRequestData(legacy);return legacy;
 }

 JSONObject hydrateForUse(JSONObject persisted)throws Exception{
  if(phase()!=StorageModels.MigrationPhase.SWITCHED_TO_SQLITE)return persisted;for(JSONObject book:allBooks(persisted))hydrateState(book,book.getString("branchId"),false,null);return persisted;
 }

 void hydrateBranch(JSONObject book,String branchId)throws Exception{
  JSONObject branch=StoryHistory.record(book.getJSONArray("branches"),branchId);hydrateState(branch.getJSONObject("state"),branchId,false,null);
 }

 void hydrateCheckpoint(JSONObject book,String checkpointId)throws Exception{
  JSONObject record=StoryHistory.record(book.getJSONArray("backups"),checkpointId);hydrateState(record.getJSONObject("book"),null,true,checkpointId);
 }

 void persist(JSONObject inMemory)throws Exception{
  StorageModels.MigrationPhase current=phase();if(current==StorageModels.MigrationPhase.DUAL_WRITE_VALIDATING){persistDualWrite(inMemory);return;}if(current!=StorageModels.MigrationPhase.SWITCHED_TO_SQLITE){store.write(inMemory);return;}JSONObject previous=store.read();SQLiteDatabase db=helper.getWritableDatabase();final boolean[] fileWritten={false};try{db.beginTransaction();try{List<JSONObject> books=allBooks(inMemory);for(JSONObject book:books)syncBook(db,book,System.currentTimeMillis());removeMissingBooks(db,books);JSONObject disk=sanitize(inMemory,db);Store.validate(disk);store.write(disk);fileWritten[0]=true;db.setTransactionSuccessful();}finally{db.endTransaction();}}catch(Exception failure){if(fileWritten[0])try{store.write(previous);}catch(Exception restore){failure.addSuppressed(restore);}throw failure;}
 }

 private void persistDualWrite(JSONObject inMemory)throws Exception{
  JSONObject previous=store.read();SQLiteDatabase db=helper.getWritableDatabase();final boolean[] fileWritten={false};try{db.beginTransaction();try{List<JSONObject> books=allBooks(inMemory);for(JSONObject book:books)syncBook(db,book,System.currentTimeMillis());removeMissingBooks(db,books);Store.validate(inMemory);store.write(inMemory);fileWritten[0]=true;StorageModels.MigrationPhase after=migration.recordDualWrite(inMemory);if(after==StorageModels.MigrationPhase.SWITCHED_TO_SQLITE){JSONObject disk=sanitize(inMemory,db);Store.validate(disk);store.write(disk);}db.setTransactionSuccessful();}finally{db.endTransaction();}}catch(Exception failure){if(fileWritten[0])try{store.write(previous);}catch(Exception restore){failure.addSuppressed(restore);}migration.failDualWrite(failure);throw failure;}
 }

 void replace(JSONObject restored)throws Exception{
  Store.validate(restored);StorageModels.MigrationPhase current=phase();
  if(current!=StorageModels.MigrationPhase.SWITCHED_TO_SQLITE){
   JSONObject previous=store.read();try{if(current==StorageModels.MigrationPhase.DUAL_WRITE_VALIDATING)migration.failDualWrite(new IOException("双写期执行整库恢复，重新建立迁移基线"));store.write(restored);migrateAndLoad(restored);return;}
   catch(Exception failure){try{migration.failDualWrite(failure);store.write(previous);}catch(Exception restore){failure.addSuppressed(restore);}throw failure;}
  }
  JSONObject previous=store.read();SQLiteDatabase db=helper.getWritableDatabase();final boolean[] fileWritten={false};
  try{db.beginTransaction();try{
   for(String table:new String[]{"generation_result_chunks","generation_results","gc_candidates","revision_external_refs","checkpoint_refs","checkpoints","branch_refs","revisions","chapters","branches","books_storage","request_runs"}){if(table.equals("revisions"))RevisionCleanup.clearUnreferencedGraph(db);else db.delete(table,null,null);}
   for(JSONObject book:allBooks(restored))syncBook(db,book,System.currentTimeMillis());
   importLegacyRequests(db,restored.optJSONArray("aiRuns"),System.currentTimeMillis());restoreRequestData(db,restored);
   JSONObject disk=sanitize(restored,db);Store.validate(disk);store.write(disk);fileWritten[0]=true;db.setTransactionSuccessful();
  }finally{db.endTransaction();}}catch(Exception failure){if(fileWritten[0])try{store.write(previous);}catch(Exception restore){failure.addSuppressed(restore);}throw failure;}
 }

 JSONObject fullExport(JSONObject inMemory)throws Exception{
  JSONObject out=StoryHistory.copy(inMemory);SQLiteDatabase db=helper.getReadableDatabase();
  db.beginTransaction();try{
   JSONArray results=GenerationResults.exportAll(db);appendResultSources(db,results);out.put("generationResults",results).put("requestRuns",SqlRequestJournal.exportAll(db));
   for(JSONObject book:allBooks(out)){
    // A rescue export must retain unsaved editor text, including the matching branch snapshot.
    if(hasBodies(book))StoryHistory.sync(book);exportState(book,book.getString("branchId"),false,null,db);
    JSONArray branches=book.getJSONArray("branches");for(int i=0;i<branches.length();i++)exportState(branches.getJSONObject(i).getJSONObject("state"),branches.getJSONObject(i).getString("id"),false,null,db);
    JSONArray backups=book.getJSONArray("backups");for(int i=0;i<backups.length();i++)exportState(backups.getJSONObject(i).getJSONObject("book"),null,true,backups.getJSONObject(i).getString("id"),db);
   }db.setTransactionSuccessful();return out;
  }finally{db.endTransaction();}
 }

 private void syncBook(SQLiteDatabase db,JSONObject book,long now)throws Exception{
  String bookId=book.getString("id"),current=book.getString("branchId"),canonical=book.optString("canonicalBranchId",current);ContentValues bv=new ContentValues();bv.put("book_id",bookId);bv.put("current_branch_id",current);bv.put("canonical_branch_id",canonical);bv.put("created_at",now);bv.put("updated_at",now);db.insertWithOnConflict("books_storage",null,bv,SQLiteDatabase.CONFLICT_IGNORE);db.update("books_storage",bv,"book_id=?",new String[]{bookId});
  JSONArray branches=book.getJSONArray("branches");for(int i=0;i<branches.length();i++){
   JSONObject branch=branches.getJSONObject(i);String id=branch.getString("id");upsertBranch(db,bookId,branch,now);JSONObject state=branch.getJSONObject("state");
   JSONObject source=id.equals(current)&&hasBodies(book)?book:state;if(hasBodies(source))syncBranchState(db,bookId,id,source,now);
   refreshPointers(state,id,false,null,db);
  }
  refreshPointers(book,current,false,null,db);
  JSONArray backups=book.getJSONArray("backups");for(int i=0;i<backups.length();i++){JSONObject record=backups.getJSONObject(i);if(hasBodies(record.getJSONObject("book")))syncCheckpoint(db,bookId,record,now);}
 }

 private void syncBranchState(SQLiteDatabase db,String bookId,String branchId,JSONObject state,long now)throws Exception{
  JSONArray chapters=state.getJSONArray("chapters");Set<String> keep=new HashSet<>();for(int i=0;i<chapters.length();i++){JSONObject chapter=chapters.getJSONObject(i);String chapterId=chapter.getString("id");keep.add(chapterId);ensureChapter(db,bookId,chapterId,i,chapter.getString("title"),now);String oldRevision=scalar(db,"SELECT revision_id FROM branch_refs WHERE branch_id=? AND chapter_id=?",new String[]{branchId,chapterId});String revisionId=resolveRevision(db,chapter,oldRevision,now,"CONFIRM");ContentValues ref=ref(branchId,chapterId,revisionId,i,chapter,now);db.insertWithOnConflict("branch_refs",null,ref,SQLiteDatabase.CONFLICT_REPLACE);chapter.put("revisionId",revisionId);}
  List<String> removed=new ArrayList<>();try(Cursor c=db.query("branch_refs",new String[]{"chapter_id","revision_id"},"branch_id=?",new String[]{branchId},null,null,null)){while(c.moveToNext())if(!keep.contains(c.getString(0)))removed.add(c.getString(0)+"\u0000"+c.getString(1));}for(String value:removed){int split=value.indexOf('\u0000');String chapter=value.substring(0,split),revision=value.substring(split+1);db.delete("branch_refs","branch_id=? AND chapter_id=?",new String[]{branchId,chapter});enqueue(db,revision,"章节或分支移除引用",now);}
 }

 private void syncCheckpoint(SQLiteDatabase db,String bookId,JSONObject record,long now)throws Exception{
  String id=record.getString("id");JSONObject state=record.getJSONObject("book");String branch=state.optString("branchId");ContentValues cp=new ContentValues();cp.put("checkpoint_id",id);cp.put("book_id",bookId);if(branch.isEmpty()||!exists(db,"SELECT 1 FROM branches WHERE branch_id=?",new String[]{branch}))cp.putNull("branch_id");else cp.put("branch_id",branch);cp.put("reason",record.optString("reason","备份"));cp.put("metadata_json","{}");cp.put("created_at",now);db.insertWithOnConflict("checkpoints",null,cp,SQLiteDatabase.CONFLICT_IGNORE);JSONArray chapters=state.getJSONArray("chapters");for(int i=0;i<chapters.length();i++){JSONObject chapter=chapters.getJSONObject(i);String chapterId=chapter.getString("id");ensureChapter(db,bookId,chapterId,i,chapter.getString("title"),now);String revision=resolveRevision(db,chapter,null,now,"RESTORE");ContentValues x=new ContentValues();x.put("checkpoint_id",id);x.put("chapter_id",chapterId);x.put("revision_id",revision);x.put("ordinal",i);x.put("title",chapter.getString("title"));x.put("instruction",chapter.optString("instruction"));x.put("metadata_json",metadata(chapter));db.insertWithOnConflict("checkpoint_refs",null,x,SQLiteDatabase.CONFLICT_REPLACE);chapter.put("revisionId",revision);}
 }

 private JSONObject sanitize(JSONObject source,SQLiteDatabase db)throws Exception{
  JSONObject out=StoryHistory.copy(source);out.remove("aiRuns");out.remove("generationResults");out.remove("requestRuns");for(JSONObject book:allBooks(out)){sanitizeState(book,book.getString("branchId"),false,null,db);JSONArray branches=book.getJSONArray("branches");for(int i=0;i<branches.length();i++){JSONObject branch=branches.getJSONObject(i);sanitizeState(branch.getJSONObject("state"),branch.getString("id"),false,null,db);}JSONArray backups=book.getJSONArray("backups");for(int i=0;i<backups.length();i++){JSONObject record=backups.getJSONObject(i);sanitizeState(record.getJSONObject("book"),null,true,record.getString("id"),db);}}out.put("chapterStorage","sqlite-v1");return out;
 }

 private void sanitizeState(JSONObject state,String branchId,boolean checkpoint,String checkpointId,SQLiteDatabase db)throws Exception{
  refreshPointers(state,branchId,checkpoint,checkpointId,db);JSONArray chapters=state.getJSONArray("chapters");for(int i=0;i<chapters.length();i++)chapters.getJSONObject(i).remove("text");
 }

 private void hydrateState(JSONObject state,String branchId,boolean checkpoint,String checkpointId)throws Exception{
  SQLiteDatabase db=helper.getReadableDatabase();JSONArray chapters=state.getJSONArray("chapters");for(int i=0;i<chapters.length();i++)hydrateChapter(chapters.getJSONObject(i),branchId,checkpoint,checkpointId,db);
 }

 private static String referencedRevision(SQLiteDatabase db,String chapterId,String branchId,boolean checkpoint,String checkpointId){
  String revision=checkpoint?scalar(db,"SELECT revision_id FROM checkpoint_refs WHERE checkpoint_id=? AND chapter_id=?",new String[]{checkpointId,chapterId}):scalar(db,"SELECT revision_id FROM branch_refs WHERE branch_id=? AND chapter_id=?",new String[]{branchId,chapterId});
  if(revision==null)throw new IllegalStateException("章节缺少Revision引用："+chapterId);return revision;
 }
 private static void refreshPointers(JSONObject state,String branchId,boolean checkpoint,String checkpointId,SQLiteDatabase db)throws JSONException{
  JSONArray chapters=state.getJSONArray("chapters");for(int i=0;i<chapters.length();i++){JSONObject chapter=chapters.getJSONObject(i);chapter.put("revisionId",referencedRevision(db,chapter.getString("id"),branchId,checkpoint,checkpointId));}
 }
 private static void hydrateChapter(JSONObject chapter,String branchId,boolean checkpoint,String checkpointId,SQLiteDatabase db)throws JSONException{
  String id=chapter.getString("id"),revision=referencedRevision(db,id,branchId,checkpoint,checkpointId);
  try(Cursor c=db.query("revisions",new String[]{"content","content_hash"},"revision_id=? AND chapter_id=?",new String[]{revision,id},null,null,null)){
   if(!c.moveToFirst())throw new IllegalStateException("Revision不存在："+revision);String content=c.getString(0);if(!StorageModels.sha256(content).equals(c.getString(1)))throw new IllegalStateException("Revision内容哈希不匹配："+revision);chapter.put("revisionId",revision).put("text",content);
  }
 }
 private static void exportState(JSONObject state,String branchId,boolean checkpoint,String checkpointId,SQLiteDatabase db)throws JSONException{
  JSONArray chapters=state.getJSONArray("chapters");for(int i=0;i<chapters.length();i++){
   JSONObject chapter=chapters.getJSONObject(i);if(!(chapter.opt("text") instanceof String)){hydrateChapter(chapter,branchId,checkpoint,checkpointId,db);continue;}
   String hint=chapter.optString("revisionId"),hash=StorageModels.sha256(chapter.getString("text"));
   if(!hint.isEmpty()&&!exists(db,"SELECT 1 FROM revisions WHERE revision_id=? AND chapter_id=? AND content_hash=?",new String[]{hint,chapter.getString("id"),hash}))chapter.remove("revisionId");
  }
 }
 /** Existing IDs are hints only; immutable content is reused only after chapter and hash match. */
 private static String resolveRevision(SQLiteDatabase db,JSONObject chapter,String previous,long now,String kind)throws JSONException{
  String id=chapter.getString("id"),content=chapter.getString("text"),hash=StorageModels.sha256(content),hint=chapter.optString("revisionId");
  if(previous!=null&&exists(db,"SELECT 1 FROM revisions WHERE revision_id=? AND chapter_id=? AND content_hash=?",new String[]{previous,id,hash}))return previous;
  boolean hintExists=!hint.isEmpty()&&exists(db,"SELECT 1 FROM revisions WHERE revision_id=?",new String[]{hint});
  if(hintExists&&exists(db,"SELECT 1 FROM revisions WHERE revision_id=? AND chapter_id=? AND content_hash=?",new String[]{hint,id,hash}))return hint;
  String same=scalar(db,"SELECT revision_id FROM revisions WHERE chapter_id=? AND content_hash=? LIMIT 1",new String[]{id,hash});if(same!=null)return same;
  String revision=!hint.isEmpty()&&!hintExists?hint:StorageModels.id(),ancestor=previous;
  if(ancestor==null&&hintExists&&exists(db,"SELECT 1 FROM revisions WHERE revision_id=? AND chapter_id=?",new String[]{hint,id}))ancestor=hint;
  ContentValues value=new ContentValues();value.put("revision_id",revision);value.put("chapter_id",id);value.put("content",content);value.put("content_hash",hash);value.put("created_at",now);value.put("source_kind",ancestor==null?kind:"EDIT");if(ancestor==null)value.putNull("source_revision_id");else value.put("source_revision_id",ancestor);db.insertOrThrow("revisions",null,value);return revision;
 }

 private static void appendResultSources(SQLiteDatabase db,JSONArray results)throws JSONException{
  for(int i=0;i<results.length();i++){JSONObject entry=results.getJSONObject(i),meta=entry.getJSONObject("metadata");String id=meta.optString("source_revision_id");if(id.isEmpty())continue;
   try(Cursor c=db.query("revisions",new String[]{"revision_id","chapter_id","content","content_hash","created_at","source_kind"},"revision_id=?",new String[]{id},null,null,null)){if(!c.moveToFirst())continue;JSONObject source=new JSONObject();for(int k=0;k<c.getColumnCount();k++)source.put(c.getColumnName(k),k==4?c.getLong(k):c.getString(k));entry.put("sourceRevision",source);}
  }
 }
 private void restoreRequestData(JSONObject root)throws Exception{SQLiteDatabase db=helper.getWritableDatabase();db.beginTransaction();try{restoreRequestData(db,root);db.setTransactionSuccessful();}finally{db.endTransaction();}}
 private static void restoreRequestData(SQLiteDatabase db,JSONObject root)throws Exception{
  SqlRequestJournal.restoreAll(db,root.optJSONArray("requestRuns"));JSONArray results=root.optJSONArray("generationResults");GenerationResultData.validateBackup(results);if(results==null)return;
  for(int i=0;i<results.length();i++){JSONObject entry=results.getJSONObject(i),meta=entry.getJSONObject("metadata"),source=entry.optJSONObject("sourceRevision");if(source==null)continue;
   String book=meta.optString("book_id"),chapter=source.getString("chapter_id"),revision=source.getString("revision_id");if(!exists(db,"SELECT 1 FROM books_storage WHERE book_id=?",new String[]{book}))continue;
   if(exists(db,"SELECT 1 FROM chapters WHERE chapter_id=? AND book_id<>?",new String[]{chapter,book}))throw new IOException("结果来源章节不属于原作品");
   ensureChapter(db,book,chapter,0,"结果来源",source.getLong("created_at"));
   if(exists(db,"SELECT 1 FROM revisions WHERE revision_id=?",new String[]{revision})){if(!exists(db,"SELECT 1 FROM revisions WHERE revision_id=? AND chapter_id=? AND content_hash=?",new String[]{revision,chapter,source.getString("content_hash")}))throw new IOException("结果来源Revision冲突");}
   else{ContentValues v=new ContentValues();v.put("revision_id",revision);v.put("chapter_id",chapter);v.put("content",source.getString("content"));v.put("content_hash",source.getString("content_hash"));v.put("created_at",source.getLong("created_at"));v.put("source_kind","RESTORE");db.insertOrThrow("revisions",null,v);}
  }
  GenerationResults.restoreAll(db,results);
  for(int i=0;i<results.length();i++){JSONObject meta=results.getJSONObject(i).getJSONObject("metadata");String revision=meta.optString("source_revision_id");if(revision.isEmpty()||!exists(db,"SELECT 1 FROM revisions WHERE revision_id=? AND chapter_id=?",new String[]{revision,meta.optString("chapter_id")}))continue;
   ContentValues ref=new ContentValues();ref.put("owner_type","generation");ref.put("owner_id",meta.getString("request_id"));ref.put("revision_id",revision);ref.put("created_at",meta.getLong("created_at"));db.insertWithOnConflict("revision_external_refs",null,ref,SQLiteDatabase.CONFLICT_IGNORE);
  }
 }

 private void upsertBranch(SQLiteDatabase db,String bookId,JSONObject branch,long now){ContentValues v=new ContentValues();v.put("branch_id",branch.optString("id"));v.put("book_id",bookId);v.put("name",branch.optString("name","主线"));String status=branch.optString("status","active").equals("pruned")?"PRUNED":"ACTIVE";v.put("status",status);v.put("created_at",now);v.put("updated_at",now);if(status.equals("PRUNED"))v.put("pruned_at",now);db.insertWithOnConflict("branches",null,v,SQLiteDatabase.CONFLICT_IGNORE);db.update("branches",v,"branch_id=?",new String[]{branch.optString("id")});}
 private static void ensureChapter(SQLiteDatabase db,String bookId,String chapterId,int ordinal,String title,long now){ContentValues v=new ContentValues();v.put("chapter_id",chapterId);v.put("book_id",bookId);v.put("initial_ordinal",ordinal);v.put("initial_title",title);v.put("created_at",now);db.insertWithOnConflict("chapters",null,v,SQLiteDatabase.CONFLICT_IGNORE);}
 private static ContentValues ref(String branch,String chapter,String revision,int ordinal,JSONObject source,long now)throws JSONException{ContentValues v=new ContentValues();v.put("branch_id",branch);v.put("chapter_id",chapter);v.put("revision_id",revision);v.put("ordinal",ordinal);v.put("title",source.getString("title"));v.put("instruction",source.optString("instruction"));v.put("metadata_json",metadata(source));v.put("attached_at",now);return v;}
 private static String metadata(JSONObject chapter)throws JSONException{JSONObject copy=StoryHistory.copy(chapter);for(String key:new String[]{"id","title","text","instruction","revisionId"})copy.remove(key);return copy.toString();}
 private static boolean hasBodies(JSONObject state){JSONArray a=state.optJSONArray("chapters");return a!=null&&(a.length()==0||a.optJSONObject(0).has("text"));}
 private static List<JSONObject> allBooks(JSONObject root)throws JSONException{List<JSONObject> out=new ArrayList<>();JSONArray books=root.getJSONArray("books");for(int i=0;i<books.length();i++)out.add(books.getJSONObject(i));JSONArray deleted=root.optJSONArray("deletedBooks");if(deleted!=null)for(int i=0;i<deleted.length();i++)out.add(deleted.getJSONObject(i).getJSONObject("book"));return out;}
 private static String scalar(SQLiteDatabase db,String sql,String[] args){try(Cursor c=db.rawQuery(sql,args)){return c.moveToFirst()?c.getString(0):null;}}
 private static boolean exists(SQLiteDatabase db,String sql,String[] args){try(Cursor c=db.rawQuery(sql,args)){return c.moveToFirst();}}
 private static boolean referenced(SQLiteDatabase db,String id){for(String sql:new String[]{"SELECT 1 FROM branch_refs WHERE revision_id=?","SELECT 1 FROM checkpoint_refs WHERE revision_id=?","SELECT 1 FROM revision_external_refs WHERE revision_id=?","SELECT 1 FROM revisions WHERE source_revision_id=?"})if(exists(db,sql+" LIMIT 1",new String[]{id}))return true;return false;}
 private static void enqueue(SQLiteDatabase db,String revision,String reason,long now){if(referenced(db,revision))return;ContentValues v=new ContentValues();v.put("revision_id",revision);v.put("discovered_at",now);v.put("reason",reason);db.insertWithOnConflict("gc_candidates",null,v,SQLiteDatabase.CONFLICT_IGNORE);}
 private static void removeMissingBooks(SQLiteDatabase db,List<JSONObject> books)throws JSONException{Set<String> keep=new HashSet<>();for(JSONObject book:books)keep.add(book.getString("id"));List<String> remove=new ArrayList<>();try(Cursor c=db.query("books_storage",new String[]{"book_id"},null,null,null,null,null)){while(c.moveToNext())if(!keep.contains(c.getString(0)))remove.add(c.getString(0));}for(String id:remove){db.delete("generation_results","book_id=?",new String[]{id});db.execSQL("DELETE FROM checkpoint_refs WHERE checkpoint_id IN (SELECT checkpoint_id FROM checkpoints WHERE book_id=?)",new Object[]{id});db.delete("checkpoints","book_id=?",new String[]{id});db.execSQL("DELETE FROM branch_refs WHERE branch_id IN (SELECT branch_id FROM branches WHERE book_id=?)",new Object[]{id});db.execSQL("DELETE FROM revision_external_refs WHERE revision_id IN (SELECT r.revision_id FROM revisions r JOIN chapters c ON c.chapter_id=r.chapter_id WHERE c.book_id=?)",new Object[]{id});while(true){db.execSQL("DELETE FROM revisions WHERE chapter_id IN (SELECT chapter_id FROM chapters WHERE book_id=?) AND revision_id NOT IN (SELECT source_revision_id FROM revisions WHERE source_revision_id IS NOT NULL)",new Object[]{id});try(Cursor c=db.rawQuery("SELECT changes()",null)){c.moveToFirst();if(c.getInt(0)==0)break;}}db.delete("chapters","book_id=?",new String[]{id});db.delete("branches","book_id=?",new String[]{id});ContentValues audit=new ContentValues();audit.putNull("book_id");audit.putNull("branch_id");audit.putNull("chapter_id");audit.putNull("revision_id");audit.put("prompt_summary","作品已永久删除，摘要已清除");audit.put("material_summary","");audit.put("output_excerpt","");audit.put("error_summary","作品永久删除后保留状态、时间与usage审计元数据");db.update("request_runs",audit,"book_id=?",new String[]{id});db.delete("books_storage","book_id=?",new String[]{id});}}
 private static void importLegacyRequests(SQLiteDatabase db,JSONArray runs,long now){if(runs==null)return;for(int i=0;i<runs.length();i++){JSONObject old=runs.optJSONObject(i);if(old==null)continue;ContentValues v=new ContentValues();v.put("request_id",old.optString("id",StorageModels.id()));String book=old.optString("bookId"),branch=old.optString("branchId");if(book.isEmpty())v.putNull("book_id");else v.put("book_id",book);if(branch.isEmpty())v.putNull("branch_id");else v.put("branch_id",branch);v.put("request_type",old.optString("role","旧版请求"));v.put("model",old.optString("model"));String status=old.optString("status");v.put("status",status.equals("进行中")||status.equals("应用退出中断")?"UNKNOWN":status.contains("返回")?"SUCCEEDED":status.contains("取消")?"CANCELLED":"FAILED");String input=old.optString("input"),system=old.optString("system");v.put("prompt_summary",input.substring(0,Math.min(4000,input.length())));v.put("material_summary",system.substring(0,Math.min(4000,system.length())));v.put("output_excerpt",old.optString("output").substring(0,Math.min(2000,old.optString("output").length())));v.put("error_summary",old.optString("error"));v.put("created_at",now+i);v.put("updated_at",now+i);db.insertWithOnConflict("request_runs",null,v,SQLiteDatabase.CONFLICT_IGNORE);}}
}
