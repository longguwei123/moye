package cn.moye.app;

import org.json.*;

/** Request diagnostics exclude credentials and cannot enter story context. */
final class RequestJournal {
 static String start(JSONObject root,String bookId,String branchId,String role,String model,String system,String input)throws JSONException{
  JSONArray runs=StoryHistory.array(root,"aiRuns");String id=StoryHistory.id();
  while(runs.length()>=30)runs.remove(0);
  runs.put(new JSONObject().put("id",id).put("time",StoryHistory.now()).put("bookId",bookId).put("branchId",branchId).put("role",role).put("model",model).put("system",system).put("input",input).put("estimatedTokens",ContextAssembler.estimateTokens(system+input)).put("status","进行中"));return id;
 }
 static void finish(JSONObject root,String id,String status,String output,String error,JSONObject usage)throws JSONException{
  JSONObject r=StoryHistory.record(StoryHistory.array(root,"aiRuns"),id);r.put("status",status).put("finishedAt",StoryHistory.now()).put("output",output).put("error",error);
  if(usage!=null){r.put("usage",StoryHistory.copy(usage));JSONObject charge=RequestComposer.usageCost(r.optJSONObject("budget"),usage);if(charge!=null)r.put("usageCostReference",charge);}
 }
 static void interrupted(JSONObject root)throws JSONException{
  JSONArray runs=root.optJSONArray("aiRuns");if(runs==null)return;for(int i=0;i<runs.length();i++){JSONObject r=runs.getJSONObject(i);if(r.optString("status").equals("进行中"))r.put("status","应用退出中断").put("error","未自动重发请求，原输入可查看；供应商可能已处理并计费。");}
 }
 static void removeBook(JSONObject root,String bookId)throws JSONException{
  JSONArray runs=root.optJSONArray("aiRuns");if(runs==null)return;for(int i=runs.length()-1;i>=0;i--)if(bookId.equals(runs.getJSONObject(i).optString("bookId")))runs.remove(i);
 }
 static void validate(JSONObject root)throws JSONException{
  if(!root.has("aiRuns"))return;JSONArray runs=root.getJSONArray("aiRuns");if(runs.length()>30)throw new JSONException("请求记录最多30条");
  for(int i=0;i<runs.length();i++){JSONObject r=runs.getJSONObject(i);for(String key:new String[]{"id","bookId","branchId","time","role","model","system","input","status"})r.getString(key);if(r.has("key")||r.has("url"))throw new JSONException("请求记录不能包含接口密钥或地址");}
 }
}
