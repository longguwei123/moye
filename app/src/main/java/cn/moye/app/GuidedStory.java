package cn.moye.app;

import org.json.*;

/** Pure, bounded proposals. Mode never changes the underlying library. */
final class GuidedStory {
 static final String[] KEYS={"core","hero","obstacle","opening","firstThree","rules"};
 static final int[] LIMITS={60,70,70,70,120,90};
 enum Task { SkeletonFromIdea, BootstrapWorldAndCast, ChapterPrep, ChapterRevise, RollForwardOutline }
 static JSONObject state(JSONObject book)throws JSONException {
  if(!book.has("guided"))book.put("guided",new JSONObject());
  return book.getJSONObject("guided");
 }
 static JSONObject object(String raw)throws JSONException {
  String value=raw.trim();
  if(value.startsWith("```")){int first=value.indexOf('\n'),last=value.lastIndexOf("```");if(first<0||last<=first)throw new JSONException("结果格式不完整");value=value.substring(first+1,last).trim();}
  if(value.length()>24000)throw new JSONException("准备内容过长，请缩小到当前阶段");
  return new JSONObject(value);
 }
 static JSONObject skeleton(JSONObject input)throws JSONException {
  JSONObject result=new JSONObject();int total=0;
  for(int i=0;i<KEYS.length;i++){Object value=input.get(KEYS[i]);if(!(value instanceof String)||((String)value).trim().isEmpty()||((String)value).length()>LIMITS[i])throw new JSONException("故事骨架应为六段简短文字，字段："+KEYS[i]);result.put(KEYS[i],((String)value).trim());}
  for(String key:KEYS)total+=result.getString(key).length();
  if(total>420)throw new JSONException("一页纸骨架合计最多420字，请保留关键方向");
  if(input.length()!=KEYS.length)throw new JSONException("故事骨架仅允许六个字段");return result;
 }
 static void propose(JSONObject book,JSONObject proposal,String source)throws JSONException {
  JSONObject valid=skeleton(proposal);state(book).put("skeleton",valid).put("status","draft").put("source",source).put("updatedAt",StoryHistory.now());
 }
 static void confirm(JSONObject book)throws JSONException {
  JSONObject g=state(book);skeleton(g.getJSONObject("skeleton"));g.put("status","confirmed").put("updatedAt",StoryHistory.now());
 }
 static boolean confirmed(JSONObject book){JSONObject g=book.optJSONObject("guided");return g!=null&&g.optString("status").equals("confirmed");}
 static boolean assistantEntry(JSONObject book,String id){JSONObject g=book.optJSONObject("guided");JSONArray ids=g==null?null:g.optJSONArray("assistantKnowledgeIds");if(ids!=null)for(int i=0;i<ids.length();i++)if(id.equals(ids.optString(i)))return true;return false;}
 static String fingerprint(JSONObject book)throws JSONException {
  JSONObject state=new JSONObject();for(String key:new String[]{"id","branchId","writingStyle","intent","outline","plan","planTree","knowledge","storyState","draft","planStale"})if(book.has(key))state.put(key,book.get(key));
  JSONArray chapters=new JSONArray(),source=book.optJSONArray("chapters");if(source!=null)for(int i=0;i<source.length();i++){JSONObject c=source.getJSONObject(i);chapters.put(new JSONObject().put("id",c.optString("id")).put("title",c.optString("title")).put("body",StoryState.fingerprint(c.optString("text"))).put("colloquial",c.optString("colloquial")).put("instruction",c.optString("instruction")));}state.put("chapters",chapters);
  JSONObject guided=book.optJSONObject("guided");if(guided!=null)state.put("skeleton",guided.optJSONObject("skeleton"));
  return StoryState.fingerprint(canonical(state));
 }
 static String canonical(Object value)throws JSONException {
  if(value instanceof JSONObject){JSONObject o=(JSONObject)value;java.util.List<String> keys=new java.util.ArrayList<>();java.util.Iterator<String> it=o.keys();while(it.hasNext())keys.add(it.next());java.util.Collections.sort(keys);StringBuilder out=new StringBuilder("{");for(String key:keys)out.append(JSONObject.quote(key)).append(':').append(canonical(o.get(key))).append(',');return out.append('}').toString();}
  if(value instanceof JSONArray){JSONArray a=(JSONArray)value;StringBuilder out=new StringBuilder("[");for(int i=0;i<a.length();i++)out.append(canonical(a.get(i))).append(',');return out.append(']').toString();}
  return value instanceof String?JSONObject.quote((String)value):String.valueOf(value);
 }
 static String render(JSONObject skeleton){StringBuilder out=new StringBuilder();for(String key:KEYS){if(out.length()>0)out.append('\n');out.append(skeleton.optString(key));}return out.toString();}
 static void validate(JSONObject book)throws JSONException {
  if(!book.has("guided"))return;JSONObject g=book.getJSONObject("guided");
  if(g.has("skeleton"))skeleton(g.getJSONObject("skeleton"));
  if(g.has("status")&&!g.getString("status").equals("draft")&&!g.getString("status").equals("confirmed"))throw new JSONException("骨架确认状态无效");
  if(g.has("proposal")){
   JSONObject proposal=g.getJSONObject("proposal");if(proposal.toString().length()>96000)throw new JSONException("待采用提案过长");
   String type=proposal.getString("type");if(!type.equals("bootstrap")&&!type.equals("plans")&&!type.equals("revision"))throw new JSONException("准备任务类型无效");
   proposal.getJSONObject("data");if(!proposal.getString("base").matches("[a-f0-9]{64}"))throw new JSONException("准备任务缺少内容校验");
   int count=proposal.getInt("count");if(type.equals("plans")&&(count<1||count>3)||!type.equals("plans")&&count!=0)throw new JSONException("准备任务章数无效");
   proposal.getBoolean("future");proposal.getString("feedback");proposal.getString("createdAt");
  }
 }
 static JSONObject validateBootstrap(JSONObject book,JSONObject proposal)throws JSONException {
  if(!confirmed(book))throw new JSONException("请先确认一页纸骨架");
  if(book.optJSONObject("guided").optBoolean("bootstrapped"))throw new JSONException("故事基础已经准备好，请在专业模式修改");
  JSONObject candidate=StoryHistory.copy(book);JSONArray entries=proposal.getJSONArray("entries");
  if(entries.length()<1||entries.length()>8)throw new JSONException("只准备1至8项基础人物和世界规则");
  JSONArray ids=new JSONArray();
  for(int i=0;i<entries.length();i++)ids.put(Knowledge.upsert(candidate,"",entries.getJSONObject(i)));
  JSONArray nodes=proposal.getJSONArray("nodes");if(nodes.length()<2||nodes.length()>8)throw new JSONException("只准备少量分卷与剧情主线");
  for(int i=0;i<nodes.length();i++){JSONObject n=StoryHistory.copy(nodes.getJSONObject(i));if(!n.optString("kind").equals("volume")&&!n.optString("kind").equals("arc"))throw new JSONException("基础准备阶段不能生成全书章节细纲");if(n.toString().length()>2000)throw new JSONException("基础规划过长");n.put("origin","assistant").put("approval","confirmed");if(findNode(candidate,n.optString("id"))!=null)throw new JSONException("规划ID与现有内容冲突");}
  JSONArray all=new JSONArray(PlanTree.nodes(candidate).toString());
  for(int i=0;i<nodes.length();i++)all.put(StoryHistory.copy(nodes.getJSONObject(i)).put("origin","assistant").put("approval","confirmed"));
  candidate.put("planTree",all);PlanTree.validate(candidate);state(candidate).put("bootstrapped",true).put("assistantKnowledgeIds",ids);
  return candidate;
 }
 static void applyBootstrap(JSONObject book,JSONObject proposal)throws JSONException {
  JSONObject candidate=validateBootstrap(book,proposal);book.put("knowledge",candidate.getJSONObject("knowledge")).put("planTree",candidate.getJSONArray("planTree")).put("guided",candidate.getJSONObject("guided"));state(book).remove("proposal");
 }
 static JSONObject findNode(JSONObject book,String id){JSONArray nodes=PlanTree.nodes(book);for(int i=0;i<nodes.length();i++){JSONObject n=nodes.optJSONObject(i);if(n!=null&&n.optString("id").equals(id))return n;}return null;}
 static JSONArray validatePlans(JSONObject book,JSONObject proposal,int count)throws JSONException {
  return validatePlans(book,proposal,count,false);
 }
 static JSONObject planningBase(JSONObject book,boolean afterDraft)throws JSONException {
  JSONObject base=StoryHistory.copy(book);if(afterDraft){JSONObject draft=book.optJSONObject("draft");if(draft==null||draft.optString("text").trim().isEmpty())throw new JSONException("当前草稿已变化，请重新准备后续");base.getJSONArray("chapters").put(StoryHistory.copy(draft));}return base;
 }
 static JSONArray validatePlans(JSONObject book,JSONObject proposal,int count,boolean afterDraft)throws JSONException {
  if(count<1||count>3)throw new JSONException("每次只准备下一至三章");
  JSONArray nodes=proposal.getJSONArray("nodes");if(nodes.length()>32)throw new JSONException("本轮安排过多，请仅准备下一至三章");
  for(int i=0;i<nodes.length();i++)if(nodes.getJSONObject(i).toString().length()>2400)throw new JSONException("单项规划过长");
  return PlanTree.mergedUpcoming(planningBase(book,afterDraft),nodes,count);
 }
 static void applyPlans(JSONObject book,JSONObject proposal,int count)throws JSONException {
  applyPlans(book,proposal,count,false);
 }
 static void applyPlans(JSONObject book,JSONObject proposal,int count,boolean afterDraft)throws JSONException {
  JSONArray merged=validatePlans(book,proposal,count,afterDraft);int last=book.getJSONArray("chapters").length()+(afterDraft?1:0);
  // Source labels belong to formal nodes, so both modes see the same provenance.
  for(int i=0;i<merged.length();i++){JSONObject n=merged.getJSONObject(i);int number=n.optInt("chapterNumber");if(n.optString("kind").equals("chapter")&&number>last&&number<=last+count)n.put("origin","assistant").put("approval","confirmed");}
  boolean preserveCurrentStale=afterDraft&&book.optBoolean("planStale");
  book.put("planTree",merged).put("plan",PlanTree.render(proposal.getJSONArray("nodes"))).put("planStale",preserveCurrentStale);state(book).remove("proposal");
 }
 static boolean fillDraft(JSONObject book)throws JSONException {
  int next=book.getJSONArray("chapters").length()+1;JSONArray nodes=PlanTree.nodes(book);
  for(int i=0;i<nodes.length();i++){JSONObject n=nodes.getJSONObject(i);if(!n.optString("kind").equals("chapter")||n.optInt("chapterNumber")!=next)continue;
   String instruction=PlanTree.instruction(book,n.getString("id"));JSONObject d=book.optJSONObject("draft");
   if(d==null){d=new JSONObject().put("id",StoryHistory.id()).put("title",n.getString("title")).put("text","").put("parts",0).put("versions",new JSONArray());book.put("draft",d);}
   if(!d.optString("instruction").isEmpty())return true;
   d.put("instruction",instruction).put("planNodeId",n.getString("id"));if(d.optString("text").isEmpty()&&!d.optBoolean("titleLocked"))d.put("title",n.getString("title"));return true;
  }return false;
 }
 static void applyRevision(JSONObject book,String body,String feedback)throws JSONException {
  if(body.trim().isEmpty()||body.length()>30000)throw new JSONException("正文结果为空或过长，未覆盖原文");JSONObject d=book.getJSONObject("draft");StoryHistory.draftVersion(d,"采用本章意见前");d.put("text",body).put("feedback",feedback);state(book).put("futureReviewSuggested",true);state(book).remove("proposal");
 }
 private GuidedStory(){}
}
