package cn.moye.app;
import org.json.*;
import java.util.*;

/** Validation for exported request history, including requests with no returned content. */
final class RequestAuditData {
 static void validate(JSONArray rows)throws JSONException{
  if(rows==null)return;if(rows.length()>100000)throw new JSONException("请求记录超过恢复上限");Set<String> ids=new HashSet<>();
  for(int i=0;i<rows.length();i++){JSONObject r=rows.getJSONObject(i);String id=r.getString("request_id");if(id.isEmpty()||!ids.add(id))throw new JSONException("请求记录标识重复或为空");
   try{StorageModels.RequestStatus.valueOf(r.getString("status"));}catch(IllegalArgumentException e){throw new JSONException("未知请求状态");}
   r.getString("request_type");r.getString("prompt_summary");r.getLong("created_at");r.getLong("updated_at");
   for(String key:new String[]{"estimated_tokens","prompt_tokens","completion_tokens","total_tokens"})if(r.has(key)&&!r.isNull(key)){Object n=r.get(key);if(!(n instanceof Number)||((Number)n).doubleValue()<0||((Number)n).doubleValue()!=((Number)n).longValue())throw new JSONException("Token用量无效");}
   if(id.equals(r.optString("retry_of_request_id")))throw new JSONException("请求不能重试自身");
  }
 }
 static String restoredStatus(String original){return original.equals("RUNNING")?"UNKNOWN":original;}
 private RequestAuditData(){}
}
