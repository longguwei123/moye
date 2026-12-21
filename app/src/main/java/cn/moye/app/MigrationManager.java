package cn.moye.app;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/** One-way, fail-closed migration from legacy JSON bodies to SQLite revisions. */
final class MigrationManager {
 static final String ID="chapter-storage-v1";
 private final MoyeDatabase helper;
 MigrationManager(MoyeDatabase helper){this.helper=helper;}

 StorageModels.MigrationPhase state(){
  SQLiteDatabase db=helper.getWritableDatabase();ensureMeta(db,System.currentTimeMillis());try(Cursor c=db.query("migration_meta",new String[]{"state"},"migration_id=?",new String[]{ID},null,null,null)){c.moveToFirst();return StorageModels.MigrationPhase.valueOf(c.getString(0));}
 }

 StorageModels.MigrationPhase migrate(JSONObject root,Store store)throws Exception{
  SQLiteDatabase db=helper.getWritableDatabase();long now=System.currentTimeMillis();ensureMeta(db,now);StorageModels.MigrationPhase current=state();if(current==StorageModels.MigrationPhase.SWITCHED_TO_SQLITE)return current;
  File backup=null;try{
   if(current==StorageModels.MigrationPhase.NOT_MIGRATED||current==StorageModels.MigrationPhase.FAILED_ROLLED_BACK){backup=store.recoveryCopyFile(root,"library-pre-sqlite-");String backupHash=fileHash(backup);transition(db,StorageModels.MigrationPhase.BACKUP_CREATED,now,backup.getAbsolutePath(),backupHash,null,null,0);}
   else backup=backupFile(db);
   if(backup==null||!backup.isFile())throw new IOException("迁移备份不存在");String expected=metaValue(db,"backup_sha256");if(!fileHash(backup).equals(expected))throw new IOException("迁移备份哈希不匹配");
   if(state()==StorageModels.MigrationPhase.BACKUP_CREATED){importAll(db,root,now);String full=validateAll(db,root);transition(db,StorageModels.MigrationPhase.DUAL_WRITE_VALIDATING,System.currentTimeMillis(),null,null,full,null,0);}
   return StorageModels.MigrationPhase.DUAL_WRITE_VALIDATING;
  }catch(Exception failure){rollbackDatabase(db,failure,System.currentTimeMillis());throw failure;}
 }

 StorageModels.MigrationPhase recordDualWrite(JSONObject root)throws Exception{
  SQLiteDatabase db=helper.getWritableDatabase();if(state()!=StorageModels.MigrationPhase.DUAL_WRITE_VALIDATING)throw new IllegalStateException("当前不在双写校验阶段");try{File backup=backupFile(db);if(backup==null||!backup.isFile()||!fileHash(backup).equals(metaValue(db,"backup_sha256")))throw new IOException("迁移备份不可用");String full=validateAll(db,root);integrity(db);int checks=checkCount(db)+1;ContentValues v=new ContentValues();v.put("full_validation_hash",full);v.put("consecutive_write_checks",checks);v.put("updated_at",System.currentTimeMillis());db.update("migration_meta",v,"migration_id=?",new String[]{ID});if(checks>=3)transition(db,StorageModels.MigrationPhase.SWITCHED_TO_SQLITE,System.currentTimeMillis(),null,null,full,null,checks);return state();}catch(Exception failure){rollbackDatabase(db,failure,System.currentTimeMillis());throw failure;}
 }

 void failDualWrite(Exception failure){rollbackDatabase(helper.getWritableDatabase(),failure,System.currentTimeMillis());}

 private void importAll(SQLiteDatabase db,JSONObject root,long now)throws Exception{
  db.beginTransaction();try{clearImported(db);for(JSONObject book:allBooks(root))importBook(db,book,now);importRequests(db,root.optJSONArray("aiRuns"),now);db.setTransactionSuccessful();}finally{db.endTransaction();}
 }

