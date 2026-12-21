package cn.moye.app;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import java.util.*;
import org.json.*;

/** Durable request lifecycle. UNKNOWN records are never retried without an explicit caller action. */
final class SqlRequestJournal {
 interface ProviderStatusQuery {String query(String providerRequestId)throws Exception;}
 static final class Run {
  final String id,retryOf,type,status,bookId,branchId,chapterId,promptSummary,materialSummary,errorSummary,model,outputExcerpt;
  final long createdAt;final Integer totalTokens;
  Run(Cursor c){id=c.getString(0);retryOf=c.isNull(1)?null:c.getString(1);type=c.getString(2);status=c.getString(3);bookId=c.isNull(4)?null:c.getString(4);branchId=c.isNull(5)?null:c.getString(5);chapterId=c.isNull(6)?null:c.getString(6);promptSummary=c.getString(7);materialSummary=c.getString(8);createdAt=c.getLong(9);totalTokens=c.isNull(10)?null:c.getInt(10);errorSummary=c.getString(11);model=c.getString(12);outputExcerpt=c.getString(13);}
 }
 private final MoyeDatabase helper;
 SqlRequestJournal(MoyeDatabase helper){this.helper=helper;}

 String start(String bookId,String branchId,String chapterId,String revisionId,String requestType,String model,String promptSummary,String materialSummary,Integer estimatedTokens,long now){
  return insertRun(null,bookId,branchId,chapterId,revisionId,requestType,model,promptSummary,materialSummary,estimatedTokens,now);
 }

 String startRetry(String oldId,String bookId,String branchId,String chapterId,String revisionId,String requestType,String model,String promptSummary,String materialSummary,Integer estimatedTokens,long now){
  SQLiteDatabase db=helper.getReadableDatabase();try(Cursor c=db.query("request_runs",new String[]{"status"},"request_id=?",new String[]{oldId},null,null,null)){if(!c.moveToFirst())throw new IllegalArgumentException("原请求记录不存在");StorageModels.RequestStatus prior=StorageModels.RequestStatus.valueOf(c.getString(0));if(prior!=StorageModels.RequestStatus.UNKNOWN&&prior!=StorageModels.RequestStatus.FAILED&&prior!=StorageModels.RequestStatus.CANCELLED&&prior!=StorageModels.RequestStatus.ABANDONED)throw new IllegalStateException("原请求状态不能重新发起");}
  return insertRun(oldId,bookId,branchId,chapterId,revisionId,requestType,model,promptSummary,materialSummary,estimatedTokens,now);
 }

 void finish(String id,StorageModels.RequestStatus target,String providerRequestId,String outputExcerpt,String errorSummary,Integer promptTokens,Integer completionTokens,Integer totalTokens,long now){
  if(target==StorageModels.RequestStatus.RUNNING||target==StorageModels.RequestStatus.ABANDONED)throw new IllegalArgumentException("无效完成状态");transition(id,target,providerRequestId,outputExcerpt,errorSummary,promptTokens,completionTokens,totalTokens,now);
 }

 int recoverRunningAsUnknown(long now){
  ContentValues v=new ContentValues();v.put("status",StorageModels.RequestStatus.UNKNOWN.name());v.put("error_summary","应用或连接中断；供应商可能已处理并计费，未自动重发。");v.put("updated_at",now);v.put("finished_at",now);return helper.getWritableDatabase().update("request_runs",v,"status=?",new String[]{StorageModels.RequestStatus.RUNNING.name()});
 }

 void abandon(String id,long now){transition(id,StorageModels.RequestStatus.ABANDONED,null,null,"用户已标记放弃；未自动重发。",null,null,null,now);}

