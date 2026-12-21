package cn.moye.app;
import org.json.*;
import java.util.*;

final class ImpactCheck {
 static String[] span(String a,String b){
  int p=0;while(p<Math.min(a.length(),b.length())&&a.charAt(p)==b.charAt(p))p++;
  int x=a.length(),y=b.length();while(x>p&&y>p&&a.charAt(x-1)==b.charAt(y-1)){x--;y--;}
  return new String[]{a.substring(p,x),b.substring(p,y)};
 }
 static JSONObject local(JSONObject before,int index,String revised)throws JSONException{
  JSONArray cs=before.getJSONArray("chapters");String old=cs.getJSONObject(index).getString("text");String[] delta=span(old,revised);
  JSONArray evidence=new JSONArray();Set<String> terms=ContextSearch.terms(delta[0]+" "+delta[1]);
  for(int i=index+1;i<cs.length();i++){
   JSONObject c=cs.getJSONObject(i);JSONArray quotes=new JSONArray();
   for(String sentence:c.getString("text").split("(?<=[。！？!?\\n])")){
    if(ContextSearch.score(sentence,terms)>0){quotes.put(sentence);if(quotes.length()==3)break;}
   }
   evidence.put(new JSONObject().put("chapter",i+1).put("title",c.getString("title")).put("quotes",quotes));
  }
  return new JSONObject().put("fromIndex",index).put("oldText",old).put("newText",revised).put("removed",delta[0]).put("added",delta[1]).put("affected",evidence).put("checkedAt",StoryHistory.now());
 }
 static String render(JSONObject impact)throws JSONException{
  StringBuilder s=new StringBuilder("本地检查仅查找改动和词语关联，不能证明存在或不存在剧情矛盾。\n状态："+impact.optString("status")+"\n\n删除/改动的原文：\n"+impact.optString("removed")+"\n\n新的内容：\n"+impact.optString("added"));
  JSONArray a=impact.getJSONArray("affected");for(int i=0;i<a.length();i++){JSONObject c=a.getJSONObject(i);s.append("\n\n待复核第").append(c.getInt("chapter")).append("章：").append(c.getString("title"));JSONArray q=c.getJSONArray("quotes");if(q.length()==0)s.append("\n未发现词语关联，仍需核对间接影响。");else for(int k=0;k<q.length();k++)s.append("\n关联原文：").append(q.getString(k));}
  if(impact.has("aiReport"))s.append("\n\n【AI语义检查，需人工判断】\n").append(impact.getString("aiReport"));return s.toString();
 }
}
