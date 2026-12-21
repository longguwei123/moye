package cn.moye.app;

import org.json.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/** Exact text operations. Offsets use UTF-16, as Android EditText does. */
final class EditorTools {
 static final int UNDO_LIMIT=10;
 static String replaceSelection(String source,int start,int end,String replacement){
  if(source==null||replacement==null)throw new IllegalArgumentException("正文或替换内容为空");
  if(start<0||end<=start||end>source.length())throw new IllegalArgumentException("请先长按正文选择需要处理的段落");
  if(splitsSurrogate(source,start)||splitsSurrogate(source,end))throw new IllegalArgumentException("选区不能拆开一个完整字符");
  return source.substring(0,start)+replacement+source.substring(end);
 }
 private static boolean splitsSurrogate(String s,int p){return p>0&&p<s.length()&&Character.isHighSurrogate(s.charAt(p-1))&&Character.isLowSurrogate(s.charAt(p));}
 static List<String> parseTitles(String raw)throws JSONException{
  String jsonString="\"(?:[^\"\\\\\\x00-\\x1f]|\\\\[\"\\\\/bfnrt]|\\\\u[0-9a-fA-F]{4})*\"";
  if(raw==null||!raw.matches("\\s*\\{\\s*\"titles\"\\s*:\\s*\\[\\s*"+jsonString+"\\s*,\\s*"+jsonString+"\\s*,\\s*"+jsonString+"\\s*\\]\\s*\\}\\s*"))throw new JSONException("标题结果需要严格 JSON：titles 数组包含 3 个字符串");
  JSONTokener tokener=new JSONTokener(raw);Object value=tokener.nextValue();
  if(!(value instanceof JSONObject)||tokener.nextClean()!=0)throw new JSONException("请返回完整的标题 JSON 对象");
  JSONObject object=(JSONObject)value;
  if(object.length()!=1||!object.has("titles"))throw new JSONException("标题结果只能包含 titles 字段");
  JSONArray titles=object.getJSONArray("titles");if(titles.length()!=3)throw new JSONException("需要恰好 3 个标题候选");
  List<String> result=new ArrayList<>();
  for(int i=0;i<titles.length();i++){
   Object item=titles.get(i);if(!(item instanceof String))throw new JSONException("标题候选必须是文字");
   String title=((String)item).trim();int size=title.codePointCount(0,title.length());
   if(size<2||size>24||title.matches("(?s).*[\\r\\n\\t\\p{Cntrl}].*")||title.contains("```"))throw new JSONException("每个标题需要 2–24 个字符，且只能一行");
   if(result.contains(title))throw new JSONException("标题候选不可重复");result.add(title);
  }
  return result;
 }
 static String hash(String value){
  try{byte[] bytes=MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));StringBuilder s=new StringBuilder();for(byte b:bytes)s.append(String.format(Locale.ROOT,"%02x",b&255));return s.toString();}
  catch(Exception e){throw new IllegalStateException(e);}
 }
 /** Undo stores text deltas, never draft snapshots or history arrays. */
 static void applyEdit(JSONObject draft,int start,int end,String replacement,String label)throws JSONException{
  String before=draft.getString("text"),after=replaceSelection(before,start,end,replacement);
  if(before.equals(after))throw new JSONException("建议与原文相同，未建立新版本");
  JSONArray stack=draft.optJSONArray("editorUndo");
  if(stack==null||(stack.length()>0&&!stack.getJSONObject(stack.length()-1).getString("afterHash").equals(hash(before))))stack=new JSONArray();
  stack.put(new JSONObject().put("start",start).put("old",before.substring(start,end)).put("new",replacement).put("beforeHash",hash(before)).put("afterHash",hash(after)).put("label",label).put("time",StoryHistory.now()));
  while(stack.length()>UNDO_LIMIT)stack.remove(0);
  draft.put("text",after).put("editorUndo",stack).put("editorRedo",new JSONArray());
 }
 static boolean canUndo(JSONObject draft){return canMove(draft,"editorUndo","afterHash");}
 static boolean canRedo(JSONObject draft){return canMove(draft,"editorRedo","beforeHash");}
 private static boolean canMove(JSONObject draft,String key,String digest){
  JSONArray stack=draft.optJSONArray(key);if(stack==null||stack.length()==0)return false;JSONObject item=stack.optJSONObject(stack.length()-1);return item!=null&&hash(draft.optString("text")).equals(item.optString(digest));
 }
 static void undo(JSONObject draft)throws JSONException{move(draft,true);}
 static void redo(JSONObject draft)throws JSONException{move(draft,false);}
 private static void move(JSONObject draft,boolean undo)throws JSONException{
  String fromKey=undo?"editorUndo":"editorRedo",toKey=undo?"editorRedo":"editorUndo";
  if(!canMove(draft,fromKey,undo?"afterHash":"beforeHash"))throw new JSONException("正文已手动修改，或没有可用的局部操作。可从草稿历史查看旧稿。");
  JSONArray from=draft.getJSONArray(fromKey);JSONObject item=from.getJSONObject(from.length()-1);
  String text=draft.getString("text"),old=item.getString(undo?"new":"old"),replacement=item.getString(undo?"old":"new");int start=item.getInt("start");
  if(start<0||start>text.length()||old.length()>text.length()-start||!text.regionMatches(start,old,0,old.length()))throw new JSONException("选区已变化，无法恢复局部操作");
  // Empty replacement is valid, so undoing a deletion inserts at an empty range.
  String next=text.substring(0,start)+replacement+text.substring(start+old.length());
  if(!hash(next).equals(item.getString(undo?"beforeHash":"afterHash")))throw new JSONException("局部操作校验失败，原文保留");
  JSONArray to=draft.optJSONArray(toKey);if(to==null)to=new JSONArray();to.put(new JSONObject(item.toString()));while(to.length()>UNDO_LIMIT)to.remove(0);
  from.remove(from.length()-1);draft.put("text",next).put(toKey,to);
 }
 static final class Stats {
  final int characters,han,paragraphs,quoted;final List<String> repetitions;
  Stats(int c,int h,int p,int q,List<String> r){characters=c;han=h;paragraphs=p;quoted=q;repetitions=r;}
  String render(){return "非空白字符："+characters+"\n其中汉字："+han+"\n非空行段落："+paragraphs+"\n引号内文字占比："+String.format(Locale.CHINA,"%.1f%%",characters==0?0:100.0*quoted/characters)+"\n\n重复短句：\n"+(repetitions.isEmpty()?"未找到符合规则的重复短句":join(repetitions,"\n"))+"\n\n规则：字符按 Unicode 字符计数，排除空白、保留标点；段落按非空行计数。引号比例只统计中文双引号、直双引号及直角引号内的非空白字符（不含引号），不能代表真实对白比例。重复短句按标点或换行切分，去除首尾空白后精确比较 4–24 字符的短句，展示出现至少两次的前 10 项。这些是文本统计，不是 AI 文本检测或质量评分。";}
 }
 static Stats stats(String source){
  int chars=0,han=0,quoted=0;Deque<Integer> ends=new ArrayDeque<>();
  for(int i=0;i<source.length();){int cp=source.codePointAt(i);i+=Character.charCount(cp);boolean whitespace=Character.isWhitespace(cp)||Character.isSpaceChar(cp);if(!whitespace)chars++;
   if(Character.UnicodeScript.of(cp)==Character.UnicodeScript.HAN)han++;
   boolean delimiter=false;
   if(!ends.isEmpty()&&cp==ends.peek()){ends.pop();delimiter=true;}
   else if(cp=='“'||cp=='「'||cp=='『'||(cp=='"'&&ends.isEmpty())){ends.push(cp=='“'?(int)'”':cp=='「'?(int)'」':cp=='『'?(int)'』':(int)'"');delimiter=true;}
   if(!delimiter&&!ends.isEmpty()&&!whitespace)quoted++;
  }
  int paragraphs=0;for(String line:source.split("\\r\\n|\\r|\\n",-1))if(!line.trim().isEmpty())paragraphs++;
  Map<String,Integer> counts=new LinkedHashMap<>();for(String fragment:source.split("[。！？!?；;，,：:\\r\\n“”「」『』\\\"]+")){String s=fragment.trim();int count=s.codePointCount(0,s.length());if(count>=4&&count<=24)counts.put(s,counts.containsKey(s)?counts.get(s)+1:1);}
  List<Map.Entry<String,Integer>> sorted=new ArrayList<>(counts.entrySet());Collections.sort(sorted,(x,y)->Integer.compare(y.getValue(),x.getValue()));
  List<String> repeats=new ArrayList<>();for(Map.Entry<String,Integer> entry:sorted)if(entry.getValue()>=2&&repeats.size()<10)repeats.add("「"+entry.getKey()+"」 × "+entry.getValue());
  return new Stats(chars,han,paragraphs,quoted,repeats);
 }
 static String join(List<String> values,String separator){StringBuilder s=new StringBuilder();for(String value:values){if(s.length()>0)s.append(separator);s.append(value);}return s.toString();}
 static final class Hit {
  final String title,text,snippet;final int chapterIndex,start;final boolean draft;
  Hit(String title,String text,int chapterIndex,int start,boolean draft,int queryLength){this.title=title;this.text=text;this.chapterIndex=chapterIndex;this.start=start;this.draft=draft;int from=Math.max(0,start-28),to=Math.min(text.length(),start+queryLength+42);if(splitsSurrogate(text,from))from--;if(splitsSurrogate(text,to))to++;snippet=(from>0?"…":"")+text.substring(from,to).replace('\n',' ')+(to<text.length()?"…":"");}
 }
 static final class SearchResult {final List<Hit> hits=new ArrayList<>();boolean limited;}
 static SearchResult search(JSONObject book,String query,int maxHits)throws JSONException{
  if(query==null||query.trim().isEmpty())throw new JSONException("请输入需要查找的文字");if(maxHits<1)throw new IllegalArgumentException("搜索上限需要大于零");
  SearchResult result=new SearchResult();JSONArray chapters=book.getJSONArray("chapters");
  for(int i=0;i<chapters.length();i++){JSONObject c=chapters.getJSONObject(i);searchOne(result,c.optString("title"),c.optString("text"),i,false,query,maxHits);if(result.limited)return result;}
  JSONObject draft=book.optJSONObject("draft");if(draft!=null)searchOne(result,"草稿 · "+draft.optString("title"),draft.optString("text"),chapters.length(),true,query,maxHits);return result;
 }
 private static void searchOne(SearchResult result,String title,String text,int index,boolean draft,String query,int max){
  int position=0;while(position<=text.length()-query.length()){int hit=text.indexOf(query,position);if(hit<0)return;if(result.hits.size()>=max){result.limited=true;return;}result.hits.add(new Hit(title,text,index,hit,draft,query.length()));position=hit+query.length();}
 }
}
