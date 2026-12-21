package cn.moye.app;
import org.json.*;

final class LibraryTransaction {
 interface Edit{void apply(JSONObject candidate)throws Exception;}
 interface Writer{void write(JSONObject candidate)throws Exception;}
 static JSONObject commit(JSONObject current,Edit edit,Writer writer)throws Exception{
  JSONObject candidate=StoryHistory.copy(current);edit.apply(candidate);LibrarySchema.validate(candidate);
  writer.write(candidate);return candidate;
 }
}
