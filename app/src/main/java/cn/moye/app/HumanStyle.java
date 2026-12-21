package cn.moye.app;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Writing-time pen control.
 *
 * <p>Instead of inspecting finished prose, this feeds a concrete set of human-writing constraints
 * into the system prompt of every generation request, so the model writes with varied sentence
 * length, physical detail, indirect emotion and unfinished dialogue from the first draft.
 *
 * <p>The directive is deliberately short (a few hundred characters) because it is prepended to
 * every request and therefore counts against the token budget. It is stored per book, defaults to
 * “standard”, and never changes existing text.
 */
final class HumanStyle {

 static final String[] LEVELS={"off","light","normal","strong"};
 static final String[] NAMES={"关","轻","标准","强"};
 static final String DEFAULT="normal";

 private static final String[] GENRE_KEYS={"都市","玄幻","修行","悬疑","推理","言情","科幻","历史","权谋"};

 /** Highest-signal machine tells. Always banned when the pen control is on. */
 private static final String CORE_BAN="不禁、不由自主、五味杂陈、难以言喻、心中涌起、油然而生、挥之不去、"
  +"淋漓尽致、不言而喻、总而言之、综上所述、值得注意的是";

 /** Hedging and set phrases that make prose read like a summary rather than a scene. */
 private static final String FULL_BAN=CORE_BAN+"、仿佛、似乎、宛如、如同、若有所思、微微一笑、淡淡地、轻轻地、"
  +"一丝不易察觉、不易察觉、不可名状、潜移默化、错综复杂、波澜壮阔、心照不宣、浑然不觉、深思熟虑、"
  +"小心翼翼、无可奈何、显而易见、与此同时";

 static String normalize(String level){
  if(level==null)return DEFAULT;
  for(String candidate:LEVELS)if(candidate.equals(level))return candidate;
  return DEFAULT;
 }

 static int indexOf(String level){
  String value=normalize(level);
  for(int i=0;i<LEVELS.length;i++)if(LEVELS[i].equals(value))return i;
  return 2;
 }

 static String name(String level){return NAMES[indexOf(level)];}

 static String level(JSONObject book){
  if(book==null)return DEFAULT;
  JSONObject config=book.optJSONObject("humanStyle");
  return normalize(config==null?null:config.optString("level"));
 }

 static void save(JSONObject book,String level)throws JSONException{
  if(book==null)throw new JSONException("还没有打开的作品");
  String valid=null;
  for(String candidate:LEVELS)if(candidate.equals(level))valid=candidate;
  if(valid==null)throw new JSONException("请选择关、轻、标准或强");
  JSONObject config=book.optJSONObject("humanStyle");
  if(config==null){config=new JSONObject();book.put("humanStyle",config);}
  config.put("level",valid).put("updatedAt",StoryHistory.now());
 }

 /** Human-readable one-liner for settings surfaces. */
 static String summary(JSONObject book){
  String level=level(book);
  if("off".equals(level))return "关 · 不加额外笔法约束";
  if("light".equals(level))return "轻 · 约束句长与最强套话";
  if("strong".equals(level))return "强 · 最像人，也允许更粗粝、更不规整";
  return "标准 · 推荐";
 }

