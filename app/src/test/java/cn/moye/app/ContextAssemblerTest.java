package cn.moye.app;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class ContextAssemblerTest {
 private JSONObject book()throws Exception{
  return new JSONObject().put("id","book-context").put("title","透明上下文测试").put("branchId","current-line")
    .put("branchName","当前线").put("intent","侦探寻找青铜钥匙").put("chapters",new JSONArray());
 }
 private JSONObject chapter(String id,String text)throws Exception{return new JSONObject().put("id",id).put("title",id).put("text",text);}
 private JSONObject item(JSONObject report,String id)throws Exception{
  JSONArray items=report.getJSONArray("items");for(int i=0;i<items.length();i++)if(items.getJSONObject(i).getString("id").equals(id))return items.getJSONObject(i);
  throw new AssertionError("Missing context manifest item "+id);
 }
 private String repeat(String value,int count){StringBuilder b=new StringBuilder();for(int i=0;i<count;i++)b.append(value);return b.toString();}
 private JSONObject fact(String id,JSONObject source)throws Exception{
  return new JSONObject().put("id",id).put("kind","character").put("name",id).put("details","林晚拿走青铜钥匙")
    .put("confirmed",true).put("stale",false).put("origin","model").put("sourceChapterId",source.getString("id"))
    .put("sourceChapterIndex",0).put("sourceFingerprint",StoryState.fingerprint(source.getString("text"))).put("sourceQuote","青铜钥匙");
 }

 @Test public void emptyBookHasDeterministicUsefulReportWithoutMutation()throws Exception{
  JSONObject book=book();book.remove("intent");String before=book.toString();
  JSONObject first=ContextAssembler.build(book,false,""),second=ContextAssembler.build(book,false,"");
  assertEquals(before,book.toString());assertEquals(first.toString(),second.toString());
  assertTrue(first.getString("text").contains("当前线"));assertEquals(24000,first.getInt("charBudget"));
  assertFalse(item(first,"material:intent").getBoolean("included"));
  String rendered=ContextAssembler.render(first);assertTrue(rendered.contains("模型上下文全文"));assertTrue(rendered.contains("并非模型供应商 tokenizer"));
 }

 @Test public void onlyCurrentBranchChaptersEnterTextAndAllStaleMaterialsAreVisibleAsSkipped()throws Exception{
  JSONObject book=book();book.getJSONArray("chapters").put(chapter("current","CURRENT_BODY"));
  book.put("branches",new JSONArray().put(new JSONObject().put("state",new JSONObject().put("chapters",new JSONArray().put(chapter("old","ARCHIVED_FUTURE"))))));
  for(String key:new String[]{"cards","memory","outline","plan"})book.put(key,"STALE_"+key).put(key+"Stale",true);
  JSONObject report=ContextAssembler.build(book,false,"ARCHIVED_FUTURE");String text=report.getString("text");
  assertTrue(text.contains("CURRENT_BODY"));assertFalse(text.contains("ARCHIVED_FUTURE"));
  for(String key:new String[]{"cards","memory","outline","plan"}){
   assertFalse(text.contains("STALE_"+key));assertFalse(item(report,"material:"+key).getBoolean("included"));
   assertTrue(item(report,"material:"+key).getString("reason").contains("失效"));
  }
 }

 @Test public void recentBridgeIsBoundedAndCannotBeExcluded()throws Exception{
  JSONObject book=book();String first=repeat("前章完整片段。",200),last=repeat("后章完整片段。",200);
  book.getJSONArray("chapters").put(chapter("earlier","UNRELATED_OLD")).put(chapter("recent",first)).put(chapter("last",last));
  book.put("contextExcludedIds",new JSONArray().put("chapter:recent").put("chapter:last").put("material:intent"));
  JSONObject report=ContextAssembler.build(book,false,"完全无关的检索");String text=report.getString("text");
  assertFalse(text.contains(first));assertFalse(text.contains(last));assertTrue(text.contains("前章完整片段。"));assertTrue(text.contains("后章完整片段。"));assertTrue(text.contains("省略中段"));
  assertEquals(first,book.getJSONArray("chapters").getJSONObject(1).getString("text"));
  assertTrue(item(report,"chapter:recent").getString("reason").contains("不能排除"));
  assertTrue(item(report,"material:intent").getBoolean("included"));
  assertFalse(item(report,"chapter:earlier").getBoolean("included"));
 }

 @Test public void hugeRecentChapterNoLongerBlocksSmallBudgetAndSourceIsUnchanged()throws Exception{
  JSONObject book=book().put("contextBudgetChars",4000);String body=repeat("长章全文",1200);
  book.getJSONArray("chapters").put(chapter("long",body));
  JSONObject report=ContextAssembler.build(book,false,"");assertTrue(report.getString("text").length()<=4000);assertFalse(report.getString("text").contains(body));assertTrue(report.getString("text").contains("接续位置"));
  book.put("intent",repeat("不可丢弃的要求",1000));
  try{ContextAssembler.build(book,false,"");fail("Required author instructions must not be silently cut");}
  catch(org.json.JSONException expected){assertTrue(expected.getMessage().contains("未发送请求"));}
  assertEquals(body,book.getJSONArray("chapters").getJSONObject(0).getString("text"));
 }

 @Test public void budgetIncludesSectionHeadingsAndSkippedMaterialHasReason()throws Exception{
  JSONObject book=book().put("contextBudgetChars",4000).put("cards",repeat("资料",3000));
  book.getJSONArray("chapters").put(chapter("recent","最近正文"));
  JSONObject report=ContextAssembler.build(book,false,"");String text=report.getString("text");
  assertTrue(text.length()<=4000);assertEquals(text.length(),report.getInt("chars"));
  assertFalse(item(report,"material:cards").getBoolean("included"));assertTrue(item(report,"material:cards").getString("reason").contains("超过剩余预算"));
  JSONArray manifest=report.getJSONArray("items");int sum=0,omitted=0;
  for(int i=0;i<manifest.length();i++){JSONObject record=manifest.getJSONObject(i);if(record.getBoolean("included"))sum+=record.getInt("chars");else omitted++;}
  assertEquals(text.length(),sum);assertEquals(omitted,report.getInt("omittedCount"));
 }

 @Test public void earlierChapterLexicalSelectionIsExplicitAndDeterministic()throws Exception{
  JSONObject book=book();JSONArray chapters=book.getJSONArray("chapters");
  for(int i=0;i<7;i++)chapters.put(chapter("old"+i,"青铜钥匙与检索事件 "+i));
  chapters.put(chapter("unrelated","别处盛开花朵")).put(chapter("recent","近日正文")).put(chapter("last","最后正文"));
  JSONObject report=ContextAssembler.build(book,false,"青铜钥匙");int count=0;
  for(int i=0;i<7;i++)if(item(report,"chapter:old"+i).getBoolean("included"))count++;
  assertEquals(4,count);assertTrue(item(report,"chapter:old6").getBoolean("included"));
  assertTrue(item(report,"chapter:old0").getString("reason").contains("排序"));
  assertTrue(item(report,"chapter:unrelated").getString("reason").contains("没有词法匹配"));
  assertEquals(report.getString("text"),ContextAssembler.build(new JSONObject(book.toString()),false,"青铜钥匙").getString("text"));
 }

 @Test public void selectedExclusionsAreHonoredWithoutSilentlyRemovingOtherMatches()throws Exception{
  JSONObject book=book().put("cards","EXCLUDED_CARDS");JSONArray chapters=book.getJSONArray("chapters");
  chapters.put(chapter("match1","青铜钥匙 FIRST_EXCLUDED")).put(chapter("match2","青铜钥匙 SECOND_INCLUDED"))
    .put(chapter("recent","近章")).put(chapter("last","末章"));
  book.put("contextExcludedIds",new JSONArray().put("material:cards").put("chapter:match1"));
  JSONObject report=ContextAssembler.build(book,false,"青铜钥匙");String text=report.getString("text");
  assertFalse(text.contains("EXCLUDED_CARDS"));assertFalse(text.contains("FIRST_EXCLUDED"));assertTrue(text.contains("SECOND_INCLUDED"));
  assertTrue(item(report,"chapter:match1").getString("reason").contains("作者"));assertTrue(item(report,"material:cards").getString("reason").contains("作者"));
 }

 @Test public void explicitSummaryUsedOnlyWhenBoundToTheCurrentSource()throws Exception{
  JSONObject book=book().put("contextBudgetChars",4000);JSONObject longChapter=chapter("old","青铜钥匙 "+repeat("旧章具体事件",1000));
  longChapter.put("summary","SOURCE_BOUND_SUMMARY").put("summarySourceFingerprint",StoryState.fingerprint(longChapter.getString("text")));
  book.getJSONArray("chapters").put(longChapter).put(chapter("recent","近日正文")).put(chapter("last","最后正文"));
  JSONObject report=ContextAssembler.build(book,false,"青铜钥匙");
  assertTrue(report.getString("text").contains("SOURCE_BOUND_SUMMARY"));assertTrue(item(report,"chapter:old").getString("reason").contains("显式摘要"));
  assertTrue(item(report,"chapter:old").getString("content").contains("非正文全文"));
  longChapter.put("text",longChapter.getString("text")+"正文已变");
  JSONObject changed=ContextAssembler.build(book,false,"青铜钥匙");assertFalse(changed.getString("text").contains("SOURCE_BOUND_SUMMARY"));
  assertTrue(item(changed,"chapter:old").getBoolean("included"));assertTrue(item(changed,"chapter:old").getString("content").contains("原文检索节选"));
 }

 @Test public void invalidOrUnconfirmedStoryFactsNeverEnterModelText()throws Exception{
  JSONObject book=book();JSONObject source=chapter("source","林晚拿走青铜钥匙。CURRENT_EVIDENCE");book.getJSONArray("chapters").put(source);
  JSONObject valid=fact("valid",source).put("details","VALID_FACT"),pending=fact("pending",source).put("confirmed",false).put("details","PENDING_FACT");
  JSONObject stale=fact("stale",source).put("stale",true).put("details","STALE_FACT");
  JSONObject foreign=fact("foreign",source).put("sourceChapterId","archive-only").put("details","FOREIGN_BRANCH_FACT");
  JSONObject changed=fact("changed",source).put("sourceFingerprint","wrong-fingerprint").put("details","MODIFIED_SOURCE_FACT");
  JSONObject invented=fact("invented",source).put("sourceQuote","正文从未出现的证据").put("details","INVENTED_QUOTE_FACT");
  book.put("storyState",new JSONObject().put("entities",new JSONArray().put(valid).put(pending).put(stale).put(foreign).put(changed).put(invented))
    .put("pending",new JSONArray().put(fact("queued",source).put("confirmed",false).put("details","QUEUED_FACT"))));
  JSONObject report=ContextAssembler.build(book,false,"");String text=report.getString("text");assertTrue(text.contains("VALID_FACT"));
  for(String secret:new String[]{"PENDING_FACT","STALE_FACT","FOREIGN_BRANCH_FACT","MODIFIED_SOURCE_FACT","INVENTED_QUOTE_FACT","QUEUED_FACT"})assertFalse(secret,text.contains(secret));
  for(String id:new String[]{"pending","stale","foreign","changed","invented"})assertFalse(item(report,"state:entities:"+id).getBoolean("included"));
  assertFalse(item(report,"state:pending:queued").getBoolean("included"));
 }

 @Test public void futurePlansCannotBecomeFactsOrLeakIntoPlannerSelfContext()throws Exception{
  JSONObject book=book().put("plan","ROLLING_FUTURE").put("outline","BOOK_FUTURE");
  JSONArray plans=new JSONArray().put(new JSONObject().put("id","volume").put("kind","volume").put("title","卷目标"))
    .put(new JSONObject().put("id","next").put("kind","chapter").put("parentId","volume").put("chapterNumber",1).put("title","NEXT_FUTURE"))
    .put(new JSONObject().put("id","scene").put("kind","scene").put("parentId","next").put("title","NEXT_SCENE"))
    .put(new JSONObject().put("id","later").put("kind","chapter").put("parentId","volume").put("chapterNumber",2).put("title","LATER_FUTURE"));
  book.put("planTree",plans);
  JSONObject writing=ContextAssembler.build(book,false,"");String text=writing.getString("text");
  assertTrue(text.contains("NEXT_FUTURE"));assertTrue(text.contains("NEXT_SCENE"));assertFalse(text.contains("LATER_FUTURE"));
  assertTrue(text.contains("未来计划，尚未发生"));assertFalse(item(writing,"plan:later").getBoolean("included"));
  JSONObject planning=ContextAssembler.build(book,true,"");assertFalse(planning.getString("text").contains("ROLLING_FUTURE"));
  assertFalse(planning.getString("text").contains("NEXT_FUTURE"));assertTrue(planning.getString("text").contains("BOOK_FUTURE"));
  assertTrue(item(planning,"plan:next").getString("reason").contains("规划模式"));
 }

 @Test public void invalidPlanAncestorsExcludeDescendants()throws Exception{
  JSONObject book=book();JSONArray plans=new JSONArray()
    .put(new JSONObject().put("id","stale-parent").put("kind","volume").put("stale",true).put("title","STALE_PARENT"))
    .put(new JSONObject().put("id","child").put("kind","chapter").put("chapterNumber",1).put("parentId","stale-parent").put("title","STALE_CHILD"))
    .put(new JSONObject().put("id","orphan").put("kind","scene").put("parentId","missing").put("title","ORPHAN"))
    .put(new JSONObject().put("id","cycle-a").put("kind","arc").put("parentId","cycle-b").put("title","CYCLE_A"))
    .put(new JSONObject().put("id","cycle-b").put("kind","arc").put("parentId","cycle-a").put("title","CYCLE_B"));
  book.put("planTree",plans);JSONObject report=ContextAssembler.build(book,false,"");
  for(String id:new String[]{"stale-parent","child","orphan","cycle-a","cycle-b"})assertFalse(item(report,"plan:"+id).getBoolean("included"));
  assertTrue(item(report,"plan:child").getString("reason").contains("失效"));
  assertTrue(item(report,"plan:orphan").getString("reason").contains("不存在"));
  assertTrue(item(report,"plan:cycle-a").getString("reason").contains("循环"));
 }

 @Test public void callerBudgetIsClampedAndTokenCountIsClearlyOnlyAnEstimate()throws Exception{
  JSONObject book=book().put("contextBudgetChars",1);assertEquals(4000,ContextAssembler.build(book,false,"").getInt("charBudget"));
  book.put("contextBudgetChars",Integer.MAX_VALUE);assertEquals(60000,ContextAssembler.build(book,false,"").getInt("charBudget"));
  assertEquals(4,ContextAssembler.estimateTokens("中文abcd\uD83D\uDCD6"));
 }

 @Test public void longApprovedSummaryIsReusableAndConflictsStayBounded()throws Exception{
  JSONObject book=book();JSONObject c=chapter("last","证据正文");ChapterMemory.save(c,repeat("摘要事实",240));book.getJSONArray("chapters").put(c);
  assertTrue(ContextAssembler.build(book,false,"").getString("text").contains(c.getString("summary")));
  JSONArray facts=new JSONArray();for(int i=0;i<100;i++){JSONObject f=fact("a"+i,c).put("name","人"+i).put("sourceQuote","证据").put("details","左值");facts.put(f);facts.put(new JSONObject(f.toString()).put("id","b"+i).put("details","右值"));}
  book.put("storyState",new JSONObject().put("entities",facts));
  JSONObject report=ContextAssembler.build(book,false,"人99");assertTrue(report.getInt("estimatedTokens")<=report.getInt("tokenBudget"));assertTrue(report.getString("text").contains("共 100 个字段"));
 }

 @Test public void projectionExclusionAlsoHidesItsConflictDetails()throws Exception{
  JSONObject book=book();JSONObject c=chapter("last","证据");book.getJSONArray("chapters").put(c);
  JSONObject a=fact("a",c).put("name","隐名").put("sourceQuote","证据").put("details","甲"),b=new JSONObject(a.toString()).put("id","b").put("details","乙");
  book.put("storyState",new JSONObject().put("entities",new JSONArray().put(a).put(b))).put("contextExcludedIds",new JSONArray().put("projection:character:隐名"));
  String text=ContextAssembler.build(book,false,"").getString("text");assertFalse(text.contains("隐名"));assertTrue(text.contains("故事状态待核对"));
 }

 @Test public void millionCharacterCorpusRetrievesDistantEvidenceWithConstantRequestSize()throws Exception{
  JSONObject book=book().put("intent","续写古印线索");JSONArray chapters=book.getJSONArray("chapters");
  for(int i=0;i<400;i++)chapters.put(chapter("c"+i,repeat("山路行军，营中整备。",250)+(i==7?"独有龙骨古印藏在枯井。":"")));
  String before=book.toString();JSONObject report=ContextAssembler.build(book,false,"龙骨古印");
  assertTrue(report.getString("text").contains("独有龙骨古印藏在枯井。"));assertTrue(report.getInt("chars")<7000);assertTrue(report.getInt("estimatedTokens")<=8000);assertEquals(before,book.toString());
  int manifestText=0;JSONArray items=report.getJSONArray("items");for(int i=0;i<items.length();i++)manifestText+=items.getJSONObject(i).getString("content").length();assertTrue(manifestText<10000);
 }

 @Test public void earlierSecretIsNotForgottenWhenLaterKnowledgeIsAdded()throws Exception{
  JSONObject book=book();JSONObject first=chapter("first","来源甲"),last=chapter("last","来源乙");book.getJSONArray("chapters").put(first).put(last);
  JSONObject a=fact("a",first).put("name","林晚").put("sourceQuote","来源甲").put("knows","知道师父是凶手"),b=fact("b",last).put("name","林晚").put("sourceChapterIndex",1).put("sourceQuote","来源乙").put("knows","知道钥匙在码头");
  book.put("storyState",new JSONObject().put("entities",new JSONArray().put(a).put(b)));
  String text=ContextAssembler.build(book,false,"林晚寻找师父").getString("text");assertTrue(text.contains("知道师父是凶手"));assertTrue(text.contains("知道钥匙在码头"));assertTrue(text.contains("不是完整知识"));
  book.put("contextExcludedIds",new JSONArray().put("projection:character:林晚"));String excluded=ContextAssembler.build(book,false,"").getString("text");assertFalse(excluded.contains("知道师父是凶手"));assertFalse(excluded.contains("知道钥匙在码头"));
 }
}
