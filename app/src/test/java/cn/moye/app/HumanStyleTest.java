package cn.moye.app;

import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** The pen directive is plain string assembly, so it can be verified without a device. */
public class HumanStyleTest {

 @Test public void defaultLevelIsNormal()throws Exception {
  assertEquals("normal",HumanStyle.level(new JSONObject()));
  assertEquals("normal",HumanStyle.level(null));
  assertEquals("标准",HumanStyle.name("normal"));
 }

 @Test public void offProducesNoDirective()throws Exception {
  JSONObject book=new JSONObject();
  HumanStyle.save(book,"off");
  assertEquals("",HumanStyle.directive(book));
  assertEquals("off",HumanStyle.level(book));
 }

 @Test public void standardDirectiveCarriesTheCoreRules(){
  String directive=HumanStyle.directive(new JSONObject());
  assertFalse(directive.isEmpty());
  assertTrue("应约束句长",directive.contains("句长"));
  assertTrue("应要求具体细节",directive.contains("具体细节"));
  assertTrue("应禁止直接命名情绪",directive.contains("情绪"));
  assertTrue("应允许对话被打断",directive.contains("打断"));
  assertTrue("应禁止段末升华",directive.contains("总结、升华"));
  assertTrue("应禁止排比",directive.contains("排比"));
  assertTrue("应约束比喻来源",directive.contains("比喻"));
  assertTrue("应带套话黑名单",directive.contains("五味杂陈"));
  assertTrue("应保留设定优先的兜底句",directive.contains("以设定为准"));
 }

 @Test public void lightIsShorterAndKeepsTheStrongestTellsOnly()throws Exception {
  JSONObject normal=new JSONObject(),light=new JSONObject();
  HumanStyle.save(light,"light");
  String lightText=HumanStyle.directive(light),normalText=HumanStyle.directive(normal);
  assertTrue("轻档应比标准短",lightText.length()<normalText.length());
  assertTrue(lightText.contains("五味杂陈"));
  assertFalse("轻档不应禁用“仿佛”",lightText.contains("仿佛、似乎"));
 }

 @Test public void strongAddsExtraConstraints()throws Exception {
  JSONObject strong=new JSONObject(),normal=new JSONObject();
  HumanStyle.save(strong,"strong");
  String strongText=HumanStyle.directive(strong);
  assertTrue("强档应更长",strongText.length()>HumanStyle.directive(normal).length());
  assertTrue(strongText.contains("信息不完整"));
  assertTrue(strongText.contains("生活细节"));
  assertTrue("强档应禁用“仿佛”",strongText.contains("仿佛"));
 }

 @Test public void directiveStaysSmallEnoughForEveryRequest(){
  for(String level:HumanStyle.LEVELS){
   JSONObject book=new JSONObject();
   try{HumanStyle.save(book,level);}catch(Exception ignored){}
   assertTrue("笔法指令不应超过 2600 字符",HumanStyle.directive(book).length()<=2600);
  }
 }

 @Test public void voiceSheetIsEmptyWithoutCharacters(){
  assertEquals("",HumanStyle.voiceSheet(new JSONObject()));
  assertEquals("",HumanStyle.voiceSheet(null));
 }

 @Test public void voiceSheetCarriesEverySpeakingCharacter()throws Exception {
  JSONObject book=new JSONObject().put("knowledge",new JSONObject().put("entries",new org.json.JSONArray()
   .put(new JSONObject().put("kind","character").put("name","陈默").put("voice","话短，先嗯一声").put("enabled",true))
   .put(new JSONObject().put("kind","character").put("name","王姨").put("voice","语速快，爱插话").put("enabled",true))
   .put(new JSONObject().put("kind","static").put("name","铁律").put("voice","不该被当成口吻").put("enabled",true))
   .put(new JSONObject().put("kind","character").put("name","停用的").put("voice","不该出现").put("enabled",false))));
  String sheet=HumanStyle.voiceSheet(book);
  assertTrue(sheet.contains("陈默"));
  assertTrue(sheet.contains("话短，先嗯一声"));
  assertTrue(sheet.contains("王姨"));
  assertFalse("静止铁律不应混进口吻表",sheet.contains("铁律"));
  assertFalse("停用的人物不应出现",sheet.contains("停用的"));
 }

