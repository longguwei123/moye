package cn.moye.app;

import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class FocusedPromptsTest {
 private JSONObject book(String body)throws Exception{return new JSONObject().put("branchId","original-branch").put("chapters",new JSONArray().put(chapter("chapter-1",body)));}
 private JSONObject chapter(String id,String body)throws Exception{return new JSONObject().put("id",id).put("title","章节").put("text",body);}
 private JSONObject report(String old,String revised)throws Exception{return new JSONObject().put("sourceBranchId","original-branch").put("fromIndex",0).put("oldText",old).put("newText",revised);}
 private void assertUnicode(String text){for(int i=0;i<text.length();i++){char c=text.charAt(i);if(Character.isHighSurrogate(c)){assertTrue(i+1<text.length());assertTrue(Character.isLowSurrogate(text.charAt(++i)));}else assertFalse(Character.isLowSurrogate(c));}}
 private int occurrences(String text,String fragment){int count=0;for(int i=0;(i=text.indexOf(fragment,i))>=0;i+=fragment.length())count++;return count;}

 @Test public void localSelectionIsSentOnceWithBoundedNearbyEvidence(){
  String left="遥远前文".repeat(10000),selection="【独一无二的待改选区】\n保留这个结果🙂",right="遥远后文".repeat(10000),body=left+selection+right;
  String prompt=FocusedPrompts.selection(body,left.length(),left.length()+selection.length(),"本章揭开身世","加强停顿感");
  assertEquals(1,occurrences(prompt,selection));assertTrue(prompt.contains("未阅读整章"));assertTrue(prompt.length()<2200);assertFalse(prompt.contains(left));
  String replaced=EditorTools.replaceSelection(body,left.length(),left.length()+selection.length(),"替换正文");assertEquals(left+"替换正文"+right,replaced);
 }
 @Test public void selectedTextAndRequestAreNeverSilentlyCut(){
  for(String request:new String[]{"", "改".repeat(1501)})try{FocusedPrompts.selection("待改",0,2,"",request);fail();}catch(IllegalArgumentException expected){}
  try{FocusedPrompts.selection("字".repeat(6001),0,6001,"","润色");fail();}catch(IllegalArgumentException expected){assertTrue(expected.getMessage().contains("不会截断"));}
  String selected="文".repeat(6000),prompt=FocusedPrompts.selection("前".repeat(5000)+selected+"后".repeat(5000),5000,11000,"纲".repeat(2000),"改".repeat(1500));assertTrue(prompt.contains(selected));assertTrue(prompt.length()<=FocusedPrompts.MAX_CHARS);
 }
 @Test public void selectionAndNearbyBoundariesPreserveSupplementaryCharacters(){
  try{FocusedPrompts.selection("A🙂B",1,2,"","改写");fail();}catch(IllegalArgumentException expected){}
  String body="🙂".repeat(600)+"选区🙂正文"+"🙂".repeat(600);int start=1200,end=1200+"选区🙂正文".length();assertUnicode(FocusedPrompts.selection(body,start,end,"","润色"));
 }
 @Test public void titlePromptUsesWholeNormalChapterAndMarksPlansAsPlans(){
  String body="开场下雨，陈默在港口收到密信。结尾他烧毁了信封。";String prompt=FocusedPrompts.titles(body,"下章追击，只是计划");assertEquals(1,occurrences(prompt,body));assertTrue(prompt.contains("本章完整正文"));assertTrue(prompt.contains("不是已发生事实"));
 }
 @Test public void longTitlePromptIsExplicitOriginalExcerptWithSalientAndEndingEvidence(){
  String body="序幕。"+"平淡叙述。".repeat(2400)+"玄铁钥匙被白玉玉玺压碎。"+"平淡叙述。".repeat(2400)+"【最终落点】陈默决定离港🙂。";
  String prompt=FocusedPrompts.titles(body,"玄铁钥匙与白玉玉玺的冲突");assertTrue(prompt.contains("这是原文摘录，不是摘要"));assertTrue(prompt.contains("长章未整章阅读"));assertTrue(prompt.contains("玄铁钥匙被白玉玉玺压碎。"));assertTrue(prompt.contains("【最终落点】"));assertTrue(prompt.length()<=FocusedPrompts.MAX_CHARS);assertUnicode(prompt);
 }
 @Test public void impactSendsCompleteChangeWithoutRepeatingUnchangedFullChapter()throws Exception{
  String prefix="长篇铺垫。".repeat(4000),suffix="相同收尾。".repeat(4000),old=prefix+"玄铁钥匙在陈默手中。"+suffix,revised=prefix+"玄铁钥匙已被林晚销毁。"+suffix;
  String prompt=FocusedPrompts.impact(book(old),report(old,revised)).getString("text");String[] delta=ImpactCheck.span(old,revised);assertTrue(prompt.contains(delta[0]));assertTrue(prompt.contains(delta[1]));assertFalse(prompt.contains(old));assertFalse(prompt.contains(prefix));assertTrue(prompt.length()<2000);assertTrue(prompt.contains("两版共同前文"));assertTrue(prompt.contains("两版共同后文"));
 }
 @Test public void impactPreservesEmojiAtChangedPrefixAndSuffix()throws Exception{
  for(String[] pair:new String[][]{{"前🙂后","前🙃后"},{"前𐀀后","前𐐀后"},{"前🙂后","前🙂新后"},{"前🙂后","前后"}}){String prompt=FocusedPrompts.impact(book(pair[0]),report(pair[0],pair[1])).getString("text");assertUnicode(prompt);}
 }
 @Test public void impactRejectsWrongBranchOrMismatchedChapterBeforeSending()throws Exception{
  JSONObject original=book("旧正文");JSONObject request=report("旧正文","新正文");request.put("sourceBranchId","another-branch");try{FocusedPrompts.impact(original,request);fail();}catch(JSONException expected){assertTrue(expected.getMessage().contains("分支"));}
  request.put("sourceBranchId","original-branch").put("oldText","并非原章");try{FocusedPrompts.impact(original,request);fail();}catch(JSONException expected){assertTrue(expected.getMessage().contains("不一致"));}
 }
 @Test public void impactRejectsUnchangedOrOversizedChange()throws Exception{
  try{FocusedPrompts.impact(book("相同🙂正文"),report("相同🙂正文","相同🙂正文"));fail();}catch(JSONException expected){assertTrue(expected.getMessage().contains("没有变更"));}
  String old="甲".repeat(3300),revised="乙".repeat(3300);try{FocusedPrompts.impact(book(old),report(old,revised));fail();}catch(JSONException expected){assertTrue(expected.getMessage().contains("不会截断"));}
 }
 @Test public void impactFindsDistantEvidenceAndNeverReadsOtherBranchesOrBackups()throws Exception{
  String old="玄铁钥匙在陈默手中。",revised="白玉玉玺已被林晚销毁。";JSONObject original=book(old);JSONArray chapters=original.getJSONArray("chapters");
  for(int i=1;i<=500;i++)chapters.put(chapter("chapter-"+(i+1),i==500?"【遥远证据】陈默用玄铁钥匙打开石门。":"市场照常开门，车船来往。".repeat(40)));
  original.put("branches",new JSONArray().put(new JSONObject().put("text","【其他分支机密】玄铁钥匙"))).put("backups",new JSONArray().put(new JSONObject().put("text","【其他备份机密】玄铁钥匙")));
  JSONObject built=FocusedPrompts.impact(original,report(old,revised)),coverage=built.getJSONObject("coverage");String prompt=built.getString("text");assertTrue(prompt.contains("【遥远证据】"));assertTrue(prompt.contains("chapter-501"));assertTrue(prompt.contains("original-branch"));assertFalse(prompt.contains("机密"));assertEquals(500,coverage.getInt("scannedChapters"));assertTrue(coverage.getInt("unmatchedChapters")>0);assertTrue(prompt.length()<=FocusedPrompts.MAX_CHARS);
 }
 @Test public void evidenceOffsetsAreExactAndBudgetCoverageExplainsOmissions()throws Exception{
  String old="玄铁钥匙归陈默所有。",revised="白玉玉玺被林晚销毁。";JSONObject original=book(old);JSONArray chapters=original.getJSONArray("chapters");
  for(int i=1;i<=400;i++)chapters.put(chapter("chapter-"+i,"普通路人🙂。".repeat(50)+"玄铁钥匙帮助陈默，白玉玉玺指向林晚。"+"普通路人🙂。".repeat(50)));
  JSONObject built=FocusedPrompts.impact(original,report(old,revised)),coverage=built.getJSONObject("coverage");String prompt=built.getString("text");assertTrue(prompt.length()<=FocusedPrompts.MAX_CHARS);assertEquals(400,coverage.getInt("matchedChapters"));assertTrue(coverage.getInt("skippedMatchedChapters")>0);assertTrue(prompt.contains("未匹配不表示无影响"));assertTrue(prompt.contains("未经本次 AI 检查"));
  JSONArray spans=coverage.getJSONArray("spans");int chars=0;for(int i=0;i<spans.length();i++){JSONObject span=spans.getJSONObject(i),chapter=chapters.getJSONObject(span.getInt("chapterIndex"));assertEquals(chapter.getString("id"),span.getString("chapterId"));String quote=chapter.getString("text").substring(span.getInt("start"),span.getInt("end"));assertTrue(prompt.contains(quote));assertUnicode(quote);chars+=quote.length();}assertEquals(chars,coverage.getInt("evidenceChars"));assertUnicode(prompt);
 }
 @Test public void retrievalWindowsOverlapSoBoundaryTermsRetainTheirEvidence()throws Exception{
  String old="玄铁钥匙消失。",revised="白玉玉玺消失。";JSONObject original=book(old);original.getJSONArray("chapters").put(chapter("next","闲".repeat(419)+"玄铁钥匙仍放在桌上。"+"闲".repeat(500)));
  String prompt=FocusedPrompts.impact(original,report(old,revised)).getString("text");assertTrue(prompt.contains("玄铁钥匙仍放在桌上。"));
 }
}
