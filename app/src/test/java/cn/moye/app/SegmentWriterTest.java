package cn.moye.app;

import org.json.JSONObject;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Scene-level drafting bookkeeping. The cutting rule must never be able to eat real prose. */
public class SegmentWriterTest {

 @Test public void draftingIsOffByDefault(){
  assertFalse(SegmentWriter.enabled(new JSONObject()));
  assertFalse(SegmentWriter.enabled(null));
 }

 @Test public void enablingAndDisablingClearsTheRememberedSegment()throws Exception {
  JSONObject draft=new JSONObject().put("text","第一段");
  SegmentWriter.setEnabled(draft,true);
  assertTrue(SegmentWriter.enabled(draft));
  SegmentWriter.remember(draft,0,"第一段");
  assertTrue(SegmentWriter.replaceable(draft));
  SegmentWriter.setEnabled(draft,false);
  assertFalse(SegmentWriter.enabled(draft));
  assertFalse("关闭分段时应清掉可替换记录",SegmentWriter.replaceable(draft));
 }

 @Test public void firstSegmentBecomesTheWholeText(){
  assertEquals("第一段",SegmentWriter.apply("",0,0,"第一段"));
 }

 @Test public void appendingAddsAParagraphBreak(){
  assertEquals("前文\n\n新段",SegmentWriter.apply("前文",0,0,"新段"));
  assertEquals("前文\n\n新段",SegmentWriter.apply("前文\n\n",0,0,"新段").replace("前文\n\n\n\n","前文\n\n"));
  assertEquals("前文\n新段",SegmentWriter.apply("前文\n",0,0,"新段"));
 }

 @Test public void replacingCutsOnlyTheRememberedSegment()throws Exception {
  JSONObject draft=new JSONObject();
  draft.put("text","");
  String first=SegmentWriter.apply("",0,0,"第一段");
  draft.put("text",first);
  SegmentWriter.remember(draft,first.length()-"第一段".length(),"第一段");
  assertTrue(SegmentWriter.replaceable(draft));

  String second=SegmentWriter.apply(first,0,0,"第二段");
  draft.put("text",second);
  int secondStart=second.length()-"第二段".length();
  SegmentWriter.remember(draft,secondStart,"第二段");

  JSONObject last=SegmentWriter.last(draft);
  assertEquals(secondStart,last.optInt("start"));
  String replaced=SegmentWriter.apply(second,secondStart,"第二段".length(),"换过的第二段");
  assertEquals("第一段\n\n换过的第二段",replaced);
 }

 @Test public void aManualEditMakesTheSegmentUnreplaceable()throws Exception {
  JSONObject draft=new JSONObject().put("text","第一段");
  SegmentWriter.remember(draft,0,"第一段");
  assertTrue(SegmentWriter.replaceable(draft));
  draft.put("text","第一段被我改过了");
  assertFalse("正文变了就不许再裁",SegmentWriter.replaceable(draft));
 }

 @Test public void writingPastTheSegmentMakesItUnreplaceable()throws Exception {
  JSONObject draft=new JSONObject().put("text","第一段");
  SegmentWriter.remember(draft,0,"第一段");
  draft.put("text","第一段\n\n我自己又写了一段");
  assertFalse("换一版必须只针对最后一段",SegmentWriter.replaceable(draft));
 }

 @Test public void aDeletedSegmentMakesTheRecordInvalid()throws Exception {
  JSONObject draft=new JSONObject().put("text","第一段");
  SegmentWriter.remember(draft,0,"第一段");
  draft.put("text","");
  assertFalse(SegmentWriter.replaceable(draft));
 }

 @Test public void missingRecordIsNotReplaceable()throws Exception {
  assertFalse(SegmentWriter.replaceable(new JSONObject().put("text","正文")));
  assertFalse(SegmentWriter.replaceable(null));
 }

 @Test public void tailKeepsOnlyTheRecentPart(){
  StringBuilder longText=new StringBuilder();
  for(int i=0;i<SegmentWriter.TAIL_CONTEXT+400;i++)longText.append("字");
  String tail=SegmentWriter.tail(longText.toString());
  assertEquals(SegmentWriter.TAIL_CONTEXT,tail.length());
  StringBuilder shortText=new StringBuilder();
  for(int i=0;i<500;i++)shortText.append("字");
  assertEquals("短文应原样返回",shortText.toString(),SegmentWriter.tail(shortText.toString()));
  assertEquals("",SegmentWriter.tail(null));
 }
}
