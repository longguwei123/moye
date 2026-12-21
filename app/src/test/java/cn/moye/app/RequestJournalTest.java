package cn.moye.app;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class RequestJournalTest {
 @Test public void interruptionRetainsExactInputWithoutAutomaticRetry()throws Exception{
  JSONObject r=new JSONObject();String id=RequestJournal.start(r,"b","branch","Writer","model","role","这段输入不得丢失");RequestJournal.interrupted(r);
  JSONObject entry=StoryHistory.record(r.getJSONArray("aiRuns"),id);assertEquals("应用退出中断",entry.getString("status"));assertEquals("这段输入不得丢失",entry.getString("input"));RequestJournal.validate(r);
 }
 @Test public void permanentBookDeletionClearsItsRequestContentsOnly()throws Exception{
  JSONObject r=new JSONObject();RequestJournal.start(r,"b1","br1","Writer","m","s","甲的正文");String retained=RequestJournal.start(r,"b2","br2","Writer","m","s","乙的正文");RequestJournal.removeBook(r,"b1");assertEquals(1,r.getJSONArray("aiRuns").length());assertEquals(retained,r.getJSONArray("aiRuns").getJSONObject(0).getString("id"));assertFalse(r.toString().contains("甲的正文"));
 }
 @Test public void usageAndOutputRetainedButCredentialsRejected()throws Exception{
  JSONObject r=new JSONObject();String id=RequestJournal.start(r,"b","br","Writer","m","s","in");RequestJournal.finish(r,id,"已返回","out","",new JSONObject().put("total_tokens",30));
  JSONObject log=r.getJSONArray("aiRuns").getJSONObject(0);assertEquals(30,log.getJSONObject("usage").getInt("total_tokens"));assertEquals("out",log.getString("output"));log.put("key","not-a-real-key");try{RequestJournal.validate(r);fail();}catch(JSONException expected){}
 }
}
