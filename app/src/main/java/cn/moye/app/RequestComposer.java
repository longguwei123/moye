package cn.moye.app;
import org.json.*;
import java.math.BigDecimal;
import java.math.RoundingMode;

/** Shared by the preview and sender: one envelope, one budget, no credentials. */
final class RequestComposer {
 static JSONObject connection()throws JSONException{return prepare(null,new JSONObject().put("outputLimit",256),"你是接口连通检查助手。","这是接口连通测试，仅回复：连接成功。");}
 static JSONObject prepare(JSONObject book,JSONObject config,String defaultPrompt,String input)throws JSONException{
  return prepare(book,config,defaultPrompt,input,WritingStyle.currentChapter(book),book==null||book.optJSONObject("draft")==null?"":book.optJSONObject("draft").optString("colloquial"));
 }
 static JSONObject prepare(JSONObject book,JSONObject config,String defaultPrompt,String input,int chapterNumber,String colloquial)throws JSONException{
  String system=config.optString("prompt",defaultPrompt),rules=systemRules(book);if(!rules.isEmpty())system+="\n\n【作者静态铁律 · 本次所有操作必须遵守】\n"+rules+"\n若任务与铁律冲突，明确指出冲突，不自行改写设定。";
  JSONObject style=null;if(book!=null){style=WritingStyle.resolve(book,chapterNumber);system+="\n\n"+WritingStyle.prompt(book,chapterNumber,colloquial);String pen=HumanStyle.directive(book);if(!pen.isEmpty())system+="\n\n"+pen;}
  JSONObject budget=RequestBudget.check(book,system,input,config.optInt("outputLimit",RequestBudget.DEFAULT_OUTPUT));JSONObject prices=prices(config);
  if(prices!=null)budget.put("pricing",prices).put("estimatedCostCeiling",cost(prices,budget.getInt("estimatedInputTokens"),budget.getInt("outputLimit")));
  JSONObject envelope=new JSONObject().put("system",system).put("input",input).put("budget",budget);if(style!=null)envelope.put("style",style);return envelope;
 }
 static String systemRules(JSONObject book)throws JSONException{
  if(book==null)return "";JSONArray items=Knowledge.contextItems(book,"");StringBuilder out=new StringBuilder();
  for(int i=0;i<items.length();i++){JSONObject item=items.getJSONObject(i);if(item.optBoolean("required")&&item.optString("reason").isEmpty())out.append("【").append(item.getString("label")).append("】\n").append(item.getString("content")).append("\n\n");}
  return out.toString();
 }
 static JSONObject prices(JSONObject config)throws JSONException{
  String in=config.optString("inputPricePerMillion").trim(),out=config.optString("outputPricePerMillion").trim();if(in.isEmpty()&&out.isEmpty())return null;
  try{BigDecimal a=new BigDecimal(in),b=new BigDecimal(out);if(a.signum()<0||b.signum()<0||a.compareTo(new BigDecimal("1000000"))>0||b.compareTo(new BigDecimal("1000000"))>0||a.scale()>8||b.scale()>8)throw new IllegalArgumentException();String currency=config.optString("priceCurrency","CNY");if(!currency.equals("CNY")&&!currency.equals("USD"))throw new IllegalArgumentException();return new JSONObject().put("inputPricePerMillion",a.toPlainString()).put("outputPricePerMillion",b.toPlainString()).put("priceCurrency",currency);}catch(Exception e){throw new JSONException("请输入完整的输入/输出单价（每百万Token，非负且最多8位小数），币种选择CNY或USD；也可两项都留空。");}
 }
 static String cost(JSONObject prices,long input,long output)throws JSONException{
  if(input<0||output<0)throw new JSONException("Token用量不能为负数");return new BigDecimal(prices.getString("inputPricePerMillion")).multiply(BigDecimal.valueOf(input)).add(new BigDecimal(prices.getString("outputPricePerMillion")).multiply(BigDecimal.valueOf(output))).divide(new BigDecimal("1000000"),8,RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
 }
 static JSONObject usageCost(JSONObject budget,JSONObject usage)throws JSONException{
  if(budget==null||usage==null||budget.optJSONObject("pricing")==null)return null;
  Object in=usage.opt("prompt_tokens"),out=usage.opt("completion_tokens");if(!(in instanceof Number)||!(out instanceof Number))return null;
  double a=((Number)in).doubleValue(),b=((Number)out).doubleValue();if(!Double.isFinite(a)||!Double.isFinite(b)||a<0||b<0||a!=Math.rint(a)||b!=Math.rint(b)||a>1000000000L||b>1000000000L)return null;
  JSONObject p=budget.getJSONObject("pricing");return new JSONObject().put("amount",cost(p,(long)a,(long)b)).put("currency",p.getString("priceCurrency")).put("note","按供应商usage和当次自填单价计算，未扣缓存折扣、不含额外费用，不是账单。");
 }
 static String render(JSONObject envelope){JSONObject b=envelope.optJSONObject("budget");String text="完整输入约 "+b.optInt("estimatedInputTokens")+" / "+b.optInt("inputLimit")+" Token\n输出上限 "+b.optInt("outputLimit")+" Token（上限不等于预计实际产出）";JSONObject p=b.optJSONObject("pricing");return text+(p==null?"\n未配置单价，仅显示Token估算。":"\n按自填单价及输出上限参考："+b.optString("estimatedCostCeiling")+" "+p.optString("priceCurrency"))+"\n估算非供应商tokenizer，不是账单；缓存折扣、隐藏用量等可能不同。";}
}
