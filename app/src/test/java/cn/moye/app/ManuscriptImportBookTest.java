package cn.moye.app;

import org.json.*;
import org.junit.Test;
import java.nio.charset.StandardCharsets;
import static org.junit.Assert.*;

public class ManuscriptImportBookTest {
 @Test public void eachImportUsesFreshBookChapterAndBranchIdentities()throws Exception{
  ManuscriptImport.Result source=ManuscriptImport.parse(ManuscriptImport.decode("第一章\n正文\r\n第二章\n".getBytes(StandardCharsets.UTF_8),ManuscriptImport.Encoding.AUTO),true);
  JSONObject one=ManuscriptImportUi.book(source,"旧稿一","old.txt",StoryHistory.id(),StoryHistory.now(),"前言","正文"),two=ManuscriptImportUi.book(source,"旧稿二","old.txt",StoryHistory.id(),StoryHistory.now(),"前言","正文");
  assertNotEquals(one.getString("id"),two.getString("id"));assertNotEquals(one.getString("branchId"),two.getString("branchId"));assertNotEquals(one.getJSONArray("chapters").getJSONObject(0).getString("id"),two.getJSONArray("chapters").getJSONObject(0).getString("id"));
  assertEquals(2,one.getJSONArray("chapters").length());assertEquals("",one.getJSONArray("chapters").getJSONObject(1).getString("text"));assertEquals("正文\r\n",one.getJSONArray("chapters").getJSONObject(0).getString("text"));
  LibrarySchema.validate(new JSONObject().put("schema",1).put("books",new JSONArray().put(one).put(two)));assertFalse(one.has("draft"));
 }
 @Test public void sourceMetadataAndChapterBodiesReconstructOriginalDecodedManuscript()throws Exception{
  String original="\r\n　第一章　归来\r\n  保留正文🙂\n\t\n第二章\n尾声  ";ManuscriptImport.Result parsed=ManuscriptImport.parse(ManuscriptImport.decode(original.getBytes(StandardCharsets.UTF_8),ManuscriptImport.Encoding.AUTO),true);
  JSONObject imported=ManuscriptImportUi.book(parsed,"故事","source.md",StoryHistory.id(),StoryHistory.now(),"前言","正文");StringBuilder restored=new StringBuilder(imported.getJSONObject("manuscriptImport").getString("prefix"));JSONArray chapters=imported.getJSONArray("chapters");for(int i=0;i<chapters.length();i++)restored.append(chapters.getJSONObject(i).getString("importSourceHeading")).append(chapters.getJSONObject(i).getString("text"));
  assertEquals(original,restored.toString());assertEquals(parsed.decoded.sourceHash,imported.getJSONObject("manuscriptImport").getString("sourceHash"));assertEquals(2,chapters.length());assertEquals("第一章　归来",chapters.getJSONObject(0).getString("title"));
 }
 @Test public void importingCreatesANewLibraryWithoutChangingExistingBook()throws Exception{
  JSONObject old=new JSONObject().put("id","existing").put("title","原作品").put("chapters",new JSONArray().put(new JSONObject().put("title","原章").put("text","原正文"))),library=new JSONObject().put("schema",1).put("books",new JSONArray().put(old));String before=library.toString();
  ManuscriptImport.Result source=ManuscriptImport.parse(ManuscriptImport.decode("导入正文".getBytes(StandardCharsets.UTF_8),ManuscriptImport.Encoding.AUTO),false);JSONObject imported=ManuscriptImportUi.book(source,"导入书","new.txt",StoryHistory.id(),StoryHistory.now(),"前言","正文");
  JSONObject committed=LibraryTransaction.commit(library,candidate->candidate.getJSONArray("books").put(imported),candidate->assertEquals(2,candidate.getJSONArray("books").length()));
  assertEquals(before,library.toString());assertEquals(old.toString(),committed.getJSONArray("books").getJSONObject(0).toString());assertEquals(2,committed.getJSONArray("books").length());
 }
 @Test public void rejectedImportPersistenceLeavesOriginalLibraryUntouched()throws Exception{
  JSONObject library=new JSONObject().put("schema",1).put("books",new JSONArray());String before=library.toString();ManuscriptImport.Result source=ManuscriptImport.parse(ManuscriptImport.decode("导入正文".getBytes(StandardCharsets.UTF_8),ManuscriptImport.Encoding.AUTO),false);JSONObject imported=ManuscriptImportUi.book(source,"导入书","new.txt",StoryHistory.id(),StoryHistory.now(),"前言","正文");
  try{LibraryTransaction.commit(library,candidate->candidate.getJSONArray("books").put(imported),candidate->{throw new java.io.IOException("simulated write failure");});fail();}catch(java.io.IOException expected){}assertEquals(before,library.toString());
 }
}