 /**
  * The block appended to the system prompt. Returns an empty string when the pen control is off,
  * so callers can concatenate unconditionally.
  */
 static String directive(JSONObject book){
  String level=level(book);
  if("off".equals(level))return "";
  StringBuilder out=new StringBuilder("【笔法要求 · 让正文读起来像人写的】\n");
  out.append("1 句长必须参差。不要连着三句长度接近；每五到八句至少安排一个八字以内的短句，允许它不成句。\n");
  out.append("2 每段至少一个可感知的具体细节：声音、气味、温度、光线的变化、手上的触感。用具体物件承担描写，不要用“仿佛”“似乎”搪塞。\n");
  out.append("3 情绪只写外部表现：动作、呼吸、视线落在哪里、话说到一半停住。不要直接命名情绪，例如“他心里五味杂陈”“他感到无比愤怒”。\n");
  out.append("4 对话允许被打断、答非所问、沉默和多余的小动作。不要每句话都完整、礼貌、信息齐全。\n");
  out.append("5 不要在段末或章末总结、升华、抒情议论。写到哪里就停在哪里。\n");
  out.append("6 不用排比，不用“不仅……而且……”“一方面……另一方面……”这类对举句式。\n");
  out.append("7 比喻只能取自本章已经出现过的具体物件和场景，不要从阳光、微风、星辰、命运这类通用意象里挑。\n");
  out.append("8 少用破折号和省略号堆情绪。\n");
  if("light".equals(level)){
   out.append("9 避免下列套话：").append(CORE_BAN).append("。需要表达时换成一个具体动作。\n");
  }else{
   out.append("9 禁止使用下列词与套话：").append(FULL_BAN).append("。需要表达时换成一个具体动作或身体反应。\n");
  }
  if("strong".equals(level)){
   out.append("10 全章至少两处“信息不完整”的写法：人物没说完、作者不解释、读者要自己想。\n");
   out.append("11 至少写一次与主线无关但真实的生活细节，不超过两句，用来打断节奏。\n");
   out.append("12 不许把上面第九条列出的任何一个词写进正文。\n");
  }
  String genre=genre(book);
  String extra=genreHint(genre);
  if(!extra.isEmpty())out.append("13 本篇题材的额外要求：").append(extra).append('\n');
  String voices=voiceSheet(book);
  if(!voices.isEmpty()){
   out.append(voices);
   out.append("台词要求：同一场面里不同人物的句子长短、称谓、用词层级必须有可见差异；不许所有角色一个腔调；叙述视角保持一致。\n");
  }
  out.append("这些要求只影响写法，不改变人物、事件、知情边界和既定事实；与上面任何设定冲突时，以设定为准。\n");
  return out.toString();
 }

 /**
  * The per-character speech sheet, injected on every request.
  *
  * <p>Lore entries only reach the model when retrieval happens to match them, which means a cast
  * member who is off-screen this chapter contributes nothing — and every character ends up talking
  * in the same voice. This block pins the whole speaking cast into the prompt instead, so dialogue
  * differentiation does not depend on the hour's retrieval result.
  */
 static String voiceSheet(JSONObject book){
  JSONObject library=book==null?null:book.optJSONObject("knowledge");
  JSONArray entries=library==null?null:library.optJSONArray("entries");
  if(entries==null)return "";
  StringBuilder out=new StringBuilder();
  int used=0;
  for(int i=0;i<entries.length()&&used<6;i++){
   JSONObject row=entries.optJSONObject(i);
   if(row==null||!"character".equals(row.optString("kind")))continue;
   if(!row.optBoolean("enabled",true))continue;
   String voice=row.optString("voice").trim(),name=row.optString("name").trim();
   if(voice.isEmpty()||name.isEmpty())continue;
   String line="· "+name+"："+voice;
   if(out.length()+line.length()>420)break;
   if(out.length()>0)out.append('\n');
   out.append(line);
   used++;
  }
  if(out.length()==0)return "";
  return "【本场人物口吻（台词必须逐人不同）】\n"+out.toString()+"\n";
 }

 static String genre(JSONObject book){
  if(book==null)return "";
  String declared=book.optString("genre","").trim();
  if(!declared.isEmpty())return declared;
  String intent=book.optString("intent","");
  for(String key:GENRE_KEYS)if(intent.contains(key))return key;
  return "";
 }

 private static String genreHint(String genre){
  if(genre.isEmpty())return "";
  if(genre.contains("悬疑")||genre.contains("推理"))return "悬念靠物件的位置、时间差和人物说法的前后不一致推进，不要靠人物用心理独白替你解释。";
  if(genre.contains("言情"))return "不要总结关系状态。用错过、停顿、手上的小动作去写感情。";
  if(genre.contains("玄幻")||genre.contains("修行"))return "少用气运、大道、天地灵气这类空词。力量变化要落到身体感受和具体代价上。";
  if(genre.contains("科幻"))return "只用一个设定，写它的后果和操作细节，不解释原理。写技术时写出笨拙、卡顿和出错。";
  if(genre.contains("历史")||genre.contains("权谋"))return "对话要绕，信息藏在称谓、礼节和文书措辞里。不要让人物直接说出自己的算计。";
  if(genre.contains("都市"))return "生活细节要落到实处：钱、时间、气味、邻居的声音。";
  return "";
 }

 private HumanStyle(){}
}
