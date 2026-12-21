package cn.moye.app;

import org.json.*;
import java.util.*;

/** A read-only, chapter-anchored projection of author-confirmed observations.
 * Identity is kind + exact name; aliases and inferred facts are deliberately not merged.
 * A missing field preserves its earlier value. An explicit empty string clears it.
 */
final class StateProjection {
 static final String[] FIELDS={"details","location","status","knows","goal","relations","storyTime","payoff"};
 static final String[] OBSERVATION_FIELDS={"knows","relations"};
 private static final String[] GROUPS={"entities","events","threads","pending"};

 static JSONObject build(JSONObject book,int throughIndex)throws JSONException{
  JSONArray records=new JSONArray(),conflicts=new JSONArray(),omitted=new JSONArray();
  JSONObject state=book.optJSONObject("storyState");
  if(state==null)return result(records,conflicts,omitted);
  Map<Integer,String> fingerprints=new HashMap<>();
  LinkedHashMap<String,Entity> entities=new LinkedHashMap<>();
  for(String group:GROUPS){
   JSONArray rows=state.optJSONArray(group);if(rows==null)continue;
   for(int i=0;i<rows.length();i++){
    JSONObject row=rows.getJSONObject(i);String reason=reason(book,row,group,throughIndex,fingerprints);
    if(!reason.isEmpty()){omitted.put(new JSONObject().put("id","state:"+group+":"+row.optString("id")).put("reason",reason));continue;}
    String kind=row.getString("kind"),name=StoryState.name(row);int sourceIndex=row.getInt("sourceChapterIndex");
    if(kind.equals("event")){records.put(event(row));continue;}
    String key=kind+'\u001f'+name;Entity entity=entities.get(key);
    if(entity==null){entity=new Entity(kind,name);entities.put(key,entity);}
    entity.sourceIndex=Math.max(entity.sourceIndex,sourceIndex);
    for(String field:FIELDS)if(row.has(field))entity.observe(field,row.getString(field),sourceIndex,source(row));
   }
  }
  for(Entity entity:entities.values())records.put(entity.render(conflicts));
  return result(records,conflicts,omitted);
 }

 /** Names only: no previous facts, source quotes or future observations are sent to extraction. */
 static String nameReference(JSONObject book,int throughIndex,String body)throws JSONException{
  JSONArray records=build(book,throughIndex).getJSONArray("records");Set<String> names=new HashSet<>();StringBuilder out=new StringBuilder("[");int count=0;
  for(int i=0;i<records.length()&&count<60;i++){
   JSONObject record=records.getJSONObject(i);String kind=record.getString("kind"),name=record.getString("name"),key=kind+'\u001f'+name;
   if(name.isEmpty()||!body.contains(name)||names.contains(key))continue;
   String entry=new JSONObject().put("kind",kind).put("name",name).toString();
   if(out.length()+(count==0?0:1)+entry.length()+1>1200)continue;
   if(count>0)out.append(',');out.append(entry);names.add(key);count++;
  }
  return out.append(']').toString();
 }

 private static JSONObject result(JSONArray records,JSONArray conflicts,JSONArray omitted)throws JSONException{
  return new JSONObject().put("records",records).put("conflicts",conflicts).put("omitted",omitted);
 }

 /** Empty optional controls on a new observation mean unspecified, not a command to erase history. */
 static JSONObject manualInput(JSONObject previous,JSONObject controls)throws JSONException{
  JSONObject value=StoryState.content(controls);
  for(String field:FIELDS)if(!field.equals("details")&&value.has(field)&&value.getString(field).trim().isEmpty()){
   if(previous!=null&&previous.has(field))value.put(field,"");else value.remove(field);
  }
  return value;
 }
 /** Editing corrects that observation at its original chapter when the source still belongs to this branch. */
 static int manualSourceIndex(JSONObject book,JSONObject previous){
  int index=previous==null?-2:previous.optInt("sourceChapterIndex",-2);
  String sourceId=previous==null?"":previous.optString("sourceChapterId");
  if(index==-1&&sourceId.isEmpty())return -1;
  JSONArray chapters=book.optJSONArray("chapters");JSONObject source=chapters==null?null:chapters.optJSONObject(index);
  if(source!=null&&!sourceId.isEmpty()&&sourceId.equals(source.optString("id")))return index;
  return chapters==null?-1:chapters.length()-1;
 }
 static boolean isObservationField(String field){return field.equals("knows")||field.equals("relations");}

