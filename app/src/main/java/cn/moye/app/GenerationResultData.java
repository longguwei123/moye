package cn.moye.app;

import org.json.*;
import java.util.*;

/** Full outputs are chunked below CursorWindow limits; UTF-16 pairs are never split. */
final class GenerationResultData {
 static final int CHUNK=16000,MAX_CONTENT=4*1024*1024;
 static List<String> chunks(String content){
  if(content==null||content.length()>MAX_CONTENT)throw new IllegalArgumentException("生成结果超过安全大小");
  List<String> parts=new ArrayList<>();for(int start=0;start<content.length();){int end=Math.min(content.length(),start+CHUNK);if(end<content.length()&&Character.isHighSurrogate(content.charAt(end-1))&&Character.isLowSurrogate(content.charAt(end)))end--;parts.add(content.substring(start,end));start=end;}return parts;
 }
 static String join(List<String> parts,String hash,int length){
  StringBuilder text=new StringBuilder();for(String part:parts){if(part==null||part.length()>CHUNK||text.length()+part.length()>MAX_CONTENT)throw new IllegalStateException("生成结果分片损坏");text.append(part);}
  String content=text.toString();if(content.length()!=length||!StorageModels.sha256(content).equals(hash))throw new IllegalStateException("生成结果校验失败，原记录保留");return content;
 }
 static boolean sameSource(JSONObject metadata,JSONObject book){
  if(book==null||!metadata.optString("book_id").equals(book.optString("id"))||!metadata.optString("branch_id").equals(book.optString("branchId")))return false;
  String id=metadata.optString("chapter_id");JSONObject source=book.optJSONObject("draft");if(source==null||!id.equals(source.optString("id"))){source=null;JSONArray chapters=book.optJSONArray("chapters");if(chapters!=null)for(int i=0;i<chapters.length();i++){JSONObject c=chapters.optJSONObject(i);if(c!=null&&id.equals(c.optString("id"))){source=c;break;}}}
  return source!=null&&metadata.optString("source_hash").equals(StorageModels.sha256(source.optString("text")));
 }
 static void validateBackup(JSONArray entries)throws JSONException{
  if(entries==null)return;if(entries.length()>10000)throw new JSONException("生成结果记录过多");Set<String> ids=new HashSet<>();
  for(int i=0;i<entries.length();i++){JSONObject item=entries.getJSONObject(i),meta=item.getJSONObject("metadata"),run=item.getJSONObject("run");String id=meta.getString("request_id"),body=item.getString("content");if(id.isEmpty()||!ids.add(id)||!id.equals(run.getString("request_id")))throw new JSONException("生成结果标识无效或重复");
   if(body.length()>MAX_CONTENT||meta.getInt("content_length")!=body.length()||!meta.getString("content_hash").equals(StorageModels.sha256(body)))throw new JSONException("生成结果正文校验失败");
   if(meta.getInt("complete")<0||meta.getInt("complete")>1||meta.getInt("handled")<0||meta.getInt("handled")>1)throw new JSONException("生成结果状态无效");
   meta.getLong("created_at");meta.getString("source_hash");meta.getString("base_fingerprint");
   String status=run.getString("status");if(status.equals("RUNNING"))throw new JSONException("结果备份不能含进行中请求");try{StorageModels.RequestStatus.valueOf(status);}catch(IllegalArgumentException e){throw new JSONException("请求状态无效");}
   run.getString("request_type");run.getString("prompt_summary");run.getLong("created_at");run.getLong("updated_at");
   for(String key:new String[]{"book_id","branch_id","chapter_id"})if(!Objects.equals(sourceId(meta,key),sourceId(run,key)))throw new JSONException("结果与请求的来源不一致");
   if(item.has("sourceRevision")){JSONObject source=item.getJSONObject("sourceRevision");String text=source.getString("content");if(text.length()>MAX_CONTENT||!source.getString("content_hash").equals(StorageModels.sha256(text))||!source.getString("revision_id").equals(meta.optString("source_revision_id"))||!source.getString("chapter_id").equals(meta.optString("chapter_id")))throw new JSONException("结果来源Revision校验失败");source.getLong("created_at");}
  }
 }
 static String nullableSourceId(String value){return value==null||value.isEmpty()?null:value;}
 private static String sourceId(JSONObject value,String key)throws JSONException{Object id=value.opt(key);if(id==null||id==JSONObject.NULL)return null;if(!(id instanceof String))throw new JSONException("结果来源标识类型无效");return nullableSourceId((String)id);}
 private GenerationResultData(){}
}
