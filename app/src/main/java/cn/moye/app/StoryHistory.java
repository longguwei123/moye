package cn.moye.app;

import org.json.*;
import java.util.*;
import java.text.SimpleDateFormat;

/** Pure data operations. Call on an isolated candidate and persist before publishing it. */
final class StoryHistory {
 static final Set<String> ARCHIVES=new HashSet<>(Arrays.asList("backups","branches","activeBranch","historyFormat","canonicalBranchId"));
 static String id(){return UUID.randomUUID().toString();}
 static String now(){return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS XXX",Locale.CHINA).format(new Date());}
 static JSONObject copy(JSONObject o)throws JSONException{return new JSONObject(o.toString());}
 static JSONArray array(JSONObject o,String key)throws JSONException{
  if(!o.has(key))o.put(key,new JSONArray());return o.getJSONArray(key);
 }
 static JSONObject snapshot(JSONObject b)throws JSONException{
  JSONObject s=new JSONObject();Iterator<String> keys=b.keys();
  while(keys.hasNext()){String k=keys.next();if(!ARCHIVES.contains(k))s.put(k,b.get(k));}
  return copy(s);
 }
 static void initialize(JSONObject b)throws JSONException{
  if(b.optInt("historyFormat")==3){BranchLifecycle.initialize(b);return;}
  // Flatten legacy archives, including snapshots which were reachable only inside older backups.
  JSONArray history=new JSONArray(),branches=new JSONArray();
  Deque<JSONObject> queue=new ArrayDeque<>();queue.add(b);
  Set<JSONObject> seen=Collections.newSetFromMap(new IdentityHashMap<JSONObject,Boolean>());
  Set<String> saved=new HashSet<>();int visits=0;
  while(!queue.isEmpty()){
   JSONObject node=queue.remove();if(!seen.add(node))continue;
   if(++visits>20000)throw new JSONException("旧版历史过多，已停止迁移并保留原文件");
   JSONArray old=node.optJSONArray("backups");
   if(old!=null)for(int i=0;i<old.length();i++){
    JSONObject record=old.getJSONObject(i),state=record.getJSONObject("book");
    JSONObject flat=snapshot(state);String signature=record.optString("time")+flat.toString();
    if(saved.add(signature))history.put(new JSONObject().put("id",id()).put("time",record.optString("time","旧版时间未记录")).put("reason",record.optString("reason","旧版备份")).put("book",flat));
    queue.add(state);
   }
   JSONArray oldBranches=node.optJSONArray("branches");
   if(oldBranches!=null)for(int i=0;i<oldBranches.length();i++){
    JSONObject br=oldBranches.getJSONObject(i),state=br.optJSONObject("baseSnapshot");
    if(state!=null){queue.add(state);JSONObject flat=snapshot(state);String sig="branch"+flat.toString();
     if(saved.add(sig))branches.put(new JSONObject().put("id",id()).put("name","旧版分支（需核对）").put("time",br.optString("createdAt","旧版时间未记录")).put("state",flat));
    }
   }
  }
  b.remove("activeBranch");b.put("backups",history);b.put("branches",branches);
  JSONArray cs=b.getJSONArray("chapters");for(int i=0;i<cs.length();i++){JSONObject c=cs.getJSONObject(i);if(!c.has("id"))c.put("id",id());}
  if(b.has("draft")){JSONArray versions=array(b.getJSONObject("draft"),"versions");for(int i=0;i<versions.length();i++){JSONObject v=versions.getJSONObject(i);if(!v.has("id"))v.put("id",id());}}
  b.put("branchId",id());b.put("branchName","主线");b.put("historyFormat",3);
  sync(b);BranchLifecycle.initialize(b);
 }
 static void migrateRoot(JSONObject root)throws JSONException{
  JSONArray books=root.getJSONArray("books");for(int i=0;i<books.length();i++)initialize(books.getJSONObject(i));
  JSONArray trash=array(root,"deletedBooks");for(int i=0;i<trash.length();i++){JSONObject r=trash.getJSONObject(i);if(!r.has("id"))r.put("id",id());initialize(r.getJSONObject("book"));}
 }
 static JSONObject record(JSONArray a,String id)throws JSONException{
  for(int i=0;i<a.length();i++){JSONObject r=a.getJSONObject(i);if(r.optString("id").equals(id))return r;}
  throw new JSONException("记录不存在，请重新打开列表");
 }
 static void remove(JSONArray a,String id)throws JSONException{
  for(int i=0;i<a.length();i++)if(a.getJSONObject(i).optString("id").equals(id)){a.remove(i);return;}
  throw new JSONException("记录不存在");
 }
 static void sync(JSONObject b)throws JSONException{
  if(!b.has("branchId"))return;JSONArray a=array(b,"branches");JSONObject br=null;
  for(int i=0;i<a.length();i++)if(a.getJSONObject(i).optString("id").equals(b.getString("branchId")))br=a.getJSONObject(i);
  if(br==null){br=new JSONObject().put("id",b.getString("branchId")).put("status","active");a.put(br);}
  if(BranchLifecycle.isPruned(br))throw new JSONException("不能向已剪枝分支写入内容，请先恢复该分支");
  br.put("name",b.optString("branchName","主线")).put("time",now()).put("state",snapshot(b));
 }
 static String checkpoint(JSONObject b,String reason)throws JSONException{
  initialize(b);String key=id();array(b,"backups").put(new JSONObject().put("id",key).put("time",now()).put("reason",reason).put("book",snapshot(b)));return key;
 }
 static void apply(JSONObject b,JSONObject state)throws JSONException{
  JSONObject clean=snapshot(state);if(!b.getString("id").equals(clean.getString("id")))throw new JSONException("备份不属于当前作品");
  BranchLifecycle.requireRestorable(b,clean);
  List<String> keys=new ArrayList<>();Iterator<String> it=b.keys();while(it.hasNext())keys.add(it.next());
  for(String k:keys)if(!ARCHIVES.contains(k))b.remove(k);
  it=clean.keys();while(it.hasNext()){String k=it.next();b.put(k,clean.get(k));}
  if(!b.has("branchId")){b.put("branchId",id());b.put("branchName","旧版恢复");}
 }
 static void restore(JSONObject b,String key)throws JSONException{
  JSONObject state=copy(record(array(b,"backups"),key).getJSONObject("book"));
  if(!b.getString("id").equals(state.getString("id")))throw new JSONException("备份不属于当前作品");
  BranchLifecycle.requireRestorable(b,state);
  checkpoint(b,"恢复备份前的当前版本");sync(b);apply(b,state);sync(b);
 }
 static void switchBranch(JSONObject b,String key)throws JSONException{
  BranchLifecycle.requireActive(b,key);
  if(key.equals(b.optString("branchId")))return;
  JSONObject state=copy(record(array(b,"branches"),key).getJSONObject("state"));
  checkpoint(b,"切换分支前的当前版本");sync(b);apply(b,state);b.put("branchId",key);sync(b);
 }
 static void draftVersion(JSONObject d,String reason)throws JSONException{
  JSONObject s=new JSONObject();Iterator<String> it=d.keys();while(it.hasNext()){String k=it.next();if(!k.equals("versions"))s.put(k,d.get(k));}
  array(d,"versions").put(new JSONObject().put("id",id()).put("time",now()).put("reason",reason).put("snapshot",copy(s)));
 }
 static void restoreDraft(JSONObject d,String key)throws JSONException{
  JSONObject old=record(array(d,"versions"),key);JSONObject state=old.optJSONObject("snapshot");
  if(state==null)state=new JSONObject().put("text",old.optString("text")).put("parts",old.optInt("parts"));
  state=copy(state);draftVersion(d,"恢复草稿前的当前版本");
  if(old.has("snapshot")){List<String> keys=new ArrayList<>();Iterator<String> it=d.keys();while(it.hasNext())keys.add(it.next());for(String k:keys)if(!k.equals("versions"))d.remove(k);}
  Iterator<String> it=state.keys();while(it.hasNext()){String k=it.next();d.put(k,state.get(k));}
 }
 static String editChapter(JSONObject b,int index,String title,String text,String instruction,boolean delete)throws JSONException{
  initialize(b);JSONArray cs=b.getJSONArray("chapters");JSONObject c=cs.getJSONObject(index);
  if(title.trim().isEmpty()||(!delete&&text.trim().isEmpty()))throw new JSONException("章节名和正文不能为空");
  boolean contentChanged=delete||!text.equals(c.getString("text"));
  if(!contentChanged&&title.equals(c.getString("title"))&&instruction.equals(c.optString("instruction")))return "没有变化";
  String key=checkpoint(b,(delete?"删除":"修改")+"第"+(index+1)+"章前");
  if(!contentChanged){c.put("title",title).put("instruction",instruction).put("editedAt",now());sync(b);return "已保存，标题或细纲修改未创建剧情分支";}
  String sourceId=b.getString("branchId");JSONObject before=snapshot(b);sync(b);
  JSONArray prefix=new JSONArray();for(int i=0;i<index;i++)prefix.put(copy(cs.getJSONObject(i)));
  if(!delete){JSONObject edited=copy(c);edited.put("title",title).put("text",text).put("instruction",instruction).put("editedAt",now());if(edited.has("summary"))edited.put("summaryStale",true);edited.remove("review");edited.remove("reviewedText");prefix.put(edited);}
  JSONObject impact=ImpactCheck.local(before,index,delete?"":text);
  impact.put("sourceBranchId",sourceId).put("backupId",key).put("status","待语义核对");
  b.put("chapters",prefix).put("branchId",id()).put("branchName","第"+(index+1)+"章"+(delete?"删除":"修改")+" · "+now());
  b.put("forkIndex",index).put("impact",impact).put("plan","").put("memory","");
  b.put("planStale",true).put("memoryStale",true).put("cardsStale",true).put("outlineStale",true);b.remove("draft");StoryState.invalidateFrom(b,index);Knowledge.invalidateFrom(b,index);PlanTree.invalidateFrom(b,index);sync(b);
  return "已创建独立分支。旧后续正文、草稿、细纲及记忆保存在原分支；新分支从当前有效正文继续。";
 }
 static void confirmDraft(JSONObject b)throws JSONException{
  JSONObject d=b.getJSONObject("draft");if(d.optString("text").trim().isEmpty())throw new JSONException("正文不能为空");
  checkpoint(b,"本章定稿前");JSONObject c=copy(d);c.put("id",id()).put("confirmedAt",now());
  array(b,"chapters").put(c);b.remove("draft");sync(b);
 }
 static String context(JSONObject b,boolean planning)throws JSONException{
  StringBuilder s=new StringBuilder("创作要求：\n"+b.optString("intent")+"\n当前分支："+b.optString("branchName"));
  if(!b.optBoolean("cardsStale"))s.append("\n已核对人物规则：\n").append(b.optString("cards"));
  if(!b.optBoolean("memoryStale"))s.append("\n已核对记忆：\n").append(b.optString("memory"));
  if(planning&&!b.optBoolean("outlineStale"))s.append("\n未来总纲：\n").append(b.optString("outline"));
  // Use all valid branch chapters; caller refuses over-budget input instead of silently losing the fork.
  JSONArray cs=b.getJSONArray("chapters");for(int i=0;i<cs.length();i++){JSONObject c=cs.getJSONObject(i);s.append("\n已确认第").append(i+1).append("章【").append(c.optString("title")).append("】\n").append(c.optString("text"));}
  return s.toString();
 }
 static String render(JSONObject b)throws JSONException{
  StringBuilder s=new StringBuilder("书名："+b.optString("title")+"\n分支："+b.optString("branchName")+"\n");
  for(String k:new String[]{"intent","outline","cards","plan","memory"})s.append("\n【").append(k).append("】\n").append(b.optString(k));
  JSONArray cs=b.getJSONArray("chapters");for(int i=0;i<cs.length();i++){JSONObject c=cs.getJSONObject(i);s.append("\n\n第").append(i+1).append("章：").append(c.optString("title")).append("\n细纲：").append(c.optString("instruction")).append("\n").append(c.optString("text")).append("\n审稿：").append(c.optString("review"));}
  if(b.has("storyState"))s.append("\n\n【故事状态资料】\n").append(StoryState.render(b));
  if(b.has("knowledge"))s.append("\n\n【设定与知识库】\n").append(Knowledge.render(b));
  if(b.has("planTree"))s.append("\n\n【分层规划】\n").append(PlanTree.render(b.getJSONArray("planTree")));
  if(b.has("draft"))s.append("\n\n【草稿及其历史】\n").append(b.getJSONObject("draft").toString(2));return s.toString();
 }
}
