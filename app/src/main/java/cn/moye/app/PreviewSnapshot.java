package cn.moye.app;
import org.json.*;
import java.util.*;

/** Detached JSON containers, shared immutable strings; no archives or draft-version copies. */
final class PreviewSnapshot {
 private static final Set<String> OMIT=new HashSet<>(Arrays.asList("backups","branches","versions","aiRuns","impact"));
 static JSONObject create(JSONObject book)throws JSONException{return (JSONObject)copy(book);}
 private static Object copy(Object value)throws JSONException{
  if(value instanceof JSONObject){JSONObject source=(JSONObject)value,out=new JSONObject();for(Iterator<String> keys=source.keys();keys.hasNext();){String key=keys.next();if(!OMIT.contains(key))out.put(key,copy(source.get(key)));}return out;}
  if(value instanceof JSONArray){JSONArray source=(JSONArray)value,out=new JSONArray();for(int i=0;i<source.length();i++)out.put(copy(source.get(i)));return out;}
  return value;
 }
}