 /** The supplied book owns the active branch. Shared chapters before a fork stay valid. */
 private static String reason(JSONObject book,JSONObject row,String group,int throughIndex,Map<Integer,String> fingerprints)throws JSONException{
  if(group.equals("pending"))return "候选事实尚未采用";
  if(row.optBoolean("stale")){String staleReason=row.optString("staleReason");return staleReason.trim().isEmpty()?"源章修改后待重新核对":staleReason;}
  if(!Boolean.TRUE.equals(row.opt("confirmed")))return "事实尚未确认";
  String kind=row.optString("kind");
  if(!StoryState.KINDS.contains(kind)||!StoryState.group(kind).equals(group))return "事实类型与栏目不符";
  if(row.optString("id").isEmpty()||StoryState.name(row).trim().isEmpty())return "事实缺少标识或名称";
  for(String field:FIELDS)if(row.has(field)&&!(row.get(field) instanceof String))return "事实字段不是文本："+field;
  Object indexValue=row.opt("sourceChapterIndex");
  if(!(indexValue instanceof Number)||((Number)indexValue).doubleValue()!=((Number)indexValue).intValue())return "事实来源章号无效";
  int index=((Number)indexValue).intValue();
  if(index< -1)return "事实来源章号无效";
  if(index>throughIndex)return "来源章节晚于当前上下文位置";
  String sourceId=row.optString("sourceChapterId"),origin=row.optString("origin");
  if(!origin.equals("manual")&&!origin.equals("model"))return "事实来源类型无效";
  if(sourceId.isEmpty())return origin.equals("manual")&&index==-1&&row.optString("sourceFingerprint").isEmpty()?"":"缺少来源章节";
  JSONArray chapters=book.optJSONArray("chapters");JSONObject chapter=chapters==null?null:chapters.optJSONObject(index);
  if(chapter==null||!sourceId.equals(chapter.optString("id")))return "来源章节已删除或不在当前分支";
  String body=chapter.optString("text"),fingerprint=fingerprints.get(index);
  if(fingerprint==null){fingerprint=StoryState.fingerprint(body);fingerprints.put(index,fingerprint);}
  if(!fingerprint.equals(row.optString("sourceFingerprint")))return "来源章节正文已变化";
  String quote=row.optString("sourceQuote");
  if(origin.equals("model")&&(quote.trim().isEmpty()||!body.contains(quote)))return "证据引文不属于来源正文";
  return "";
 }

 private static JSONObject source(JSONObject row)throws JSONException{
  return new JSONObject().put("recordId",row.getString("id")).put("sourceChapterIndex",row.getInt("sourceChapterIndex"))
   .put("sourceChapterId",row.optString("sourceChapterId")).put("sourceQuote",row.optString("sourceQuote"));
 }

 private static JSONObject event(JSONObject row)throws JSONException{
  JSONObject fields=new JSONObject(),sources=new JSONObject(),observations=new JSONObject();
  for(String field:FIELDS)if(row.has(field)){fields.put(field,row.getString(field));sources.put(field,source(row));}
  for(String field:OBSERVATION_FIELDS){JSONArray history=new JSONArray();if(row.has(field)&&!row.getString(field).isEmpty())history.put(source(row).put("value",row.getString(field)));observations.put(field,history);}
  return new JSONObject().put("id","projection:event:"+row.getString("id")).put("kind","event").put("name",StoryState.name(row))
   .put("fields",fields).put("sources",sources).put("observations",observations).put("sourceChapterIndex",row.getInt("sourceChapterIndex"));
 }

 private static final class Observation {
  int index=-2;
  final LinkedHashMap<String,JSONObject> choices=new LinkedHashMap<>();
  void add(String value,int sourceIndex,JSONObject source)throws JSONException{
   if(sourceIndex<index)return;
   if(sourceIndex>index){index=sourceIndex;choices.clear();}
   JSONObject previous=choices.get(value);
   if(previous==null||source.getString("recordId").compareTo(previous.getString("recordId"))<0)choices.put(value,source);
  }
 }

 private static final class Entity {
  final String kind,name;int sourceIndex=-1;
  final Map<String,Observation> observations=new HashMap<>();
  final Map<String,TreeMap<Integer,Observation>> histories=new HashMap<>();
  Entity(String kind,String name){this.kind=kind;this.name=name;}
  void observe(String field,String value,int index,JSONObject source)throws JSONException{
   Observation observation=observations.get(field);
   if(observation==null){observation=new Observation();observations.put(field,observation);}
   observation.add(value,index,source);
   if(isObservationField(field)){
    TreeMap<Integer,Observation> history=histories.get(field);if(history==null){history=new TreeMap<>();histories.put(field,history);}
    Observation at=history.get(index);if(at==null){at=new Observation();history.put(index,at);}at.add(value,index,source);
   }
  }
  JSONObject render(JSONArray conflicts)throws JSONException{
   String id="projection:"+kind+":"+name;JSONObject fields=new JSONObject(),sources=new JSONObject(),history=new JSONObject();
   for(String field:FIELDS){
    Observation observation=observations.get(field);if(observation==null)continue;
    if(observation.choices.size()==1){Map.Entry<String,JSONObject> chosen=observation.choices.entrySet().iterator().next();fields.put(field,chosen.getKey());sources.put(field,chosen.getValue());}
    else if(!isObservationField(field))conflict(conflicts,id+":"+field,field,observation);
   }
   for(String field:OBSERVATION_FIELDS){
    JSONArray active=new JSONArray();TreeMap<Integer,Observation> timeline=histories.get(field);
    if(timeline!=null){
     int clearAt=-2;for(Observation at:timeline.values())if(at.choices.size()==1&&at.choices.containsKey(""))clearAt=at.index;
     for(Observation at:timeline.values())if(at.index>clearAt){
      if(at.choices.size()>1){conflict(conflicts,id+":"+field+":"+at.index,field,at);continue;}
      Map.Entry<String,JSONObject> chosen=at.choices.entrySet().iterator().next();
      active.put(new JSONObject(chosen.getValue().toString()).put("value",chosen.getKey()));
     }
    }
    history.put(field,active);
   }
   return new JSONObject().put("id",id).put("kind",kind).put("name",name).put("fields",fields).put("sources",sources).put("observations",history).put("sourceChapterIndex",sourceIndex);
  }
  void conflict(JSONArray conflicts,String id,String field,Observation observation)throws JSONException{
   JSONArray values=new JSONArray();
   for(Map.Entry<String,JSONObject> choice:observation.choices.entrySet())values.put(new JSONObject(choice.getValue().toString()).put("value",choice.getKey()));
   conflicts.put(new JSONObject().put("id",id).put("kind",kind).put("name",name).put("field",field)
    .put("sourceChapterIndex",observation.index).put("values",values));
  }
 }
}
