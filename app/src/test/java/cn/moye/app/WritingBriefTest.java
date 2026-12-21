package cn.moye.app;

import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class WritingBriefTest {
 JSONObject node(String id,String parent,String kind,String title)throws Exception{return new JSONObject().put("id",id).put("parentId",parent).put("kind",kind).put("title",title);}
 JSONObject book()throws Exception{
  JSONArray chapters=new JSONArray().put(new JSONObject().put("id","ch1").put("title","启程").put("text","林舟启程前往江城。"))
   .put(new JSONObject().put("id","ch2").put("title","归还").put("text","林舟归还玉佩。"));
  JSONArray plans=new JSONArray().put(node("v","","volume","江城卷")).put(node("a","v","arc","旧事重访"))
   .put(node("c","a","chapter","夜访").put("chapterNumber",3).put("goal","取得账本").put("pov","林舟").put("hook","门外响起敲门声").put("avoid","无"))
   .put(node("s","c","scene","账房").put("goal","找到藏账的位置"));
  return new JSONObject().put("id","b").put("title","测试").put("chapters",chapters).put("planTree",plans);
 }
 JSONObject fact(String kind,String name,String details)throws Exception{return new JSONObject().put("kind",kind).put("name",name).put("details",details);}
 @Test public void missingHookAndSceneGoalAreFieldRemindersWithoutQualityScoring()throws Exception{
  JSONObject b=book();PlanTree.find(PlanTree.nodes(b),"c").remove("hook");PlanTree.find(PlanTree.nodes(b),"s").remove("goal");String report=WritingBrief.render(b);
  assertTrue(report.contains("章末钩子：未填写"));assertTrue(report.contains("场景检查：1 场，1 场缺少目标"));assertTrue(report.contains("缺目标的场景：账房"));assertTrue(report.contains("不对节奏质量或语义一致性作自动判断"));
 }
 @Test public void sourceConflictsAndUnprocessedCandidatesAreVisible()throws Exception{
  JSONObject b=book();StoryState.saveManual(b,null,fact("character","林舟","停留").put("location","江城"));StoryState.saveManual(b,null,fact("character","林舟","停留").put("location","海城"));
  JSONObject candidate=fact("item","玉佩","已归还").put("sourceChapterId","ch2").put("sourceQuote","林舟归还玉佩。");StoryState.addCandidates(b,1,new JSONObject().put("facts",new JSONArray().put(candidate)).toString());
  String before=b.toString(),report=WritingBrief.render(b);assertTrue(report.contains("状态字段冲突：1 项"));assertTrue(report.contains("林舟 / 位置"));assertTrue(report.contains("未处理候选（含待重核）：1 条"));assertEquals(before,b.toString());
 }
 @Test public void staleAncestorAndSceneAreReportedEvenWhenChapterHasNoStaleFlag()throws Exception{
  JSONObject b=book();PlanTree.find(PlanTree.nodes(b),"a").put("stale",true);PlanTree.find(PlanTree.nodes(b),"s").put("stale",true);String report=WritingBrief.render(b);
  assertTrue(report.contains("待核对规划：剧情弧 · 旧事重访"));assertTrue(report.contains("场景检查：1 场，0 场缺少目标，1 场待核对"));assertFalse(report.contains("本章及上级规划：没有待核对标记"));
 }
 @Test public void onlyExplicitlyRecoveredThreadsAreFilteredAndDatesAreNotInterpreted()throws Exception{
  JSONObject b=book();StoryState.saveManual(b,null,fact("thread","银钥匙","钥匙线索").put("status","已回收"));StoryState.saveManual(b,null,fact("thread","朱砂印","仍有谜团").put("status","未回收").put("payoff","2000-01-01"));StoryState.saveManual(b,null,fact("thread","无名来信","含义未明").put("status","已回收？"));
  String report=WritingBrief.render(b);assertTrue(report.contains("仍需关注的伏笔：2 条"));assertFalse(report.contains("银钥匙"));assertTrue(report.contains("朱砂印"));assertTrue(report.contains("无名来信"));assertTrue(report.contains("回收备注：2000-01-01"));assertTrue(report.contains("不据时间字符串判断是否逾期"));assertFalse(report.contains("已经逾期"));
 }
 @Test public void conflictingThreadStatusCannotHideAnUnresolvedThread()throws Exception{
  JSONObject b=book();StoryState.saveManual(b,null,fact("thread","旧欠条","还需关注").put("status","已回收"));StoryState.saveManual(b,null,fact("thread","旧欠条","还需关注").put("status","推进中"));
  String report=WritingBrief.render(b);assertTrue(report.contains("状态字段冲突：1 项"));assertTrue(report.contains("仍需关注的伏笔：1 条"));assertTrue(report.contains("旧欠条 · 状态未明确或待核对"));
 }
 @Test public void recentSummaryCoverageRequiresCurrentSourceAndNeverRepairsDataOnRead()throws Exception{
  JSONObject b=book();JSONArray chapters=b.getJSONArray("chapters");ChapterMemory.save(chapters.getJSONObject(0),"林舟出发前往江城。");ChapterMemory.save(chapters.getJSONObject(1),"林舟归还玉佩。");assertTrue(WritingBrief.render(b).contains("最近两章摘要覆盖：2/2"));
  chapters.getJSONObject(0).put("text","林舟取消了前往江城的计划。");String before=b.toString(),report=WritingBrief.render(b);assertTrue(report.contains("最近两章摘要覆盖：1/2"));assertTrue(report.contains("第1章缺少有效摘要"));assertEquals(before,b.toString());
 }
 @Test public void emptyBookDoesNotInventAPlanOrSummaryAndChecksOnlyTheNextChapter()throws Exception{
  JSONObject empty=new JSONObject().put("id","b").put("title","空书").put("chapters",new JSONArray());String before=empty.toString(),report=WritingBrief.render(empty);assertTrue(report.contains("第1章 · 写前检查"));assertTrue(report.contains("尚未建立本章结构化规划"));assertTrue(report.contains("最近两章摘要覆盖：0/0"));assertEquals(before,empty.toString());
  JSONObject b=book();PlanTree.find(PlanTree.nodes(b),"c").put("chapterNumber",8);report=WritingBrief.render(b);assertTrue(report.contains("尚未建立本章结构化规划"));assertFalse(report.contains("章纲：夜访"));
 }
}
