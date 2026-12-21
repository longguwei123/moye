package cn.moye.app;

import org.json.*;
import java.util.*;

/** Author-owned lore, separate from extracted observations and future plans. */
final class Knowledge {
 static final String[] KINDS={"character","static","dynamic"};
 static final String[] STATUSES={"unknown","active","injured","critical","retreat","missing","dead"};
 static final int MAX_ENTRIES=200,MAX_STATIC_CHARS=3500;
 private static final Set<String> COMMON=new HashSet<>(Arrays.asList("id","kind","name","details","enabled","stale","staleReason","sourceChapterId","sourceChapterIndex","sourceFingerprint","updatedAt"));
 private static final Set<String> CHARACTER=new HashSet<>(Arrays.asList("powerTier","powerRank","faction","relations","dynamicStatus","aliases","voice"));
 private static final Set<String> INPUT=new HashSet<>(Arrays.asList("kind","name","details","enabled","powerTier","powerRank","faction","relations","dynamicStatus","aliases","voice"));
 static JSONObject empty()throws JSONException{return new JSONObject().put("version",1).put("entries",new JSONArray());}
 static String kindLabel(String kind){switch(kind){case "character":return "人物卡";case "static":return "静态铁律";case "dynamic":return "动态设定";default:return kind;}}
 static String statusLabel(String status){switch(status){case "active":return "正常活动";case "injured":return "受伤";case "critical":return "重伤";case "retreat":return "闭关";case "missing":return "失踪";case "dead":return "死亡";default:return "尚未记录";}}
 static String text(JSONObject r,String key,int limit,boolean required)throws JSONException{
  Object value=r.get(key);if(!(value instanceof String))throw new JSONException("设定字段必须是文本："+key);String s=(String)value;
  if(required&&s.trim().isEmpty())throw new JSONException("设定字段不能为空："+key);if(s.length()>limit)throw new JSONException("设定字段过长："+key+"（最多"+limit+"字）");return s;
 }
 static int integer(JSONObject r,String key,int min,int max)throws JSONException{
  Object v=r.get(key);if(!(v instanceof Integer)&&!(v instanceof Long))throw new JSONException("设定字段必须是整数："+key);long n=((Number)v).longValue();if(n<min||n>max)throw new JSONException("设定数值超出范围："+key);return (int)n;
 }
 static void booleanField(JSONObject r,String key)throws JSONException{if(!(r.get(key) instanceof Boolean))throw new JSONException("设定开关必须是布尔值："+key);}
 static void fields(JSONObject value,Set<String> allowed)throws JSONException{Iterator<String> it=value.keys();while(it.hasNext()){String key=it.next();if(!allowed.contains(key))throw new JSONException("未知设定字段："+key);}}
 static void validate(JSONObject book)throws JSONException{
  if(!book.has("knowledge"))return;JSONObject library=book.getJSONObject("knowledge");fields(library,new HashSet<>(Arrays.asList("version","entries")));integer(library,"version",1,1);
  JSONArray rows=library.getJSONArray("entries");if(rows.length()>MAX_ENTRIES)throw new JSONException("专用设定库最多"+MAX_ENTRIES+"项，请整理停用的条目");Set<String> ids=new HashSet<>();Map<Integer,String> fingerprints=new HashMap<>();int staticChars=0;
  for(int i=0;i<rows.length();i++){
   JSONObject r=rows.getJSONObject(i);String kind=text(r,"kind",20,true);if(!Arrays.asList(KINDS).contains(kind))throw new JSONException("未知设定类型："+kind);
   Set<String> allowed=new HashSet<>(COMMON);if(kind.equals("character"))allowed.addAll(CHARACTER);fields(r,allowed);
   if(!ids.add(text(r,"id",100,true)))throw new JSONException("设定ID重复");text(r,"name",80,true);text(r,"details",1200,true);booleanField(r,"enabled");booleanField(r,"stale");text(r,"updatedAt",80,true);
   int source=integer(r,"sourceChapterIndex",-1,1000000);String chapter=text(r,"sourceChapterId",100,false),hash=text(r,"sourceFingerprint",64,false);
   if(source==-1&&(!chapter.isEmpty()||!hash.isEmpty())||source>=0&&(chapter.isEmpty()||!hash.matches("[a-f0-9]{64}")))throw new JSONException("设定来源格式无效");
   if(r.has("staleReason"))text(r,"staleReason",300,true);if(r.getBoolean("stale")&&!r.has("staleReason"))throw new JSONException("失效设定必须说明原因");
   if(kind.equals("static")){
    if(source!=-1||r.getBoolean("stale"))throw new JSONException("静态铁律须由作者确立，不可绑定剧情章节或自动失效");
    if(r.getBoolean("enabled"))staticChars+=contextContent(r).length()+kindLabel(kind).length()+r.getString("name").length()+8;
   }else if(!r.getBoolean("stale")&&!validityReason(book,r,fingerprints).isEmpty())throw new JSONException("设定来源失效："+validityReason(book,r,fingerprints));
   if(kind.equals("character")){
    for(String key:new String[]{"powerTier","faction"})if(r.has(key))text(r,key,80,false);if(r.has("relations"))text(r,"relations",400,false);
    if(r.has("voice"))text(r,"voice",400,false);
    if(r.has("powerRank"))integer(r,"powerRank",0,100);String status=text(r,"dynamicStatus",20,true);if(!Arrays.asList(STATUSES).contains(status))throw new JSONException("未知人物动态状态："+status);
    JSONArray aliases=r.getJSONArray("aliases");if(aliases.length()>8)throw new JSONException("每个人物最多8个别名");Set<String> names=new HashSet<>();names.add(r.getString("name").trim().toLowerCase(Locale.ROOT));
    for(int j=0;j<aliases.length();j++){Object value=aliases.get(j);if(!(value instanceof String)||((String)value).trim().isEmpty()||((String)value).length()>40)throw new JSONException("别名须为1至40字文本");if(!names.add(((String)value).trim().toLowerCase(Locale.ROOT)))throw new JSONException("人物名称或别名重复");}
   }
  }
  if(staticChars>MAX_STATIC_CHARS)throw new JSONException("已启用铁律合计超过"+MAX_STATIC_CHARS+"字，请精简或停用部分规则；铁律不会被预算静默截掉");
 }
 static String validityReason(JSONObject book,JSONObject r){return validityReason(book,r,new HashMap<>());}
 private static String validityReason(JSONObject book,JSONObject r,Map<Integer,String> fingerprints){
  if(r.optString("kind").equals("static"))return "";if(r.optBoolean("stale"))return r.optString("staleReason","来源章节改变，待重新核对");int index=r.optInt("sourceChapterIndex",-2);
  if(index==-1)return r.optString("sourceChapterId").isEmpty()&&r.optString("sourceFingerprint").isEmpty()?"":"初始设定来源格式无效";
  JSONArray chapters=book.optJSONArray("chapters");JSONObject chapter=chapters==null?null:chapters.optJSONObject(index);
  if(chapter==null||!chapter.optString("id").equals(r.optString("sourceChapterId")))return "来源章已删除或不在当前分支";
  if(!chapter.has("text")&&chapter.has("revisionId"))return "";
  String hash=fingerprints.get(index);if(hash==null){hash=StoryState.fingerprint(chapter.optString("text"));fingerprints.put(index,hash);}return hash.equals(r.optString("sourceFingerprint"))?"":"来源章正文已变化";
 }
 static JSONObject find(JSONObject book,String id)throws JSONException{JSONArray rows=book.getJSONObject("knowledge").getJSONArray("entries");for(int i=0;i<rows.length();i++)if(id.equals(rows.getJSONObject(i).optString("id")))return rows.getJSONObject(i);throw new JSONException("设定已变化，请重新打开");}
 static void publish(JSONObject book,JSONObject next)throws JSONException{JSONObject candidate=new JSONObject().put("chapters",book.getJSONArray("chapters")).put("knowledge",next);validate(candidate);book.put("knowledge",next);}
 /** An explicit manual save reaffirms a mutable entry at the current final chapter. */
 static String upsert(JSONObject book,String id,JSONObject input)throws JSONException{
  fields(input,INPUT);JSONObject next=book.has("knowledge")?StoryHistory.copy(book.getJSONObject("knowledge")):empty();JSONArray rows=next.getJSONArray("entries");JSONObject r=StoryHistory.copy(input);
  String kind=text(r,"kind",20,true);if(kind.equals("character")){if(!r.has("dynamicStatus"))r.put("dynamicStatus","unknown");if(!r.has("aliases"))r.put("aliases",new JSONArray());}
  String key=id==null||id.isEmpty()?StoryHistory.id():id;int existing=-1;
  if(id!=null&&!id.isEmpty()){JSONObject prior=find(book,id);if(!prior.getString("kind").equals(kind))throw new JSONException("编辑时不可改变设定类型");for(int i=0;i<rows.length();i++)if(id.equals(rows.getJSONObject(i).getString("id")))existing=i;}
  if(!r.has("enabled"))r.put("enabled",true);r.put("id",key).put("stale",false).put("updatedAt",StoryHistory.now());int source=kind.equals("static")?-1:book.getJSONArray("chapters").length()-1;r.put("sourceChapterIndex",source);
  if(source<0)r.put("sourceChapterId","").put("sourceFingerprint","");else {JSONObject c=book.getJSONArray("chapters").getJSONObject(source);r.put("sourceChapterId",c.getString("id")).put("sourceFingerprint",StoryState.fingerprint(c.getString("text")));}
  if(existing<0)rows.put(r);else rows.put(existing,r);publish(book,next);return key;
 }
 static void remove(JSONObject book,String id)throws JSONException{find(book,id);JSONObject next=StoryHistory.copy(book.getJSONObject("knowledge"));JSONArray rows=next.getJSONArray("entries");for(int i=0;i<rows.length();i++)if(id.equals(rows.getJSONObject(i).getString("id"))){rows.remove(i);break;}publish(book,next);}
 static void setEnabled(JSONObject book,String id,boolean enabled)throws JSONException{find(book,id);JSONObject next=StoryHistory.copy(book.getJSONObject("knowledge"));JSONArray rows=next.getJSONArray("entries");for(int i=0;i<rows.length();i++)if(id.equals(rows.getJSONObject(i).getString("id")))rows.getJSONObject(i).put("enabled",enabled).put("updatedAt",StoryHistory.now());publish(book,next);}
 static void invalidateFrom(JSONObject book,int index)throws JSONException{
  if(index<0)throw new JSONException("改写起点章号无效");JSONObject library=book.optJSONObject("knowledge");if(library==null)return;Map<Integer,String> fingerprints=new HashMap<>();JSONArray rows=library.getJSONArray("entries");for(int i=0;i<rows.length();i++){JSONObject r=rows.getJSONObject(i);if(!r.getString("kind").equals("static")&&(r.getInt("sourceChapterIndex")>=index||!validityReason(book,r,fingerprints).isEmpty()))r.put("stale",true).put("staleReason","第"+(index+1)+"章改写后待作者重新核对").put("updatedAt",StoryHistory.now());}
 }
 static String contextContent(JSONObject r){
  StringBuilder out=new StringBuilder(r.optString("name")+"："+r.optString("details"));if(r.optString("kind").equals("character")){
   JSONArray aliases=r.optJSONArray("aliases");if(aliases!=null&&aliases.length()>0){out.append("\n别名：");for(int i=0;i<aliases.length();i++){if(i>0)out.append("、");out.append(aliases.optString(i));}}
   String[] keys={"powerTier","faction","relations"},labels={"战力阶梯","所属阵营","阵营 / 人物关系"};for(int i=0;i<keys.length;i++)if(!r.optString(keys[i]).isEmpty())out.append('\n').append(labels[i]).append('：').append(r.optString(keys[i]));
   if(r.has("powerRank"))out.append("\n作者战力序位：").append(r.optInt("powerRank")).append(" / 100（仅本书内部比较）");out.append("\n动态状态：").append(statusLabel(r.optString("dynamicStatus")));
    if(!r.optString("voice").isEmpty())out.append("\n口吻（这个人物说话必须像这样，与其他人物明显不同）：").append(r.optString("voice"));
  }
  if(r.optString("kind").equals("static"))out.append("\n作者确立的静态铁律，情节必须遵守；若材料矛盾，先提示作者核对。");else out.append("\n作者确认来源：").append(r.optInt("sourceChapterIndex",-1)<0?"初始设定":"第"+(r.optInt("sourceChapterIndex")+1)+"章后");return out.toString();
 }
 static JSONArray contextItems(JSONObject book,String query)throws JSONException{
  JSONArray out=new JSONArray();JSONObject library=book.optJSONObject("knowledge");if(library==null)return out;JSONArray rows=library.getJSONArray("entries");String search=query==null?"":query.trim();Set<String> terms=ContextSearch.terms(search);Map<Integer,String> fingerprints=new HashMap<>();
  for(int i=0;i<rows.length();i++){
   JSONObject r=rows.getJSONObject(i);String kind=r.getString("kind"),content=contextContent(r),reason=!r.getBoolean("enabled")?"作者已停用":validityReason(book,r,fingerprints);boolean exact=!search.isEmpty()&&search.contains(r.getString("name"));JSONArray aliases=r.optJSONArray("aliases");if(aliases!=null)for(int j=0;j<aliases.length();j++)if(!search.isEmpty()&&search.contains(aliases.getString(j)))exact=true;
   if(reason.isEmpty()&&!kind.equals("static")&&!search.isEmpty()&&!exact&&ContextSearch.score(content,terms)==0)reason="与本次创作意图未发现词面关联";
   JSONObject item=new JSONObject().put("id","knowledge:"+r.getString("id")).put("label",kindLabel(kind)+" · "+r.getString("name")).put("content",content).put("required",kind.equals("static")&&r.getBoolean("enabled")).put("priority",kind.equals("static")?0:exact?4:6);
   if(!reason.isEmpty())item.put("reason",reason);out.put(item);
  }return out;
 }
 static String renderRecord(JSONObject book,JSONObject r){String reason=validityReason(book,r);return kindLabel(r.optString("kind"))+"\n"+contextContent(r)+"\n\n"+(r.optBoolean("enabled")?"已启用":"已停用")+(reason.isEmpty()?"":" · 待重核："+reason)+"\n修改时间："+r.optString("updatedAt")+"\n说明：作者设定与提取事实分别保存，不自动合并，也不证明剧情没有矛盾。";}
 static String render(JSONObject book)throws JSONException{JSONObject library=book.optJSONObject("knowledge");if(library==null)return "尚未添加专用设定";JSONArray rows=library.getJSONArray("entries");StringBuilder out=new StringBuilder();for(int i=0;i<rows.length();i++){if(i>0)out.append("\n\n────────\n\n");out.append(renderRecord(book,rows.getJSONObject(i)));}return out.length()==0?"尚未添加专用设定":out.toString();}
}
