package cn.moye.app;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class StoryHistoryTest {
 JSONObject chapter(String title,String text)throws Exception{return new JSONObject().put("title",title).put("text",text).put("instruction","本章细纲");}
 JSONObject fixture()throws Exception{
  JSONObject b=new JSONObject().put("id","book-one").put("title","测试小说").put("outline","OLD_OUTLINE").put("cards","OLD_CARDS").put("plan","OLD_PLAN").put("memory","OLD_MEMORY").put("chapters",new JSONArray().put(chapter("起点","林晚拿走铜钥匙。陈默活着。" )).put(chapter("后续","陈默用铜钥匙打开旧车站的门。OLD_FUTURE")));
  StoryHistory.initialize(b);return b;
 }
 JSONObject root(JSONObject b)throws Exception{return new JSONObject().put("schema",1).put("books",new JSONArray().put(b));}
 @Test public void restorePreservesCurrentAndCanUndoRestore()throws Exception{
  JSONObject b=fixture();String old=StoryHistory.checkpoint(b,"original");b.put("title","修改后");
  StoryHistory.restore(b,old);assertEquals("测试小说",b.getString("title"));
  JSONArray versions=b.getJSONArray("backups");String beforeRestore=versions.getJSONObject(versions.length()-1).getString("id");
  StoryHistory.restore(b,beforeRestore);assertEquals("修改后",b.getString("title"));assertEquals(3,b.getJSONArray("backups").length());LibrarySchema.validate(root(b));
 }
 @Test public void backupsStayFlatAndGrowLinearly()throws Exception{
  JSONObject b=fixture();for(int i=0;i<10;i++)StoryHistory.checkpoint(b,"edit");int ten=b.toString().length();
  for(int i=0;i<30;i++)StoryHistory.checkpoint(b,"edit");assertEquals(40,b.getJSONArray("backups").length());assertTrue(b.toString().length()<ten*5);
  for(int i=0;i<40;i++){JSONObject s=b.getJSONArray("backups").getJSONObject(i).getJSONObject("book");assertFalse(s.has("backups"));assertFalse(s.has("branches"));}LibrarySchema.validate(root(b));
 }
 @Test public void branchExcludesAllOldFutureInputs()throws Exception{
  JSONObject b=fixture();String original=b.getString("branchId");b.put("draft",draft());
  StoryHistory.editChapter(b,0,"起点改","林晚留下铜钥匙。陈默死了。","新细纲",false);
  assertEquals(1,b.getJSONArray("chapters").length());assertFalse(b.has("draft"));assertNotEquals(original,b.getString("branchId"));
  String prompt=StoryHistory.context(b,true);assertTrue(prompt.contains("陈默死了"));
  for(String old:new String[]{"OLD_FUTURE","OLD_MEMORY","OLD_PLAN","OLD_OUTLINE","OLD_CARDS"})assertFalse(prompt.contains(old));
  String newId=b.getString("branchId");b.put("plan","NEW_PLAN").put("planStale",false);StoryHistory.sync(b);
  StoryHistory.switchBranch(b,original);assertEquals(2,b.getJSONArray("chapters").length());assertTrue(b.has("draft"));assertEquals("OLD_PLAN",b.getString("plan"));
  StoryHistory.switchBranch(b,newId);assertEquals("NEW_PLAN",b.getString("plan"));assertEquals(1,b.getJSONArray("chapters").length());LibrarySchema.validate(root(b));
 }
 @Test public void titleAndInstructionDoNotFork()throws Exception{
  JSONObject b=fixture();String branch=b.getString("branchId");StoryHistory.editChapter(b,0,"改章名",b.getJSONArray("chapters").getJSONObject(0).getString("text"),"修细纲",false);
  assertEquals(branch,b.getString("branchId"));assertEquals(2,b.getJSONArray("chapters").length());assertEquals(1,b.getJSONArray("branches").length());assertEquals(1,b.getJSONArray("backups").length());
 }
 @Test public void lastChapterChangeStillForksAndInvalidatesPlan()throws Exception{
  JSONObject b=fixture();StoryHistory.editChapter(b,1,"后续","全新的结尾","新细纲",false);assertEquals(2,b.getJSONArray("branches").length());assertTrue(b.getBoolean("planStale"));assertEquals(0,b.getJSONObject("impact").getJSONArray("affected").length());
 }
 @Test public void deletionArchivesWholeTail()throws Exception{
  JSONObject b=fixture();String original=b.getString("branchId");StoryHistory.editChapter(b,0,"起点","","",true);assertEquals(0,b.getJSONArray("chapters").length());StoryHistory.switchBranch(b,original);assertEquals(2,b.getJSONArray("chapters").length());
 }
 JSONObject draft()throws Exception{return new JSONObject().put("title","草稿标题").put("instruction","草稿细纲").put("text","草稿正文").put("parts",2).put("review","审稿意见").put("reviewedText","草稿正文").put("versions",new JSONArray());}
 @Test public void confirmationRetainsDraftDetailsAndVersions()throws Exception{
  JSONObject b=fixture(),d=draft();StoryHistory.draftVersion(d,"原始稿");b.put("draft",d);StoryHistory.confirmDraft(b);
  JSONObject c=b.getJSONArray("chapters").getJSONObject(2);assertEquals("草稿细纲",c.getString("instruction"));assertEquals("审稿意见",c.getString("review"));assertEquals(1,c.getJSONArray("versions").length());assertFalse(b.has("draft"));LibrarySchema.validate(root(b));
 }
 @Test public void draftRestoreKeepsFullStateAndCurrentVersion()throws Exception{
  JSONObject d=draft();StoryHistory.draftVersion(d,"初稿");String first=d.getJSONArray("versions").getJSONObject(0).getString("id");d.put("title","新版标题").put("instruction","新版细纲").put("text","新版正文");StoryHistory.restoreDraft(d,first);
  assertEquals("草稿标题",d.getString("title"));assertEquals("草稿细纲",d.getString("instruction"));assertEquals(2,d.getJSONArray("versions").length());StoryHistory.restoreDraft(d,d.getJSONArray("versions").getJSONObject(1).getString("id"));assertEquals("新版正文",d.getString("text"));
 }
 @Test public void diskFailureDoesNotPublishDeletion()throws Exception{
  JSONObject original=root(fixture());String serialized=original.toString();
  try{LibraryTransaction.commit(original,r->r.getJSONArray("books").remove(0),r->{throw new java.io.IOException("disk full");});fail();}catch(java.io.IOException expected){}
  assertEquals(serialized,original.toString());
 }
 @Test public void diskFailureDoesNotPublishRestoreOrFork()throws Exception{
  JSONObject original=root(fixture());String serialized=original.toString();
  try{LibraryTransaction.commit(original,r->StoryHistory.editChapter(r.getJSONArray("books").getJSONObject(0),0,"新","新事实","新细纲",false),r->{throw new java.io.IOException("disk full");});fail();}catch(java.io.IOException expected){}
  assertEquals(serialized,original.toString());
 }
 @Test public void persistenceRoundtripKeepsAllBranchesAndRestorableHistory()throws Exception{
  JSONObject b=fixture();String old=StoryHistory.checkpoint(b,"原稿");StoryHistory.editChapter(b,0,"变化","修改正文","修改細纲",false);
  JSONObject reloaded=new JSONObject(root(b).toString());LibrarySchema.validate(reloaded);JSONObject state=reloaded.getJSONArray("books").getJSONObject(0);StoryHistory.restore(state,old);assertEquals(2,state.getJSONArray("chapters").length());assertEquals(2,state.getJSONArray("branches").length());
 }
 @Test public void localReportShowsRelevantQuotesWithoutClaimingSemanticTruth()throws Exception{
  JSONObject b=fixture();JSONObject impact=ImpactCheck.local(b,0,"林晚丢掉铜钥匙。陈默死了。");String report=ImpactCheck.render(impact);assertTrue(report.contains("陈默用铜钥匙"));assertTrue(report.contains("不能证明"));assertTrue(impact.getString("removed").contains("活着"));
 }
 @Test public void legacyNestedSnapshotsFlattenAndRetainOlderState()throws Exception{
  JSONObject older=new JSONObject().put("id","book-one").put("title","最初").put("chapters",new JSONArray());
  JSONObject mid=StoryHistory.copy(older).put("title","中间").put("backups",new JSONArray().put(new JSONObject().put("time","2020").put("book",older)));
  JSONObject latest=StoryHistory.copy(older).put("title","最终").put("backups",new JSONArray().put(new JSONObject().put("time","2021").put("book",mid)));
  StoryHistory.initialize(latest);assertEquals(2,latest.getJSONArray("backups").length());LibrarySchema.validate(root(latest));
  String saved=latest.toString();StoryHistory.initialize(latest);assertEquals(saved,latest.toString());
 }
 @Test public void rejectsForeignOrNestedSnapshots()throws Exception{
  JSONObject b=fixture();StoryHistory.checkpoint(b,"test");JSONObject s=b.getJSONArray("backups").getJSONObject(0).getJSONObject("book");s.put("id","other");
  try{LibrarySchema.validate(root(b));fail();}catch(JSONException expected){}
  s.put("id",b.getString("id")).put("backups",new JSONArray());try{LibrarySchema.validate(root(b));fail();}catch(JSONException expected){}
 }
 @Test public void removalUsesStableIdentity()throws Exception{
  JSONObject b=fixture();String one=StoryHistory.checkpoint(b,"one"),two=StoryHistory.checkpoint(b,"two");StoryHistory.checkpoint(b,"three");StoryHistory.remove(b.getJSONArray("backups"),one);StoryHistory.remove(b.getJSONArray("backups"),two);assertEquals("three",b.getJSONArray("backups").getJSONObject(0).getString("reason"));
 }
}
