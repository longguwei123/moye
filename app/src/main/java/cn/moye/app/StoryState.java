package cn.moye.app;

import org.json.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/** Branch-owned facts. Model suggestions never become context until explicitly adopted. */
final class StoryState {
 static final String[] GROUPS={"entities","events","threads"};
 static final String[] FIELDS={"kind","name","title","details","location","status","knows","goal","relations","storyTime","payoff"};
 static final Set<String> KINDS=new HashSet<>(Arrays.asList("character","place","rule","item","event","thread"));
 static JSONObject empty()throws JSONException{return new JSONObject().put("version",1).put("entities",new JSONArray()).put("events",new JSONArray()).put("threads",new JSONArray()).put("pending",new JSONArray());}
 static void initialize(JSONObject book)throws JSONException{if(!book.has("storyState"))book.put("storyState",empty());validate(book);}
 static String group(String kind)throws JSONException{if(!KINDS.contains(kind))throw new JSONException("未知事实类型："+kind);return kind.equals("event")?"events":kind.equals("thread")?"threads":"entities";}
 static String name(JSONObject r){return r.optString("name",r.optString("title"));}
 static String kindLabel(String kind){switch(kind){case "character":return "人物";case "place":return "地点";case "rule":return "规则";case "item":return "物品";case "event":return "事件";case "thread":return "伏笔 / 未解线索";default:return kind;}}
 static String fingerprint(String text){try{byte[] bytes=MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));StringBuilder out=new StringBuilder();for(byte b:bytes)out.append(String.format(Locale.ROOT,"%02x",b&255));return out.toString();}catch(Exception e){throw new IllegalStateException(e);}}
 static JSONObject chapter(JSONObject book,int index)throws JSONException{return book.getJSONArray("chapters").getJSONObject(index);}
 static String string(JSONObject r,String key)throws JSONException{Object value=r.get(key);if(!(value instanceof String))throw new JSONException("事实字段必须是文本："+key);return (String)value;}
 static String nonempty(JSONObject r,String key)throws JSONException{String value=string(r,key);if(value.trim().isEmpty())throw new JSONException("事实字段不能为空："+key);return value;}
 static void validate(JSONObject book)throws JSONException{
  if(!book.has("storyState"))return;
  JSONObject state=book.getJSONObject("storyState");if(state.getInt("version")!=1)throw new JSONException("未知故事状态版本");
  Set<String> ids=new HashSet<>();
  for(String target:new String[]{"entities","events","threads","pending"}){
   JSONArray records=state.getJSONArray(target);
   for(int i=0;i<records.length();i++){
    JSONObject r=records.getJSONObject(i);if(!ids.add(nonempty(r,"id")))throw new JSONException("故事事实ID重复");
    String actual=group(nonempty(r,"kind"));if(!target.equals("pending")&&!actual.equals(target))throw new JSONException("故事事实类型与栏目不符");
    if(name(r).trim().isEmpty())throw new JSONException("事实名称不能为空");nonempty(r,"details");
    for(String key:FIELDS)if(r.has(key))string(r,key);
    for(String key:new String[]{"sourceChapterId","sourceQuote","sourceFingerprint","origin","updatedAt"})string(r,key);
    if(!(r.get("sourceChapterIndex") instanceof Number)||r.getInt("sourceChapterIndex")< -1)throw new JSONException("事实来源章号无效");
    if(!(r.get("confirmed") instanceof Boolean)||!(r.get("stale") instanceof Boolean))throw new JSONException("事实确认状态无效");
    if(target.equals("pending")&&r.getBoolean("confirmed"))throw new JSONException("候选事实不可直接设为已确认");
    if(!r.getString("origin").equals("manual")&&!r.getString("origin").equals("model"))throw new JSONException("事实来源类型无效");
    if(r.getBoolean("stale")&&r.getBoolean("confirmed"))throw new JSONException("失效事实不可继续确认");
    if(!r.getBoolean("stale")){String reason=validityReason(book,r);if(!reason.isEmpty())throw new JSONException("事实来源失效："+reason);}
   }
  }
 }
 /** Empty means valid source. Caller must additionally require confirmed and !stale. */
 static String validityReason(JSONObject book,JSONObject r){
  if(r.optBoolean("stale"))return r.optString("staleReason","源章修改后待重新核对");
  String source=r.optString("sourceChapterId"),origin=r.optString("origin");int index=r.optInt("sourceChapterIndex",-2);
  if(source.isEmpty())return origin.equals("manual")&&index==-1&&r.optString("sourceFingerprint").isEmpty()?"":"缺少来源章节";
  JSONArray chapters=book.optJSONArray("chapters");if(chapters==null)return "当前分支没有来源章节";
  JSONObject c=chapters.optJSONObject(index);if(c==null||!source.equals(c.optString("id")))return "来源章节已删除或不在当前分支";
  if(!c.has("text")&&c.has("revisionId"))return "";
  String body=c.optString("text");if(!fingerprint(body).equals(r.optString("sourceFingerprint")))return "来源章节正文已变化";
  if(origin.equals("model")&&(r.optString("sourceQuote").trim().isEmpty()||!body.contains(r.optString("sourceQuote"))))return "证据引文不属于来源正文";
  return "";
 }
 static JSONObject content(JSONObject input)throws JSONException{
  String kind=nonempty(input,"kind");group(kind);String label=name(input).trim();if(label.isEmpty())throw new JSONException("请输入名称");
  JSONObject out=new JSONObject().put("kind",kind).put("name",label).put("details",nonempty(input,"details"));
  for(String key:FIELDS)if(input.has(key)&&!key.equals("name")){String value=string(input,key);if(value.length()>20000)throw new JSONException("单项事实内容过长");out.put(key,value);}
  return out;
 }
 static void anchor(JSONObject book,JSONObject record,int index,String quote,String origin)throws JSONException{
  record.put("sourceChapterIndex",index).put("sourceQuote",quote).put("origin",origin);
  if(index<0)record.put("sourceChapterId","").put("sourceFingerprint","");
  else {JSONObject c=chapter(book,index);record.put("sourceChapterId",nonempty(c,"id")).put("sourceFingerprint",fingerprint(c.getString("text")));}
 }
 /** Adds a human-confirmed observation anchored to the current final chapter. */
 static String saveManual(JSONObject book,String existingId,JSONObject input)throws JSONException{
  initialize(book);JSONObject next=content(input);String target=group(next.getString("kind"));
  if(existingId!=null&&!existingId.isEmpty()){JSONObject previous=find(book,existingId);if(!group(previous.getString("kind")).equals(target))throw new JSONException("编辑时不可改变事实栏目");remove(book,existingId);}
  String key=existingId==null||existingId.isEmpty()?StoryHistory.id():existingId;
  next.put("id",key).put("confirmed",true).put("stale",false).put("updatedAt",StoryHistory.now());anchor(book,next,book.getJSONArray("chapters").length()-1,"","manual");
  book.getJSONObject("storyState").getJSONArray(target).put(next);validate(book);return key;
 }
 /** Parse every candidate before adding any, so a fabricated quote rejects the entire batch. */
 static int addCandidates(JSONObject book,int chapterIndex,String output)throws JSONException{
  initialize(book);JSONObject c=chapter(book,chapterIndex);String text=output.trim();
  if(text.startsWith("```")){int start=text.indexOf('\n'),end=text.lastIndexOf("```");if(start<0||end<=start)throw new JSONException("无法解析事实JSON");text=text.substring(start+1,end).trim();}
  JSONObject parsed=new JSONObject(text);JSONArray facts=parsed.getJSONArray("facts");if(facts.length()>60)throw new JSONException("一次最多提取60条事实，请缩小范围");
  JSONArray staged=new JSONArray();Set<String> signatures=new HashSet<>();JSONArray pending=book.getJSONObject("storyState").getJSONArray("pending");
  for(String g:new String[]{"entities","events","threads","pending"}){JSONArray existing=book.getJSONObject("storyState").getJSONArray(g);for(int i=0;i<existing.length();i++)if(!existing.getJSONObject(i).optBoolean("stale"))signatures.add(signature(existing.getJSONObject(i)));}
  for(int i=0;i<facts.length();i++){
   JSONObject fact=facts.getJSONObject(i);if(!c.getString("id").equals(nonempty(fact,"sourceChapterId")))throw new JSONException("第"+(i+1)+"条的源章ID不符，整批未保存");
   String quote=nonempty(fact,"sourceQuote");if(!c.getString("text").contains(quote))throw new JSONException("第"+(i+1)+"条证据不在原文中，整批未保存");
   JSONObject next=content(fact);anchor(book,next,chapterIndex,quote,"model");next.put("id",StoryHistory.id()).put("confirmed",false).put("stale",false).put("updatedAt",StoryHistory.now());
   if(signatures.add(signature(next)))staged.put(next);
  }
  for(int i=0;i<staged.length();i++)pending.put(staged.getJSONObject(i));validate(book);return staged.length();
 }
 static String signature(JSONObject r){StringBuilder s=new StringBuilder(r.optString("sourceChapterId"));for(String key:FIELDS)s.append('\u001f').append(r.optString(key));s.append('\u001f').append(r.optString("sourceQuote"));return s.toString();}
 static JSONObject find(JSONObject book,String id)throws JSONException{
  JSONObject state=book.getJSONObject("storyState");for(String g:new String[]{"entities","events","threads","pending"}){JSONArray rows=state.getJSONArray(g);for(int i=0;i<rows.length();i++)if(id.equals(rows.getJSONObject(i).optString("id")))return rows.getJSONObject(i);}throw new JSONException("事实记录已变化，请重新打开");
 }
 static void remove(JSONObject book,String id)throws JSONException{
  JSONObject state=book.getJSONObject("storyState");for(String g:new String[]{"entities","events","threads","pending"}){JSONArray rows=state.getJSONArray(g);for(int i=0;i<rows.length();i++)if(id.equals(rows.getJSONObject(i).optString("id"))){rows.remove(i);return;}}throw new JSONException("事实记录不存在");
 }
 static void adopt(JSONObject book,String id)throws JSONException{adoptMany(book,Collections.singletonList(id));}
 static void adoptMany(JSONObject book,List<String> ids)throws JSONException{
  initialize(book);JSONArray pending=book.getJSONObject("storyState").getJSONArray("pending");List<JSONObject> checked=new ArrayList<>();Set<String> seen=new HashSet<>();
  for(String id:ids){if(!seen.add(id))throw new JSONException("重复采用记录");JSONObject r=StoryHistory.record(pending,id);String reason=validityReason(book,r);if(!reason.isEmpty())throw new JSONException("不能采用："+reason);checked.add(StoryHistory.copy(r));}
  for(JSONObject r:checked){StoryHistory.remove(pending,r.getString("id"));r.put("confirmed",true).put("updatedAt",StoryHistory.now());book.getJSONObject("storyState").getJSONArray(group(r.getString("kind"))).put(r);}validate(book);
 }
 /** Called only on the new branch, after the old branch was snapshotted. */
 static void invalidateFrom(JSONObject book,int index)throws JSONException{
  if(!book.has("storyState"))return;JSONObject state=book.getJSONObject("storyState");
  for(String g:new String[]{"entities","events","threads","pending"}){JSONArray records=state.getJSONArray(g);for(int i=0;i<records.length();i++){
   JSONObject r=records.getJSONObject(i);if(r.optInt("sourceChapterIndex",-1)>=index||!validityReason(book,r).isEmpty())r.put("confirmed",false).put("stale",true).put("staleReason","第"+(index+1)+"章改动后失效，请按新正文重新提取或人工确认").put("updatedAt",StoryHistory.now());
  }}
 }
 static JSONObject confirmed(JSONObject book)throws JSONException{return confirmedThrough(book,Integer.MAX_VALUE);}
 static JSONObject confirmedThrough(JSONObject book,int maxIndex)throws JSONException{
  JSONObject result=new JSONObject(),state=book.optJSONObject("storyState");
  for(String g:GROUPS){JSONArray out=new JSONArray(),records=state==null?null:state.optJSONArray(g);if(records!=null)for(int i=0;i<records.length();i++){JSONObject r=records.getJSONObject(i);if(r.optBoolean("confirmed")&&!r.optBoolean("stale")&&r.optInt("sourceChapterIndex",-1)<=maxIndex&&validityReason(book,r).isEmpty())out.put(StoryHistory.copy(r));}result.put(g,out);}return result;
 }
 /** Latest observation per named entity/thread; event history remains complete. */
 static JSONObject current(JSONObject book)throws JSONException{
  JSONObject result=confirmed(book);for(String g:new String[]{"entities","threads"}){LinkedHashMap<String,JSONObject> latest=new LinkedHashMap<>();JSONArray rows=result.getJSONArray(g);for(int i=0;i<rows.length();i++){JSONObject r=rows.getJSONObject(i);String key=r.getString("kind")+"\u001f"+name(r);JSONObject prev=latest.get(key);if(prev==null||r.getInt("sourceChapterIndex")>=prev.getInt("sourceChapterIndex"))latest.put(key,r);}JSONArray out=new JSONArray();for(JSONObject r:latest.values())out.put(r);result.put(g,out);}return result;
 }
 static JSONObject counts(JSONObject book)throws JSONException{
  JSONObject out=new JSONObject(),confirmed=confirmed(book),state=book.optJSONObject("storyState");for(String g:GROUPS)out.put(g,confirmed.getJSONArray(g).length());int pending=0,stale=0;
  if(state!=null)for(String g:new String[]{"entities","events","threads","pending"}){JSONArray rows=state.getJSONArray(g);for(int i=0;i<rows.length();i++){JSONObject r=rows.getJSONObject(i);if(r.optBoolean("stale")||!validityReason(book,r).isEmpty())stale++;else if(g.equals("pending"))pending++;}}
  return out.put("pending",pending).put("stale",stale);
 }
 static String renderRecord(JSONObject r){StringBuilder s=new StringBuilder(kindLabel(r.optString("kind"))+" · "+name(r)+"\n"+r.optString("details"));String[] keys={"location","status","knows","goal","relations","storyTime","payoff"},labels={"位置","状态","知情范围","目标","关系","故事时间","预计回收"};for(int i=0;i<keys.length;i++)if(!r.optString(keys[i]).trim().isEmpty())s.append("\n").append(labels[i]).append("：").append(r.optString(keys[i]));s.append("\n\n来源：").append(r.optInt("sourceChapterIndex",-1)<0?"作者初始设定":"第"+(r.optInt("sourceChapterIndex")+1)+"章");if(!r.optString("sourceQuote").isEmpty())s.append("\n原文证据：").append(r.optString("sourceQuote"));s.append("\n记录时间：").append(r.optString("updatedAt"));if(r.optBoolean("stale"))s.append("\n待重核：").append(r.optString("staleReason"));else s.append("\n").append(r.optBoolean("confirmed")?"作者已确认":"候选待确认，不用于后续生成");return s.toString();}
 static String render(JSONObject book)throws JSONException{JSONObject state=book.optJSONObject("storyState");if(state==null)return "还没有故事事实";StringBuilder out=new StringBuilder();for(String g:new String[]{"entities","events","threads","pending"}){JSONArray rows=state.getJSONArray(g);for(int i=0;i<rows.length();i++)out.append(renderRecord(rows.getJSONObject(i))).append("\n\n────────\n\n");}return out.length()==0?"还没有故事事实":out.toString();}
}