 private void importBook(SQLiteDatabase db,JSONObject book,long now)throws Exception{
  String bookId=book.getString("id"),current=book.getString("branchId"),canonical=book.optString("canonicalBranchId",current);ContentValues bv=new ContentValues();bv.put("book_id",bookId);bv.put("current_branch_id",current);bv.put("canonical_branch_id",canonical);bv.put("created_at",now);bv.put("updated_at",now);db.insertOrThrow("books_storage",null,bv);
  JSONArray branches=book.getJSONArray("branches");Set<String> imported=new HashSet<>();for(int i=0;i<branches.length();i++){JSONObject branch=branches.getJSONObject(i);String id=branch.getString("id");insertBranch(db,bookId,branch,now);JSONObject state=branch.optJSONObject("state");if(state!=null){importBranchState(db,bookId,id,state,now);imported.add(id);}}
  if(!imported.contains(current)){JSONObject branch=new JSONObject().put("id",current).put("name",book.optString("branchName","主线")).put("status","active");insertBranch(db,bookId,branch,now);importBranchState(db,bookId,current,book,now);}
  JSONArray backups=book.optJSONArray("backups");if(backups!=null)for(int i=0;i<backups.length();i++)importCheckpoint(db,bookId,backups.getJSONObject(i),now);
 }

 private void insertBranch(SQLiteDatabase db,String bookId,JSONObject branch,long now){
  ContentValues v=new ContentValues();v.put("branch_id",branch.optString("id"));v.put("book_id",bookId);v.put("name",branch.optString("name","主线"));String old=branch.optString("status","active");v.put("status",old.equals("pruned")?"PRUNED":"ACTIVE");v.put("created_at",now);v.put("updated_at",now);if(old.equals("pruned"))v.put("pruned_at",now);db.insertWithOnConflict("branches",null,v,SQLiteDatabase.CONFLICT_IGNORE);
 }

 private void importBranchState(SQLiteDatabase db,String bookId,String branchId,JSONObject state,long now)throws Exception{
  JSONArray chapters=state.getJSONArray("chapters");for(int i=0;i<chapters.length();i++){JSONObject chapter=chapters.getJSONObject(i);String chapterId=chapter.getString("id"),title=chapter.getString("title"),content=chapter.getString("text");ensureChapter(db,bookId,chapterId,i,title,now);String revisionId=revisionId(chapterId,content);ensureRevision(db,revisionId,chapterId,content,"MIGRATION",now);ContentValues ref=refValues(branchId,chapterId,revisionId,i,title,chapter.optString("instruction"),chapterMetadata(chapter),now);db.insertWithOnConflict("branch_refs",null,ref,SQLiteDatabase.CONFLICT_REPLACE);}
 }

 private void importCheckpoint(SQLiteDatabase db,String bookId,JSONObject record,long now)throws Exception{
  JSONObject state=record.getJSONObject("book");String checkpointId=record.getString("id"),branchId=state.optString("branchId");if(!exists(db,"SELECT 1 FROM branches WHERE branch_id=?",new String[]{branchId}))branchId=null;ContentValues cp=new ContentValues();cp.put("checkpoint_id",checkpointId);cp.put("book_id",bookId);if(branchId==null)cp.putNull("branch_id");else cp.put("branch_id",branchId);cp.put("reason",record.optString("reason","旧版备份"));cp.put("metadata_json","{}");cp.put("created_at",now);db.insertWithOnConflict("checkpoints",null,cp,SQLiteDatabase.CONFLICT_IGNORE);JSONArray chapters=state.getJSONArray("chapters");for(int i=0;i<chapters.length();i++){JSONObject chapter=chapters.getJSONObject(i);String chapterId=chapter.getString("id"),title=chapter.getString("title"),content=chapter.getString("text");ensureChapter(db,bookId,chapterId,i,title,now);String revisionId=revisionId(chapterId,content);ensureRevision(db,revisionId,chapterId,content,"MIGRATION",now);ContentValues ref=new ContentValues();ref.put("checkpoint_id",checkpointId);ref.put("chapter_id",chapterId);ref.put("revision_id",revisionId);ref.put("ordinal",i);ref.put("title",title);ref.put("instruction",chapter.optString("instruction"));ref.put("metadata_json",chapterMetadata(chapter));db.insertWithOnConflict("checkpoint_refs",null,ref,SQLiteDatabase.CONFLICT_REPLACE);}
 }