 String manualRetry(String oldId,long now){
  SQLiteDatabase db=helper.getWritableDatabase();db.beginTransaction();try{
   ContentValues v=null;try(Cursor c=db.query("request_runs",new String[]{"book_id","branch_id","chapter_id","revision_id","request_type","model","prompt_summary","material_summary","estimated_tokens","status"},"request_id=?",new String[]{oldId},null,null,null)){if(!c.moveToFirst())throw new IllegalArgumentException("请求记录不存在");StorageModels.RequestStatus prior=StorageModels.RequestStatus.valueOf(c.getString(9));if(prior!=StorageModels.RequestStatus.UNKNOWN&&prior!=StorageModels.RequestStatus.FAILED&&prior!=StorageModels.RequestStatus.CANCELLED&&prior!=StorageModels.RequestStatus.ABANDONED)throw new IllegalStateException("此状态不能重新发起");v=new ContentValues();String id=StorageModels.id();v.put("request_id",id);v.put("retry_of_request_id",oldId);copyNullable(c,v,0,"book_id");copyNullable(c,v,1,"branch_id");copyNullable(c,v,2,"chapter_id");copyNullable(c,v,3,"revision_id");v.put("request_type",c.getString(4));v.put("model",c.getString(5));v.put("status",StorageModels.RequestStatus.RUNNING.name());v.put("prompt_summary",c.getString(6));v.put("material_summary",c.getString(7));if(!c.isNull(8))v.put("estimated_tokens",c.getInt(8));v.put("created_at",now);v.put("updated_at",now);v.put("dispatched_at",now);db.insertOrThrow("request_runs",null,v);db.setTransactionSuccessful();return id;}
  }finally{db.endTransaction();}
 }

 List<Run> list(int limit){
  int safe=Math.max(1,Math.min(500,limit));List<Run> out=new ArrayList<>();String[] cols={"request_id","retry_of_request_id","request_type","status","book_id","branch_id","chapter_id","prompt_summary","material_summary","created_at","total_tokens","error_summary","model","output_excerpt"};try(Cursor c=helper.getReadableDatabase().query("request_runs",cols,null,null,null,null,"created_at DESC",Integer.toString(safe))){while(c.moveToNext())out.add(new Run(c));}return out;
 }

 int deleteForBook(String bookId){ContentValues v=new ContentValues();v.putNull("book_id");v.putNull("branch_id");v.putNull("chapter_id");v.putNull("revision_id");v.put("prompt_summary","作品已永久删除，Prompt摘要已清除");v.put("material_summary","");v.put("output_excerpt","");v.put("error_summary","作品永久删除后保留状态、时间与usage审计元数据");return helper.getWritableDatabase().update("request_runs",v,"book_id=?",new String[]{bookId});}

 String queryProviderStatus(String id,ProviderStatusQuery query)throws Exception{
  String providerId=null;try(Cursor c=helper.getReadableDatabase().query("request_runs",new String[]{"provider_request_id"},"request_id=?",new String[]{id},null,null,null)){if(!c.moveToFirst())throw new IllegalArgumentException("请求记录不存在");if(!c.isNull(0))providerId=c.getString(0);}if(providerId==null||providerId.isEmpty())return "UNSUPPORTED";return query.query(providerId);
 }

 private void transition(String id,StorageModels.RequestStatus target,String providerId,String output,String error,Integer prompt,Integer completion,Integer total,long now){
  SQLiteDatabase db=helper.getWritableDatabase();db.beginTransaction();try{StorageModels.RequestStatus current;try(Cursor c=db.query("request_runs",new String[]{"status"},"request_id=?",new String[]{id},null,null,null)){if(!c.moveToFirst())throw new IllegalArgumentException("请求记录不存在");current=StorageModels.RequestStatus.valueOf(c.getString(0));}if(!current.canMoveTo(target))throw new IllegalStateException("请求状态不能从 "+current+" 变为 "+target);if(output!=null&&!output.isEmpty())GenerationResults.storeOutput(db,id,output,target==StorageModels.RequestStatus.SUCCEEDED,now);ContentValues v=new ContentValues();v.put("status",target.name());if(providerId!=null)v.put("provider_request_id",limit(providerId,500));if(output!=null)v.put("output_excerpt",limit(output,2000));if(error!=null)v.put("error_summary",limit(error,2000));if(prompt!=null)v.put("prompt_tokens",prompt);if(completion!=null)v.put("completion_tokens",completion);if(total!=null)v.put("total_tokens",total);v.put("finished_at",now);v.put("updated_at",now);if(db.update("request_runs",v,"request_id=? AND status=?",new String[]{id,current.name()})!=1)throw new IllegalStateException("请求状态已变化");db.setTransactionSuccessful();}finally{db.endTransaction();}
 }

