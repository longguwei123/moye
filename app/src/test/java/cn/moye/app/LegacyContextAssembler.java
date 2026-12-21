package cn.moye.app;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Read-only context selection. Archives and unconfirmed facts never enter the model input. */
final class LegacyContextAssembler {
 static final int DEFAULT_BUDGET=24000, MIN_BUDGET=4000, MAX_BUDGET=60000;
 private static final int EARLIER_CHAPTER_LIMIT=4;
 private static final String TOKEN_NOTE="Token 按字符粗略估算，并非模型供应商 tokenizer；实际计费以接口返回为准。";

 private static final class Item {
  String id,label,reason,content,summary="";
  boolean required,included;
  int priority,order,score;
  Item(String id,String label,String content,int priority,int order){
   this.id=id;this.label=label;this.content=content;this.priority=priority;this.order=order;
  }
  String section(){return "【"+label+"】\n"+content+"\n\n";}
 }

 /** query is used for lexical retrieval; the caller supplies its task separately. */
 static JSONObject build(JSONObject book,boolean planning,String query)throws JSONException{
  if(book==null)throw new JSONException("请先选择作品，再查看上下文。");
  int budget=Math.max(MIN_BUDGET,Math.min(MAX_BUDGET,book.optInt("contextBudgetChars",DEFAULT_BUDGET)));
  JSONArray chapters=array(book,"chapters");
  Set<String> excluded=new HashSet<>();JSONArray exclusions=array(book,"contextExcludedIds");
  for(int i=0;i<exclusions.length();i++)if(exclusions.opt(i) instanceof String)excluded.add(exclusions.optString(i));
  List<Item> items=new ArrayList<>();
  Item identity=add(items,"book:identity","作品与当前分支", "书名："+book.optString("title","未命名作品")+"\n当前分支："+book.optString("branchName","主线")
    +"\n已确认正文是已发生事实；大纲与场景是未来计划。人物和伏笔记录按来源章排序，较早记录不等于当前状态。",0);
  identity.required=true;
  Item intent=add(items,"material:intent","创作要求",book.optString("intent"),0);intent.required=true;
  material(items,book,"cards","已核对人物与世界规则",10);
  material(items,book,"memory","已核对前情记忆",30);
  material(items,book,"outline","全书大纲 · 未来计划",40);
  Item rolling=material(items,book,"plan","近期细纲 · 未来计划",45);
  if(planning)rolling.reason="规划模式不引用旧细纲，避免把旧计划当作新规划依据";
  addState(items,book);
  addPlans(items,book,chapters.length()+1,planning);

  String lookup=query==null?"":query.trim();
  if(lookup.isEmpty())lookup=book.optString("intent");
  Set<String> terms=LegacyContextSearch.terms(lookup);
  List<Item> earlier=new ArrayList<>();
  for(int i=0;i<chapters.length();i++){
   JSONObject c=chapters.optJSONObject(i);
   if(c==null){Item invalid=add(items,"chapter:invalid-"+i,"第 "+(i+1)+" 章","",80);invalid.reason="章节记录无效";continue;}
   String id=c.optString("id");if(id.isEmpty())id="index-"+i;
   Item item=add(items,"chapter:"+id,"已确认第 "+(i+1)+" 章 · "+c.optString("title"),c.optString("text"),70);
   item.order=i;
   if(i>=chapters.length()-2){item.required=true;item.priority=1;}
   else{
    item.score=LegacyContextSearch.score(c.optString("title")+"\n"+c.optString("text"),terms);
    item.summary=validSummary(c);
    earlier.add(item);
   }
  }
  // Deterministic lexical ranking: ties favor the more recent chapter.
  Collections.sort(earlier,(a,b)->a.score!=b.score?Integer.compare(b.score,a.score):Integer.compare(b.order,a.order));
  int selected=0;
  for(Item item:earlier){
   if(excluded.contains(item.id)){item.reason="作者在上下文设置中排除此条目";continue;}
   if(item.score==0){item.reason=terms.isEmpty()?"未提供可检索要求；仅自动保留最近两章":"与本次要求没有词法匹配；仅自动保留最近两章";continue;}
   if(selected>=EARLIER_CHAPTER_LIMIT){item.reason="词法检索排序在前 "+EARLIER_CHAPTER_LIMIT+" 章之外（匹配 "+item.score+" 项）";continue;}
   item.priority=70+selected++;item.reason=null;
  }

  int used=0;
  for(Item item:items){
   if(item.content.trim().isEmpty()&&item.reason==null)item.reason="内容为空";
   if(item.required&&!item.content.trim().isEmpty()){
    item.included=true;item.reason="必需信息，完整纳入"+(excluded.contains(item.id)?"；该条目不能排除":"");
    used+=item.section().length();
   }else if(excluded.contains(item.id)&&item.reason==null)item.reason="作者在上下文设置中排除此条目";
  }
  if(used>budget)throw new JSONException("创作要求与最近两章的完整内容需要 "+used+" 字符，超过当前上下文预算 "+budget
    +" 字符。未发送请求，未截断正文。请提高预算（最高 "+MAX_BUDGET+"），或调整创作要求和章节长度。");
  List<Item> candidates=new ArrayList<>();
  for(Item item:items)if(!item.required&&item.reason==null)candidates.add(item);
  Collections.sort(candidates,Comparator.comparingInt((Item item)->item.priority).thenComparingInt(item->item.order));
  for(Item item:candidates){
   int remaining=budget-used;
   if(item.section().length()<=remaining){
    item.included=true;item.reason=item.id.startsWith("chapter:")?"词法匹配 "+item.score+" 项，完整正文纳入":"内容有效且预算充足，完整纳入";
    used+=item.section().length();
   }else if(!item.summary.isEmpty()){
    String original=item.content;
    item.content="显式摘要（非正文全文，已校验对应当前章正文）：\n"+item.summary;
    if(item.section().length()<=remaining){item.included=true;item.reason="全文超出剩余预算，采用来源匹配的显式摘要；词法匹配 "+item.score+" 项";used+=item.section().length();}
    else{item.content=original;item.reason="全文及有效摘要均超过剩余预算 "+remaining+" 字符";}
   }else item.reason="完整内容超过剩余预算 "+remaining+" 字符；未截断，也没有来源匹配的显式摘要";
  }

  // Output follows material order and chapter chronology, independently of retrieval ranking.
  JSONArray manifest=new JSONArray();StringBuilder text=new StringBuilder();int omitted=0;
  for(Item item:items){
   if(item.included)text.append(item.section());else omitted++;
   String reason=item.reason==null?"未选入":item.reason;
   manifest.put(new JSONObject().put("id",item.id).put("label",item.label).put("reason",reason)
     .put("chars",item.section().length()).put("estimatedTokens",estimateTokens(item.section()))
     .put("included",item.included).put("required",item.required).put("content",item.content));
  }
  return new JSONObject().put("text",text.toString()).put("items",manifest).put("estimatedTokens",estimateTokens(text.toString()))
    .put("charBudget",budget).put("chars",text.length()).put("omittedCount",omitted).put("tokenEstimateNote",TOKEN_NOTE)
    .put("planning",planning).put("query",query==null?"":query);
 }