 private void importRequests(SQLiteDatabase db,JSONArray runs,long now)throws Exception{
  if(runs==null)return;for(int i=0;i<runs.length();i++){JSONObject old=runs.getJSONObject(i);ContentValues v=new ContentValues();v.put("request_id",old.getString("id"));nullable(v,"book_id",old.optString("bookId"));nullable(v,"branch_id",old.optString("branchId"));v.put("request_type",old.optString("role","旧版请求"));v.put("model",old.optString("model"));v.put("status",mapStatus(old.optString("status")));v.put("prompt_summary",summary(old.optString("input"),4000));v.put("material_summary",summary(old.optString("system"),4000));if(old.has("estimatedTokens"))v.put("estimated_tokens",old.optInt("estimatedTokens"));JSONObject usage=old.optJSONObject("usage");if(usage!=null){if(usage.has("prompt_tokens"))v.put("prompt_tokens",usage.optInt("prompt_tokens"));if(usage.has("completion_tokens"))v.put("completion_tokens",usage.optInt("completion_tokens"));if(usage.has("total_tokens"))v.put("total_tokens",usage.optInt("total_tokens"));}v.put("output_excerpt",summary(old.optString("output"),2000));v.put("error_summary",summary(old.optString("error"),2000));v.put("created_at",now+i);v.put("updated_at",now+i);db.insertWithOnConflict("request_runs",null,v,SQLiteDatabase.CONFLICT_IGNORE);}
 }

 private String validateAll(SQLiteDatabase db,JSONObject root)throws Exception{
  List<String> tuples=new ArrayList<>();for(JSONObject book:allBooks(root)){String bookId=book.getString("id");JSONArray branches=book.getJSONArray("branches");Set<String> checked=new HashSet<>();for(int i=0;i<branches.length();i++){JSONObject branch=branches.getJSONObject(i);JSONObject state=branch.optJSONObject("state");if(state!=null){validateState(db,bookId,branch.getString("id"),state,tuples);checked.add(branch.getString("id"));}}String current=book.getString("branchId");if(!checked.contains(current))validateState(db,bookId,current,book,tuples);JSONArray backups=book.optJSONArray("backups");if(backups!=null)for(int i=0;i<backups.length();i++)validateCheckpoint(db,backups.getJSONObject(i),tuples);}
  Collections.sort(tuples);return StorageModels.sha256(String.join("\n",tuples));
 }

 private void validateState(SQLiteDatabase db,String bookId,String branchId,JSONObject state,List<String> tuples)throws Exception{
  JSONArray chapters=state.getJSONArray("chapters");for(int i=0;i<chapters.length();i++){JSONObject c=chapters.getJSONObject(i);String expected=StorageModels.sha256(c.getString("text"));try(Cursor row=db.rawQuery("SELECT r.content_hash,r.content FROM branch_refs x JOIN revisions r ON r.revision_id=x.revision_id WHERE x.branch_id=? AND x.chapter_id=? AND x.ordinal=?",new String[]{branchId,c.getString("id"),Integer.toString(i)})){if(!row.moveToFirst())throw new IOException("迁移缺少章节引用："+branchId+"/"+c.getString("id"));if(!expected.equals(row.getString(0))||!expected.equals(StorageModels.sha256(row.getString(1))))throw new IOException("迁移正文哈希不一致："+c.getString("id"));}tuples.add(bookId+"|"+branchId+"|"+i+"|"+c.getString("id")+"|"+expected);}
 }

 private void validateCheckpoint(SQLiteDatabase db,JSONObject record,List<String> tuples)throws Exception{
  JSONArray chapters=record.getJSONObject("book").getJSONArray("chapters");for(int i=0;i<chapters.length();i++){JSONObject c=chapters.getJSONObject(i);String expected=StorageModels.sha256(c.getString("text"));try(Cursor row=db.rawQuery("SELECT r.content_hash,r.content FROM checkpoint_refs x JOIN revisions r ON r.revision_id=x.revision_id WHERE x.checkpoint_id=? AND x.chapter_id=?",new String[]{record.getString("id"),c.getString("id")})){if(!row.moveToFirst()||!expected.equals(row.getString(0))||!expected.equals(StorageModels.sha256(row.getString(1))))throw new IOException("迁移备份哈希不一致："+record.getString("id"));}tuples.add("checkpoint|"+record.getString("id")+"|"+i+"|"+expected);}
 }

