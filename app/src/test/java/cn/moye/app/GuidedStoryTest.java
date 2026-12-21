package cn.moye.app;

import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class GuidedStoryTest {
 JSONObject book()throws Exception {
  JSONObject b=new JSONObject().put("id","test").put("title","Test").put("chapters",new JSONArray());StoryHistory.initialize(b);StoryState.initialize(b);return b;
 }
 JSONObject skeleton()throws Exception {JSONObject out=new JSONObject();for(String key:GuidedStory.KEYS)out.put(key,"A short intent");return out;}
 JSONObject bootstrap()throws Exception {
  return new JSONObject().put("entries",new JSONArray().put(new JSONObject().put("kind","character").put("name","Lin").put("details","An explorer"))).put("nodes",new JSONArray().put(new JSONObject().put("id","v").put("parentId","").put("kind","volume").put("title","Volume")).put(new JSONObject().put("id","a").put("parentId","v").put("kind","arc").put("title","Arc")));
 }
 JSONObject plans(int start,int count)throws Exception {
  JSONArray nodes=new JSONArray(bootstrap().getJSONArray("nodes").toString());
  for(int i=0;i<count;i++){int n=start+i;nodes.put(new JSONObject().put("id","c"+n).put("parentId","a").put("kind","chapter").put("title","Chapter"+n).put("chapterNumber",n).put("goal","Move forward"));nodes.put(new JSONObject().put("id","s"+n).put("parentId","c"+n).put("kind","scene").put("title","Scene"));}
  return new JSONObject().put("nodes",nodes);
 }
 JSONObject confirmed()throws Exception {JSONObject b=book();GuidedStory.propose(b,skeleton(),"author");GuidedStory.confirm(b);return b;}
 @Test public void sixShortFieldsRoundTrip()throws Exception {assertEquals(6,GuidedStory.skeleton(skeleton()).length());}
 @Test(expected=JSONException.class) public void emptyIntentRejected()throws Exception {GuidedStory.skeleton(skeleton().put("hero"," "));}
 @Test(expected=JSONException.class) public void longIntentRejected()throws Exception {GuidedStory.skeleton(skeleton().put("core","x".repeat(101)));}
 @Test(expected=JSONException.class) public void wrongTypeRejected()throws Exception {GuidedStory.skeleton(skeleton().put("rules",new JSONArray()));}
 @Test(expected=JSONException.class) public void unknownFieldRejected()throws Exception {GuidedStory.skeleton(skeleton().put("surprise","x"));}
 @Test public void fencedJsonAcceptedWithoutFreeText()throws Exception {assertEquals(6,GuidedStory.object("```json\n"+skeleton()+"\n```").length());}
 @Test public void proposalRemainsIntentUntilConfirmed()throws Exception {JSONObject b=book();GuidedStory.propose(b,skeleton(),"assistant");assertFalse(GuidedStory.confirmed(b));assertFalse(b.has("knowledge"));assertEquals(0,PlanTree.nodes(b).length());GuidedStory.confirm(b);assertTrue(GuidedStory.confirmed(b));}
 @Test(expected=JSONException.class) public void bootstrapRequiresConfirmation()throws Exception {GuidedStory.applyBootstrap(book(),bootstrap());}
 @Test public void bootstrapUsesProfessionalStructures()throws Exception {JSONObject b=confirmed();GuidedStory.applyBootstrap(b,bootstrap());assertEquals("Lin",b.getJSONObject("knowledge").getJSONArray("entries").getJSONObject(0).getString("name"));assertEquals(2,PlanTree.nodes(b).length());Knowledge.validate(b);PlanTree.validate(b);LibrarySchema.book(b);}
 @Test public void badBootstrapLeavesBookUntouched()throws Exception {JSONObject b=confirmed(),bad=bootstrap();bad.getJSONArray("nodes").getJSONObject(1).put("parentId","missing");String before=b.toString();try{GuidedStory.applyBootstrap(b,bad);fail();}catch(JSONException expected){}assertEquals(before,b.toString());}
 @Test(expected=JSONException.class) public void bootstrapCannotOverwriteExistingPlan()throws Exception {JSONObject b=confirmed();b.put("planTree",bootstrap().getJSONArray("nodes"));GuidedStory.applyBootstrap(b,bootstrap());}
 @Test(expected=JSONException.class) public void bootstrapCannotBeAppliedTwice()throws Exception {JSONObject b=confirmed();GuidedStory.applyBootstrap(b,bootstrap());GuidedStory.applyBootstrap(b,bootstrap());}
 @Test public void currentDraftTextSurvivesPlanPreparation()throws Exception {JSONObject b=book();b.put("draft",new JSONObject().put("id","d").put("title","My title").put("titleLocked",true).put("text","Handwritten paragraph").put("parts",0).put("versions",new JSONArray()));GuidedStory.applyPlans(b,plans(1,1),1);assertTrue(GuidedStory.fillDraft(b));assertEquals("Handwritten paragraph",b.getJSONObject("draft").getString("text"));assertEquals("My title",b.getJSONObject("draft").getString("title"));assertFalse(b.getJSONObject("draft").getString("instruction").isEmpty());}
 @Test public void invalidChapterWindowDoesNotMutateBook()throws Exception {JSONObject b=book();String before=b.toString();try{GuidedStory.applyPlans(b,plans(2,3),3);fail();}catch(JSONException expected){}assertEquals(before,b.toString());}
 @Test public void revisionPreservesOldDraftAndOnlyMarksFutureReview()throws Exception {JSONObject b=book();b.put("draft",new JSONObject().put("id","d").put("title","T").put("text","old").put("parts",0).put("versions",new JSONArray()));GuidedStory.applyPlans(b,plans(1,3),3);String prior=PlanTree.nodes(b).toString();GuidedStory.applyRevision(b,"new","faster");assertEquals("new",b.getJSONObject("draft").getString("text"));assertEquals("old",b.getJSONObject("draft").getJSONArray("versions").getJSONObject(0).getJSONObject("snapshot").getString("text"));assertEquals(prior,PlanTree.nodes(b).toString());assertTrue(b.getJSONObject("guided").getBoolean("futureReviewSuggested"));}
 @Test public void rollingMergeRetainsDistantFutureAndPast()throws Exception {JSONObject b=book();PlanTree.mergeUpcoming(b,plans(1,5).getJSONArray("nodes"),5);JSONArray initial=PlanTree.nodes(b);String far=PlanTree.find(initial,"c5").toString();GuidedStory.applyPlans(b,plans(1,3),3);assertEquals(far,PlanTree.find(PlanTree.nodes(b),"c5").toString());}
 @Test(expected=JSONException.class) public void moreThanThreeChaptersRejected()throws Exception {GuidedStory.applyPlans(book(),plans(1,4),4);}
 @Test public void editingSkeletonRequiresNewConfirmation()throws Exception {JSONObject b=confirmed();GuidedStory.propose(b,skeleton().put("core","New direction"),"author");assertFalse(GuidedStory.confirmed(b));}
 @Test public void guidedStateIsPartOfBranchSnapshot()throws Exception {JSONObject b=confirmed();JSONObject snapshot=StoryHistory.snapshot(b);assertTrue(GuidedStory.confirmed(snapshot));assertEquals(b.getJSONObject("guided").toString(),snapshot.getJSONObject("guided").toString());}
 @Test public void proposalDoesNotInvalidateItsOwnFingerprint()throws Exception {JSONObject b=confirmed();String hash=GuidedStory.fingerprint(b);GuidedStory.state(b).put("proposal",new JSONObject().put("data","x"));assertEquals(hash,GuidedStory.fingerprint(b));}
 @Test public void canonicalOrderIsStableAcrossSerialization()throws Exception {JSONObject a=new JSONObject().put("b",2).put("a",1),b=new JSONObject().put("a",1).put("b",2);assertEquals(GuidedStory.canonical(a),GuidedStory.canonical(b));}
 @Test public void storageRevisionIdDoesNotInvalidateProposal()throws Exception {JSONObject b=book();JSONObject chapter=new JSONObject().put("id","c").put("title","T").put("text","content");b.getJSONArray("chapters").put(chapter);String before=GuidedStory.fingerprint(b);chapter.put("revisionId","r");assertEquals(before,GuidedStory.fingerprint(b));}
 @Test public void editingOrChangingBranchInvalidatesProposal()throws Exception {JSONObject b=book();String before=GuidedStory.fingerprint(b);b.put("branchId","other");assertNotEquals(before,GuidedStory.fingerprint(b));before=GuidedStory.fingerprint(b);b.put("intent","new");assertNotEquals(before,GuidedStory.fingerprint(b));}
 @Test public void followupWindowExcludesCurrentUnconfirmedDraft()throws Exception {JSONObject b=book();PlanTree.mergeUpcoming(b,plans(1,5).getJSONArray("nodes"),5);String current=PlanTree.find(PlanTree.nodes(b),"c1").toString(),distant=PlanTree.find(PlanTree.nodes(b),"c5").toString();b.put("draft",new JSONObject().put("id","draft").put("title","Current").put("text","Current manuscript").put("instruction","Current goal").put("parts",0).put("versions",new JSONArray()));String draft=b.getJSONObject("draft").toString();GuidedStory.applyPlans(b,plans(2,3),3,true);assertEquals(0,b.getJSONArray("chapters").length());assertEquals(draft,b.getJSONObject("draft").toString());assertEquals(current,PlanTree.find(PlanTree.nodes(b),"c1").toString());assertEquals(distant,PlanTree.find(PlanTree.nodes(b),"c5").toString());}
 @Test(expected=JSONException.class) public void followupCannotIncludeCurrentDraft()throws Exception {JSONObject b=book();b.put("draft",new JSONObject().put("id","d").put("title","T").put("text","draft"));GuidedStory.applyPlans(b,plans(1,3),3,true);}
}