 private static Item add(List<Item> items,String id,String label,String content,int priority){
  Item item=new Item(id,label,content,priority,items.size());items.add(item);return item;
 }
 private static Item material(List<Item> items,JSONObject book,String key,String label,int priority){
  Item item=add(items,"material:"+key,label,book.optString(key),priority);
  if(book.optBoolean(key+"Stale"))item.reason="资料已因剧情修改失效，待重新核对";
  return item;
 }
 private static JSONArray array(JSONObject object,String key){JSONArray value=object.optJSONArray(key);return value==null?new JSONArray():value;}

 private static void addState(List<Item> items,JSONObject book)throws JSONException{
  JSONObject state=book.optJSONObject("storyState");if(state==null)return;
  String[] kinds={"entities","events","threads","pending"},labels={"人物与世界状态","已发生事件","伏笔与未解决线索","候选事实"};
  for(int kind=0;kind<kinds.length;kind++){
   JSONArray records=array(state,kinds[kind]);List<JSONObject> ordered=new ArrayList<>();
   for(int i=0;i<records.length();i++){
    if(records.optJSONObject(i)!=null)ordered.add(records.optJSONObject(i));
    else{Item invalid=add(items,"state:"+kinds[kind]+":invalid-"+i,labels[kind]+" · 无效记录","",20);invalid.reason="故事状态记录结构无效";}
   }
   Collections.sort(ordered,Comparator.comparingInt(record->record.optInt("sourceChapterIndex",-1)));
   Map<String,JSONObject> latest=new HashMap<>();
   for(JSONObject record:ordered)if(Boolean.TRUE.equals(record.opt("confirmed"))&&!record.optBoolean("stale")&&StoryState.validityReason(book,record).isEmpty())
    latest.put(record.optString("kind")+"\u001f"+record.optString("name",record.optString("title")),record);
   for(int i=0;i<ordered.size();i++){
    JSONObject record=ordered.get(i);String key=record.optString("id",Integer.toString(i));
    int chapter=record.optInt("sourceChapterIndex",-1);
    String title=record.optString("name",record.optString("title","未命名"));
    String source=chapter<0?"初始设定":"第 "+(chapter+1)+" 章时";
    boolean history=!kinds[kind].equals("events")&&latest.get(record.optString("kind")+"\u001f"+title)!=record;
    Item item=add(items,"state:"+kinds[kind]+":"+key,labels[kind]+" · "+title+" · "+source+(history?" · 历史观察":""),stateContent(record),history?60:20);
    if(record.optBoolean("stale"))item.reason="故事状态已失效，待重新核对";
    else if(kinds[kind].equals("pending")||!Boolean.TRUE.equals(record.opt("confirmed")))item.reason="候选尚未由作者确认，不可进入模型上下文";
    else{
     String invalid=StoryState.validityReason(book,record);
     if(!invalid.isEmpty())item.reason="故事状态来源无效："+invalid;
    }
   }
  }
 }
 private static String stateContent(JSONObject record){
  StringBuilder out=new StringBuilder();
  String[][] fields={{"kind","类型"},{"name","名称"},{"title","标题"},{"details","事实"},{"location","地点"},{"status","状态"},
    {"knows","知情范围"},{"goal","目标"},{"relations","关系"},{"storyTime","故事内时间"},{"payoff","预计回收"},{"sourceQuote","来源原句"}};
  for(String[] field:fields){Object value=record.opt(field[0]);if(value!=null&&value!=JSONObject.NULL&&!value.toString().trim().isEmpty())out.append(field[1]).append("：").append(value).append('\n');}
  return out.toString();
 }

