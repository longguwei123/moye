package cn.moye.app;

import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class BranchLifecycleTest {
 interface Action {void run()throws Exception;}
 JSONObject fixture()throws Exception{
  JSONObject c=new JSONObject().put("title","渡口").put("text","陆川到达渡口，船还没有来。").put("instruction","等船");
  JSONObject b=new JSONObject().put("id","book-one").put("title","渡口记").put("chapters",new JSONArray().put(c));
  StoryHistory.initialize(b);return b;
 }
 String fork(JSONObject b,String text)throws Exception{StoryHistory.editChapter(b,0,"渡口",text,"登船",false);return b.getString("branchId");}
 JSONObject branch(JSONObject b,String id)throws Exception{return StoryHistory.record(b.getJSONArray("branches"),id);}
 void rejectedUnchanged(JSONObject b,Action action)throws Exception{
  String before=b.toString();try{action.run();fail("operation should reject");}catch(JSONException expected){assertFalse(expected.getMessage().isEmpty());}assertEquals(before,b.toString());
 }
 @Test public void legacyMigrationChoosesCurrentAsOnlyCanonicalAndIsIdempotent()throws Exception{
  JSONObject b=fixture();String original=b.getString("branchId"),current=fork(b,"陆川选择了山路。");
  b.remove("canonicalBranchId");JSONArray branches=b.getJSONArray("branches");for(int i=0;i<branches.length();i++)branches.getJSONObject(i).remove("status");
  BranchLifecycle.validate(b);StoryHistory.initialize(b);assertEquals(current,b.getString("canonicalBranchId"));assertEquals("active",branch(b,original).getString("status"));
  String once=b.toString();StoryHistory.initialize(b);assertEquals(once,b.toString());BranchLifecycle.validate(b);
 }
 @Test public void newForkDoesNotChangeCanonical()throws Exception{
  JSONObject b=fixture();String original=b.getString("branchId"),fork=fork(b,"陆川离开渡口。");
  assertNotEquals(original,fork);assertEquals(original,b.getString("canonicalBranchId"));assertFalse(BranchLifecycle.isCanonical(b,fork));assertEquals("active",branch(b,fork).getString("status"));
 }
 @Test public void promotionDoesNotSwitchWorkingLineOrMergeItsState()throws Exception{
  JSONObject b=fixture();String original=b.getString("branchId"),fork=fork(b,"陆川选择山路。");
  StoryHistory.switchBranch(b,original);String currentText=b.getJSONArray("chapters").getJSONObject(0).getString("text");
  BranchLifecycle.promote(b,fork);assertEquals(original,b.getString("branchId"));assertEquals(fork,b.getString("canonicalBranchId"));assertEquals(currentText,b.getJSONArray("chapters").getJSONObject(0).getString("text"));
  assertTrue(branch(b,fork).has("promotedAt"));assertTrue(branch(b,original).has("demotedAt"));assertEquals("active",branch(b,original).getString("status"));BranchLifecycle.validate(b);
 }
 @Test public void repeatedPromotionIsNoOp()throws Exception{
  JSONObject b=fixture();String before=b.toString();BranchLifecycle.promote(b,b.getString("branchId"));assertEquals(before,b.toString());
 }
 @Test public void cannotPruneCurrentOrCanonicalOrUnknownBranch()throws Exception{
  JSONObject b=fixture();String canonical=b.getString("branchId"),current=fork(b,"陆川走上山路。");
  rejectedUnchanged(b,()->BranchLifecycle.prune(b,canonical));rejectedUnchanged(b,()->BranchLifecycle.prune(b,current));rejectedUnchanged(b,()->BranchLifecycle.prune(b,"unknown"));
 }
 @Test public void prunedBranchKeepsSnapshotAndRestoresWithoutSwitching()throws Exception{
  JSONObject b=fixture();String canonical=b.getString("branchId"),fork=fork(b,"陆川改变了约定。");StoryHistory.switchBranch(b,canonical);
  String state=branch(b,fork).getJSONObject("state").toString();int checkpoints=b.getJSONArray("backups").length();
  BranchLifecycle.prune(b,fork);assertEquals(state,branch(b,fork).getJSONObject("state").toString());assertEquals("pruned",branch(b,fork).getString("status"));assertTrue(branch(b,fork).has("prunedAt"));assertEquals(checkpoints+1,b.getJSONArray("backups").length());
  BranchLifecycle.restorePruned(b,fork);assertEquals(state,branch(b,fork).getJSONObject("state").toString());assertEquals("active",branch(b,fork).getString("status"));assertTrue(branch(b,fork).has("restoredAt"));assertEquals(canonical,b.getString("branchId"));assertEquals(canonical,b.getString("canonicalBranchId"));
 }
 @Test public void cannotPromoteOrSwitchPrunedBranch()throws Exception{
  JSONObject b=fixture();String canonical=b.getString("branchId"),fork=fork(b,"陆川离开故乡。");StoryHistory.switchBranch(b,canonical);BranchLifecycle.prune(b,fork);
  rejectedUnchanged(b,()->BranchLifecycle.promote(b,fork));rejectedUnchanged(b,()->StoryHistory.switchBranch(b,fork));rejectedUnchanged(b,()->BranchLifecycle.prune(b,fork));
 }
 @Test public void restoreOfPrunedBackupRequiresExplicitBranchRecovery()throws Exception{
  JSONObject b=fixture();String canonical=b.getString("branchId"),fork=fork(b,"陆川已前往京都。");String backup=StoryHistory.checkpoint(b,"京都线");StoryHistory.switchBranch(b,canonical);BranchLifecycle.prune(b,fork);
  rejectedUnchanged(b,()->StoryHistory.restore(b,backup));BranchLifecycle.restorePruned(b,fork);StoryHistory.restore(b,backup);
  assertEquals(fork,b.getString("branchId"));assertEquals(canonical,b.getString("canonicalBranchId"));assertEquals("陆川已前往京都。",b.getJSONArray("chapters").getJSONObject(0).getString("text"));
 }
 @Test public void directApplyCannotReactivatePrunedBranch()throws Exception{
  JSONObject b=fixture();String canonical=b.getString("branchId"),fork=fork(b,"陆川不再等船。");JSONObject state=StoryHistory.snapshot(b);StoryHistory.switchBranch(b,canonical);BranchLifecycle.prune(b,fork);
  rejectedUnchanged(b,()->StoryHistory.apply(b,state));
 }
 @Test public void canonicalMarkerIsAbsentFromSnapshotsAndSurvivesRestoreAndSwitch()throws Exception{
  JSONObject b=fixture();String original=b.getString("branchId"),backup=StoryHistory.checkpoint(b,"原始正史"),fork=fork(b,"陆川选择新的命运。");
  BranchLifecycle.promote(b,fork);assertFalse(StoryHistory.snapshot(b).has("canonicalBranchId"));StoryHistory.restore(b,backup);
  assertEquals(original,b.getString("branchId"));assertEquals(fork,b.getString("canonicalBranchId"));StoryHistory.switchBranch(b,fork);assertEquals(fork,b.getString("canonicalBranchId"));
  JSONArray backups=b.getJSONArray("backups");for(int i=0;i<backups.length();i++)assertFalse(backups.getJSONObject(i).getJSONObject("book").has("canonicalBranchId"));
  JSONArray branches=b.getJSONArray("branches");for(int i=0;i<branches.length();i++)assertFalse(branches.getJSONObject(i).getJSONObject("state").has("canonicalBranchId"));
 }
 @Test public void externalSnapshotCannotHijackCanonicalMarker()throws Exception{
  JSONObject b=fixture();String canonical=b.getString("canonicalBranchId");JSONObject state=StoryHistory.snapshot(b).put("canonicalBranchId","injected");StoryHistory.apply(b,state);
  assertEquals(canonical,b.getString("canonicalBranchId"));
 }
 @Test public void malformedLifecycleMetadataIsRejected()throws Exception{
  JSONObject b=fixture();String id=b.getString("branchId");
  JSONObject wrong=StoryHistory.copy(b).put("canonicalBranchId","missing");try{BranchLifecycle.validate(wrong);fail();}catch(JSONException expected){}
  wrong=StoryHistory.copy(b);branch(wrong,id).put("status","canonical");try{BranchLifecycle.validate(wrong);fail();}catch(JSONException expected){}
  wrong=StoryHistory.copy(b);branch(wrong,id).put("status","pruned");try{BranchLifecycle.validate(wrong);fail();}catch(JSONException expected){}
  wrong=StoryHistory.copy(b);wrong.remove("canonicalBranchId");try{BranchLifecycle.validate(wrong);fail();}catch(JSONException expected){}
  wrong=StoryHistory.copy(b);wrong.getJSONArray("branches").put(StoryHistory.copy(branch(wrong,id)));try{BranchLifecycle.validate(wrong);fail();}catch(JSONException expected){}
 }
 @Test public void rejectedRestoreAndPromotionDoNotAddBackups()throws Exception{
  JSONObject b=fixture();rejectedUnchanged(b,()->BranchLifecycle.restorePruned(b,b.getString("branchId")));rejectedUnchanged(b,()->BranchLifecycle.restorePruned(b,"missing"));rejectedUnchanged(b,()->BranchLifecycle.promote(b,"missing"));
 }
 @Test public void branchLabelsDistinguishCurrentCanonicalAndPruned()throws Exception{
  JSONObject b=fixture();String canonical=b.getString("branchId"),fork=fork(b,"陆川进入新城。");
  assertTrue(BranchLifecycle.label(b,branch(b,canonical)).contains("正史"));assertFalse(BranchLifecycle.label(b,branch(b,canonical)).contains("当前"));assertTrue(BranchLifecycle.label(b,branch(b,fork)).contains("当前"));assertFalse(BranchLifecycle.label(b,branch(b,fork)).contains("正史"));
  StoryHistory.switchBranch(b,canonical);BranchLifecycle.prune(b,fork);assertTrue(BranchLifecycle.label(b,branch(b,fork)).contains("已剪枝"));
 }
 @Test public void pruningRetainsImpactBackupAndNeverAddsOtherBranchContext()throws Exception{
  JSONObject b=fixture();String original=b.getString("branchId"),fork=fork(b,"支线独有线索：赤金虎符失踪。");JSONObject impact=StoryHistory.copy(b.getJSONObject("impact"));
  StoryHistory.switchBranch(b,original);BranchLifecycle.prune(b,fork);
  assertEquals(impact.toString(),branch(b,fork).getJSONObject("state").getJSONObject("impact").toString());
  assertEquals(original,StoryHistory.record(b.getJSONArray("backups"),impact.getString("backupId")).getJSONObject("book").getString("branchId"));
  String context=ContextAssembler.build(b,false,"赤金虎符").getString("text");assertFalse(context.contains("赤金虎符失踪"));assertFalse(context.contains("支线独有线索"));
 }
 @Test public void failedTransactionLeavesPruningUnpublished()throws Exception{
  JSONObject b=fixture();String canonical=b.getString("branchId"),fork=fork(b,"另一个结局。");StoryHistory.switchBranch(b,canonical);
  JSONObject root=new JSONObject().put("schema",1).put("books",new JSONArray().put(b));String before=root.toString();
  try{LibraryTransaction.commit(root,r->BranchLifecycle.prune(r.getJSONArray("books").getJSONObject(0),fork),r->{throw new java.io.IOException("disk full");});fail();}catch(java.io.IOException expected){}
  assertEquals(before,root.toString());
 }
}
