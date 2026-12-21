package cn.moye.app;

import org.json.JSONException;
import org.json.JSONObject;

/**
 * Scene-level drafting: one tap writes roughly one scene, not a whole chapter.
 *
 * <p>A whole-chapter dump is the fastest way to get prose the author accepts wholesale without
 * reading it — which is exactly how machine-smell gets into a manuscript. Writing in segments puts
 * a decision every few hundred characters, keeps the author in the loop, and lets any single
 * segment be redone without touching the rest.
 *
 * <p>The remembered segment is verified by content hash before it can be replaced, so a manual edit
 * or a history restore can never cause the wrong text to be cut.
 */
final class SegmentWriter {
 static final int TARGET_CHARS=420;
 static final int TAIL_CONTEXT=1600;

 static boolean enabled(JSONObject draft){return draft!=null&&draft.optBoolean("segmenting",false);}

 static void setEnabled(JSONObject draft,boolean on)throws JSONException{
  draft.put("segmenting",on);
  if(!on)draft.remove("lastSegment");
 }

 static JSONObject last(JSONObject draft){return draft==null?null:draft.optJSONObject("lastSegment");}

 /** True only while the remembered segment is still the exact tail of the draft. */
 static boolean replaceable(JSONObject draft){
  JSONObject last=last(draft);
  if(last==null)return false;
  String text=draft.optString("text");
  int start=last.optInt("start",-1),length=last.optInt("length",-1);
  if(start<0||length<=0||start+length>text.length())return false;
  // "Redo the last segment" must never reach back into prose the author has since written past.
  if(start+length!=text.length())return false;
  return StoryState.fingerprint(text.substring(start,start+length)).equals(last.optString("hash"));
 }

 static void remember(JSONObject draft,int start,String segment)throws JSONException{
  draft.put("lastSegment",new JSONObject()
   .put("start",start).put("length",segment.length())
   .put("hash",StoryState.fingerprint(segment)).put("createdAt",StoryHistory.now()));
 }

 static void clear(JSONObject draft)throws JSONException{draft.remove("lastSegment");}

 /** The tail of the draft: enough for continuity without resending the whole chapter. */
 static String tail(String text){
  if(text==null)return "";
  return text.length()<=TAIL_CONTEXT?text:text.substring(text.length()-TAIL_CONTEXT);
 }

 /**
  * Joins a new segment onto the draft, replacing the previous segment when {@code length > 0}.
  * Returns the full new text; the caller derives the new start as {@code next.length()-segment.length()}.
  */
 static String apply(String text,int start,int length,String segment){
  String before=length>0?text.substring(0,start):text;
  String separator=before.trim().isEmpty()?"":(before.endsWith("\n\n")||before.endsWith("\n")?"":"\n\n");
  return before+separator+segment;
 }

 private SegmentWriter(){}
}
