package cn.moye.app;

import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class ProseRevisionTest {
 @Test public void changedHistoricalRequirementsBlockOldProposal()throws Exception {
  JSONObject b=book();ProseRevision.offer(b,"c2","陈默把铜钥匙往林晚掌心一放。","",true);
  b.getJSONArray("chapters").getJSONObject(1).put("instruction","不要交出钥匙");rejectsApplyUnchanged(b);
 }
 JSONObject chapter(String id,String title,String text)throws Exception {
  return new JSONObject().put("id",id).put("title",title).put("text",text).put("instruction","保留钥匙的来历");
 }
 JSONObject book()throws Exception {
  JSONArray chapters=new JSONArray().put(chapter("c1","来信","林晚收到一封信。"))
   .put(chapter("c2","钥匙","陈默将铜钥匙交给林晚。"))
   .put(chapter("c3","旧站","林晚拿铜钥匙打开旧车站。"));
  JSONObject draft=new JSONObject().put("id","d4").put("title","门后").put("text","门后有一盏灯，灯亮着。")
   .put("instruction","林晚进门，只看见灯，不揭露写信的人。")
   .put("colloquial","先别急").put("parts",1).put("versions",new JSONArray());
  JSONObject b=new JSONObject().put("id","prose-book").put("title","旧站来信").put("chapters",chapters).put("draft",draft)
   .put("plan","下一章追查灯的来历").put("memory","铜钥匙由陈默交出");
  StoryHistory.initialize(b);WritingStyle.save(b,WritingStyle.defaults());StoryHistory.sync(b);return b;
 }
 String state(JSONObject b)throws Exception {return GuidedStory.canonical(b);}
 void rejectsApplyUnchanged(JSONObject b)throws Exception {
  String before=state(b);assertFalse(ProseRevision.current(b));
  try{ProseRevision.apply(b);fail("Stale proposal must be rejected");}catch(JSONException expected){}
  assertEquals(before,state(b));
 }

 @Test public void offeringProposalDoesNotChangeManuscriptOrHistory()throws Exception {
  JSONObject b=book();String draft=state(b.getJSONObject("draft")),chapters=b.getJSONArray("chapters").toString(),branches=b.getJSONArray("branches").toString();
  String base=ProseRevision.fingerprint(b);JSONObject proposal=ProseRevision.offer(b,"","门后那盏灯还亮着。","少一点重复",true);
  assertEquals(draft,state(b.getJSONObject("draft")));assertEquals(chapters,b.getJSONArray("chapters").toString());assertEquals(branches,b.getJSONArray("branches").toString());
  assertEquals(0,b.getJSONArray("backups").length());assertEquals(base,proposal.getString("base"));assertEquals(base,ProseRevision.fingerprint(b));assertTrue(ProseRevision.current(b));
  assertEquals("d4",proposal.getString("targetId"));assertFalse(proposal.getString("createdAt").isEmpty());ProseRevision.validate(b);
 }

 @Test public void acceptingDraftSavesOriginalVersionAndWholeBookCheckpoint()throws Exception {
  JSONObject b=book(),original=StoryHistory.copy(b.getJSONObject("draft"));String branch=b.getString("branchId");
  ProseRevision.offer(b,"","门后那盏灯还亮着。","少一点重复",true);ProseRevision.apply(b);
  JSONObject draft=b.getJSONObject("draft");assertEquals("门后那盏灯还亮着。",draft.getString("text"));assertEquals(branch,b.getString("branchId"));assertFalse(b.has(ProseRevision.KEY));
  JSONArray versions=draft.getJSONArray("versions");assertEquals(1,versions.length());JSONObject saved=versions.getJSONObject(0),snapshot=saved.getJSONObject("snapshot");
  for(String key:new String[]{"id","title","text","instruction","colloquial"})assertEquals(original.getString(key),snapshot.getString(key));
  assertFalse(saved.getString("time").isEmpty());assertFalse(snapshot.has("versions"));assertEquals(1,b.getJSONArray("backups").length());
  JSONObject before=b.getJSONArray("backups").getJSONObject(0).getJSONObject("book");assertEquals(original.getString("text"),before.getJSONObject("draft").getString("text"));assertFalse(before.has(ProseRevision.KEY));
  StoryHistory.sync(b);LibrarySchema.book(b);
 }

 @Test public void ordinaryRevisionSuggestsFutureReviewWithoutRewritingPlans()throws Exception {
  JSONObject b=book();String plan=b.getString("plan"),chapters=b.getJSONArray("chapters").toString();
  ProseRevision.offer(b,"","门里亮着一盏灯。林晚先停住脚。","让人物更谨慎",false);ProseRevision.apply(b);
  assertTrue(b.getJSONObject("guided").getBoolean("futureReviewSuggested"));assertEquals(plan,b.getString("plan"));assertEquals(chapters,b.getJSONArray("chapters").toString());
 }

 @Test public void naturalizingDraftDoesNotRequestPlotRewrite()throws Exception {
  JSONObject b=book();String plan=b.getString("plan");ProseRevision.offer(b,"","门后那盏灯还亮着。","",true);ProseRevision.apply(b);
  JSONObject guided=b.optJSONObject("guided");assertFalse(guided!=null&&guided.optBoolean("futureReviewSuggested"));assertEquals(plan,b.getString("plan"));
 }

 @Test public void editingHistoricalChapterForksAndKeepsOriginalFuture()throws Exception {
  JSONObject b=book();String originalBranch=b.getString("branchId"),originalChapters=b.getJSONArray("chapters").toString(),originalDraft=state(b.getJSONObject("draft"));
  ProseRevision.offer(b,"c2","陈默把铜钥匙往林晚掌心一放。","动作自然些",true);ProseRevision.apply(b);
  String revisedBranch=b.getString("branchId");assertNotEquals(originalBranch,revisedBranch);assertEquals(2,b.getJSONArray("chapters").length());assertFalse(b.has("draft"));
  assertEquals("林晚收到一封信。",b.getJSONArray("chapters").getJSONObject(0).getString("text"));assertEquals("陈默把铜钥匙往林晚掌心一放。",b.getJSONArray("chapters").getJSONObject(1).getString("text"));assertTrue(b.getBoolean("planStale"));
  JSONObject prior=StoryHistory.record(b.getJSONArray("branches"),originalBranch).getJSONObject("state");assertEquals(originalChapters,prior.getJSONArray("chapters").toString());assertEquals(originalDraft,state(prior.getJSONObject("draft")));assertEquals("下一章追查灯的来历",prior.getString("plan"));assertFalse(prior.has(ProseRevision.KEY));
  assertFalse(b.getJSONArray("backups").getJSONObject(0).getJSONObject("book").has(ProseRevision.KEY));
  StoryHistory.switchBranch(b,originalBranch);assertEquals(originalChapters,b.getJSONArray("chapters").toString());assertEquals(originalDraft,state(b.getJSONObject("draft")));
  StoryHistory.switchBranch(b,revisedBranch);assertEquals(2,b.getJSONArray("chapters").length());assertEquals("陈默把铜钥匙往林晚掌心一放。",b.getJSONArray("chapters").getJSONObject(1).getString("text"));LibrarySchema.book(b);
 }

 @Test public void changedDraftTextBlocksAdoption()throws Exception {
  JSONObject b=book();ProseRevision.offer(b,"","门后那盏灯还亮着。","",true);b.getJSONObject("draft").put("text","作者刚写了另一句话。");rejectsApplyUnchanged(b);
 }

 @Test public void changedHistoricalTextBlocksAdoption()throws Exception {
  JSONObject b=book();ProseRevision.offer(b,"c2","陈默把铜钥匙往林晚掌心一放。","",true);b.getJSONArray("chapters").getJSONObject(1).put("text","林晚拒绝收下钥匙。");rejectsApplyUnchanged(b);
 }

 @Test public void changedStyleScaleOrStageBlocksAdoption()throws Exception {
  for(String change:new String[]{"style","scale","stage"}){
   JSONObject b=book();ProseRevision.offer(b,"","门后那盏灯还亮着。","",true);JSONObject config=WritingStyle.config(b);
   if(change.equals("style"))config.put("defaultStyle","suspense");
   else if(change.equals("scale"))config.put("languageScale","clean");
   else config.put("stagesEnabled",true).put("stages",new JSONArray().put(new JSONObject().put("fromChapter",3).put("toChapter",8).put("styleId","somber").put("note","现实后果逐渐加重")));
   WritingStyle.save(b,config);rejectsApplyUnchanged(b);
  }
 }

 @Test public void changedBranchOrTargetIdentityBlocksAdoption()throws Exception {
  JSONObject b=book();ProseRevision.offer(b,"","门后那盏灯还亮着。","",true);b.put("branchId","another-branch");rejectsApplyUnchanged(b);
  b=book();ProseRevision.offer(b,"","门后那盏灯还亮着。","",true);b.getJSONObject("draft").put("id","replacement-draft");rejectsApplyUnchanged(b);
 }

 @Test public void proposalSurvivesJsonRoundTripAndStorageRevisionPointer()throws Exception {
  JSONObject b=book();ProseRevision.offer(b,"c2","陈默把铜钥匙往林晚掌心一放。","",true);StoryHistory.sync(b);
  JSONObject reloaded=new JSONObject(b.toString());reloaded.getJSONArray("chapters").getJSONObject(1).put("revisionId","sqlite-pointer");
  ProseRevision.validate(reloaded);assertTrue(ProseRevision.current(reloaded));ProseRevision.apply(reloaded);assertEquals("陈默把铜钥匙往林晚掌心一放。",reloaded.getJSONArray("chapters").getJSONObject(1).getString("text"));
 }

 @Test public void replacingPendingProposalStillPreservesOriginalUntilAccepted()throws Exception {
  JSONObject b=book();String original=b.getJSONObject("draft").getString("text");ProseRevision.offer(b,"","门后那盏灯还亮着。","",true);ProseRevision.offer(b,"","门后，灯还亮着。","再简洁一点",true);
  assertEquals(original,b.getJSONObject("draft").getString("text"));assertTrue(ProseRevision.current(b));ProseRevision.apply(b);assertEquals("门后，灯还亮着。",b.getJSONObject("draft").getString("text"));
  assertEquals(original,b.getJSONObject("draft").getJSONArray("versions").getJSONObject(0).getJSONObject("snapshot").getString("text"));
 }

 @Test public void emptyOversizedOrIdenticalOutputCannotCreateProposal()throws Exception {
  for(String invalid:new String[]{"", " \n\t ","x".repeat(30001),"门后有一盏灯，灯亮着。"}){
   JSONObject b=book();String before=state(b);try{ProseRevision.offer(b,"",invalid,"",true);fail("Invalid output must be rejected");}catch(JSONException expected){}assertEquals(before,state(b));
  }
 }

 @Test public void missingTargetCannotCreateProposal()throws Exception {
  JSONObject b=book();String before=state(b);try{ProseRevision.offer(b,"removed-chapter","新的正文。","",true);fail();}catch(JSONException expected){}assertEquals(before,state(b));
 }

 @Test public void corruptProposalIsRejectedWithoutTouchingOriginal()throws Exception {
  for(String field:new String[]{"base","originalHash","text"}){
   JSONObject b=book();ProseRevision.offer(b,"","门后那盏灯还亮着。","",true);b.getJSONObject(ProseRevision.KEY).put(field,field.equals("text")?" ":"invalid-hash");String before=state(b);
   try{ProseRevision.apply(b);fail("Corrupt proposal must be rejected");}catch(JSONException expected){}assertEquals(before,state(b));
  }
 }

 @Test public void naturalizationPromptPreservesFactsAndForbidsPadding()throws Exception {
  String prompt=ProseRevision.prompt("林晚收下钥匙。","少一点书面腔",true,"钥匙仍由陈默交出");
  for(String required:new String[]{"严格保持人物、事件、信息、时间顺序与因果","不新增设定，不改剧情事实","闲笔仅服务语气","同义反复","无关风景","粗口服从表达尺度和人物时代","不为像人而每段刷骂","只返回完整正文","少一点书面腔","钥匙仍由陈默交出","林晚收下钥匙。"})assertTrue(required,prompt.contains(required));
 }

 @Test public void promptRejectsEmptyOrOversizedSource()throws Exception {
  for(String body:new String[]{" \n ","x".repeat(30001)})try{ProseRevision.prompt(body,"",true,"");fail("Invalid source must not be sent");}catch(JSONException expected){}
 }

 @Test public void failedPersistenceKeepsManuscriptAndPendingProposal()throws Exception {
  JSONObject b=book();ProseRevision.offer(b,"","门后那盏灯还亮着。","",true);JSONObject root=new JSONObject().put("schema",1).put("books",new JSONArray().put(b));String before=state(root);
  try{LibraryTransaction.commit(root,r->{JSONObject candidate=r.getJSONArray("books").getJSONObject(0);ProseRevision.apply(candidate);StoryHistory.sync(candidate);},r->{throw new java.io.IOException("disk full");});fail();}catch(java.io.IOException expected){}
  assertEquals(before,state(root));assertTrue(ProseRevision.current(root.getJSONArray("books").getJSONObject(0)));
 }
}
