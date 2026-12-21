package cn.moye.app;

import org.json.*;
import java.util.*;

/** Read-only preparation reminders, never a semantic or pacing quality score. */
final class WritingBrief {
 static String render(JSONObject book)throws JSONException{
  JSONArray chapters=book.getJSONArray("chapters");int next=chapters.length()+1;StringBuilder out=new StringBuilder("第"+next+"章 · 写前检查\n");
  appendPlan(book,next,out);
  JSONObject draft=book.optJSONObject("draft");if(draft!=null)out.append(draft.has("pacing")?Pacing.instructions(draft):"\n本章未设置节奏目标，可在写作页按需填写；未设置不影响正常写作。\n");
  JSONObject projection=StateProjection.build(book,chapters.length()-1);JSONArray conflicts=projection.getJSONArray("conflicts");
  out.append("\n状态字段冲突：").append(conflicts.length()).append(" 项\n");
  if(conflicts.length()>0){
   out.append("同一来源位置的字段值不一致，请回到故事事实核对，冲突值不会自动选择。\n");
   for(int i=0;i<Math.min(5,conflicts.length());i++){JSONObject c=conflicts.getJSONObject(i);out.append("• ").append(shortText(c.optString("name"),40)).append(" / ").append(fieldLabel(c.optString("field"))).append('\n');}
   if(conflicts.length()>5)out.append("另有 ").append(conflicts.length()-5).append(" 项，请在故事资料查看。\n");
  }else out.append("未发现当前投影规则识别的同章字段冲突。\n");
  JSONObject state=book.optJSONObject("storyState");JSONArray pending=state==null?null:state.optJSONArray("pending");
  out.append("未处理候选（含待重核）：").append(pending==null?0:pending.length()).append(" 条。候选不会作为已确认事实使用。\n");
  appendThreads(projection.getJSONArray("records"),out);
  int first=Math.max(0,chapters.length()-2),valid=0;List<String> missing=new ArrayList<>();
  for(int i=first;i<chapters.length();i++){if(ChapterMemory.validSummary(chapters.getJSONObject(i)).isEmpty())missing.add("第"+(i+1)+"章");else valid++;}
  out.append("\n最近两章摘要覆盖：").append(valid).append('/').append(chapters.length()-first).append("（按正文指纹核验）\n");
  if(chapters.length()==0)out.append("尚无已定稿章节。\n");
  else if(!missing.isEmpty())out.append(String.join("、",missing)).append("缺少有效摘要；可补充或重新核对，未生成摘要时仍会使用明确标注的原文节选。\n");
  out.append("\n本页仅检查字段完整性与已有记录，不对节奏质量或语义一致性作自动判断。");return out.toString();
 }
 private static void appendPlan(JSONObject book,int number,StringBuilder out)throws JSONException{
  PlanTree.validate(book);JSONArray nodes=PlanTree.nodes(book);JSONObject chapter=null;Map<String,JSONObject> byId=new HashMap<>();
  for(int i=0;i<nodes.length();i++){JSONObject node=nodes.getJSONObject(i);byId.put(node.getString("id"),node);if(node.optString("kind").equals("chapter")&&node.optInt("chapterNumber")==number)chapter=node;}
  if(chapter==null){out.append("\n尚未建立本章结构化规划。请补充本章目标、叙事视角、章末钩子和不能提前揭露的事项；不从自由文本推断这些字段已完成。\n");return;}
  out.append("\n章纲：").append(shortText(chapter.optString("title"),80)).append('\n');
  for(String[] field:new String[][]{{"goal","本章目标"},{"pov","叙事视角（POV）"},{"hook","章末钩子"},{"avoid","不能提前揭露 / 禁止事项"}}){
   out.append(field[1]).append("：");String value=chapter.optString(field[0]).trim();out.append(value.isEmpty()?"未填写":shortText(value,160)).append('\n');
  }
  out.append("若本章没有禁止事项，可明确填写“无”，避免与漏填混淆。\n");
  int stale=0;JSONObject ancestor=chapter;
  while(ancestor!=null){if(ancestor.optBoolean("stale")){stale++;out.append("待核对规划：").append(PlanTree.label(ancestor.optString("kind"))).append(" · ").append(shortText(ancestor.optString("title"),60)).append('\n');}String parent=ancestor.optString("parentId");ancestor=parent.isEmpty()?null:byId.get(parent);}
  if(stale==0)out.append("本章及上级规划：没有待核对标记。\n");
  int scenes=0,missing=0,staleScenes=0;List<String> labels=new ArrayList<>();
  for(int i=0;i<nodes.length();i++){
   JSONObject scene=nodes.getJSONObject(i);if(!chapter.getString("id").equals(scene.optString("parentId")))continue;scenes++;
   if(scene.optBoolean("stale"))staleScenes++;
   if(scene.optString("goal").trim().isEmpty()){missing++;if(labels.size()<8)labels.add(shortText(scene.optString("title"),50));}
  }
  out.append("场景检查：").append(scenes).append(" 场，").append(missing).append(" 场缺少目标，").append(staleScenes).append(" 场待核对。\n");
  if(scenes==0)out.append("尚未拆分场景，请确定每场戏需要推进的目标。\n");
  if(!labels.isEmpty())out.append("缺目标的场景：").append(String.join("、",labels)).append(missing>labels.size()?"等 "+missing+" 场":"").append('\n');
 }
 private static void appendThreads(JSONArray records,StringBuilder out)throws JSONException{
  List<JSONObject> visible=new ArrayList<>();
  for(int i=0;i<records.length();i++){JSONObject r=records.getJSONObject(i);if(!r.optString("kind").equals("thread"))continue;JSONObject fields=r.getJSONObject("fields");if(!fields.optString("status").trim().equals("已回收"))visible.add(r);}
  out.append("\n仍需关注的伏笔：").append(visible.size()).append(" 条（仅过滤明确标为“已回收”的记录）\n");
  for(int i=0;i<Math.min(8,visible.size());i++){
   JSONObject r=visible.get(i),fields=r.getJSONObject("fields");String status=fields.optString("status").trim(),payoff=fields.optString("payoff").trim();
   out.append("• ").append(shortText(r.optString("name"),40)).append(" · ").append(status.isEmpty()?"状态未明确或待核对":shortText(status,50));
   if(!payoff.isEmpty())out.append(" · 回收备注：").append(shortText(payoff,100));out.append('\n');
  }
  if(visible.size()>8)out.append("另有 ").append(visible.size()-8).append(" 条，请在伏笔资料查看。\n");
  if(!visible.isEmpty())out.append("回收备注按作者原文展示，不据时间字符串判断是否逾期。\n");
 }
 private static String fieldLabel(String key){String[] keys={"details","location","status","knows","goal","relations","storyTime","payoff"},labels={"事实描述","位置","状态","知情范围","目标","关系","故事时间","回收备注"};for(int i=0;i<keys.length;i++)if(keys[i].equals(key))return labels[i];return key;}
 private static String shortText(String value,int limit){if(value.length()<=limit)return value;int end=limit;if(end>0&&Character.isHighSurrogate(value.charAt(end-1))&&Character.isLowSurrogate(value.charAt(end)))end--;return value.substring(0,end)+"…";}
}
