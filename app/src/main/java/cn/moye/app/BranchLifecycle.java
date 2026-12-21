package cn.moye.app;

import org.json.*;
import java.util.*;

/** Book-global branch metadata. Pruning archives a branch reversibly; it does not reclaim disk space. */
final class BranchLifecycle {
 static void initialize(JSONObject b)throws JSONException{
  JSONArray branches=b.getJSONArray("branches");
  for(int i=0;i<branches.length();i++){
   JSONObject branch=branches.getJSONObject(i);
   if(!branch.has("status"))branch.put("status","active");
  }
  if(!b.has("canonicalBranchId"))b.put("canonicalBranchId",b.getString("branchId"));
  validate(b);
 }
 /** Fully legacy history v3 is readable before migration; partial lifecycle metadata is rejected. */
 static void validate(JSONObject b)throws JSONException{
  JSONArray branches=b.getJSONArray("branches");boolean legacy=!b.has("canonicalBranchId");
  for(int i=0;i<branches.length();i++)if(branches.getJSONObject(i).has("status"))legacy=false;
  if(legacy)return;
  String current=b.getString("branchId"),canonical=b.getString("canonicalBranchId");
  if(current.isEmpty()||canonical.isEmpty())throw new JSONException("当前分支与正史分支不能为空");
  Set<String> ids=new HashSet<>();boolean foundCurrent=false,foundCanonical=false;
  for(int i=0;i<branches.length();i++){
   JSONObject branch=branches.getJSONObject(i);String id=branch.getString("id"),status=branch.getString("status");
   if(id.isEmpty()||!ids.add(id))throw new JSONException("分支ID无效或重复");
   if(!status.equals("active")&&!status.equals("pruned"))throw new JSONException("分支状态无效");
   if(id.equals(current)){foundCurrent=true;if(status.equals("pruned"))throw new JSONException("当前分支不能处于剪枝状态");}
   if(id.equals(canonical)){foundCanonical=true;if(status.equals("pruned"))throw new JSONException("正史分支不能处于剪枝状态");}
   for(String key:new String[]{"promotedAt","demotedAt","prunedAt","restoredAt"})if(branch.has(key)&&!(branch.get(key) instanceof String))throw new JSONException("分支时间字段无效");
  }
  if(!foundCurrent||!foundCanonical)throw new JSONException("当前分支或正史分支不存在");
 }
 static boolean isPruned(JSONObject branch){return branch.optString("status").equals("pruned");}
 static boolean isCanonical(JSONObject b,String id){return id.equals(b.optString("canonicalBranchId"));}
 static String label(JSONObject b,JSONObject branch){
  String id=branch.optString("id");return (id.equals(b.optString("branchId"))?"当前 · ":"")+(isCanonical(b,id)?"正史 · ":"")+(isPruned(branch)?"已剪枝 · ":"")+branch.optString("name","未命名分支");
 }
 static JSONObject requireActive(JSONObject b,String id)throws JSONException{
  JSONObject branch=StoryHistory.record(b.getJSONArray("branches"),id);
  if(isPruned(branch))throw new JSONException("此分支已剪枝，请先在“已剪枝分支”中恢复，再切换或恢复它的备份");
  if(branch.has("status")&&!branch.getString("status").equals("active"))throw new JSONException("分支状态无效");
  return branch;
 }
 static void requireRestorable(JSONObject b,JSONObject state)throws JSONException{
  String id=state.optString("branchId");JSONArray branches=b.getJSONArray("branches");
  for(int i=0;i<branches.length();i++){JSONObject branch=branches.getJSONObject(i);if(branch.optString("id").equals(id)&&isPruned(branch))throw new JSONException("备份所属分支已剪枝，请先在“已剪枝分支”中恢复该分支，再恢复备份");}
 }
 static void promote(JSONObject b,String id)throws JSONException{
  validate(b);JSONObject branch=requireActive(b,id);String previous=b.getString("canonicalBranchId");
  if(id.equals(previous))return;
  JSONObject prior=StoryHistory.record(b.getJSONArray("branches"),previous);
  StoryHistory.checkpoint(b,"更换正史前："+prior.optString("name")+" → "+branch.optString("name"));
  String time=StoryHistory.now();prior.put("demotedAt",time);branch.put("promotedAt",time);b.put("canonicalBranchId",id);
 }
 static void prune(JSONObject b,String id)throws JSONException{
  validate(b);JSONObject branch=requireActive(b,id);
  if(id.equals(b.optString("branchId")))throw new JSONException("不能剪枝当前分支，请先切换到其他分支");
  if(isCanonical(b,id))throw new JSONException("不能剪枝正史分支，请先指定另一条正史");
  StoryHistory.checkpoint(b,"剪枝前："+branch.optString("name"));branch.put("status","pruned").put("prunedAt",StoryHistory.now());
 }
 static void restorePruned(JSONObject b,String id)throws JSONException{
  validate(b);JSONObject branch=StoryHistory.record(b.getJSONArray("branches"),id);
  if(!isPruned(branch))throw new JSONException("该分支未被剪枝");
  StoryHistory.checkpoint(b,"恢复已剪枝分支前："+branch.optString("name"));branch.put("status","active").put("restoredAt",StoryHistory.now());
 }
}
