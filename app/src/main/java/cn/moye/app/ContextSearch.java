package cn.moye.app;
import java.util.*;
/** Offline lexical retrieval. Scores are calculated once; rare terms beat common filler. */
final class ContextSearch {
 private static final Set<String> STOP=new HashSet<>(Arrays.asList("本章","章节","正文","继续","续写","人物","故事","一个","这个","那个","然后","已经","没有","他的","她的","他们"));
 static Set<String> terms(String s){
  Set<String> out=new LinkedHashSet<>();if(s==null)return out;
  for(String word:s.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+")){
   if(word.matches("[a-z0-9]+")){if(word.length()>1)out.add(word);continue;}
   int[] points=word.codePoints().toArray();for(int i=0;i+1<points.length;i++){String term=new String(points,i,2);if(!STOP.contains(term))out.add(term);}
  }return out;
 }
 static int score(String text,Set<String> terms){int value=0;String lower=text.toLowerCase(Locale.ROOT);for(String term:terms)if(lower.contains(term))value++;return value;}
 static List<Integer> select(List<String> texts,String query,int limit){
  Set<String> terms=terms(query);Map<String,Integer> frequency=new HashMap<>();List<Set<String>> matches=new ArrayList<>();
  for(String text:texts){if(Thread.currentThread().isInterrupted())throw new java.util.concurrent.CancellationException("已取消旧的上下文预览");String lower=text.toLowerCase(Locale.ROOT);Set<String> hit=new HashSet<>();for(String term:terms)if(lower.contains(term)){hit.add(term);frequency.put(term,frequency.getOrDefault(term,0)+1);}matches.add(hit);}
  double[] scores=new double[texts.size()];List<Integer> order=new ArrayList<>();
  for(int i=0;i<texts.size();i++){for(String term:matches.get(i))scores[i]+=Math.log(1d+(texts.size()+1d)/(frequency.get(term)+1d));if(scores[i]>0)order.add(i);}
  order.sort((a,b)->{int c=Double.compare(scores[b],scores[a]);return c==0?Integer.compare(b,a):c;});
  return new ArrayList<>(order.subList(0,Math.min(Math.max(0,limit),order.size())));
 }
 /** UTF-16 offsets always stay on code point boundaries. */
 static int boundary(String text,int offset){int p=Math.max(0,Math.min(text.length(),offset));return p>0&&p<text.length()&&Character.isLowSurrogate(text.charAt(p))&&Character.isHighSurrogate(text.charAt(p-1))?p-1:p;}
 static String head(String text,int chars){return text.substring(0,boundary(text,chars));}
 static String tail(String text,int chars){int start=boundary(text,text.length()-chars);if(text.length()-start>chars)start+=2;return text.substring(Math.min(text.length(),start));}
 /** Two best non-overlapping original windows; omissions are marked, never called a summary. */
 static String excerpts(String text,String query,int maxChars){
  if(text.length()<=maxChars)return "原文全文 [0,"+text.length()+")：\n"+text;
  int size=Math.max(80,(maxChars-160)/2),step=Math.max(1,size/2);Set<String> terms=terms(query);List<int[]> windows=new ArrayList<>();
  for(int start=0;start<text.length();){int end=boundary(text,Math.min(text.length(),start+size));windows.add(new int[]{start,end,score(text.substring(start,end),terms)});if(end==text.length())break;int next=boundary(text,start+step);start=next>start?next:end;}
  windows.sort((a,b)->a[2]!=b[2]?Integer.compare(b[2],a[2]):Integer.compare(b[0],a[0]));List<int[]> chosen=new ArrayList<>();
  for(int[] w:windows){boolean overlap=false;for(int[] c:chosen)if(w[0]<c[1]&&c[0]<w[1])overlap=true;if(!overlap){chosen.add(w);if(chosen.size()==2)break;}}
  chosen.sort(Comparator.comparingInt(w->w[0]));StringBuilder out=new StringBuilder("原文检索节选（其余未发送；位置为 UTF-16）：\n");
  for(int[] w:chosen)out.append('[').append(w[0]).append(',').append(w[1]).append(")：\n").append(text,w[0],w[1]).append("\n[…省略…]\n");return out.toString();
 }
}
