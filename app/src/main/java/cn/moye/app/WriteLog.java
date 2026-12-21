package cn.moye.app;

import org.json.JSONObject;

import java.time.LocalDate;

/**
 * A tiny local writing log: how many characters were typed today, and how many days in a row.
 *
 * <p>It records net typing deltas, which is what a writer actually wants to see ("今天写了 800 字"),
 * not the final character count. It never blocks writing: any failure is swallowed, because a
 * counter must not be able to stop a keystroke from being saved.
 */
final class WriteLog {

 static void record(JSONObject book,int delta){
  if(book==null||delta==0)return;
  try{
   String today=LocalDate.now().toString();
   JSONObject log=book.optJSONObject("writeLog");
   if(log==null){log=new JSONObject();book.put("writeLog",log);}
   String recorded=log.optString("date","");
   if(!today.equals(recorded)){
    int streak=1;
    try{
     if(!recorded.isEmpty()&&LocalDate.parse(recorded).plusDays(1).toString().equals(today))streak=log.optInt("streak",0)+1;
    }catch(Exception ignored){/* a corrupt date just restarts the streak */}
    log.put("date",today).put("today",0).put("streak",streak);
   }
   int words=log.optInt("today",0)+delta;
   if(words<0)words=0;
   log.put("today",words).put("updatedAt",StoryHistory.now());
  }catch(Exception ignored){/* never let a counter break a save */}
 }

 static int today(JSONObject book){return book==null?0:Math.max(0,book.optJSONObject("writeLog")==null?0:book.optJSONObject("writeLog").optInt("today",0));}

 static int streak(JSONObject book){
  if(book==null)return 0;
  JSONObject log=book.optJSONObject("writeLog");
  if(log==null)return 0;
  try{
   String recorded=log.optString("date","");
   if(recorded.isEmpty())return 0;
   LocalDate last=LocalDate.parse(recorded);
   return last.equals(LocalDate.now())?log.optInt("streak",1):0;
  }catch(Exception ignored){return 0;}
 }

 private WriteLog(){}
}
