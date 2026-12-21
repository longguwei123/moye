package cn.moye.app;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import org.json.*;
import java.util.*;

/** Durable creative outputs, separate from the deliberately short request audit log. */
final class GenerationResults {
 private final MoyeDatabase helper;
 GenerationResults(MoyeDatabase helper){this.helper=helper;}
 static void createSchema(SQLiteDatabase db){
  db.execSQL("CREATE TABLE generation_results (request_id TEXT PRIMARY KEY REFERENCES request_runs(request_id) ON DELETE CASCADE,book_id TEXT,branch_id TEXT,chapter_id TEXT,source_revision_id TEXT,source_hash TEXT NOT NULL DEFAULT '',base_fingerprint TEXT NOT NULL DEFAULT '',content_hash TEXT NOT NULL DEFAULT '',content_length INTEGER NOT NULL DEFAULT 0,complete INTEGER NOT NULL DEFAULT 0 CHECK(complete IN (0,1)),handled INTEGER NOT NULL DEFAULT 0 CHECK(handled IN (0,1)),created_at INTEGER NOT NULL)");
  db.execSQL("CREATE INDEX idx_generation_results_time ON generation_results(created_at DESC)");
  db.execSQL("CREATE INDEX idx_generation_results_book ON generation_results(book_id,created_at DESC)");
  db.execSQL("CREATE TABLE generation_result_chunks (request_id TEXT NOT NULL REFERENCES generation_results(request_id) ON DELETE CASCADE,part_index INTEGER NOT NULL,content TEXT NOT NULL,PRIMARY KEY(request_id,part_index))");
 }
 void prepare(String id,String bookId,String branchId,String chapterId,String revisionId,String sourceHash,String base,long now){
  SQLiteDatabase db=helper.getWritableDatabase();revisionId=null;if(branchId!=null&&chapterId!=null)try(Cursor source=db.rawQuery("SELECT r.revision_id FROM branch_refs x JOIN revisions r ON r.revision_id=x.revision_id WHERE x.branch_id=? AND x.chapter_id=? AND r.content_hash=?",new String[]{branchId,chapterId,sourceHash})){if(source.moveToFirst())revisionId=source.getString(0);}ContentValues values=new ContentValues();values.put("request_id",id);values.put("book_id",GenerationResultData.nullableSourceId(bookId));values.put("branch_id",GenerationResultData.nullableSourceId(branchId));values.put("chapter_id",GenerationResultData.nullableSourceId(chapterId));values.put("source_revision_id",revisionId);values.put("source_hash",sourceHash);values.put("base_fingerprint",base);values.put("created_at",now);db.insertOrThrow("generation_results",null,values);
  if(revisionId!=null&&!revisionId.isEmpty()){try(Cursor c=db.rawQuery("SELECT 1 FROM revisions WHERE revision_id=?",new String[]{revisionId})){if(c.moveToFirst()){ContentValues ref=new ContentValues();ref.put("owner_type","generation");ref.put("owner_id",id);ref.put("revision_id",revisionId);ref.put("created_at",now);db.insertWithOnConflict("revision_external_refs",null,ref,SQLiteDatabase.CONFLICT_IGNORE);}}}
 }
 static void storeOutput(SQLiteDatabase db,String id,String output,boolean complete,long now){
  if(output==null||output.isEmpty())return;List<String> parts=GenerationResultData.chunks(output);
  try(Cursor c=db.rawQuery("SELECT content_length FROM generation_results WHERE request_id=?",new String[]{id})){if(c.moveToFirst()&&c.getInt(0)>0)throw new IllegalStateException("完整结果已保存，不能覆盖");}
  db.execSQL("INSERT OR IGNORE INTO generation_results(request_id,book_id,branch_id,chapter_id,source_revision_id,created_at) SELECT request_id,book_id,branch_id,chapter_id,revision_id,created_at FROM request_runs WHERE request_id=?",new Object[]{id});
  ContentValues meta=new ContentValues();meta.put("content_hash",StorageModels.sha256(output));meta.put("content_length",output.length());meta.put("complete",complete?1:0);db.update("generation_results",meta,"request_id=?",new String[]{id});
  for(int i=0;i<parts.size();i++){ContentValues row=new ContentValues();row.put("request_id",id);row.put("part_index",i);row.put("content",parts.get(i));db.insertOrThrow("generation_result_chunks",null,row);}
 }
 List<JSONObject> list(String bookId,int limit)throws JSONException{return list(bookId,limit,0);}
 List<JSONObject> list(String bookId,int limit,int offset)throws JSONException{
  List<JSONObject> rows=new ArrayList<>();String filter="g.content_length>0"+(bookId==null||bookId.isEmpty()?"":" AND g.book_id=?");String[] args=bookId==null||bookId.isEmpty()?null:new String[]{bookId};
  try(Cursor c=helper.getReadableDatabase().rawQuery("SELECT g.*,r.request_type,r.model,r.status,r.total_tokens FROM generation_results g JOIN request_runs r ON r.request_id=g.request_id WHERE "+filter+" ORDER BY g.created_at DESC LIMIT "+Math.max(1,Math.min(limit,200))+" OFFSET "+Math.max(0,offset),args)){while(c.moveToNext())rows.add(row(c));}return rows;
 }
 JSONObject metadata(String id)throws JSONException{try(Cursor c=helper.getReadableDatabase().query("generation_results",null,"request_id=?",new String[]{id},null,null,null)){if(!c.moveToFirst())throw new IllegalStateException("结果不存在");return row(c);}}
 String content(String id)throws JSONException{return content(helper.getReadableDatabase(),metadata(id));}
 private static String content(SQLiteDatabase db,JSONObject metadata){List<String> parts=new ArrayList<>();int index=0;try(Cursor c=db.query("generation_result_chunks",new String[]{"part_index","content"},"request_id=?",new String[]{metadata.optString("request_id")},null,null,"part_index")){while(c.moveToNext()){if(c.getInt(0)!=index++)throw new IllegalStateException("结果分片缺失");parts.add(c.getString(1));}}return GenerationResultData.join(parts,metadata.optString("content_hash"),metadata.optInt("content_length"));}
 void markHandled(String id){ContentValues v=new ContentValues();v.put("handled",1);helper.getWritableDatabase().update("generation_results",v,"request_id=?",new String[]{id});}
 void delete(String id){SQLiteDatabase db=helper.getWritableDatabase();db.beginTransaction();try{db.delete("revision_external_refs","owner_type=? AND owner_id=?",new String[]{"generation",id});db.delete("generation_results","request_id=?",new String[]{id});db.setTransactionSuccessful();}finally{db.endTransaction();}}
 static JSONArray exportAll(SQLiteDatabase db)throws JSONException{
  JSONArray rows=new JSONArray();try(Cursor c=db.query("generation_results",null,"content_length>0",null,null,null,"created_at")){while(c.moveToNext()){JSONObject meta=row(c);try(Cursor run=db.query("request_runs",null,"request_id=?",new String[]{meta.getString("request_id")},null,null,null)){if(!run.moveToFirst())throw new IllegalStateException("结果缺少请求记录");rows.put(new JSONObject().put("metadata",meta).put("run",row(run)).put("content",content(db,meta)));}}}return rows;
 }
 static void restoreAll(SQLiteDatabase db,JSONArray entries)throws JSONException{
  GenerationResultData.validateBackup(entries);if(entries==null)return;
  Set<String> runCols=columns(db,"request_runs"),metaCols=columns(db,"generation_results");
  for(int i=0;i<entries.length();i++){JSONObject item=entries.getJSONObject(i),run=item.getJSONObject("run"),meta=item.getJSONObject("metadata");String id=meta.getString("request_id");
   try(Cursor existing=db.query("generation_results",null,"request_id=?",new String[]{id},null,null,null)){if(existing.moveToFirst()){if(!content(db,row(existing)).equals(item.getString("content")))throw new JSONException("已存在不同的生成结果");continue;}}
   ContentValues rv=values(run,runCols);rv.putNull("retry_of_request_id");db.insertWithOnConflict("request_runs",null,rv,SQLiteDatabase.CONFLICT_IGNORE);ContentValues mv=values(meta,metaCols);mv.put("content_length",0);db.insertOrThrow("generation_results",null,mv);storeOutput(db,id,item.getString("content"),meta.getInt("complete")==1,meta.getLong("created_at"));}
 }
 private static Set<String> columns(SQLiteDatabase db,String table){Set<String> names=new HashSet<>();try(Cursor c=db.query(table,null,"1=0",null,null,null,null)){Collections.addAll(names,c.getColumnNames());}return names;}
 private static ContentValues values(JSONObject o,Set<String> allowed)throws JSONException{ContentValues v=new ContentValues();for(String key:allowed)if(o.has(key)){Object value=o.get(key);if(value==JSONObject.NULL)v.putNull(key);else if(value instanceof Number)v.put(key,((Number)value).longValue());else if(value instanceof String)v.put(key,(String)value);else throw new JSONException("备份字段类型无效");}return v;}
 private static JSONObject row(Cursor c)throws JSONException{JSONObject o=new JSONObject();for(int i=0;i<c.getColumnCount();i++){if(c.isNull(i))o.put(c.getColumnName(i),JSONObject.NULL);else if(c.getType(i)==Cursor.FIELD_TYPE_INTEGER)o.put(c.getColumnName(i),c.getLong(i));else o.put(c.getColumnName(i),c.getString(i));}return o;}
}
