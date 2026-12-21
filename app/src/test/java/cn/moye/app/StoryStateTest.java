package cn.moye.app;

import org.json.*;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class StoryStateTest {
 JSONObject fixture()throws Exception{
  JSONObject first=new JSONObject().put("id","c1").put("title","入城").put("text","林晚进入旧城区。陈默不知道林晚的身份。").put("instruction","入城"),second=new JSONObject().put("id","c2").put("title","钥匙").put("text","林晚拿到铜钥匙。她得知陈默已经离开北港。").put("instruction","拿钥匙");
  JSONObject book=new JSONObject().put("id","story-book").put("title","测试").put("chapters",new JSONArray().put(first).put(second));StoryHistory.initialize(book);StoryState.initialize(book);return book;
 }
 JSONObject fact(String kind,String name,String detail,String chapter,String quote)throws Exception{return new JSONObject().put("kind",kind).put("name",name).put("details",detail).put("sourceChapterId",chapter).put("sourceQuote",quote);}
 String output(JSONObject... facts)throws Exception{JSONArray rows=new JSONArray();for(JSONObject f:facts)rows.put(f);return new JSONObject().put("facts",rows).toString();}
 JSONObject firstFact()throws Exception{return fact("character","林晚","进入旧城区","c1","林晚进入旧城区。").put("location","旧城区");}
 JSONObject secondFact()throws Exception{return fact("character","林晚","获得铜钥匙","c2","林晚拿到铜钥匙。");}
 String pendingId(JSONObject b,int index)throws Exception{return b.getJSONObject("storyState").getJSONArray("pending").getJSONObject(index).getString("id");}
 @Test public void legacyInitializationIsIdempotentAndDoesNotInventFacts()throws Exception{
  JSONObject b=fixture();b.remove("storyState");String before=b.toString();assertEquals(0,StoryState.confirmed(b).getJSONArray("entities").length());assertEquals(before,b.toString());
  StoryState.initialize(b);String initialized=b.toString();StoryState.initialize(b);assertEquals(initialized,b.toString());assertEquals(0,StoryState.counts(b).getInt("pending"));
 }
 @Test public void modelCandidatesNeverEnterContextBeforeExplicitAdoption()throws Exception{
  JSONObject b=fixture();StoryState.addCandidates(b,0,output(firstFact().put("confirmed",true).put("stale",false).put("id","forged")));
  assertEquals(0,StoryState.confirmed(b).getJSONArray("entities").length());assertEquals(1,StoryState.counts(b).getInt("pending"));
  String id=pendingId(b,0);assertNotEquals("forged",id);assertFalse(StoryState.find(b,id).getBoolean("confirmed"));
  StoryState.adopt(b,id);assertEquals(1,StoryState.confirmed(b).getJSONArray("entities").length());assertEquals(0,StoryState.counts(b).getInt("pending"));
 }
 @Test public void rejectsFabricatedQuoteAndWrongChapterWithoutPartialCandidateSave()throws Exception{
  JSONObject b=fixture();
  try{StoryState.addCandidates(b,0,output(firstFact(),fact("event","遇见","不存在","c1","这句话不在正文")));fail();}catch(JSONException expected){}
  assertEquals(0,b.getJSONObject("storyState").getJSONArray("pending").length());
  try{StoryState.addCandidates(b,0,output(firstFact().put("sourceChapterId","c2")));fail();}catch(JSONException expected){}
  assertEquals(0,b.getJSONObject("storyState").getJSONArray("pending").length());
 }
 @Test public void onlySelectedCandidatesAreAdoptedAndDuplicateExtractionIsIgnored()throws Exception{
  JSONObject b=fixture();JSONObject event=fact("event","入城","林晚进入旧城区","c1","林晚进入旧城区。");
  assertEquals(2,StoryState.addCandidates(b,0,output(firstFact(),event)));String id=pendingId(b,1);StoryState.adopt(b,id);
  assertEquals(0,StoryState.confirmed(b).getJSONArray("entities").length());assertEquals(1,StoryState.confirmed(b).getJSONArray("events").length());
  assertEquals(0,StoryState.addCandidates(b,0,output(firstFact(),event)));assertEquals(1,StoryState.counts(b).getInt("pending"));
 }
 @Test public void oldChapterRewriteInvalidatesStateAndCandidatesFromThatPoint()throws Exception{
  JSONObject b=fixture();StoryState.addCandidates(b,0,output(firstFact()));StoryState.adopt(b,pendingId(b,0));StoryState.addCandidates(b,1,output(secondFact()));
  StoryState.invalidateFrom(b,1);assertEquals(1,StoryState.confirmed(b).getJSONArray("entities").length());assertEquals(0,StoryState.counts(b).getInt("pending"));
  String stale=pendingId(b,0);try{StoryState.adopt(b,stale);fail();}catch(JSONException expected){}
  StoryState.invalidateFrom(b,0);assertEquals(0,StoryState.confirmed(b).getJSONArray("entities").length());assertEquals(2,StoryState.counts(b).getInt("stale"));
 }
 @Test public void changedOrMissingSourceCannotLeakEvenWithoutInvalidationCall()throws Exception{
  JSONObject b=fixture();StoryState.addCandidates(b,1,output(secondFact()));StoryState.adopt(b,pendingId(b,0));JSONObject r=StoryState.confirmed(b).getJSONArray("entities").getJSONObject(0);
  b.getJSONArray("chapters").getJSONObject(1).put("text","林晚没有拿到钥匙。");assertEquals(0,StoryState.confirmed(b).getJSONArray("entities").length());assertTrue(StoryState.validityReason(b,r).contains("变化"));
  b.getJSONArray("chapters").remove(1);assertEquals(0,StoryState.confirmed(b).getJSONArray("entities").length());assertTrue(StoryState.validityReason(b,r).contains("删除"));
 }
 @Test public void forkAndRestoreKeepOriginalConfirmedFactsIsolated()throws Exception{
  JSONObject b=fixture();StoryState.addCandidates(b,1,output(secondFact()));StoryState.adopt(b,pendingId(b,0));String old=b.getString("branchId");StoryHistory.sync(b);
  StoryHistory.editChapter(b,0,"新起点","林晚留在村里。","未进城",false);StoryState.invalidateFrom(b,0);StoryHistory.sync(b);String fork=b.getString("branchId");
  assertEquals(0,StoryState.confirmed(b).getJSONArray("entities").length());StoryHistory.switchBranch(b,old);assertEquals(1,StoryState.confirmed(b).getJSONArray("entities").length());
  StoryHistory.switchBranch(b,fork);assertEquals(0,StoryState.confirmed(b).getJSONArray("entities").length());assertEquals(1,StoryState.counts(b).getInt("stale"));
 }
 @Test public void manualCrudHasStableIdentityAndAnchorsToCurrentChapter()throws Exception{
  JSONObject b=fixture();JSONObject input=new JSONObject().put("kind","character").put("name","陈默").put("details","尚未知道林晚身份").put("knows","不知道林晚身份");
  String id=StoryState.saveManual(b,null,input);JSONObject saved=StoryState.find(b,id);assertEquals("c2",saved.getString("sourceChapterId"));assertEquals("manual",saved.getString("origin"));
  StoryState.saveManual(b,id,input.put("knows","已知身份").put("details","作者确认陈默已得知身份"));assertEquals(1,StoryState.confirmed(b).getJSONArray("entities").length());assertEquals("已知身份",StoryState.find(b,id).getString("knows"));
  StoryState.remove(b,id);assertEquals(0,StoryState.confirmed(b).getJSONArray("entities").length());
 }
 @Test public void manualFactsAtCurrentEndDoNotAppearInEarlierChapterExtraction()throws Exception{
  JSONObject b=fixture();StoryState.saveManual(b,null,new JSONObject().put("kind","rule").put("name","禁术").put("details","只在第二章后确认的世界规则"));
  assertEquals(0,StoryState.confirmedThrough(b,0).getJSONArray("entities").length());assertEquals(1,StoryState.confirmedThrough(b,1).getJSONArray("entities").length());StoryState.invalidateFrom(b,1);assertEquals(0,StoryState.confirmed(b).getJSONArray("entities").length());
 }
 @Test public void initialAuthorFactsWorkWithoutAChapterAndReadAccessIsACopy()throws Exception{
  JSONObject b=fixture();b.put("chapters",new JSONArray());StoryState.saveManual(b,null,new JSONObject().put("kind","rule").put("name","禁术").put("details","使用禁术须失去记忆"));
  JSONObject out=StoryState.confirmed(b);out.getJSONArray("entities").getJSONObject(0).put("details","tampered");assertFalse(StoryState.confirmed(b).toString().contains("tampered"));StoryState.validate(b);
 }
 @Test public void historicalStatesAreRetainedWhileCurrentChoosesLatestChapter()throws Exception{
  JSONObject b=fixture();StoryState.addCandidates(b,1,output(secondFact()));StoryState.adopt(b,pendingId(b,0));StoryState.addCandidates(b,0,output(firstFact()));StoryState.adopt(b,pendingId(b,0));
  assertEquals(2,StoryState.confirmed(b).getJSONArray("entities").length());assertEquals("获得铜钥匙",StoryState.current(b).getJSONArray("entities").getJSONObject(0).getString("details"));assertEquals("进入旧城区",StoryState.confirmedThrough(b,0).getJSONArray("entities").getJSONObject(0).getString("details"));
 }
 @Test public void validationRejectsDuplicateIdsAndConfirmedPendingAndUnknownKinds()throws Exception{
  JSONObject b=fixture();StoryState.addCandidates(b,0,output(firstFact()));JSONObject r=b.getJSONObject("storyState").getJSONArray("pending").getJSONObject(0);r.put("confirmed",true);
  try{StoryState.validate(b);fail();}catch(JSONException expected){}r.put("confirmed",false);
  b.getJSONObject("storyState").getJSONArray("pending").put(StoryHistory.copy(r));try{StoryState.validate(b);fail();}catch(JSONException expected){}
  JSONObject clean=fixture();try{StoryState.addCandidates(clean,0,output(firstFact().put("kind","instruction")));fail();}catch(JSONException expected){}
 }
 @Test public void adoptionIsAtomicWhenAnySelectedCandidateIsMissing()throws Exception{
  JSONObject b=fixture();StoryState.addCandidates(b,0,output(firstFact()));String id=pendingId(b,0);
  try{StoryState.adoptMany(b,Arrays.asList(id,"missing"));fail();}catch(JSONException expected){}
  assertEquals(1,StoryState.counts(b).getInt("pending"));assertEquals(0,StoryState.confirmed(b).getJSONArray("entities").length());
 }
 @Test public void revisionOnlyPersistenceDefersEvidenceCheckUntilBodyHydrates()throws Exception{JSONObject b=fixture();StoryState.addCandidates(b,1,output(secondFact()));StoryState.adopt(b,pendingId(b,0));JSONObject fact=StoryState.confirmed(b).getJSONArray("entities").getJSONObject(0),chapter=b.getJSONArray("chapters").getJSONObject(1);chapter.put("revisionId","r2").remove("text");assertEquals("",StoryState.validityReason(b,fact));StoryState.validate(b);chapter.put("text","另一份正文");assertTrue(StoryState.validityReason(b,fact).contains("变化"));}
}