 private void integrity(SQLiteDatabase db)throws IOException{
  try(Cursor c=db.rawQuery("PRAGMA quick_check",null)){if(!c.moveToFirst()||!"ok".equalsIgnoreCase(c.getString(0)))throw new IOException("SQLite quick_check失败");}try(Cursor c=db.rawQuery("PRAGMA foreign_key_check",null)){if(c.moveToFirst())throw new IOException("SQLite外键检查失败");}try(Cursor c=db.rawQuery("SELECT 1 FROM books_storage b LEFT JOIN branches x ON x.branch_id=b.current_branch_id AND x.book_id=b.book_id LEFT JOIN branches y ON y.branch_id=b.canonical_branch_id AND y.book_id=b.book_id WHERE x.branch_id IS NULL OR y.branch_id IS NULL LIMIT 1",null)){if(c.moveToFirst())throw new IOException("作品当前分支或正史引用无效");}
 }

 private void transition(SQLiteDatabase db,StorageModels.MigrationPhase next,long now,String backupPath,String backupHash,String fullHash,String error,Integer checks){
  StorageModels.MigrationPhase current=phase(db);if(!current.canMoveTo(next))throw new IllegalStateException("迁移状态不能从 "+current+" 变为 "+next);ContentValues v=new ContentValues();v.put("state",next.name());v.put("updated_at",now);if(next==StorageModels.MigrationPhase.BACKUP_CREATED)v.put("started_at",now);if(next==StorageModels.MigrationPhase.SWITCHED_TO_SQLITE)v.put("switched_at",now);if(backupPath!=null)v.put("backup_path",backupPath);if(backupHash!=null)v.put("backup_sha256",backupHash);if(fullHash!=null)v.put("full_validation_hash",fullHash);if(error!=null)v.put("last_error",summary(error,2000));if(checks!=null)v.put("consecutive_write_checks",checks);
  if(next==StorageModels.MigrationPhase.BACKUP_CREATED||next==StorageModels.MigrationPhase.SWITCHED_TO_SQLITE)v.putNull("last_error");db.update("migration_meta",v,"migration_id=?",new String[]{ID});
 }

 private void rollbackDatabase(SQLiteDatabase db,Exception failure,long now){
  try{StorageModels.MigrationPhase current=phase(db);if(current==StorageModels.MigrationPhase.NOT_MIGRATED||current==StorageModels.MigrationPhase.BACKUP_CREATED||current==StorageModels.MigrationPhase.DUAL_WRITE_VALIDATING){db.beginTransaction();try{if(current!=StorageModels.MigrationPhase.NOT_MIGRATED)clearImported(db);ContentValues v=new ContentValues();v.put("state",StorageModels.MigrationPhase.FAILED_ROLLED_BACK.name());v.put("last_error",summary(failure.getMessage(),2000));v.put("updated_at",now);v.put("consecutive_write_checks",0);db.update("migration_meta",v,"migration_id=?",new String[]{ID});db.setTransactionSuccessful();}finally{db.endTransaction();}}}catch(Exception ignored){}
 }

