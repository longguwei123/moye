package cn.moye.app;

import org.json.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Iterator;
import java.util.Locale;

/** Portable backup format and scheduling policy; no Android or device preferences. */
final class BackupPolicy {
 static final long INTERVAL_MS=24L*60*60*1000,RETRY_MS=30L*60*1000;
 static final int MAX_BYTES=64*1024*1024;
 static final String FORMAT="moye-external-backup";
 private BackupPolicy(){}

 static boolean due(boolean enabled,boolean directorySelected,long now,long lastSuccess,long lastAttempt){
  if(!enabled||!directorySelected||now<=0)return false;
  // Clock changes must not cause a burst of retries or a backup on every keystroke.
  if(lastAttempt>0&&(now<lastAttempt||now-lastAttempt<RETRY_MS))return false;
  return lastSuccess<=0||(now>=lastSuccess&&now-lastSuccess>=INTERVAL_MS);
 }
 static long successAfterAttempt(long previous,long attemptedAt,boolean verified){return verified?attemptedAt:previous;}
 static String sha256(byte[] bytes){
  try{byte[] digest=MessageDigest.getInstance("SHA-256").digest(bytes);StringBuilder out=new StringBuilder();for(byte b:digest)out.append(String.format(Locale.ROOT,"%02x",b&255));return out.toString();}
  catch(Exception e){throw new IllegalStateException(e);}
 }
 static String encode(JSONObject root,long createdAt)throws JSONException{
  validateComplete(root);String payload=root.toString();
  String encoded=new JSONObject().put("format",FORMAT).put("version",1).put("createdAt",createdAt)
   .put("sha256",sha256(payload.getBytes(StandardCharsets.UTF_8))).put("payload",payload).toString();
  if(encoded.getBytes(StandardCharsets.UTF_8).length>MAX_BYTES)throw new JSONException("BACKUP_TOO_LARGE");return encoded;
 }
 /** Old plain JSON remains importable. New envelopes always require a valid digest. */
 static JSONObject decode(String raw)throws JSONException{
  if(raw.getBytes(StandardCharsets.UTF_8).length>MAX_BYTES)throw new JSONException("BACKUP_TOO_LARGE");
  JSONObject outer=new JSONObject(raw),root=outer;
  if(outer.has("format")){
   if(!FORMAT.equals(outer.optString("format"))||!(outer.opt("version") instanceof Integer)||outer.getInt("version")!=1)throw new JSONException("BACKUP_FORMAT_UNSUPPORTED");
   Object value=outer.get("payload");if(!(value instanceof String))throw new JSONException("BACKUP_PAYLOAD_INVALID");String payload=(String)value;
   String expected=outer.getString("sha256"),actual=sha256(payload.getBytes(StandardCharsets.UTF_8));
   if(!expected.matches("[0-9a-f]{64}")||!MessageDigest.isEqual(expected.getBytes(StandardCharsets.US_ASCII),actual.getBytes(StandardCharsets.US_ASCII)))throw new JSONException("BACKUP_HASH_MISMATCH");
   root=new JSONObject(payload);
  }
  validateComplete(root);return root;
 }
 static void validateComplete(JSONObject root)throws JSONException{LibrarySchema.validate(root);completeBodies(root,0);}
 private static void completeBodies(Object value,int depth)throws JSONException{
  if(depth>64)throw new JSONException("BACKUP_NESTING_LIMIT");
  if(value instanceof JSONObject){JSONObject object=(JSONObject)value;
   if(object.has("chapters")){JSONArray chapters=object.getJSONArray("chapters");for(int i=0;i<chapters.length();i++)if(!(chapters.getJSONObject(i).opt("text") instanceof String))throw new JSONException("BACKUP_BODY_MISSING");}
   Iterator<String> keys=object.keys();while(keys.hasNext())completeBodies(object.get(keys.next()),depth+1);
  }else if(value instanceof JSONArray){JSONArray rows=(JSONArray)value;for(int i=0;i<rows.length();i++)completeBodies(rows.get(i),depth+1);}
 }
 static Counts preview(JSONObject root)throws JSONException{
  validateComplete(root);JSONArray books=root.getJSONArray("books");long chapters=0,characters=0;
  for(int i=0;i<books.length();i++){JSONObject book=books.getJSONObject(i);JSONArray rows=book.getJSONArray("chapters");chapters+=rows.length();for(int j=0;j<rows.length();j++){String text=rows.getJSONObject(j).getString("text");characters+=text.codePointCount(0,text.length());}JSONObject draft=book.optJSONObject("draft");if(draft!=null){String text=draft.optString("text");characters+=text.codePointCount(0,text.length());}}
  JSONArray deleted=root.optJSONArray("deletedBooks");return new Counts(books.length(),chapters,characters,deleted==null?0:deleted.length());
 }
 static final class Counts {
  final int books,deletedBooks;final long chapters,characters;
  Counts(int books,long chapters,long characters,int deletedBooks){this.books=books;this.chapters=chapters;this.characters=characters;this.deletedBooks=deletedBooks;}
 }
}
