package cn.moye.app;
import org.json.*;
import java.util.*;

final class LibrarySchema {
 static void validate(JSONObject root)throws JSONException{
  if(root.getInt("schema")!=1)throw new JSONException("不支持的备份版本");
  RequestJournal.validate(root);
  GenerationResultData.validateBackup(root.optJSONArray("generationResults"));
  RequestAuditData.validate(root.optJSONArray("requestRuns"));
  for(String key:new String[]{"generationResults","requestRuns"})if(root.has(key)&&!(root.get(key) instanceof JSONArray))throw new JSONException("备份记录应为数组："+key);
  Set<String> ids=new HashSet<>();JSONArray books=root.getJSONArray("books");
  if(books.length()>1000)throw new JSONException("作品过多");
  for(int i=0;i<books.length();i++){JSONObject b=books.getJSONObject(i);book(b);if(!ids.add(b.getString("id")))throw new JSONException("作品ID重复");}
  if(root.has("deletedBooks")){JSONArray a=root.getJSONArray("deletedBooks");for(int i=0;i<a.length();i++){JSONObject r=a.getJSONObject(i);r.getString("deletedAt");book(r.getJSONObject("book"));}}
 }
 static void content(JSONObject b)throws JSONException{
  StoryState.validate(b);PlanTree.validate(b);Pacing.validateBook(b);Knowledge.validate(b);GuidedStory.validate(b);WritingStyle.validate(b);ProseRevision.validate(b);
  if(b.has("contextBudgetChars")&&(b.getInt("contextBudgetChars")<4000||b.getInt("contextBudgetChars")>60000))throw new JSONException("上下文预算超出范围");
  if(b.has("contextBudgetTokens")&&(b.getInt("contextBudgetTokens")<2000||b.getInt("contextBudgetTokens")>40000))throw new JSONException("材料Token预算超出范围");
  if(b.has("requestBudgetTokens")&&(b.getInt("requestBudgetTokens")<2000||b.getInt("requestBudgetTokens")>60000))throw new JSONException("完整请求Token预算超出范围");
  if(b.has("contextExcludedIds")){JSONArray ids=b.getJSONArray("contextExcludedIds");for(int i=0;i<ids.length();i++)ids.getString(i);}
  b.getString("id");b.getString("title");JSONArray cs=b.getJSONArray("chapters");
  for(int i=0;i<cs.length();i++){JSONObject c=cs.getJSONObject(i);c.getString("title");if(c.has("text"))c.getString("text");else c.getString("revisionId");if(c.has("versions"))versions(c.getJSONArray("versions"));}
  if(b.has("draft")){JSONObject d=b.getJSONObject("draft");d.getString("title");d.getString("text");int n=d.optInt("parts");if(n<0||n>2)throw new JSONException("草稿阶段无效");versions(d.getJSONArray("versions"));}
 }
 static void versions(JSONArray a)throws JSONException{
  for(int i=0;i<a.length();i++){JSONObject v=a.getJSONObject(i);if(v.has("snapshot")){JSONObject s=v.getJSONObject("snapshot");s.getString("text");Pacing.validate(s);if(s.has("versions"))throw new JSONException("草稿快照不可嵌套历史");}else v.getString("text");}
 }
 static void book(JSONObject b)throws JSONException{
  content(b);
  if(b.optInt("historyFormat")==3){
   Set<String> ids=new HashSet<>();JSONArray history=b.getJSONArray("backups");
   for(int i=0;i<history.length();i++){JSONObject r=history.getJSONObject(i);r.getString("time");r.getString("reason");if(!ids.add(r.getString("id")))throw new JSONException("备份ID重复");flat(b,r.getJSONObject("book"));}
   ids.clear();JSONArray branches=b.getJSONArray("branches");
   for(int i=0;i<branches.length();i++){JSONObject r=branches.getJSONObject(i);if(!ids.add(r.getString("id")))throw new JSONException("分支ID重复");flat(b,r.getJSONObject("state"));}
   if(!ids.contains(b.getString("branchId")))throw new JSONException("当前分支不存在");
  }else if(b.has("historyFormat"))throw new JSONException("未知历史格式");
  if(b.optInt("historyFormat")==3)BranchLifecycle.validate(b);
 }
 static void flat(JSONObject b,JSONObject s)throws JSONException{
  content(s);if(!s.getString("id").equals(b.getString("id")))throw new JSONException("快照作品ID不匹配");
  for(String key:StoryHistory.ARCHIVES)if(s.has(key))throw new JSONException("快照包含嵌套历史："+key);
 }
}
