package cn.moye.app;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/** Packs are data, so every shipped file must prove it satisfies the schema before it ships. */
public class StoryPackTest {

 private static File packsDirectory(){
  for(String path:new String[]{"src/main/assets/packs","app/src/main/assets/packs"}){
   File directory=new File(path);
   if(directory.isDirectory())return directory;
  }
  fail("找不到内置开局包目录，测试工作目录是 "+new File(".").getAbsolutePath());
  return null;
 }

 private static String read(File file)throws Exception{
  return new String(Files.readAllBytes(file.toPath()),StandardCharsets.UTF_8);
 }

 private static List<StoryPack.Pack> shipped()throws Exception{
  List<StoryPack.Pack> packs=new ArrayList<>();
  File[] files=packsDirectory().listFiles();
  if(files==null)throw new IllegalStateException("开局包目录不可读");
  java.util.Arrays.sort(files);
  for(File file:files){
   if(!file.getName().endsWith(".json"))continue;
   packs.add(StoryPack.parse("builtin",read(file)));
  }
  return packs;
 }

 @Test public void everyShippedPackParses()throws Exception {
  List<StoryPack.Pack> packs=shipped();
  assertTrue("至少应有 12 个内置题材，实际 "+packs.size(),packs.size()>=12);
 }

 @Test public void shippedPacksHaveUniqueIdsAndNames()throws Exception {
  Set<String> ids=new HashSet<>(),names=new HashSet<>();
  for(StoryPack.Pack pack:shipped()){
   assertTrue("id 重复："+pack.id,ids.add(pack.id));
   assertTrue("名称重复："+pack.name,names.add(pack.name));
  }
 }

 @Test public void everyShippedPackIsSubstantial()throws Exception {
  for(StoryPack.Pack pack:shipped()){
   String where="［"+pack.name+"］";
   assertTrue(where+"人物太少",pack.cast.length>=4);
   assertTrue(where+"设定太少",pack.world.length>=4);
   assertTrue(where+"细纲少于 8 章",pack.chapters.length>=8);
   assertTrue(where+"开场句太少",pack.openings.length>=3);
   assertTrue(where+"感官细节太少",pack.seeds.length>=6);
   for(StoryPack.Cast cast:pack.cast){
    assertFalse(where+cast.name+"缺少口吻",cast.voice.trim().isEmpty());
    assertTrue(where+cast.name+"口吻太长",cast.voice.length()<=400);
    assertFalse(where+cast.name+"缺少设定",cast.details.trim().isEmpty());
   }
   for(StoryPack.Chapter chapter:pack.chapters){
    assertFalse(where+"有章节缺少目标",chapter.goal.trim().isEmpty());
    assertFalse(where+"有章节缺少标题",chapter.title.trim().isEmpty());
   }
   assertFalse(where+"缺少故事想法",pack.idea.trim().isEmpty());
   assertFalse(where+"缺少书名",pack.title.trim().isEmpty());
  }
 }

 @Test public void shippedSkeletonsRespectPlannerLimits()throws Exception {
  for(StoryPack.Pack pack:shipped()){
   JSONObject skeleton=StoryPack.skeleton(pack);
   JSONObject valid=GuidedStory.skeleton(skeleton);
   assertEquals(GuidedStory.KEYS.length,valid.length());
  }
 }

 @Test public void shippedPacksBuildAValidPlanTree()throws Exception {
  for(StoryPack.Pack pack:shipped()){
   JSONArray nodes=StoryPack.planTree(pack);
   assertEquals("分卷 + 剧情弧 + 每章一个节点",pack.chapters.length+2,nodes.length());
   PlanTree.validate(new JSONObject().put("planTree",nodes));
   for(int i=0;i<nodes.length();i++){
    JSONObject node=nodes.getJSONObject(i);
    if("chapter".equals(node.optString("kind"))){
     assertFalse(node.optString("goal").isEmpty());
     assertTrue(node.optInt("chapterNumber")>=1);
    }
   }
  }
 }