 static JSONArray exportAll(SQLiteDatabase db)throws JSONException{
  JSONArray out=new JSONArray();try(Cursor c=db.query("request_runs",null,null,null,null,null,"created_at")){while(c.moveToNext()){JSONObject row=new JSONObject();for(int i=0;i<c.getColumnCount();i++)row.put(c.getColumnName(i),c.isNull(i)?JSONObject.NULL:c.getType(i)==Cursor.FIELD_TYPE_INTEGER?c.getLong(i):c.getString(i));out.put(row);}}return out;
 }
 static void restoreAll(SQLiteDatabase db,JSONArray rows)throws JSONException{
  RequestAuditData.validate(rows);if(rows==null)return;Set<String> columns=new HashSet<>(),ids=new HashSet<>();try(Cursor c=db.query("request_runs",null,"1=0",null,null,null,null)){Collections.addAll(columns,c.getColumnNames());}
  for(int i=0;i<rows.length();i++){JSONObject row=rows.getJSONObject(i);ContentValues v=new ContentValues();for(String key:columns)if(row.has(key)){Object value=row.get(key);if(value==JSONObject.NULL)v.putNull(key);else if(value instanceof Number)v.put(key,((Number)value).longValue());else if(value instanceof String)v.put(key,(String)value);else throw new JSONException("请求记录字段类型无效");}
   v.putNull("retry_of_request_id");v.put("status",RequestAuditData.restoredStatus(row.getString("status")));if(row.getString("status").equals("RUNNING"))v.put("error_summary","备份中的请求未完成，恢复为UNKNOWN，未自动重发。");db.insertWithOnConflict("request_runs",null,v,SQLiteDatabase.CONFLICT_IGNORE);ids.add(row.getString("request_id"));}
  for(int i=0;i<rows.length();i++){JSONObject row=rows.getJSONObject(i);String retry=row.optString("retry_of_request_id");if(ids.contains(retry)){ContentValues v=new ContentValues();v.put("retry_of_request_id",retry);db.update("request_runs",v,"request_id=?",new String[]{row.getString("request_id")});}}
 }
 private static String limit(String value,int max){if(value==null)return "";return value.length()<=max?value:value.substring(0,max);}
 private String insertRun(String retryOf,String bookId,String branchId,String chapterId,String revisionId,String requestType,String model,String promptSummary,String materialSummary,Integer estimatedTokens,long now){String id=StorageModels.id();ContentValues v=new ContentValues();v.put("request_id",id);if(retryOf!=null)v.put("retry_of_request_id",retryOf);putNullable(v,"book_id",bookId);putNullable(v,"branch_id",branchId);putNullable(v,"chapter_id",chapterId);putNullable(v,"revision_id",revisionId);v.put("request_type",requestType);v.put("model",model==null?"":model);v.put("status",StorageModels.RequestStatus.RUNNING.name());v.put("prompt_summary",limit(promptSummary,4000));v.put("material_summary",limit(materialSummary,4000));if(estimatedTokens!=null)v.put("estimated_tokens",estimatedTokens);v.put("created_at",now);v.put("dispatched_at",now);v.put("updated_at",now);helper.getWritableDatabase().insertOrThrow("request_runs",null,v);return id;}
 private static void putNullable(ContentValues v,String key,String value){if(value==null||value.isEmpty())v.putNull(key);else v.put(key,value);}
 private static void copyNullable(Cursor c,ContentValues v,int index,String key){if(c.isNull(index))v.putNull(key);else v.put(key,c.getString(index));}
}
