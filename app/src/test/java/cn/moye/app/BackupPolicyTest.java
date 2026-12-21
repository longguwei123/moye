package cn.moye.app;

import org.json.*;
import org.junit.Test;
import java.nio.charset.StandardCharsets;
import static org.junit.Assert.*;

public class BackupPolicyTest {
 private JSONObject library()throws Exception{return new JSONObject().put("schema",1).put("books",new JSONArray().put(book()));}
 private JSONObject book()throws Exception{return new JSONObject().put("id","book1").put("title","长篇试稿").put("chapters",new JSONArray().put(new JSONObject().put("id","c1").put("title","第一章").put("text","夜雨🌧落在山门。")));}
 private void rejects(String raw)throws Exception{try{BackupPolicy.decode(raw);fail("Corrupt or incomplete backup accepted");}catch(JSONException expected){assertNotNull(expected.getMessage());}}
 @Test public void noScheduleUntilAuthorEnabledAndSelectedDirectory(){assertFalse(BackupPolicy.due(false,true,100,0,0));assertFalse(BackupPolicy.due(true,false,100,0,0));assertTrue(BackupPolicy.due(true,true,100,0,0));}
 @Test public void successfulBackupWaitsFullDay(){long success=100000;assertFalse(BackupPolicy.due(true,true,success+BackupPolicy.INTERVAL_MS-1,success,success));assertTrue(BackupPolicy.due(true,true,success+BackupPolicy.INTERVAL_MS,success,success));}
 @Test public void failedAttemptHasThirtyMinuteBackoff(){long attempt=100000;assertFalse(BackupPolicy.due(true,true,attempt+BackupPolicy.RETRY_MS-1,0,attempt));assertTrue(BackupPolicy.due(true,true,attempt+BackupPolicy.RETRY_MS,0,attempt));}
 @Test public void backwardClockDoesNotCauseRetryBurst(){assertFalse(BackupPolicy.due(true,true,20,100,100));assertFalse(BackupPolicy.due(true,true,20,100,0));}
 @Test public void failedVerificationKeepsPreviousSuccess(){assertEquals(120,BackupPolicy.successAfterAttempt(120,240,false));assertEquals(240,BackupPolicy.successAfterAttempt(120,240,true));}
 @Test public void digestUsesUtf8AndKnownSha256(){assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",BackupPolicy.sha256(new byte[0]));assertNotEquals(BackupPolicy.sha256("雨".getBytes(StandardCharsets.UTF_8)),BackupPolicy.sha256("雪".getBytes(StandardCharsets.UTF_8)));}
 @Test public void completeSnapshotRoundTripsWithUnicodeAndHistoryFields()throws Exception{JSONObject source=library();source.put("futureResultPayload",new JSONArray().put("完整候选\n\"下一章\""));String before=source.toString(),encoded=BackupPolicy.encode(source,1234);JSONObject decoded=BackupPolicy.decode(encoded);assertEquals(before,source.toString());assertEquals("完整候选\n\"下一章\"",decoded.getJSONArray("futureResultPayload").getString(0));assertEquals("夜雨🌧落在山门。",decoded.getJSONArray("books").getJSONObject(0).getJSONArray("chapters").getJSONObject(0).getString("text"));}
 @Test public void legacyJsonRemainsSupported()throws Exception{assertEquals(1,BackupPolicy.decode(library().toString()).getJSONArray("books").length());}
 @Test public void modifiedPayloadFailsBeforeLibraryImport()throws Exception{JSONObject encoded=new JSONObject(BackupPolicy.encode(library(),1234));encoded.put("payload",encoded.getString("payload").replace("夜雨","晴天"));rejects(encoded.toString());}
 @Test public void modifiedDigestFails()throws Exception{JSONObject encoded=new JSONObject(BackupPolicy.encode(library(),1234));encoded.put("sha256",new String(new char[64]).replace('\0','0'));rejects(encoded.toString());}
 @Test public void unsupportedEnvelopeNeverFallsBackToLegacy()throws Exception{JSONObject encoded=new JSONObject(BackupPolicy.encode(library(),1234));encoded.put("version",2);rejects(encoded.toString());encoded.put("version","1");rejects(encoded.toString());}
 @Test public void truncatedFileCannotBeImported()throws Exception{String encoded=BackupPolicy.encode(library(),1234);rejects(encoded.substring(0,encoded.length()/2));}
 @Test public void revisionPointerWithoutBodyIsNotRecoverableBackup()throws Exception{JSONObject root=library();JSONObject chapter=root.getJSONArray("books").getJSONObject(0).getJSONArray("chapters").getJSONObject(0);chapter.remove("text");chapter.put("revisionId","r1");rejects(root.toString());}
 @Test public void recycledBooksMustAlsoContainBodies()throws Exception{JSONObject root=library(),deleted=book();deleted.getJSONArray("chapters").getJSONObject(0).remove("text");deleted.getJSONArray("chapters").getJSONObject(0).put("revisionId","r1");root.put("deletedBooks",new JSONArray().put(new JSONObject().put("deletedAt","2026-09-19").put("book",deleted)));rejects(root.toString());}
 @Test public void emptyLibraryIsValidAndScalePreviewCountsCodePoints()throws Exception{JSONObject empty=new JSONObject().put("schema",1).put("books",new JSONArray());assertEquals(0,BackupPolicy.preview(BackupPolicy.decode(BackupPolicy.encode(empty,1234))).books);BackupPolicy.Counts counts=BackupPolicy.preview(library());assertEquals(1,counts.books);assertEquals(1,counts.chapters);assertEquals(8,counts.characters);assertEquals(0,counts.deletedBooks);}
 @Test public void validHashDoesNotExcuseInvalidLibrary()throws Exception{String payload=new JSONObject().put("schema",99).put("books",new JSONArray()).toString();JSONObject encoded=new JSONObject().put("format",BackupPolicy.FORMAT).put("version",1).put("payload",payload).put("sha256",BackupPolicy.sha256(payload.getBytes(StandardCharsets.UTF_8)));rejects(encoded.toString());}
}
