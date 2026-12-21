package cn.moye.app;

import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class StateProjectionTest {
 JSONObject book()throws Exception{
  JSONArray chapters=new JSONArray();
  chapters.put(new JSONObject().put("id","c1").put("text","林晚进入旧城区。陈默不知道她的身份。"));
  chapters.put(new JSONObject().put("id","c2").put("text","林晚取得铜钥匙。林晚抵达码头。"));
  chapters.put(new JSONObject().put("id","c3").put("text","林晚离开码头前往南山。"));
  return new JSONObject().put("id","book").put("branchId","main").put("chapters",chapters).put("storyState",StoryState.empty());
 }
 JSONObject fact(JSONObject book,String id,String kind,String name,int index)throws Exception{
  JSONObject row=new JSONObject().put("id",id).put("kind",kind).put("name",name).put("details","固定说明")
   .put("confirmed",true).put("stale",false).put("updatedAt","2026-09-15");
  StoryState.anchor(book,row,index,index<0?"":book.getJSONArray("chapters").getJSONObject(index).getString("text"),index<0?"manual":"model");
  book.getJSONObject("storyState").getJSONArray(StoryState.group(kind)).put(row);return row;
 }
 JSONObject record(JSONObject projected,String name)throws Exception{
  JSONArray rows=projected.getJSONArray("records");for(int i=0;i<rows.length();i++)if(name.equals(rows.getJSONObject(i).getString("name")))return rows.getJSONObject(i);
  throw new AssertionError("Missing projection: "+name);
 }
 @Test public void mergesFieldsWithoutLosingEarlierKnowledgeAndKeepsFieldProvenance()throws Exception{
  JSONObject b=book();fact(b,"early","character","林晚",0).put("location","旧城区").put("knows","不知道陈默去向");
  fact(b,"late","character","林晚",1).put("location","码头");
  JSONObject projected=record(StateProjection.build(b,2),"林晚"),fields=projected.getJSONObject("fields"),sources=projected.getJSONObject("sources");
  assertEquals("码头",fields.getString("location"));assertEquals("不知道陈默去向",fields.getString("knows"));
  assertEquals("late",sources.getJSONObject("location").getString("recordId"));assertEquals("c1",sources.getJSONObject("knows").getString("sourceChapterId"));
 }
 @Test public void explicitEmptyValueClearsInsteadOfResurrectingEarlierField()throws Exception{
  JSONObject b=book();fact(b,"early","character","林晚",0).put("goal","找到钥匙");fact(b,"late","character","林晚",1).put("goal","");
  JSONObject p=record(StateProjection.build(b,2),"林晚");assertTrue(p.getJSONObject("fields").has("goal"));assertEquals("",p.getJSONObject("fields").getString("goal"));
  assertEquals("late",p.getJSONObject("sources").getJSONObject("goal").getString("recordId"));
 }
 @Test public void sameChapterContradictionIsExplicitAndOtherFieldsSurvive()throws Exception{
  JSONObject b=book();fact(b,"a","character","林晚",1).put("location","码头").put("goal","保管钥匙");
  fact(b,"b","character","林晚",1).put("location","旧城");
  JSONObject output=StateProjection.build(b,2),p=record(output,"林晚");
  assertFalse(p.getJSONObject("fields").has("location"));assertFalse(p.getJSONObject("sources").has("location"));assertEquals("保管钥匙",p.getJSONObject("fields").getString("goal"));
  JSONArray conflicts=output.getJSONArray("conflicts");assertEquals(1,conflicts.length());JSONObject c=conflicts.getJSONObject(0);
  assertEquals("location",c.getString("field"));assertEquals(1,c.getInt("sourceChapterIndex"));assertEquals(2,c.getJSONArray("values").length());
  assertEquals("a",c.getJSONArray("values").getJSONObject(0).getString("recordId"));assertEquals("c2",c.getJSONArray("values").getJSONObject(1).getString("sourceChapterId"));
 }
 @Test public void laterObservationResolvesConflictEvenWhenStoredBeforeOlderRows()throws Exception{
  JSONObject b=book();fact(b,"latest","character","林晚",2).put("location","南山");
  fact(b,"a","character","林晚",1).put("location","码头");fact(b,"b","character","林晚",1).put("location","旧城");
  JSONObject output=StateProjection.build(b,2);assertEquals(0,output.getJSONArray("conflicts").length());assertEquals("南山",record(output,"林晚").getJSONObject("fields").getString("location"));
  JSONObject old=StateProjection.build(b,1);assertEquals(1,old.getJSONArray("conflicts").length());assertFalse(record(old,"林晚").getJSONObject("fields").has("location"));
 }
 @Test public void laterPartialObservationDoesNotClearAnUnresolvedEarlierConflict()throws Exception{
  JSONObject b=book();fact(b,"a","character","林晚",1).put("location","码头");fact(b,"b","character","林晚",1).put("location","旧城");
  fact(b,"latest","character","林晚",2).put("goal","上山");
  JSONObject output=StateProjection.build(b,2);assertEquals(1,output.getJSONArray("conflicts").length());assertFalse(record(output,"林晚").getJSONObject("fields").has("location"));
  assertEquals("上山",record(output,"林晚").getJSONObject("fields").getString("goal"));
 }
 @Test public void identicalValuesAtSameChapterDoNotBecomeFalseConflicts()throws Exception{
  JSONObject b=book();fact(b,"b","character","林晚",1).put("status","持有钥匙");fact(b,"a","character","林晚",1).put("status","持有钥匙");
  JSONObject output=StateProjection.build(b,2);assertEquals(0,output.getJSONArray("conflicts").length());assertEquals("a",record(output,"林晚").getJSONObject("sources").getJSONObject("status").getString("recordId"));
 }
 @Test public void chapterAnchorPreventsFutureKnowledgeLeakingIntoEarlierWriting()throws Exception{
  JSONObject b=book();fact(b,"old","character","林晚",0).put("knows","不知道陈默去向");fact(b,"new","character","林晚",1).put("knows","陈默已离开北港");
  JSONObject output=StateProjection.build(b,0);assertEquals("不知道陈默去向",record(output,"林晚").getJSONObject("fields").getString("knows"));
  assertEquals(1,output.getJSONArray("omitted").length());assertEquals("state:entities:new",output.getJSONArray("omitted").getJSONObject(0).getString("id"));
 }
 @Test public void invalidSourcePendingAndUnconfirmedFactsAreExcluded()throws Exception{
  JSONObject b=book();fact(b,"wrong-branch","character","外分支人物",0).put("sourceChapterId","different-c1");
  fact(b,"wrong-hash","character","过期人物",1).put("sourceFingerprint","obsolete");
  fact(b,"wrong-quote","character","伪证据",1).put("sourceQuote","正文没有这句话");
  fact(b,"unconfirmed","character","未确认",0).put("confirmed",false);
  fact(b,"stale","character","失效",0).put("stale",true).put("staleReason","");
  JSONObject pending=new JSONObject(fact(b,"temporary","character","林晚",0).toString()).put("id","candidate");
  b.getJSONObject("storyState").getJSONArray("entities").remove(5);b.getJSONObject("storyState").getJSONArray("pending").put(pending);
  JSONObject output=StateProjection.build(b,2);assertEquals(0,output.getJSONArray("records").length());assertEquals(6,output.getJSONArray("omitted").length());
  assertEquals("state:pending:candidate",output.getJSONArray("omitted").getJSONObject(5).getString("id"));
 }
 @Test public void initialAuthorRulesAndSharedPreForkChaptersRemainAvailable()throws Exception{
  JSONObject b=book();fact(b,"rule","rule","禁术",-1).put("details","禁术会消耗记忆");fact(b,"old","character","林晚",0).put("location","旧城区");
  b.put("branchId","new-branch");JSONObject output=StateProjection.build(b,0);assertEquals(2,output.getJSONArray("records").length());assertEquals(-1,record(output,"禁术").getInt("sourceChapterIndex"));
  JSONObject beforeStory=StateProjection.build(b,-1);assertEquals(1,beforeStory.getJSONArray("records").length());assertEquals("禁术",beforeStory.getJSONArray("records").getJSONObject(0).getString("name"));
 }
 @Test public void eventsRemainIndependentWhileThreadsMergeFieldByField()throws Exception{
  JSONObject b=book();fact(b,"e1","event","夜访",0).put("details","第一次拜访");fact(b,"e2","event","夜访",1).put("details","第二次拜访");
  fact(b,"t1","thread","铜钥匙",0).put("payoff","南山篇").put("status","埋下");fact(b,"t2","thread","铜钥匙",1).put("status","推进");
  JSONObject output=StateProjection.build(b,2);assertEquals(3,output.getJSONArray("records").length());
  assertEquals("projection:event:e1",output.getJSONArray("records").getJSONObject(0).getString("id"));assertEquals("projection:event:e2",output.getJSONArray("records").getJSONObject(1).getString("id"));
  JSONObject fields=record(output,"铜钥匙").getJSONObject("fields");assertEquals("南山篇",fields.getString("payoff"));assertEquals("推进",fields.getString("status"));
 }
 @Test public void projectionDoesNotMutateBookOrShareReturnedMutableObjects()throws Exception{
  JSONObject b=book();fact(b,"a","character","林晚",0).put("location","旧城");String before=b.toString();
  JSONObject output=StateProjection.build(b,2),p=record(output,"林晚");p.getJSONObject("fields").put("location","篡改");p.getJSONObject("sources").getJSONObject("location").put("sourceQuote","篡改");
  assertEquals(before,b.toString());assertEquals("旧城",record(StateProjection.build(b,2),"林晚").getJSONObject("fields").getString("location"));
 }
 @Test public void legacyBookWithoutStateIsReadOnlyAndEmpty()throws Exception{
  JSONObject b=book();b.remove("storyState");String before=b.toString();JSONObject output=StateProjection.build(b,2);
  assertEquals(0,output.getJSONArray("records").length());assertEquals(0,output.getJSONArray("conflicts").length());assertEquals(0,output.getJSONArray("omitted").length());assertEquals(before,b.toString());
 }
 @Test public void extractionNameReferenceContainsOnlyRelevantNamesWithoutFactsOrFutureKnowledge()throws Exception{
  JSONObject b=book();fact(b,"old","character","林晚",0).put("details","秘密设定不应随名称发送");fact(b,"future","character","陈默",1);
  fact(b,"unrelated","rule","禁术",-1);fact(b,"e1","event","入城",0);fact(b,"e2","event","入城",0);
  String reference=StateProjection.nameReference(b,0,"林晚入城，陈默在门口。");JSONArray names=new JSONArray(reference);assertEquals(2,names.length());
  assertFalse(reference.contains("秘密"));assertFalse(reference.contains("陈默"));assertFalse(reference.contains("禁术"));
  for(int i=0;i<names.length();i++){JSONObject name=names.getJSONObject(i);assertEquals(2,name.length());assertTrue(name.has("kind"));assertTrue(name.has("name"));}
 }
 @Test public void extractionNameReferenceIsBoundedAndSkipsOversizedNamesWithoutBlockingLaterNames()throws Exception{
  JSONObject b=book();String longName=String.join("",java.util.Collections.nCopies(1250,"长"));StringBuilder body=new StringBuilder(longName);
  fact(b,"long","character",longName,-1);
  for(int i=0;i<100;i++){String name="人物"+i+"号";body.append(name).append('；');fact(b,"f"+i,"character",name,-1);}
  String reference=StateProjection.nameReference(b,2,body.toString());assertTrue(reference.length()<=1200);JSONArray names=new JSONArray(reference);
  assertTrue(names.length()>0);assertTrue(names.length()<=60);assertEquals("人物0号",names.getJSONObject(0).getString("name"));assertFalse(reference.contains(longName));
 }
 @Test public void separateSecretsAndRelationsRemainSourceBoundObservationsNotOneCompleteSnapshot()throws Exception{
  JSONObject b=book();fact(b,"late","character","林晚",1).put("knows","得知铜钥匙藏在码头").put("relations","认识摆渡人");
  fact(b,"early","character","林晚",0).put("knows","知道师父是凶手").put("relations","陈默仍是盟友");
  JSONObject p=record(StateProjection.build(b,2),"林晚");JSONArray knowledge=p.getJSONObject("observations").getJSONArray("knows"),relations=p.getJSONObject("observations").getJSONArray("relations");
  assertEquals("得知铜钥匙藏在码头",p.getJSONObject("fields").getString("knows"));assertEquals(2,knowledge.length());assertEquals(2,relations.length());
  assertEquals("知道师父是凶手",knowledge.getJSONObject(0).getString("value"));assertEquals("early",knowledge.getJSONObject(0).getString("recordId"));assertEquals("c1",knowledge.getJSONObject(0).getString("sourceChapterId"));
  assertEquals("得知铜钥匙藏在码头",knowledge.getJSONObject(1).getString("value"));assertEquals(1,knowledge.getJSONObject(1).getInt("sourceChapterIndex"));assertEquals("认识摆渡人",relations.getJSONObject(1).getString("value"));
  JSONObject earlier=record(StateProjection.build(b,0),"林晚");assertEquals(1,earlier.getJSONObject("observations").getJSONArray("knows").length());
 }
 @Test public void explicitClearCutsOffEarlierObservationsButNotSubsequentOnes()throws Exception{
  JSONObject b=book();fact(b,"early","character","林晚",0).put("knows","旧秘密").put("relations","旧关系");
  fact(b,"clear","character","林晚",1).put("knows","").put("relations","");fact(b,"new","character","林晚",2).put("knows","新秘密");
  JSONObject afterClear=record(StateProjection.build(b,1),"林晚");assertEquals("",afterClear.getJSONObject("fields").getString("knows"));assertEquals(0,afterClear.getJSONObject("observations").getJSONArray("knows").length());
  JSONObject p=record(StateProjection.build(b,2),"林晚");JSONArray knowledge=p.getJSONObject("observations").getJSONArray("knows");assertEquals(1,knowledge.length());assertEquals("新秘密",knowledge.getJSONObject(0).getString("value"));assertEquals(0,p.getJSONObject("observations").getJSONArray("relations").length());
 }
 @Test public void laterUnrelatedKnowledgeDoesNotResolveEarlierCompetingObservations()throws Exception{
  JSONObject b=book();fact(b,"a","character","林晚",0).put("knows","知道师父是凶手");fact(b,"b","character","林晚",0).put("knows","不知道师父是凶手");
  fact(b,"c","character","林晚",1).put("knows","知道码头有钥匙");fact(b,"d","character","林晚",1).put("knows","不知道码头有钥匙");fact(b,"later","character","林晚",2).put("knows","认识摆渡人");
  JSONObject output=StateProjection.build(b,2);JSONArray conflicts=output.getJSONArray("conflicts");assertEquals(2,conflicts.length());assertNotEquals(conflicts.getJSONObject(0).getString("id"),conflicts.getJSONObject(1).getString("id"));
  JSONArray knowledge=record(output,"林晚").getJSONObject("observations").getJSONArray("knows");assertEquals(1,knowledge.length());assertEquals("认识摆渡人",knowledge.getJSONObject(0).getString("value"));
  fact(b,"cleared","character","林晚",2).put("knows","");assertEquals(3,StateProjection.build(b,2).getJSONArray("conflicts").length());
 }
 @Test public void clearBoundaryCanResolveHistoricalKnowledgeConflictWithoutInventingNewKnowledge()throws Exception{
  JSONObject b=book();fact(b,"a","character","林晚",0).put("knows","知道");fact(b,"b","character","林晚",0).put("knows","不知道");fact(b,"clear","character","林晚",1).put("knows","");
  JSONObject output=StateProjection.build(b,2);assertEquals(0,output.getJSONArray("conflicts").length());assertEquals(0,record(output,"林晚").getJSONObject("observations").getJSONArray("knows").length());
 }
 @Test public void observationsExcludeInvalidSourcesAndReturnedHistoryCannotChangeBook()throws Exception{
  JSONObject b=book();fact(b,"valid","character","林晚",0).put("knows","有效知识");fact(b,"invalid","character","林晚",1).put("knows","错误分支知识").put("sourceChapterId","foreign");
  String original=b.toString();JSONArray knowledge=record(StateProjection.build(b,2),"林晚").getJSONObject("observations").getJSONArray("knows");assertEquals(1,knowledge.length());knowledge.getJSONObject(0).put("value","篡改").put("sourceQuote","篡改");assertEquals(original,b.toString());
 }
 JSONObject controls()throws Exception{return new JSONObject().put("kind","character").put("name","林晚").put("details","人工补充位置").put("location","南山").put("knows","").put("relations"," ").put("goal","");}
 @Test public void newManualBlankControlsDoNotEraseUnmentionedKnowledgeOrRelations()throws Exception{
  JSONObject b=book();fact(b,"earlier","character","林晚",0).put("knows","知道旧秘密").put("relations","与陈默结盟");JSONObject controls=controls();String input=controls.toString();
  JSONObject value=StateProjection.manualInput(new JSONObject(),controls);assertFalse(value.has("knows"));assertFalse(value.has("relations"));assertFalse(value.has("goal"));assertEquals(input,controls.toString());
  StoryState.saveManual(b,null,value);JSONObject p=record(StateProjection.build(b,2),"林晚");assertEquals("知道旧秘密",p.getJSONObject("fields").getString("knows"));assertEquals("与陈默结盟",p.getJSONObject("fields").getString("relations"));assertEquals("南山",p.getJSONObject("fields").getString("location"));
 }
 @Test public void editingExistingManualFieldCanExplicitlyClearWithoutClearingNeverRecordedFields()throws Exception{
  JSONObject original=new JSONObject().put("knows","旧秘密");String before=original.toString();JSONObject value=StateProjection.manualInput(original,controls());
  assertTrue(value.has("knows"));assertEquals("",value.getString("knows"));assertFalse(value.has("goal"));assertFalse(value.has("relations"));assertEquals(before,original.toString());
 }
 @Test public void manualCorrectionKeepsOriginalChapterIdAndRecordIdAndReplacesModelQuoteWithAuthorOrigin()throws Exception{
  JSONObject b=book(),previous=new JSONObject(fact(b,"original","character","林晚",0).put("location","旧城").toString());
  int anchor=StateProjection.manualSourceIndex(b,previous);JSONObject value=StateProjection.manualInput(previous,controls());String id=StoryState.saveManual(b,"original",value);JSONObject changed=StoryState.find(b,id);StoryState.anchor(b,changed,anchor,"","manual");StoryState.validate(b);
  assertEquals("original",id);assertEquals(0,changed.getInt("sourceChapterIndex"));assertEquals("c1",changed.getString("sourceChapterId"));assertEquals("manual",changed.getString("origin"));assertEquals("",changed.getString("sourceQuote"));assertEquals("",StoryState.validityReason(b,changed));
  assertEquals("南山",record(StateProjection.build(b,0),"林晚").getJSONObject("fields").getString("location"));
 }
 @Test public void missingManualSourceFallsBackToCurrentChapterWhileInitialSettingStaysInitial()throws Exception{
  JSONObject b=book();assertEquals(2,StateProjection.manualSourceIndex(b,new JSONObject()));
  assertEquals(2,StateProjection.manualSourceIndex(b,new JSONObject().put("sourceChapterIndex",0).put("sourceChapterId","other-branch")));
  assertEquals(-1,StateProjection.manualSourceIndex(b,new JSONObject().put("sourceChapterIndex",-1).put("sourceChapterId","")));
 }
}
