package cn.moye.app;
import org.json.*;
import java.util.*;

/** Authorial targets on drafts and plans, never measured reader emotions or story facts. */
final class Pacing {
 static final String[] BEATS={"setup","pressure","reversal","payoff","aftermath","transition"};
 static final String[] BEAT_LABELS={"铺垫蓄势","压迫 / 打压","反转破局","爆发 / 兑现爽点","余波与代价","过渡与喘息"};
 static final String[] HOOKS={"none","mystery","danger","reveal","promise","cliffhanger"};
 static final String[] HOOK_LABELS={"自然收束","悬念待解","危机逼近","信息揭露","承诺下一步","关键行动中断"};
 static final Set<String> FIELDS=new HashSet<>(Arrays.asList("tension","expectation","beat","hookType","payoff","emotionalGoal"));
 static void validate(JSONObject object)throws JSONException{
  if(!object.has("pacing"))return;Object raw=object.get("pacing");if(!(raw instanceof JSONObject))throw new JSONException("节奏目标必须是对象");JSONObject p=(JSONObject)raw;
  for(Iterator<String> it=p.keys();it.hasNext();){String key=it.next();if(!FIELDS.contains(key))throw new JSONException("未知节奏字段："+key);}
  for(String key:new String[]{"tension","expectation"}){Object value=p.get(key);if(!(value instanceof Integer)||((Integer)value)<0||((Integer)value)>5)throw new JSONException("紧张/期待目标需为0–5整数");}
  enumValue(p,"beat",BEATS);enumValue(p,"hookType",HOOKS);
  for(String key:new String[]{"payoff","emotionalGoal"})if(p.has(key)&&(!(p.get(key) instanceof String)||p.getString(key).length()>500))throw new JSONException("节奏备注需为不超过500字符的文本");
 }
 static void enumValue(JSONObject p,String key,String[] allowed)throws JSONException{if(!(p.get(key) instanceof String)||!Arrays.asList(allowed).contains(p.getString(key)))throw new JSONException("无效节奏类型："+key);}
 static void validateBook(JSONObject book)throws JSONException{
  JSONObject draft=book.optJSONObject("draft");if(draft!=null)validate(draft);JSONArray chapters=book.optJSONArray("chapters");if(chapters!=null)for(int i=0;i<chapters.length();i++)validate(chapters.getJSONObject(i));
  JSONArray nodes=book.optJSONArray("planTree");if(nodes!=null)for(int i=0;i<nodes.length();i++)validate(nodes.getJSONObject(i));
 }
 static int index(String[] keys,String key){for(int i=0;i<keys.length;i++)if(keys[i].equals(key))return i;return 0;}
 static String instructions(JSONObject object)throws JSONException{
  validate(object);JSONObject p=object.optJSONObject("pacing");if(p==null)return "";
  return "\n【作者节奏目标 · 非已发生事实、非读者评分】\n阶段："+BEAT_LABELS[index(BEATS,p.getString("beat"))]+"；紧张度目标："+p.getInt("tension")+"/5；期待值目标："+p.getInt("expectation")+"/5\n章末钩子："+HOOK_LABELS[index(HOOKS,p.getString("hookType"))]+"\n本次兑现与代价："+p.optString("payoff","未指定")+"\n情绪落点："+p.optString("emotionalGoal","未指定")+"\n节奏服从人物动机与世界铁律；不强造打脸、不为断章截断应交代的因果。\n";
 }
 static void copyTarget(JSONObject from,JSONObject to)throws JSONException{validate(from);if(from.has("pacing"))to.put("pacing",StoryHistory.copy(from.getJSONObject("pacing")));else to.remove("pacing");}
 static String schemaHint(){return "章节/场景可含pacing:{tension:0至5整数,expectation:0至5整数,beat:setup|pressure|reversal|payoff|aftermath|transition,hookType:none|mystery|danger|reveal|promise|cliffhanger,payoff:兑现与代价文本,emotionalGoal:情绪目标文本}。pacing为未来创作意图，不得写为已发生事实；不要每章都高潮。";}
}
