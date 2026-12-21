package cn.moye.app;
import org.json.*;

/** App-side estimates are separate from the provider's model window and billing. */
final class RequestBudget {
 static final int DEFAULT_INPUT=16000,DEFAULT_OUTPUT=6000;
 static JSONObject check(JSONObject book,String system,String input,int output)throws JSONException{
  int limit=book==null?DEFAULT_INPUT:book.optInt("requestBudgetTokens",DEFAULT_INPUT);
  if(limit<2000||limit>60000)throw new JSONException("完整输入预算需在2000–60000估算Token之间。");
  if(output<256||output>16000)throw new JSONException("输出上限需在256–16000 Token之间。");
  int estimate=ContextAssembler.estimateTokens(system+input)+12;
  if(estimate>limit)throw new JSONException("完整请求约 "+estimate+" Token，超过本书输入预算 "+limit+"。包含角色指令与任务正文；未发送，请缩小处理范围或在上下文页调整预算。");
  if(system.length()+input.length()>90000)throw new JSONException("完整请求超过90000字符，请缩小处理范围。");
  return new JSONObject().put("estimatedInputTokens",estimate).put("inputLimit",limit).put("outputLimit",output)
    .put("estimatedTotalCeiling",estimate+output).put("note","输入是本机估算，非供应商 tokenizer；输出通过 max_tokens 限制，模型自身窗口仍由接口校验。");
 }
}