 @Test public void directiveCarriesTheVoiceSheetAndDialogueRule()throws Exception {
  JSONObject book=new JSONObject().put("knowledge",new JSONObject().put("entries",new org.json.JSONArray()
   .put(new JSONObject().put("kind","character").put("name","陈默").put("voice","话短").put("enabled",true))
   .put(new JSONObject().put("kind","character").put("name","王姨").put("voice","语速快").put("enabled",true))));
  String directive=HumanStyle.directive(book);
  assertTrue("应带人物口吻",directive.contains("本场人物口吻"));
  assertTrue(directive.contains("陈默：话短"));
  assertTrue("应要求逐人不同",directive.contains("不许所有角色一个腔调"));
 }

 @Test public void voiceSheetIsBoundedForLongCasts()throws Exception {
  org.json.JSONArray entries=new org.json.JSONArray();
  for(int i=0;i<40;i++)entries.put(new JSONObject().put("kind","character").put("name","角色"+i)
   .put("voice","这是一个很长很长的口吻描述，用来占位置，确保口吻表不会无限增长，也不会把提示词撑爆。").put("enabled",true));
  JSONObject book=new JSONObject().put("knowledge",new JSONObject().put("entries",entries));
  String sheet=HumanStyle.voiceSheet(book);
  assertTrue("口吻表应被截断",sheet.length()<=520);
  assertTrue(HumanStyle.directive(book).length()<=2600);
 }

 @Test public void invalidStoredLevelFallsBackToNormal(){
  JSONObject book=new JSONObject();
  try{book.put("humanStyle",new JSONObject().put("level","bogus"));}catch(Exception ignored){}
  assertEquals("normal",HumanStyle.level(book));
  assertFalse(HumanStyle.directive(book).isEmpty());
 }

 @Test public void saveRejectsAnUnknownLevel(){
  try{HumanStyle.save(new JSONObject(),"extreme");org.junit.Assert.fail("应拒绝未知档位");}
  catch(Exception expected){/* expected */}
 }

 @Test public void saveRejectsAMissingBook(){
  try{HumanStyle.save(null,"normal");org.junit.Assert.fail("应拒绝空作品");}
  catch(Exception expected){/* expected */}
 }

 @Test public void declaredGenreSelectsTheGenreHint()throws Exception {
  JSONObject book=new JSONObject().put("genre","悬疑推理");
  String directive=HumanStyle.directive(book);
  assertTrue(directive.contains("题材"));
  assertTrue(directive.contains("物件的位置"));
 }

 @Test public void genreIsInferredFromTheStoryIdeaWhenUndeclared()throws Exception {
  JSONObject book=new JSONObject().put("intent","一座城市把不要的记忆集中销毁。");
  assertFalse(HumanStyle.directive(book).isEmpty());
  assertEquals("科幻",HumanStyle.genre(new JSONObject().put("intent","一项科幻设定带来的后果")));
  assertEquals("",HumanStyle.genre(new JSONObject().put("intent","没有题材词的普通故事")));
 }

 @Test public void everyDeclaredGenreHintFires()throws Exception {
  for(String genre:new String[]{"都市","玄幻","修行","悬疑","推理","言情","科幻","历史","权谋"}){
   JSONObject book=new JSONObject().put("genre",genre);
   assertTrue(genre+" 应有题材要求",HumanStyle.directive(book).contains("题材"));
  }
 }

 @Test public void levelNamesAndIndexesLineUp(){
  assertEquals(HumanStyle.LEVELS.length,HumanStyle.NAMES.length);
  for(int i=0;i<HumanStyle.LEVELS.length;i++)assertEquals(i,HumanStyle.indexOf(HumanStyle.LEVELS[i]));
  assertEquals(2,HumanStyle.indexOf("unknown"));
 }
}
