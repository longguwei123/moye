package cn.moye.app;

import org.json.*;

/** A prose proposal is never a live revision until the author accepts it. */
final class ProseRevision {
 static final String KEY="proseProposal";
 static int chapterIndex(JSONObject book,String id)throws JSONException {
  JSONArray chapters=book.getJSONArray("chapters");for(int i=0;i<chapters.length();i++)if(id.equals(chapters.getJSONObject(i).optString("id")))return i;
  throw new JSONException("目标章节已变化，请重新打开");
 }
 static JSONObject target(JSONObject book,String chapterId)throws JSONException {
  return chapterId.isEmpty()?book.getJSONObject("draft"):book.getJSONArray("chapters").getJSONObject(chapterIndex(book,chapterId));
 }
 static String fingerprint(JSONObject book)throws JSONException {return GuidedStory.fingerprint(book);}
 static JSONObject offer(JSONObject book,String chapterId,String body,String instruction,boolean natural)throws JSONException {
  if(body.trim().isEmpty()||body.length()>30000)throw new JSONException("修改结果为空或超过本次处理上限，未覆盖原文");
  JSONObject source=target(book,chapterId);String original=source.getString("text");if(original.equals(body))throw new JSONException("这一版与原文相同，原文已保留");
  JSONObject proposal=new JSONObject().put("chapterId",chapterId).put("targetId",source.optString("id")).put("base",fingerprint(book)).put("originalHash",StoryState.fingerprint(original)).put("text",body).put("instruction",instruction).put("natural",natural).put("createdAt",StoryHistory.now());
  book.put(KEY,proposal);return proposal;
 }
 static void validate(JSONObject book)throws JSONException {
  if(!book.has(KEY))return;JSONObject p=book.getJSONObject(KEY);
  p.getString("chapterId");p.getString("targetId");p.getString("instruction");p.getBoolean("natural");p.getString("createdAt");
  if(!p.getString("base").matches("[a-f0-9]{64}")||!p.getString("originalHash").matches("[a-f0-9]{64}"))throw new JSONException("修改提案缺少内容校验");
  if(p.getString("text").trim().isEmpty()||p.getString("text").length()>30000)throw new JSONException("修改提案正文无效");
 }
 static boolean current(JSONObject book){try{JSONObject p=book.getJSONObject(KEY),source=target(book,p.getString("chapterId"));return p.getString("base").equals(fingerprint(book))&&p.getString("targetId").equals(source.optString("id"))&&p.getString("originalHash").equals(StoryState.fingerprint(source.getString("text")));}catch(Exception e){return false;}}
 static void apply(JSONObject book)throws JSONException {
  validate(book);if(!current(book))throw new JSONException("原稿、文风或资料已变化，请重新生成修改稿");
  JSONObject p=book.getJSONObject(KEY);String chapterId=p.getString("chapterId"),body=p.getString("text");
  // Keep proposals outside archived book content; every old manuscript remains in normal history.
  book.remove(KEY);
  if(chapterId.isEmpty()){
   StoryHistory.checkpoint(book,"采用修改稿前");JSONObject draft=book.getJSONObject("draft");StoryHistory.draftVersion(draft,"采用修改稿前");draft.put("text",body).put("feedback",p.getString("instruction"));
   if(!p.getBoolean("natural"))GuidedStory.state(book).put("futureReviewSuggested",true);
  }else{int index=chapterIndex(book,chapterId);JSONObject c=book.getJSONArray("chapters").getJSONObject(index);StoryHistory.editChapter(book,index,c.getString("title"),body,c.optString("instruction"),false);}
 }
 static String prompt(String body,String instruction,boolean natural,String requirements)throws JSONException {
  if(body.trim().isEmpty()||body.length()>30000)throw new JSONException("请先写下正文；单次最多处理三万字符");
  String task=natural?"任务：读起来更自然。删除套话、段末升华、空洞议论，适度加入符合人物的口语闲笔、小动作和接话。严格保持人物、事件、信息、时间顺序与因果，不新增设定，不改剧情事实。闲笔仅服务语气，不用同义反复、大段无关风景或无立场议论凑字数。粗口服从表达尺度和人物时代，不为像人而每段刷骂。":"任务：按作者意见修改本章，保持未要求变更的事件、人物知情与世界规则。";
  return task+"\n只返回完整正文，不附章名、解释或检测承诺。\n本章要求（资料）：\n"+requirements+"\n作者意见：\n"+instruction+"\n原文：\n"+body;
 }
 private ProseRevision(){}
}
