package cn.moye.app;
import java.util.*;
/** Offline lexical retrieval; future plans are deliberately not inputs. */
final class LegacyContextSearch {
 static List<Integer> select(List<String> texts,String query,int limit){
  Set<String> terms=terms(query);List<Integer> order=new ArrayList<>();
  for(int i=0;i<texts.size();i++)order.add(i);
  order.sort((a,b)->{int c=Integer.compare(score(texts.get(b),terms),score(texts.get(a),terms));return c==0?Integer.compare(b,a):c;});
  List<Integer> hits=new ArrayList<>();for(int i:order){if(hits.size()>=limit)break;if(score(texts.get(i),terms)>0)hits.add(i);}return hits;
 }
 static Set<String> terms(String s){Set<String> out=new HashSet<>();String clean=s.replaceAll("[^\\p{L}\\p{N}]"," ").toLowerCase(Locale.ROOT);for(String word:clean.split("\\s+")){if(word.length()<2)continue;for(int i=0;i<word.length()-1;i++)out.add(word.substring(i,i+2));}return out;}
 static int score(String text,Set<String> terms){int score=0;String lower=text.toLowerCase(Locale.ROOT);for(String term:terms)if(lower.contains(term))score++;return score;}
}