 private static void addPlans(List<Item> items,JSONObject book,int nextChapter,boolean planning){
  JSONArray plans=array(book,"planTree");Map<String,JSONObject> byId=new HashMap<>();
  for(int i=0;i<plans.length();i++){JSONObject node=plans.optJSONObject(i);if(node!=null&&!node.optString("id").isEmpty())byId.put(node.optString("id"),node);}
  for(int i=0;i<plans.length();i++){
   JSONObject node=plans.optJSONObject(i);if(node==null)continue;
   String key=node.optString("id",Integer.toString(i));
   Item item=add(items,"plan:"+key,"未来规划 · "+planKind(node.optString("kind"))+" · "+node.optString("title"),planContent(node),50);
   if(planning){item.reason="规划模式不引用旧分层计划，避免自引用";continue;}
   String invalid=planValidity(node,byId,nextChapter);
   if(!invalid.isEmpty())item.reason=invalid;
  }
 }
 private static String planValidity(JSONObject node,Map<String,JSONObject> byId,int nextChapter){
  Set<String> visited=new HashSet<>();JSONObject cursor=node;int chapterNumber=0;
  while(cursor!=null){
   if(cursor.optBoolean("stale"))return "本项或上层规划已失效，待重新规划";
   String id=cursor.optString("id");if(!id.isEmpty()&&!visited.add(id))return "规划层级存在循环，未纳入";
   if(cursor.optString("kind").equals("chapter"))chapterNumber=cursor.optInt("chapterNumber");
   String parent=cursor.optString("parentId");
   if(parent.isEmpty())break;
   cursor=byId.get(parent);if(cursor==null)return "上层规划不存在，未纳入";
  }
  String kind=node.optString("kind");
  if(!kind.equals("volume")&&!kind.equals("arc")&&!kind.equals("chapter")&&!kind.equals("scene"))return "规划类型无法识别";
  if(kind.equals("chapter")||kind.equals("scene")){
   if(chapterNumber<=0)return "规划尚未指定章节序号";
   if(chapterNumber!=nextChapter)return "本项属于第 "+chapterNumber+" 章；当前准备第 "+nextChapter+" 章";
  }
  return "";
 }
 private static String planKind(String kind){
  if(kind.equals("volume"))return "卷";if(kind.equals("arc"))return "剧情弧";if(kind.equals("chapter"))return "章节";if(kind.equals("scene"))return "场景";return kind;
 }
 private static String planContent(JSONObject node){
  StringBuilder out=new StringBuilder("以下是未来计划，尚未发生。\n");
  String[][] fields={{"title","标题"},{"goal","目标"},{"details","内容"},{"pov","视角"},{"place","地点"},{"hook","章末钩子"},{"avoid","禁止提前发生"},{"targetWords","目标字数"}};
  for(String[] field:fields){Object value=node.opt(field[0]);if(value!=null&&value!=JSONObject.NULL&&!value.toString().trim().isEmpty())out.append(field[1]).append("：").append(value).append('\n');}
  return out.toString();
 }
 private static String validSummary(JSONObject chapter){
  String summary=chapter.optString("summary");
  if(summary.trim().isEmpty()||chapter.optBoolean("summaryStale"))return "";
  String fingerprint=chapter.optString("summarySourceFingerprint",chapter.optString("summaryFingerprint"));
  return !fingerprint.isEmpty()&&fingerprint.equals(StoryState.fingerprint(chapter.optString("text")))?summary:"";
 }
 /** One token per CJK/non-ASCII code point, one per four ASCII chars: estimate only. */
 static int estimateTokens(String text){
  int ascii=0,other=0;for(int i=0;i<text.length();){int c=text.codePointAt(i);i+=Character.charCount(c);if(c<=127)ascii++;else other++;}
  return other+(ascii+3)/4;
 }
 static String render(JSONObject report){
  StringBuilder out=new StringBuilder("本次上下文 "+report.optInt("chars")+" / "+report.optInt("charBudget")+" 字符 · 估算 "+report.optInt("estimatedTokens")+" Token\n")
    .append(TOKEN_NOTE).append("\n此预算仅含下方上下文；发送时还包括角色指令和具体任务。\n")
    .append("纳入/跳过清单（跳过 ").append(report.optInt("omittedCount")).append(" 项）\n\n");
  JSONArray manifest=array(report,"items");
  for(int i=0;i<manifest.length();i++){
   JSONObject item=manifest.optJSONObject(i);if(item==null)continue;
   out.append(item.optBoolean("included")?"✓ 纳入 · ":"○ 跳过 · ").append(item.optString("label"))
     .append("\n").append(item.optString("reason")).append("\n")
     .append(item.optInt("chars")).append(" 字符 · 约 ").append(item.optInt("estimatedTokens")).append(" Token\n\n");
  }
  return out.append("———————— 模型上下文全文 ————————\n\n").append(report.optString("text")).toString();
 }
}