 @Test public void applyWritesIntoTheRealModels()throws Exception {
  StoryPack.Pack pack=shipped().get(0);
  JSONObject book=new JSONObject().put("id","book-1").put("title","测试").put("chapters",new JSONArray());
  StoryPack.apply(book,pack);

  JSONObject knowledge=book.getJSONObject("knowledge");
  assertEquals(pack.cast.length+pack.world.length,knowledge.getJSONArray("entries").length());
  assertEquals(pack.idea,book.optString("intent"));
  assertEquals(pack.genre,book.optString("genre"));
  assertFalse(book.optString("outline").isEmpty());

  JSONArray nodes=book.getJSONArray("planTree");
  assertEquals(pack.chapters.length+2,nodes.length());
  assertEquals("开局包不应创建章节",0,book.getJSONArray("chapters").length());
  assertFalse("plan 文本应写入",book.optString("plan").isEmpty());
  assertEquals("开局不应判定细纲过期",false,book.optBoolean("planStale",true));

  JSONObject guided=book.getJSONObject("guided");
  assertEquals("draft",guided.optString("status"));
  assertEquals("author",guided.optString("source"));
  assertFalse("开局包不应替作者确认骨架",GuidedStory.confirmed(book));

  JSONObject starter=book.getJSONObject("starter");
  assertEquals(pack.id,starter.optString("pack"));
  assertEquals(pack.openings.length,starter.getJSONArray("openings").length());
  assertEquals(pack.seeds.length,starter.getJSONArray("seeds").length());
 }

 @Test public void applyRefusesABookThatAlreadyHasChapters()throws Exception {
  StoryPack.Pack pack=shipped().get(0);
  JSONObject chapter=new JSONObject().put("id","c1").put("title","第一章").put("text","正文");
  JSONObject book=new JSONObject().put("chapters",new JSONArray().put(chapter));
  try{StoryPack.apply(book,pack);fail("已有章节时不应套用开局包");}
  catch(Exception expected){assertTrue(expected.getMessage().contains("已经有章节"));}
 }

 @Test public void applyRefusesABookWithADraft()throws Exception {
  StoryPack.Pack pack=shipped().get(0);
  JSONObject book=new JSONObject()
   .put("chapters",new JSONArray())
   .put("draft",new JSONObject().put("text","已经写了一些"));
  try{StoryPack.apply(book,pack);fail("已有草稿时不应套用开局包");}
  catch(Exception expected){assertTrue(expected.getMessage().contains("草稿"));}
 }

 @Test public void unknownFieldsAreIgnoredForForwardCompatibility()throws Exception {
  String raw="{\"id\":\"x\",\"name\":\"测试题材\",\"note\":\"说明\",\"title\":\"书名\",\"idea\":\"想法\","
   +"\"genre\":\"都市\",\"skeleton\":{\"core\":\"a\",\"hero\":\"b\",\"obstacle\":\"c\",\"opening\":\"d\",\"firstThree\":\"e\",\"rules\":\"f\"},"
   +"\"cast\":[{\"name\":\"甲\",\"voice\":\"说话短\",\"details\":\"设定\",\"futureField\":\"以后才有的字段\"}],"
   +"\"world\":[],\"chapters\":[{\"title\":\"第一章\",\"goal\":\"目标\"}],\"openings\":[],\"seeds\":[],\"extra\":123}";
  StoryPack.Pack pack=StoryPack.parse("builtin",raw);
  assertEquals("x",pack.id);
  assertEquals(1,pack.cast.length);
 }

 @Test public void missingRequiredFieldFailsWithAReadableReason()throws Exception {
  String raw="{\"id\":\"x\",\"name\":\"测试\",\"title\":\"书名\",\"idea\":\"想法\","
   +"\"skeleton\":{\"core\":\"a\",\"hero\":\"b\",\"obstacle\":\"c\",\"opening\":\"d\",\"firstThree\":\"e\",\"rules\":\"f\"},"
   +"\"chapters\":[{\"title\":\"第一章\",\"goal\":\"目标\"}]}";
  try{StoryPack.parse("builtin",raw);fail("缺少 cast 应被拒绝");}
  catch(Exception expected){assertTrue(expected.getMessage(),expected.getMessage().contains("cast"));}
 }

