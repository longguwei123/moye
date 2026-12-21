package cn.moye.app;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class PlanTreeTest {
 JSONObject node(String id,String parent,String kind,String title)throws Exception{return new JSONObject().put("id",id).put("parentId",parent).put("kind",kind).put("title",title);}
 JSONObject fixture()throws Exception{
  JSONArray plans=new JSONArray().put(node("v","","volume","入城")).put(node("a","v","arc","追查")).put(node("c","a","chapter","线索").put("chapterNumber",2).put("goal","找到钥匙")).put(node("s","c","scene","码头").put("hook","钥匙上的缺口"));
  JSONObject b=new JSONObject().put("id","b").put("title","测试").put("planTree",plans).put("chapters",new JSONArray().put(new JSONObject().put("id","old").put("title","旧章").put("text","陈默进入北港。")));
  StoryHistory.initialize(b);return b;
 }
 @Test public void validHierarchyProducesChapterWithScenes()throws Exception{JSONObject b=fixture();PlanTree.validate(b);String text=PlanTree.instruction(b,"c");assertTrue(text.contains("找到钥匙"));assertTrue(text.contains("钥匙上的缺口"));}
 @Test public void invalidHierarchyAndDuplicateChapterNumberRejected()throws Exception{
  JSONObject b=fixture();JSONObject before=StoryHistory.copy(b);try{PlanTree.upsert(b,node("bad","v","scene","跨级"));fail();}catch(JSONException expected){}assertEquals(before.toString(),b.toString());
  try{PlanTree.upsert(b,node("other","a","chapter","重复").put("chapterNumber",2));fail();}catch(JSONException expected){}
 }
 @Test public void deletionRemovesOnlySelectedSubtree()throws Exception{JSONObject b=fixture();PlanTree.remove(b,"c");assertEquals(2,PlanTree.nodes(b).length());PlanTree.validate(b);}
 @Test public void forkInvalidatesPlansWithoutDamagingOldBranch()throws Exception{
  JSONObject b=fixture();String old=b.getString("branchId");StoryHistory.sync(b);StoryHistory.editChapter(b,0,"新章","陈默留在村里。","留村",false);String current=b.getString("branchId");
  assertTrue(PlanTree.find(PlanTree.nodes(b),"c").getBoolean("stale"));assertTrue(PlanTree.find(PlanTree.nodes(b),"s").getBoolean("stale"));
  try{PlanTree.instruction(b,"c");fail();}catch(JSONException expected){}
  StoryHistory.switchBranch(b,old);assertFalse(PlanTree.find(PlanTree.nodes(b),"c").optBoolean("stale"));assertTrue(PlanTree.instruction(b,"c").contains("钥匙"));
  StoryHistory.switchBranch(b,current);assertTrue(PlanTree.find(PlanTree.nodes(b),"c").getBoolean("stale"));
 }
 @Test public void parseRequiresStructuredValidPlan()throws Exception{JSONObject b=fixture();JSONArray a=PlanTree.parse("```json\n"+new JSONObject().put("nodes",PlanTree.nodes(b))+"\n```");assertEquals(4,a.length());try{PlanTree.parse("只有一些文字");fail();}catch(JSONException expected){}}
 @Test public void generatedPlanMustCoverEveryUpcomingChapterAndScene()throws Exception{
  JSONObject b=fixture();JSONArray a=new JSONArray(PlanTree.nodes(b).toString());
  try{PlanTree.validateUpcoming(b,a,3);fail();}catch(JSONException expected){}
  for(int i=3;i<=4;i++){a.put(node("c"+i,"a","chapter","计划"+i).put("chapterNumber",i));a.put(node("s"+i,"c"+i,"scene","场景"+i));}
  PlanTree.validateUpcoming(b,a,3);a.remove(a.length()-1);try{PlanTree.validateUpcoming(b,a,3);fail();}catch(JSONException expected){}
 }
 JSONArray upcoming()throws Exception{
  JSONArray a=new JSONArray().put(node("v","","volume","入城")).put(node("a","v","arc","追查"));
  for(int number=2;number<=4;number++){a.put(node("c"+number,"a","chapter","新计划"+number).put("chapterNumber",number));a.put(node("s"+number,"c"+number,"scene","新场景"+number));}return a;
 }
 JSONObject byNumber(JSONObject book,int number)throws Exception{
  JSONArray a=PlanTree.nodes(book);for(int i=0;i<a.length();i++){JSONObject n=a.getJSONObject(i);if(n.optString("kind").equals("chapter")&&n.optInt("chapterNumber")==number)return n;}throw new JSONException("找不到章号");
 }
 @Test public void rollingWindowPreservesCompletedAndFarFuturePlansWhileReplacingItsOldScenes()throws Exception{
  JSONObject b=fixture();JSONArray old=PlanTree.nodes(b);
  old.put(node("done","a","chapter","已完成章").put("chapterNumber",1)).put(node("doneScene","done","scene","旧场景"));
  old.put(node("far","a","chapter","远期回收").put("chapterNumber",20).put("stale",true)).put(node("farScene","far","scene","旧伏笔").put("stale",true));
  old.put(node("old3","a","chapter","原第三章").put("chapterNumber",3)).put(node("old3Scene","old3","scene","原第三场景"));
  String done=PlanTree.find(old,"done").toString(),far=PlanTree.find(old,"far").toString(),farScene=PlanTree.find(old,"farScene").toString();
  PlanTree.mergeUpcoming(b,upcoming(),3);JSONArray merged=PlanTree.nodes(b);PlanTree.validate(b);
  assertEquals(done,PlanTree.find(merged,"done").toString());assertEquals(far,PlanTree.find(merged,"far").toString());assertEquals(farScene,PlanTree.find(merged,"farScene").toString());
  assertEquals("新计划2",byNumber(b,2).getString("title"));assertEquals("新计划3",byNumber(b,3).getString("title"));assertEquals("新计划4",byNumber(b,4).getString("title"));
  for(String removed:new String[]{"c","s","old3","old3Scene"})try{PlanTree.find(merged,removed);fail("窗口内旧节点仍然存在");}catch(JSONException expected){}
  assertEquals(12,merged.length());
 }
 @Test public void equalVerifiedAncestorsAreReusedAndPreviewDoesNotMutateEitherInput()throws Exception{
  JSONObject b=fixture();PlanTree.find(PlanTree.nodes(b),"v").put("updatedAt","旧时间").put("stale",false);
  JSONArray proposed=upcoming();proposed.getJSONObject(0).put("updatedAt","新时间").put("stale",false);
  String before=b.toString(),input=proposed.toString();JSONArray preview=PlanTree.mergedUpcoming(b,proposed,3);
  assertEquals(before,b.toString());assertEquals(input,proposed.toString());assertEquals(8,preview.length());assertEquals("旧时间",PlanTree.find(preview,"v").getString("updatedAt"));
  PlanTree.mergeUpcoming(b,proposed,3);assertEquals(input,proposed.toString());assertEquals("a",byNumber(b,2).getString("parentId"));
 }
 @Test public void collidingIdsRemapTheWholeNewHierarchyEvenForOutOfOrderApiNodes()throws Exception{
  JSONObject b=fixture();PlanTree.nodes(b).put(node("far","a","chapter","远期").put("chapterNumber",30));
  JSONArray proposed=upcoming();proposed.getJSONObject(0).put("title","另一卷");proposed.getJSONObject(1).put("title","另一条弧");
  JSONArray reversed=new JSONArray();for(int i=proposed.length()-1;i>=0;i--)reversed.put(proposed.getJSONObject(i));
  PlanTree.mergeUpcoming(b,reversed,3);JSONArray merged=PlanTree.nodes(b);PlanTree.validate(b);
  assertEquals("入城",PlanTree.find(merged,"v").getString("title"));assertEquals("追查",PlanTree.find(merged,"a").getString("title"));assertEquals("a",byNumber(b,30).getString("parentId"));
  JSONObject chapter=byNumber(b,2),arc=PlanTree.find(merged,chapter.getString("parentId")),volume=PlanTree.find(merged,arc.getString("parentId"));
  assertNotEquals("a",arc.getString("id"));assertNotEquals("v",volume.getString("id"));assertEquals("另一卷",volume.getString("title"));assertEquals("另一条弧",arc.getString("title"));
  assertEquals(chapter.getString("id"),PlanTree.find(merged,"s2").getString("parentId"));assertTrue(PlanTree.instruction(b,chapter.getString("id")).contains("新场景2"));
 }
 @Test public void generatedIdsDoNotStealAnotherProposedNodesOriginalId()throws Exception{
  JSONObject b=fixture();JSONArray proposed=upcoming();proposed.getJSONObject(0).put("title","新卷");proposed.put(node("v~2","","volume","额外远景"));
  PlanTree.mergeUpcoming(b,proposed,3);JSONArray merged=PlanTree.nodes(b);PlanTree.validate(b);
  assertEquals("额外远景",PlanTree.find(merged,"v~2").getString("title"));JSONObject arc=PlanTree.find(merged,byNumber(b,2).getString("parentId"));assertNotEquals("v~2",arc.getString("parentId"));assertEquals("新卷",PlanTree.find(merged,arc.getString("parentId")).getString("title"));
 }
 @Test public void staleAncestorIsPreservedAndNeverSilentlyRevalidatedByNewWindow()throws Exception{
  JSONObject b=fixture();JSONArray old=PlanTree.nodes(b);PlanTree.find(old,"v").put("stale",true);PlanTree.find(old,"a").put("stale",true);
  old.put(node("far","a","chapter","远期").put("chapterNumber",20).put("stale",true));PlanTree.mergeUpcoming(b,upcoming(),3);JSONArray merged=PlanTree.nodes(b);
  assertTrue(PlanTree.find(merged,"v").getBoolean("stale"));assertTrue(PlanTree.find(merged,"a").getBoolean("stale"));assertTrue(PlanTree.find(merged,"far").getBoolean("stale"));
  assertTrue(PlanTree.instruction(b,byNumber(b,2).getString("id")).contains("新场景2"));try{PlanTree.instruction(b,"far");fail();}catch(JSONException expected){}
 }
 @Test public void invalidOrStaleProposalLeavesOriginalTreeUnchanged()throws Exception{
  for(int scenario=0;scenario<5;scenario++){
   JSONObject b=fixture();JSONArray proposed=upcoming();String before=b.toString();
   if(scenario==0)proposed.getJSONObject(1).put("parentId","不存在");
   else if(scenario==1)proposed.remove(proposed.length()-1);
   else if(scenario==2)proposed.getJSONObject(0).put("stale",true);
   else if(scenario==3)proposed.getJSONObject(0).put("stale","false");
   else proposed.getJSONObject(4).put("chapterNumber",2);
   String input=proposed.toString();try{PlanTree.mergeUpcoming(b,proposed,3);fail("坏规划不能修改原树");}catch(JSONException expected){}
   assertEquals(before,b.toString());assertEquals(input,proposed.toString());
  }
 }
 @Test public void mergedNodeLimitIsCheckedBeforePublishingAnything()throws Exception{
  JSONObject b=fixture();JSONArray nodes=PlanTree.nodes(b);for(int i=0;i<1995;i++)nodes.put(node("futureVolume"+i,"","volume","远期卷"+i));
  String before=b.toString();try{PlanTree.mergeUpcoming(b,upcoming(),3);fail();}catch(JSONException expected){assertTrue(expected.getMessage().contains("2000"));}assertEquals(before,b.toString());
 }
}
