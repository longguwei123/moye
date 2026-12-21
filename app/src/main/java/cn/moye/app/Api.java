package cn.moye.app;
import org.json.*;
import java.net.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
final class Api {
 volatile HttpURLConnection active;
 volatile boolean cancelled;
 JSONObject usage;
 String partialOutput="";
 void cancel(){cancelled=true;HttpURLConnection c=active;if(c!=null)c.disconnect();}
 String call(String base,String key,String model,String system,String prompt) throws Exception {
  return call(base,key,model,system,prompt,RequestBudget.DEFAULT_OUTPUT);
 }
 static JSONObject payload(String model,String system,String prompt,int outputLimit)throws JSONException{
  if(outputLimit<256||outputLimit>16000)throw new JSONException("输出上限需在256–16000 Token之间");
  JSONArray messages=new JSONArray().put(new JSONObject().put("role","system").put("content",system)).put(new JSONObject().put("role","user").put("content",prompt));
  return new JSONObject().put("model",model).put("messages",messages).put("stream",false).put("max_tokens",outputLimit);
 }
 String call(String base,String key,String model,String system,String prompt,int outputLimit) throws Exception {
  if(cancelled)throw new Exception("任务已取消");
  if(model.trim().isEmpty())throw new Exception("请填写模型名称");
  String address=base.trim().replaceAll("/+$","");
  if(!address.endsWith("/chat/completions")) address+="/chat/completions";
  URL url=new URL(address);
  if(!url.getProtocol().equals("https")||url.getUserInfo()!=null)throw new Exception("接口必须使用HTTPS且不能含登录信息");
  HttpURLConnection c=(HttpURLConnection)url.openConnection();active=c;
  try{
   c.setInstanceFollowRedirects(false);c.setConnectTimeout(20000);c.setReadTimeout(180000);c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json");if(!key.isEmpty())c.setRequestProperty("Authorization","Bearer "+key);
   byte[] bytes=payload(model,system,prompt,outputLimit).toString().getBytes(StandardCharsets.UTF_8);
   try(OutputStream out=c.getOutputStream()){out.write(bytes);}
   int status=c.getResponseCode();
   if(status<200||status>=300)throw new Exception("接口返回 HTTP "+status+"；请检查地址、模型、额度和权限。未自动重试。");
   ByteArrayOutputStream result=new ByteArrayOutputStream();
   try(InputStream in=c.getInputStream()){byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){if(cancelled)throw new Exception("任务已取消");if(result.size()+n>4*1024*1024)throw new Exception("响应过大");result.write(buf,0,n);}}
   return parseResponse(new JSONObject(result.toString("UTF-8")));
  }finally{active=null;c.disconnect();}
 }
 String parseResponse(JSONObject response)throws Exception{
  usage=response.optJSONObject("usage");JSONObject choice=response.getJSONArray("choices").getJSONObject(0);
  String text=choice.getJSONObject("message").optString("content","");
  if(text.trim().isEmpty()||text.equals("null"))throw new Exception("模型未返回正文，请检查接口兼容性");
  partialOutput=text;
  if(choice.optString("finish_reason").equals("length"))throw new Exception("输出达到接口限制。已返回的部分内容保留在请求记录，未自动覆盖正文；可先取回内容再决定是否续写。");
  if(cancelled)throw new Exception("任务已取消");return text;
 }
}