 @Test public void castWithoutAVoiceIsRejected()throws Exception {
  String raw="{\"id\":\"x\",\"name\":\"测试\",\"title\":\"书名\",\"idea\":\"想法\","
   +"\"skeleton\":{\"core\":\"a\",\"hero\":\"b\",\"obstacle\":\"c\",\"opening\":\"d\",\"firstThree\":\"e\",\"rules\":\"f\"},"
   +"\"cast\":[{\"name\":\"甲\",\"voice\":\"\",\"details\":\"设定\"}],"
   +"\"chapters\":[{\"title\":\"第一章\",\"goal\":\"目标\"}]}";
  try{StoryPack.parse("builtin",raw);fail("空口吻应被拒绝");}
  catch(Exception expected){assertTrue(expected.getMessage().contains("voice"));}
 }

 @Test public void samplePackIsValidAndSelfDescribing()throws Exception {
  StoryPack.Pack pack=StoryPack.parse("user",StoryPack.sample());
  assertEquals("my-pack",pack.id);
  assertEquals(1,pack.chapters.length);
  assertFalse("示例必须能当作真正的包使用",pack.preview().isEmpty());
 }

 @Test public void previewListsEverythingThePackContains()throws Exception {
  StoryPack.Pack pack=shipped().get(1);
  String preview=pack.preview();
  assertTrue(preview.contains(pack.title));
  assertTrue(preview.contains(pack.cast[0].name));
  assertTrue(preview.contains(pack.cast[0].voice));
  assertTrue(preview.contains(pack.chapters[0].title));
  assertTrue(preview.contains("细纲"));
 }

 private static JSONObject newBook(String id)throws Exception {
  JSONObject book=new JSONObject().put("id",id).put("title","测试作品").put("intent","").put("chapters",new JSONArray());
  WritingStyle.save(book,WritingStyle.defaults());
  StoryHistory.initialize(book);
  StoryState.initialize(book);
  return book;
 }

 @Test public void appliedPackProducesASaveableLibrary()throws Exception {
  for(StoryPack.Pack pack:shipped()){
   JSONObject book=newBook("b-"+pack.id);
   StoryPack.apply(book,pack);
   JSONObject root=new JSONObject().put("schema",1).put("books",new JSONArray().put(book));
   LibrarySchema.validate(root);
  }
 }

 @Test public void voiceSheetAndStaticRulesReachTheSystemPrompt()throws Exception {
  StoryPack.Pack pack=shipped().get(0);
  JSONObject book=newBook("b-envelope");
  StoryPack.apply(book,pack);

  JSONObject config=new JSONObject().put("outputLimit",4000);
  JSONObject envelope=RequestComposer.prepare(book,config,"你是主笔，只输出正文。","任务：写第一章的开头。");
  String system=envelope.getString("system");

  assertTrue("system 必须带本场人物口吻，实际：" + system,system.contains("本场人物口吻"));
  for(StoryPack.Cast member:pack.cast){
   if(member.voice.isEmpty())continue;
   assertTrue(pack.name+"缺少 "+member.name+" 的口吻",system.contains(member.name+"："+member.voice));
  }
  assertTrue("必须要求逐人不同",system.contains("不许所有角色一个腔调"));
  assertTrue("静态铁律应进入 system 提示",system.contains("【作者静态铁律"));
  assertTrue("开局包的铁律正文应可见",system.contains(pack.world[0].name));
  assertTrue("文风块应随请求发送",envelope.has("style"));
  assertEquals("输入不应被系统提示污染","任务：写第一章的开头。",envelope.getString("input"));
 }

 @Test public void changingTheCastChangesTheRequestFingerprint()throws Exception {
  StoryPack.Pack pack=shipped().get(0);
  JSONObject book=newBook("b-fingerprint");
  StoryPack.apply(book,pack);
  JSONObject draft=new JSONObject().put("text","第一段正文").put("instruction","写下去");
  String before=WritingRequests.reviewFingerprint(book,draft);
  JSONObject entry=book.getJSONObject("knowledge").getJSONArray("entries").getJSONObject(0);
  entry.put("voice","改成完全不同的口吻");
  String after=WritingRequests.reviewFingerprint(book,draft);
  assertFalse("改了人物口吻，旧的审阅意见必须失效",before.equals(after));
 }


 @Test public void outlineNumbersEveryChapter()throws Exception {
  StoryPack.Pack pack=shipped().get(2);
  String outline=StoryPack.outline(pack);
  for(int i=1;i<=pack.chapters.length;i++)assertTrue(outline.contains("第"+i+"章"));
 }
}
