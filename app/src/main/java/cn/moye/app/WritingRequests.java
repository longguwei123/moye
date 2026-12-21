package cn.moye.app;
import org.json.*;

/** Exact user payloads shared by on-screen estimates and actual writer/reviewer calls. */
final class WritingRequests {
 static String build(JSONObject book,JSONObject draft,String operation)throws JSONException{
  String context=ContextAssembler.build(book,operation.equals("generate")||operation.equals("segment")?"writing":"review",draft.optString("instruction")).getString("text");
  String target="\n本章细纲："+draft.optString("instruction")+Pacing.instructions(draft),body=draft.optString("text");
  if(operation.equals("generate"))return context+target+"\n任务："+(draft.optInt("parts")==0?"写前半章约1500个中文字，完成本章前半场景，不提前写完整结尾。":"从下文最后一句自然续写后半章约1500个中文字，完成剩余场景。不要复述前半章，不要重复标题。\n前半章完整正文：\n"+body);
  if(operation.equals("review"))return context+target+"\n审阅时检查所设节奏目标是否有正文证据，区分主观建议与硬性矛盾。\n当前字数："+body.length()+"\n正文："+body;
  if(operation.equals("repair"))return context+target+"\n按有效意见修订完整正文，保留原有情节，输出约3000字完整章节。\n意见："+draft.optString("review")+"\n原文："+body;
  if(operation.equals("segment"))return context+target+"\n任务：接着往下写，只写这一段，约"+SegmentWriter.TARGET_CHARS+"个中文字，写完就停。只写一个场景或一个连续的动作单元；不要收束整章，不要总结、抒情、点题，不要跳到下一段，不要复述已有内容。\n\n最近的前文：\n"+SegmentWriter.tail(body);
  throw new JSONException("未知写作请求");
 }
 static String reviewFingerprint(JSONObject book,JSONObject draft)throws JSONException{return StoryState.fingerprint(book.optString("branchId")+RequestComposer.systemRules(book)+WritingStyle.prompt(book,WritingStyle.currentChapter(book),draft.optString("colloquial"))+HumanStyle.directive(book)+build(book,draft,"review"));}
 static boolean reviewCurrent(JSONObject book,JSONObject draft){try{return !draft.optString("review").isEmpty()&&draft.optString("reviewedContextFingerprint").equals(reviewFingerprint(book,draft));}catch(Exception e){return false;}}
}
