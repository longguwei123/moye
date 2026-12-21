package cn.moye.app;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import org.json.*;

/** Last-resort files remain visible even if the result database cannot be opened. */
final class EmergencyResults {
 static File[] files(File directory){File[] list=directory.listFiles((dir,name)->name.startsWith("generation-emergency-")&&name.endsWith(".json"));if(list==null)return new File[0];Arrays.sort(list,(a,b)->Long.compare(b.lastModified(),a.lastModified()));return list;}
 static JSONObject read(File file)throws Exception{if(file.length()>32L*1024*1024)throw new IOException("应急副本超过读取上限");JSONObject record=new JSONObject(new String(Files.readAllBytes(file.toPath()),StandardCharsets.UTF_8));String content=record.getString("content");if(content.length()>GenerationResultData.MAX_CONTENT||!StorageModels.sha256(content).equals(record.getString("sha256")))throw new IOException("应急副本内容校验失败");return record;}
 static void pruneMissingBooks(File directory,JSONObject root){Set<String> ids=new HashSet<>();JSONArray books=root.optJSONArray("books"),trash=root.optJSONArray("deletedBooks");if(books!=null)for(int i=0;i<books.length();i++)ids.add(books.optJSONObject(i).optString("id"));if(trash!=null)for(int i=0;i<trash.length();i++)ids.add(trash.optJSONObject(i).optJSONObject("book").optString("id"));for(File file:files(directory))try{JSONObject record=read(file);String id=record.optString("bookId");if(!id.isEmpty()&&!ids.contains(id))Files.delete(file.toPath());}catch(Exception ignored){/* Damaged files remain available for manual recovery. */}}
 private EmergencyResults(){}
}
