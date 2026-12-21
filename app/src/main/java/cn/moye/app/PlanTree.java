package cn.moye.app;

import org.json.*;
import java.util.*;

/** Planned events are never treated as established story facts. */
final class PlanTree {
 static final String[] KINDS={"volume","arc","chapter","scene"};
 static String label(String kind){switch(kind){case "volume":return "分卷";case "arc":return "剧情弧";case "chapter":return "章节";default:return "场景";}}
 static JSONArray nodes(JSONObject book){JSONArray a=book.optJSONArray("planTree");return a==null?new JSONArray():a;}
 static int level(String kind){for(int i=0;i<KINDS.length;i++)if(KINDS[i].equals(kind))return i;return -1;}
 static void validate(JSONObject book)throws JSONException{
  if(!book.has("planTree"))return;
  JSONArray a=book.getJSONArray("planTree");if(a.length()>2000)throw new JSONException("规划节点超过2000项");
  Map<String,JSONObject> all=new HashMap<>();Set<Integer> chapterNumbers=new HashSet<>();
  for(int i=0;i<a.length();i++){
   JSONObject n=a.getJSONObject(i);String id=n.getString("id"),kind=n.getString("kind");
   Pacing.validate(n);if(n.has("pacing")&&!kind.equals("chapter")&&!kind.equals("scene"))throw new JSONException("节奏目标只用于章节或场景");
   if(id.trim().isEmpty()||all.put(id,n)!=null||level(kind)<0||n.getString("title").trim().isEmpty())throw new JSONException("规划节点名称、ID或类型无效");
   if(n.has("targetWords")&&!(n.get("targetWords") instanceof Integer))throw new JSONException("目标字数必须为整数");
    if(n.optInt("targetWords",0)<0||n.optInt("targetWords",0)>100000)throw new JSONException("目标字数需在0到100000之间");
    if(n.has("stale")&&!(n.get("stale") instanceof Boolean))throw new JSONException("规划核对状态必须为布尔值");
   if(kind.equals("chapter")&&(n.optInt("chapterNumber")<1||!chapterNumbers.add(n.optInt("chapterNumber"))))throw new JSONException("章节序号必须为不重复的正整数");
  }
  for(JSONObject n:all.values()){
   String parent=n.optString("parentId");int depth=level(n.getString("kind"));
   if(depth==0){if(!parent.isEmpty())throw new JSONException("分卷不能有父节点");}
   else {JSONObject p=all.get(parent);if(p==null||level(p.getString("kind"))!=depth-1)throw new JSONException("规划层级应为分卷 → 剧情弧 → 章节 → 场景");}
  }
 }
 static JSONObject find(JSONArray a,String id)throws JSONException{return StoryHistory.record(a,id);}
 static void upsert(JSONObject book,JSONObject node)throws JSONException{
  JSONArray a=nodes(book),next=new JSONArray();boolean replaced=false;
  for(int i=0;i<a.length();i++){JSONObject n=a.getJSONObject(i);if(n.getString("id").equals(node.getString("id"))){next.put(StoryHistory.copy(node));replaced=true;}else next.put(StoryHistory.copy(n));}
  if(!replaced)next.put(StoryHistory.copy(node));JSONObject candidate=StoryHistory.copy(book).put("planTree",next);validate(candidate);book.put("planTree",next);
 }
 static void remove(JSONObject book,String id)throws JSONException{
  JSONArray a=nodes(book);find(a,id);Set<String> removed=new HashSet<>();removed.add(id);
  for(int p=0;p<4;p++)for(int i=0;i<a.length();i++){JSONObject n=a.getJSONObject(i);if(removed.contains(n.optString("parentId")))removed.add(n.getString("id"));}
  JSONArray next=new JSONArray();for(int i=0;i<a.length();i++)if(!removed.contains(a.getJSONObject(i).getString("id")))next.put(a.getJSONObject(i));book.put("planTree",next);
 }
 static void invalidateFrom(JSONObject book,int index)throws JSONException{
  JSONArray a=nodes(book);Set<String> stale=new HashSet<>();
  for(int i=0;i<a.length();i++){JSONObject n=a.getJSONObject(i);if(n.optString("kind").equals("chapter")&&n.optInt("chapterNumber")>=index+1)stale.add(n.getString("id"));}
  for(int i=0;i<a.length();i++){JSONObject n=a.getJSONObject(i);if(stale.contains(n.optString("parentId")))stale.add(n.getString("id"));}
  // Parent goals also depend on the changed chapter; preserve unrelated earlier subtrees.
  for(int pass=0;pass<3;pass++)for(int i=0;i<a.length();i++){JSONObject n=a.getJSONObject(i);if(stale.contains(n.getString("id"))&&!n.optString("parentId").isEmpty())stale.add(n.optString("parentId"));}
  for(int i=0;i<a.length();i++){JSONObject n=a.getJSONObject(i);if(stale.contains(n.getString("id")))n.put("stale",true);}
 }
 static JSONArray parse(String raw)throws JSONException{
  String s=raw.trim();if(s.startsWith("```")){int start=s.indexOf('\n'),end=s.lastIndexOf("```");if(start<0||end<=start)throw new JSONException("规划JSON格式不完整");s=s.substring(start+1,end).trim();}
  JSONArray a=new JSONObject(s).getJSONArray("nodes");JSONObject b=new JSONObject().put("planTree",a);validate(b);
  for(int i=0;i<a.length();i++){JSONObject n=a.getJSONObject(i);n.put("stale",false).put("updatedAt",StoryHistory.now());}return a;
 }
 static String instruction(JSONObject book,String id)throws JSONException{
  JSONArray a=nodes(book);JSONObject c=find(a,id);if(!c.optString("kind").equals("chapter"))throw new JSONException("请选择章节规划");
  if(c.optBoolean("stale"))throw new JSONException("此规划已失效，请先核对或重新生成");
  String parent=c.optString("parentId");while(!parent.isEmpty()){JSONObject n=find(a,parent);if(n.optBoolean("stale"))throw new JSONException("所属分卷或剧情弧待核对，请先更新上级规划");parent=n.optString("parentId");}
  StringBuilder out=new StringBuilder();JSONObject chapterText=StoryHistory.copy(c);chapterText.remove("pacing");append(out,chapterText);
  for(int i=0;i<a.length();i++){JSONObject n=a.getJSONObject(i);if(id.equals(n.optString("parentId"))){if(n.optBoolean("stale"))throw new JSONException("该章仍有失效场景，请先核对");append(out,n);}}
  return out.toString();
 }
 static void validateUpcoming(JSONObject book,JSONArray nodes,int count)throws JSONException{
  if(count<1||count>2000)throw new JSONException("滚动规划章数无效");
  validate(new JSONObject().put("planTree",nodes));int first=book.getJSONArray("chapters").length()+1;Set<Integer> numbers=new HashSet<>();
  for(int i=0;i<nodes.length();i++){JSONObject c=nodes.getJSONObject(i);if(!c.optString("kind").equals("chapter"))continue;int number=c.getInt("chapterNumber");if(number<first||number>=first+count)throw new JSONException("生成章号必须从第"+first+"章连续规划"+count+"章");numbers.add(number);boolean scene=false;for(int j=0;j<nodes.length();j++)if(c.getString("id").equals(nodes.getJSONObject(j).optString("parentId")))scene=true;if(!scene)throw new JSONException("每章必须至少包含一个场景");}
  if(numbers.size()!=count)throw new JSONException("模型未返回完整的"+count+"章规划，旧规划保留");
 }
 /** Replace only the upcoming chapter window. The book and proposal remain untouched until validation succeeds. */
 static JSONArray mergedUpcoming(JSONObject book,JSONArray proposed,int count)throws JSONException{
  validate(book);validateUpcoming(book,proposed,count);
  int first=book.getJSONArray("chapters").length()+1;JSONArray existing=nodes(book);Set<String> removed=new HashSet<>();
  for(int i=0;i<proposed.length();i++)if(proposed.getJSONObject(i).optBoolean("stale"))throw new JSONException("新规划仍有待核对项目，不能采用");
  for(int i=0;i<existing.length();i++){
   JSONObject n=existing.getJSONObject(i);int number=n.optInt("chapterNumber");
   if(n.optString("kind").equals("chapter")&&number>=first&&number<first+count)removed.add(n.getString("id"));
  }
  for(int pass=0;pass<4;pass++)for(int i=0;i<existing.length();i++){JSONObject n=existing.getJSONObject(i);if(removed.contains(n.optString("parentId")))removed.add(n.getString("id"));}
  JSONArray merged=new JSONArray();Map<String,JSONObject> retained=new HashMap<>();Set<String> used=new HashSet<>(),reserved=new HashSet<>();
  for(int i=0;i<existing.length();i++){
   JSONObject n=existing.getJSONObject(i);String id=n.getString("id");if(removed.contains(id))continue;
   JSONObject copy=StoryHistory.copy(n);merged.put(copy);retained.put(id,copy);used.add(id);
  }
  reserved.addAll(used);for(int i=0;i<proposed.length();i++)reserved.add(proposed.getJSONObject(i).getString("id"));
  Map<String,String> remapped=new HashMap<>();
  // Process parents first even when the API returns nodes in arbitrary array order.
  for(int depth=0;depth<KINDS.length;depth++)for(int i=0;i<proposed.length();i++){
   JSONObject original=proposed.getJSONObject(i);if(level(original.getString("kind"))!=depth)continue;
   JSONObject next=StoryHistory.copy(original);String id=next.getString("id"),parent=next.optString("parentId");
   next.put("parentId",parent.isEmpty()?"":remapped.get(parent));
   JSONObject sameId=retained.get(id);
   // Model-generated short IDs alone are not proof that a volume or arc is the same one.
   if(depth<2&&sameId!=null&&sameAncestor(sameId,next)){remapped.put(id,id);continue;}
   String assigned=id;if(used.contains(assigned)){int suffix=2;do{assigned=id+"~"+suffix++;}while(reserved.contains(assigned));}
   remapped.put(id,assigned);used.add(assigned);reserved.add(assigned);
   next.put("id",assigned).put("stale",false);if(!next.has("updatedAt"))next.put("updatedAt",StoryHistory.now());merged.put(next);
  }
  validate(new JSONObject().put("planTree",merged));return merged;
 }
 static void mergeUpcoming(JSONObject book,JSONArray proposed,int count)throws JSONException{JSONArray merged=mergedUpcoming(book,proposed,count);book.put("planTree",merged);}
 static boolean sameAncestor(JSONObject old,JSONObject proposed)throws JSONException{
  if(old.optBoolean("stale")||proposed.optBoolean("stale"))return false;
  Set<String> keys=new HashSet<>();Iterator<String> it=old.keys();while(it.hasNext())keys.add(it.next());it=proposed.keys();while(it.hasNext())keys.add(it.next());
  keys.remove("id");keys.remove("stale");keys.remove("updatedAt");keys.remove("origin");keys.remove("approval");
  for(String key:keys)if(!Objects.equals(old.opt(key),proposed.opt(key)))return false;return true;
 }
 static void append(StringBuilder s,JSONObject n){
  s.append("\n【").append(label(n.optString("kind"))).append("】").append(n.optString("title"));
  if(n.optInt("chapterNumber")>0)s.append(" · 第").append(n.optInt("chapterNumber")).append("章");
  for(String[] f:new String[][]{{"goal","目标"},{"details","冲突与变化"},{"pov","视角"},{"place","时间地点"},{"hook","伏笔与章末钩子"},{"avoid","不能提前揭露"}})if(!n.optString(f[0]).isEmpty())s.append('\n').append(f[1]).append("：").append(n.optString(f[0]));
  if(n.optInt("targetWords")>0)s.append("\n目标字数：").append(n.optInt("targetWords"));try{s.append(Pacing.instructions(n));}catch(JSONException e){throw new IllegalArgumentException(e.getMessage(),e);}s.append('\n');
 }
 static String render(JSONArray a)throws JSONException{StringBuilder s=new StringBuilder("未来创作计划，不是已发生事实。\n");renderChildren(a,"",0,s);return s.toString();}
 static void renderChildren(JSONArray a,String parent,int depth,StringBuilder s)throws JSONException{
  if(depth>3)return;for(int i=0;i<a.length();i++){JSONObject n=a.getJSONObject(i);if(!n.optString("parentId").equals(parent))continue;s.append(n.optBoolean("stale")?"[待核对] ":"");append(s,n);renderChildren(a,n.getString("id"),depth+1,s);}
 }
}
