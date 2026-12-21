package cn.moye.app;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class ChapterMemoryTest {
 private JSONObject chapter()throws Exception{return new JSONObject().put("id","c").put("text","林晚找到青铜钥匙，但还不知道匣中信的主人。").put("title","钥匙");}
 @Test public void approvedSummaryIsBoundToSourceNotTitle()throws Exception{JSONObject c=chapter();ChapterMemory.save(c,"林晚找到钥匙，信主未知。");assertFalse(ChapterMemory.validSummary(c).isEmpty());c.put("title","改名");assertFalse(ChapterMemory.validSummary(c).isEmpty());c.put("text","新正文");assertEquals("",ChapterMemory.validSummary(c));}
 @Test public void oldBodyRestorationRevalidatesUnlessExplicitlyStale()throws Exception{JSONObject c=chapter();ChapterMemory.save(c,"有效摘要");c.put("summaryStale",true);assertEquals("",ChapterMemory.validSummary(c));c.put("summaryStale",false);assertEquals("有效摘要",ChapterMemory.validSummary(c));}
 @Test public void savingInvalidSummaryDoesNotChangeData()throws Exception{JSONObject c=chapter();String before=c.toString();for(String invalid:new String[]{" ",new String(new char[1201]).replace('\0','文')}){try{ChapterMemory.save(c,invalid);fail();}catch(JSONException expected){}assertEquals(before,c.toString());}}
 @Test public void fallbackIsClearlyAnExcerptAndNeverSplitsEmoji()throws Exception{JSONObject c=chapter().put("text",new String(new char[800]).replace("\0","📖甲"));String source=c.getString("text"),out=ChapterMemory.brief(c,450);assertTrue(out.contains("非摘要"));assertEquals(source,c.getString("text"));for(int i=0;i<out.length();i++)if(Character.isSurrogate(out.charAt(i))){assertTrue(Character.isHighSurrogate(out.charAt(i)));assertTrue(Character.isLowSurrogate(out.charAt(++i)));}}
 @Test public void summaryRequestSendsOnlyOneSourceChapter()throws Exception{JSONObject c=chapter();String prompt=ChapterMemory.summaryPrompt(c);assertTrue(prompt.contains(c.getString("text")));assertTrue(prompt.contains("不自动确认"));}
 @Test public void rareTermsBeatCommonNoiseAndEnglishWordsStayWhole(){java.util.List<String> docs=java.util.Arrays.asList("龙骨 线索 行军","线索 行军","线索 行军","线索 行军");assertEquals(Integer.valueOf(0),ContextSearch.select(docs,"龙骨 线索",1).get(0));assertTrue(ContextSearch.terms("detective").contains("detective"));assertFalse(ContextSearch.terms("继续 本章 章节").contains("本章"));}
}