 private void clearImported(SQLiteDatabase db){for(String table:new String[]{"generation_result_chunks","generation_results","gc_candidates","revision_external_refs","checkpoint_refs","checkpoints","branch_refs","revisions","chapters","branches","books_storage","request_runs"}){if(table.equals("revisions"))RevisionCleanup.clearUnreferencedGraph(db);else db.delete(table,null,null);}}
 private void setChecks(SQLiteDatabase db,int count,long now){ContentValues v=new ContentValues();v.put("consecutive_write_checks",count);v.put("updated_at",now);db.update("migration_meta",v,"migration_id=?",new String[]{ID});}
 private int checkCount(SQLiteDatabase db){try(Cursor c=db.query("migration_meta",new String[]{"consecutive_write_checks"},"migration_id=?",new String[]{ID},null,null,null)){return c.moveToFirst()?c.getInt(0):0;}}
 private void ensureMeta(SQLiteDatabase db,long now){ContentValues v=new ContentValues();v.put("migration_id",ID);v.put("state",StorageModels.MigrationPhase.NOT_MIGRATED.name());v.put("schema_version",MoyeDatabase.VERSION);v.put("updated_at",now);db.insertWithOnConflict("migration_meta",null,v,SQLiteDatabase.CONFLICT_IGNORE);}
 private StorageModels.MigrationPhase phase(SQLiteDatabase db){try(Cursor c=db.query("migration_meta",new String[]{"state"},"migration_id=?",new String[]{ID},null,null,null)){if(!c.moveToFirst())return StorageModels.MigrationPhase.NOT_MIGRATED;return StorageModels.MigrationPhase.valueOf(c.getString(0));}}
 private File backupFile(SQLiteDatabase db){String path=metaValue(db,"backup_path");return path==null?null:new File(path);}
 private String metaValue(SQLiteDatabase db,String column){try(Cursor c=db.query("migration_meta",new String[]{column},"migration_id=?",new String[]{ID},null,null,null)){return c.moveToFirst()&&!c.isNull(0)?c.getString(0):null;}}
 private static List<JSONObject> allBooks(JSONObject root)throws JSONException{List<JSONObject> out=new ArrayList<>();JSONArray books=root.getJSONArray("books");for(int i=0;i<books.length();i++)out.add(books.getJSONObject(i));JSONArray deleted=root.optJSONArray("deletedBooks");if(deleted!=null)for(int i=0;i<deleted.length();i++)out.add(deleted.getJSONObject(i).getJSONObject("book"));return out;}
 private static void ensureChapter(SQLiteDatabase db,String bookId,String chapterId,int ordinal,String title,long now){ContentValues v=new ContentValues();v.put("chapter_id",chapterId);v.put("book_id",bookId);v.put("initial_ordinal",ordinal);v.put("initial_title",title);v.put("created_at",now);db.insertWithOnConflict("chapters",null,v,SQLiteDatabase.CONFLICT_IGNORE);}
 private static void ensureRevision(SQLiteDatabase db,String revisionId,String chapterId,String content,String kind,long now){ContentValues v=new ContentValues();v.put("revision_id",revisionId);v.put("chapter_id",chapterId);v.put("content",content);v.put("content_hash",StorageModels.sha256(content));v.put("created_at",now);v.put("source_kind",kind);db.insertWithOnConflict("revisions",null,v,SQLiteDatabase.CONFLICT_IGNORE);}
 private static ContentValues refValues(String branchId,String chapterId,String revisionId,int ordinal,String title,String instruction,String metadata,long now){ContentValues v=new ContentValues();v.put("branch_id",branchId);v.put("chapter_id",chapterId);v.put("revision_id",revisionId);v.put("ordinal",ordinal);v.put("title",title);v.put("instruction",instruction);v.put("metadata_json",metadata);v.put("attached_at",now);return v;}
 private static String revisionId(String chapterId,String content){return "mig-"+UUID.nameUUIDFromBytes((chapterId+"\u0000"+StorageModels.sha256(content)).getBytes(StandardCharsets.UTF_8));}
 private static String chapterMetadata(JSONObject chapter)throws JSONException{JSONObject copy=StoryHistory.copy(chapter);for(String key:new String[]{"id","title","text","instruction"})copy.remove(key);return copy.toString();}
 private static String mapStatus(String old){if(old.equals("进行中")||old.equals("应用退出中断"))return "UNKNOWN";if(old.contains("返回")||old.contains("成功"))return "SUCCEEDED";if(old.contains("取消"))return "CANCELLED";return "FAILED";}
 private static void nullable(ContentValues v,String key,String value){if(value==null||value.isEmpty())v.putNull(key);else v.put(key,value);}
 private static String summary(String s,int max){if(s==null)return "";return s.length()<=max?s:s.substring(0,max);}
 private static boolean exists(SQLiteDatabase db,String sql,String[] args){try(Cursor c=db.rawQuery(sql,args)){return c.moveToFirst();}}
 private static String fileHash(File file)throws Exception{MessageDigest digest=MessageDigest.getInstance("SHA-256");try(InputStream in=new FileInputStream(file)){byte[] buffer=new byte[8192];int n;while((n=in.read(buffer))!=-1)digest.update(buffer,0,n);}StringBuilder out=new StringBuilder(64);for(byte b:digest.digest())out.append(String.format(Locale.ROOT,"%02x",b&255));return out.toString();}
}
