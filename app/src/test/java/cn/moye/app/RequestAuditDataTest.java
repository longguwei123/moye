package cn.moye.app;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class RequestAuditDataTest {
 static JSONObject run(String id,String status)throws Exception{return new JSONObject().put("request_id",id).put("status",status).put("request_type","Writer").put("prompt_summary","").put("created_at",1).put("updated_at",1);}
 @Test public void unknownWithoutUsageOrOutputSurvivesValidation()throws Exception{JSONObject record=run("a","UNKNOWN");RequestAuditData.validate(new JSONArray().put(record));assertFalse(record.has("total_tokens"));assertEquals("UNKNOWN",RequestAuditData.restoredStatus(record.getString("status")));}
 @Test public void runningRestoresAsUnknownWithoutRetry(){assertEquals("UNKNOWN",RequestAuditData.restoredStatus("RUNNING"));assertEquals("ABANDONED",RequestAuditData.restoredStatus("ABANDONED"));}
 @Test public void invalidUsageFailsBeforeDatabaseMutation()throws Exception{try{RequestAuditData.validate(new JSONArray().put(run("a","SUCCEEDED").put("total_tokens",-2)));fail();}catch(JSONException expected){assertTrue(expected.getMessage().contains("Token"));}}
 @Test public void duplicateIdsRejected()throws Exception{try{RequestAuditData.validate(new JSONArray().put(run("a","UNKNOWN")).put(run("a","FAILED")));fail();}catch(JSONException expected){assertTrue(expected.getMessage().contains("重复"));}}
}
