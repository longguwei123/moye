package cn.moye.app;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class RequestBudgetTest {
 @Test public void completeRequestIncludesSystemAndTaskAndOutputReserve()throws Exception{JSONObject report=RequestBudget.check(null,"中文角色","abcd",6000);assertEquals(ContextAssembler.estimateTokens("中文角色abcd")+12,report.getInt("estimatedInputTokens"));assertEquals(report.getInt("estimatedInputTokens")+6000,report.getInt("estimatedTotalCeiling"));}
 @Test public void oversizedRequestAndInvalidLimitsFailBeforeSending()throws Exception{String huge=new String(new char[3000]).replace('\0','字');try{RequestBudget.check(new JSONObject().put("requestBudgetTokens",2000),huge,"",6000);fail();}catch(JSONException expected){assertTrue(expected.getMessage().contains("未发送"));}for(int n:new int[]{0,255,16001}){try{RequestBudget.check(null,"","",n);fail();}catch(JSONException expected){}}}
 @Test public void apiPayloadCapsOutputWithoutRepeatingInputOrCredentials()throws Exception{JSONObject payload=Api.payload("model","role","task",2048);assertEquals(2048,payload.getInt("max_tokens"));assertEquals(2,payload.getJSONArray("messages").length());assertFalse(payload.has("key"));assertFalse(payload.getBoolean("stream"));assertEquals("task",payload.getJSONArray("messages").getJSONObject(1).getString("content"));}
 @Test public void truncatedResponsePreservesBillableUsageAndPartialTextWithoutApplying()throws Exception{
  JSONObject response=new JSONObject().put("usage",new JSONObject().put("completion_tokens",2048)).put("choices",new JSONArray().put(new JSONObject().put("finish_reason","length").put("message",new JSONObject().put("content","已生成但未完成的正文"))));
  Api api=new Api();try{api.parseResponse(response);fail();}catch(Exception expected){assertTrue(expected.getMessage().contains("请求记录"));}assertEquals("已生成但未完成的正文",api.partialOutput);assertEquals(2048,api.usage.getInt("completion_tokens"));
  JSONObject root=new JSONObject();String id=RequestJournal.start(root,"b","branch","Writer","model","role","input");RequestJournal.finish(root,id,"失败",api.partialOutput,"达到上限",api.usage);assertEquals(api.partialOutput,root.getJSONArray("aiRuns").getJSONObject(0).getString("output"));
 }
}
