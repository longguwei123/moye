package cn.moye.app;

import org.json.*;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class EditorToolsTest {
 @Test public void selectionReplacementPreservesEverythingOutsideRange(){
  String source="序\r\n  原文🙂\t\n尾声";int start=source.indexOf("原"),end=source.indexOf('\t');String result=EditorTools.replaceSelection(source,start,end,"新对白\n动作");assertEquals(source.substring(0,start),result.substring(0,start));assertTrue(result.endsWith(source.substring(end)));assertEquals("序\r\n  新对白\n动作\t\n尾声",result);
 }
 @Test public void cannotReplaceMissingOrSplitCharacterSelection(){
  for(int[] range:new int[][]{{0,0},{-1,1},{1,8},{1,2}}){try{EditorTools.replaceSelection("A🙂B",range[0],range[1],"X");fail();}catch(IllegalArgumentException expected){}}
 }
 @Test public void titlesRequireThreeUniqueShortStringsAndCompleteObject()throws Exception{
  assertEquals(Arrays.asList("雨夜来客","消失的信","港口回声"),EditorTools.parseTitles("{\"titles\":[\"雨夜来客\",\"消失的信\",\"港口回声\"]}"));
  for(String raw:new String[]{"```json\n{\"titles\":[\"雨夜\",\"来客\",\"回声\"]}\n```","{\"titles\":[\"雨夜\",\"雨夜\",\"回声\"]}","{\"titles\":[\"雨夜\",\"来客\",4]}","{\"titles\":[\"雨夜\",\"来客\",\"回声\"]} trailing","{\"titles\":[\"雨夜\",\"来客\"]}"}){try{EditorTools.parseTitles(raw);fail(raw);}catch(JSONException expected){}}
 }
 JSONObject draft(String text)throws Exception{return new JSONObject().put("text",text).put("versions",new JSONArray());}
 @Test public void explicitEditsUndoRedoExactlyAndDoNotContainNestedDrafts()throws Exception{
  JSONObject d=draft("前文旧段后文");EditorTools.applyEdit(d,2,4,"新段落","扩写");assertEquals("前文新段落后文",d.getString("text"));assertTrue(EditorTools.canUndo(d));EditorTools.undo(d);assertEquals("前文旧段后文",d.getString("text"));EditorTools.redo(d);assertEquals("前文新段落后文",d.getString("text"));assertFalse(d.getJSONArray("editorUndo").getJSONObject(0).has("versions"));
 }
 @Test public void typingAfterProposalCannotBeOverwrittenByUndoOrRedo()throws Exception{
  JSONObject d=draft("甲乙丙");EditorTools.applyEdit(d,1,2,"丁","改写");d.put("text","甲丁丙加字");assertFalse(EditorTools.canUndo(d));String before=d.toString();try{EditorTools.undo(d);fail();}catch(JSONException expected){}assertEquals(before,d.toString());EditorTools.applyEdit(d,0,1,"新","改写");assertEquals(1,d.getJSONArray("editorUndo").length());EditorTools.undo(d);assertEquals("甲丁丙加字",d.getString("text"));
 }
 @Test public void deletingSelectionCanBeUndoneAndRedoIsInvalidatedByNewEdit()throws Exception{
  JSONObject d=draft("ABCDE");EditorTools.applyEdit(d,1,4,"","删除");assertEquals("AE",d.getString("text"));EditorTools.undo(d);assertEquals("ABCDE",d.getString("text"));EditorTools.applyEdit(d,0,1,"X","改写");assertFalse(EditorTools.canRedo(d));
 }
 @Test public void undoLimitIsTenFlatDeltas()throws Exception{
  JSONObject d=draft("起正文");for(int i=0;i<15;i++)EditorTools.applyEdit(d,0,1,i%2==0?"新":"起","改写");assertEquals(10,d.getJSONArray("editorUndo").length());for(int i=0;i<10;i++)EditorTools.undo(d);assertFalse(EditorTools.canUndo(d));
 }
 @Test public void statsCountUnicodeAndExplainHeuristic(){
  EditorTools.Stats stats=EditorTools.stats("“你好”🙂\n\n他转身离开。\n他转身离开。");assertEquals(17,stats.characters);assertEquals(12,stats.han);assertEquals(3,stats.paragraphs);assertEquals(2,stats.quoted);assertEquals(1,stats.repetitions.size());assertTrue(stats.render().contains("不是 AI 文本检测"));
 }
 @Test public void searchOnlyCurrentBranchAndDraftAndReportsLimit()throws Exception{
  JSONObject book=new JSONObject().put("chapters",new JSONArray().put(new JSONObject().put("title","第一章").put("text","雨夜，第二场雨夜。"))).put("draft",new JSONObject().put("title","第二章").put("text","又是雨夜" )).put("branches",new JSONArray().put(new JSONObject().put("text","雨夜旧线")));
  EditorTools.SearchResult all=EditorTools.search(book,"雨夜",100);assertEquals(3,all.hits.size());assertTrue(all.hits.get(2).draft);assertFalse(all.limited);EditorTools.SearchResult limited=EditorTools.search(book,"雨夜",2);assertEquals(2,limited.hits.size());assertTrue(limited.limited);assertEquals(0,EditorTools.search(book,"旧线",10).hits.size());
 }
}
