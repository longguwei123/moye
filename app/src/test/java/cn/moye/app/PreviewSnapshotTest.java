package cn.moye.app;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class PreviewSnapshotTest {
 @Test public void archivesAndVersionsAreNotCopiedButCurrentTextIsComplete()throws Exception{
  String body="长篇正文".repeat(250000);JSONObject source=new JSONObject().put("chapters",new JSONArray().put(new JSONObject().put("text",body).put("versions",new JSONArray().put("旧版本")))).put("backups",new JSONArray().put("OLD_SECRET")).put("branches",new JSONArray().put("BRANCH_SECRET")).put("impact",new JSONObject().put("text","OLD_IMPACT")).put("aiRuns",new JSONArray().put("OLD_LOG"));
  JSONObject copy=PreviewSnapshot.create(source);assertSame(body,copy.getJSONArray("chapters").getJSONObject(0).getString("text"));assertFalse(copy.has("backups"));assertFalse(copy.has("branches"));assertFalse(copy.has("impact"));assertFalse(copy.has("aiRuns"));assertFalse(copy.getJSONArray("chapters").getJSONObject(0).has("versions"));assertTrue(source.getJSONArray("chapters").getJSONObject(0).has("versions"));
 }
 @Test public void nestedContainersAreDetachedForConcurrentPreview()throws Exception{JSONObject source=new JSONObject().put("draft",new JSONObject().put("text","初稿").put("pacing",new JSONObject().put("tension",2))).put("knowledge",new JSONObject().put("entries",new JSONArray().put(new JSONObject().put("details","铁律"))));JSONObject snapshot=PreviewSnapshot.create(source);source.getJSONObject("draft").put("text","已编辑").getJSONObject("pacing").put("tension",5);source.getJSONObject("knowledge").getJSONArray("entries").getJSONObject(0).put("details","新规则");assertEquals("初稿",snapshot.getJSONObject("draft").getString("text"));assertEquals(2,snapshot.getJSONObject("draft").getJSONObject("pacing").getInt("tension"));assertEquals("铁律",snapshot.getJSONObject("knowledge").getJSONArray("entries").getJSONObject(0).getString("details"));}
 @Test public void staleBackgroundSearchCanBeCancelledWithoutLeavingInterruptOnTestThread(){Thread.currentThread().interrupt();try{ContextSearch.select(java.util.Arrays.asList("正文"),"正文",1);fail();}catch(java.util.concurrent.CancellationException expected){}finally{Thread.interrupted();}}
}
