package cn.moye.app;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import java.util.*;

/** SQLite source of truth for immutable chapter bodies and branch references. */
final class ChapterRepository {
 private final MoyeDatabase helper;
 ChapterRepository(MoyeDatabase helper){this.helper=helper;}

 void ensureBook(String bookId,String currentBranchId,String canonicalBranchId,long now){
  StorageModels.requireId(bookId,"bookId");StorageModels.requireId(currentBranchId,"currentBranchId");StorageModels.requireId(canonicalBranchId,"canonicalBranchId");
  SQLiteDatabase db=helper.getWritableDatabase();ContentValues v=new ContentValues();v.put("book_id",bookId);v.put("current_branch_id",currentBranchId);v.put("canonical_branch_id",canonicalBranchId);v.put("created_at",now);v.put("updated_at",now);
  db.insertWithOnConflict("books_storage",null,v,SQLiteDatabase.CONFLICT_IGNORE);
 }

 void ensureBranch(String bookId,String branchId,String name,String status,long now){
  SQLiteDatabase db=helper.getWritableDatabase();ContentValues v=new ContentValues();v.put("branch_id",branchId);v.put("book_id",bookId);v.put("name",name);v.put("status",status);v.put("created_at",now);v.put("updated_at",now);
  db.insertWithOnConflict("branches",null,v,SQLiteDatabase.CONFLICT_IGNORE);
 }

 void ensureChapter(String bookId,String chapterId,int initialOrdinal,String initialTitle,long now){
  SQLiteDatabase db=helper.getWritableDatabase();ContentValues v=new ContentValues();v.put("chapter_id",chapterId);v.put("book_id",bookId);v.put("initial_ordinal",initialOrdinal);v.put("initial_title",initialTitle);v.put("created_at",now);
  db.insertWithOnConflict("chapters",null,v,SQLiteDatabase.CONFLICT_IGNORE);
 }

 String createRevision(String chapterId,String content,String sourceKind,String sourceRevisionId,long now){
  StorageModels.requireId(chapterId,"chapterId");if(content==null)throw new IllegalArgumentException("content不能为空");
  String revisionId=StorageModels.id();ContentValues v=revisionValues(revisionId,chapterId,content,sourceKind,sourceRevisionId,now);
  if(helper.getWritableDatabase().insertOrThrow("revisions",null,v)<0)throw new IllegalStateException("revision写入失败");return revisionId;
 }

 String createRevisionAndAttach(String branchId,String chapterId,String content,String sourceKind,String sourceRevisionId,int ordinal,String title,String instruction,String metadataJson,long now){
  SQLiteDatabase db=helper.getWritableDatabase();db.beginTransaction();try{
   requireActiveBranch(db,branchId);requireChapter(db,chapterId);if(sourceRevisionId!=null&&!sourceRevisionId.isEmpty())requireRevisionChapter(db,sourceRevisionId,chapterId);
   String revisionId=StorageModels.id();db.insertOrThrow("revisions",null,revisionValues(revisionId,chapterId,content,sourceKind,emptyToNull(sourceRevisionId),now));
   attach(db,branchId,chapterId,revisionId,ordinal,title,instruction,metadataJson,now);db.setTransactionSuccessful();return revisionId;
  }finally{db.endTransaction();}
 }

 void attachExisting(String branchId,String chapterId,String revisionId,int ordinal,String title,String instruction,String metadataJson,long now){
  SQLiteDatabase db=helper.getWritableDatabase();db.beginTransaction();try{requireActiveBranch(db,branchId);requireRevisionChapter(db,revisionId,chapterId);attach(db,branchId,chapterId,revisionId,ordinal,title,instruction,metadataJson,now);db.setTransactionSuccessful();}finally{db.endTransaction();}
 }

 private void attach(SQLiteDatabase db,String branchId,String chapterId,String revisionId,int ordinal,String title,String instruction,String metadataJson,long now){
  ContentValues v=new ContentValues();v.put("branch_id",branchId);v.put("chapter_id",chapterId);v.put("revision_id",revisionId);v.put("ordinal",ordinal);v.put("title",title);v.put("instruction",instruction==null?"":instruction);v.put("metadata_json",metadataJson==null?"{}":metadataJson);v.put("attached_at",now);
  db.insertWithOnConflict("branch_refs",null,v,SQLiteDatabase.CONFLICT_REPLACE);
 }

 void updateMetadata(String branchId,String chapterId,int ordinal,String title,String instruction,String metadataJson,long now){
  SQLiteDatabase db=helper.getWritableDatabase();ContentValues v=new ContentValues();v.put("ordinal",ordinal);v.put("title",title);v.put("instruction",instruction==null?"":instruction);v.put("metadata_json",metadataJson==null?"{}":metadataJson);v.put("attached_at",now);
  if(db.update("branch_refs",v,"branch_id=? AND chapter_id=?",new String[]{branchId,chapterId})!=1)throw new IllegalArgumentException("章节引用不存在");
 }

 StorageModels.RevisionRecord loadRevision(String revisionId,boolean verifyHash){
  SQLiteDatabase db=helper.getReadableDatabase();try(Cursor c=db.query("revisions",new String[]{"revision_id","chapter_id","content","content_hash","created_at","source_kind","source_revision_id"},"revision_id=?",new String[]{revisionId},null,null,null)){
   if(!c.moveToFirst())throw new IllegalArgumentException("Revision不存在");StorageModels.RevisionRecord r=new StorageModels.RevisionRecord(c.getString(0),c.getString(1),c.getString(2),c.getString(3),c.getLong(4),c.getString(5),c.isNull(6)?null:c.getString(6));if(verifyHash&&!r.hashValid())throw new IllegalStateException("Revision内容哈希不匹配："+revisionId);return r;
  }
 }

 StorageModels.RevisionRecord loadCurrent(String bookId,String chapterId,boolean verifyHash){
  SQLiteDatabase db=helper.getReadableDatabase();String sql="SELECT r.revision_id,r.chapter_id,r.content,r.content_hash,r.created_at,r.source_kind,r.source_revision_id FROM books_storage b JOIN branch_refs x ON x.branch_id=b.current_branch_id JOIN revisions r ON r.revision_id=x.revision_id WHERE b.book_id=? AND x.chapter_id=?";
  try(Cursor c=db.rawQuery(sql,new String[]{bookId,chapterId})){if(!c.moveToFirst())throw new IllegalArgumentException("当前分支没有此章节");StorageModels.RevisionRecord r=new StorageModels.RevisionRecord(c.getString(0),c.getString(1),c.getString(2),c.getString(3),c.getLong(4),c.getString(5),c.isNull(6)?null:c.getString(6));if(verifyHash&&!r.hashValid())throw new IllegalStateException("Revision内容哈希不匹配："+r.revisionId);return r;}
 }

 List<StorageModels.ChapterMeta> listCurrentChapterMeta(String bookId){
  SQLiteDatabase db=helper.getReadableDatabase();String sql="SELECT x.chapter_id,x.revision_id,x.ordinal,x.title,x.instruction,x.metadata_json FROM books_storage b JOIN branch_refs x ON x.branch_id=b.current_branch_id JOIN chapters c ON c.chapter_id=x.chapter_id WHERE b.book_id=? AND c.deleted_at IS NULL ORDER BY x.ordinal";List<StorageModels.ChapterMeta> out=new ArrayList<>();
  try(Cursor c=db.rawQuery(sql,new String[]{bookId})){while(c.moveToNext())out.add(new StorageModels.ChapterMeta(c.getString(0),c.getString(1),c.getInt(2),c.getString(3),c.getString(4),c.getString(5)));}return out;
 }

 void createBranch(String bookId,String sourceBranchId,String newBranchId,String name,long now){
  SQLiteDatabase db=helper.getWritableDatabase();db.beginTransaction();try{
   requireActiveBranch(db,bookId,sourceBranchId);ContentValues b=new ContentValues();b.put("branch_id",newBranchId);b.put("book_id",bookId);b.put("name",name);b.put("status","ACTIVE");b.put("created_at",now);b.put("updated_at",now);db.insertOrThrow("branches",null,b);
   db.execSQL("INSERT INTO branch_refs(branch_id,chapter_id,revision_id,ordinal,title,instruction,metadata_json,attached_at) SELECT ?,chapter_id,revision_id,ordinal,title,instruction,metadata_json,? FROM branch_refs WHERE branch_id=?",new Object[]{newBranchId,now,sourceBranchId});db.setTransactionSuccessful();
  }finally{db.endTransaction();}
 }

 void switchBranch(String bookId,String branchId,long now){
  SQLiteDatabase db=helper.getWritableDatabase();requireActiveBranch(db,bookId,branchId);ContentValues v=new ContentValues();v.put("current_branch_id",branchId);v.put("updated_at",now);if(db.update("books_storage",v,"book_id=?",new String[]{bookId})!=1)throw new IllegalArgumentException("作品不存在");
 }

 void promoteCanonical(String bookId,String branchId,long now){
  SQLiteDatabase db=helper.getWritableDatabase();requireActiveBranch(db,bookId,branchId);ContentValues v=new ContentValues();v.put("canonical_branch_id",branchId);v.put("updated_at",now);if(db.update("books_storage",v,"book_id=?",new String[]{bookId})!=1)throw new IllegalArgumentException("作品不存在");
 }

 void pruneBranch(String bookId,String branchId,long now){setBranchStatus(bookId,branchId,"PRUNED",now,true);}
 void restoreBranch(String bookId,String branchId,long now){setBranchStatus(bookId,branchId,"ACTIVE",now,false);}

 private void setBranchStatus(String bookId,String branchId,String status,long now,boolean rejectProtected){
  SQLiteDatabase db=helper.getWritableDatabase();if(rejectProtected){try(Cursor c=db.query("books_storage",new String[]{"current_branch_id","canonical_branch_id"},"book_id=?",new String[]{bookId},null,null,null)){if(!c.moveToFirst())throw new IllegalArgumentException("作品不存在");if(branchId.equals(c.getString(0))||branchId.equals(c.getString(1)))throw new IllegalStateException("当前分支或正史分支不能剪枝");}}
  ContentValues v=new ContentValues();v.put("status",status);v.put("updated_at",now);if(status.equals("PRUNED"))v.put("pruned_at",now);else v.putNull("pruned_at");if(db.update("branches",v,"book_id=? AND branch_id=? AND status<>?",new String[]{bookId,branchId,status})!=1)throw new IllegalArgumentException("分支不存在或状态未变化");
 }

 String createCheckpoint(String bookId,String branchId,String reason,String metadataJson,long now){
  SQLiteDatabase db=helper.getWritableDatabase();String id=StorageModels.id();db.beginTransaction();try{requireActiveBranch(db,branchId);ContentValues v=new ContentValues();v.put("checkpoint_id",id);v.put("book_id",bookId);v.put("branch_id",branchId);v.put("reason",reason);v.put("metadata_json",metadataJson==null?"{}":metadataJson);v.put("created_at",now);db.insertOrThrow("checkpoints",null,v);db.execSQL("INSERT INTO checkpoint_refs(checkpoint_id,chapter_id,revision_id,ordinal,title,instruction,metadata_json) SELECT ?,chapter_id,revision_id,ordinal,title,instruction,metadata_json FROM branch_refs WHERE branch_id=?",new Object[]{id,branchId});db.setTransactionSuccessful();return id;}finally{db.endTransaction();}
 }

 void removeChapterReference(String branchId,String chapterId,String reason,long now){
  SQLiteDatabase db=helper.getWritableDatabase();db.beginTransaction();try{String revisionId=scalar(db,"SELECT revision_id FROM branch_refs WHERE branch_id=? AND chapter_id=?",new String[]{branchId,chapterId});if(revisionId==null)throw new IllegalArgumentException("章节引用不存在");db.delete("branch_refs","branch_id=? AND chapter_id=?",new String[]{branchId,chapterId});enqueueIfUnreferenced(db,revisionId,reason,now);db.setTransactionSuccessful();}finally{db.endTransaction();}
 }

 boolean isRevisionReferenced(String revisionId){return isRevisionReferenced(helper.getReadableDatabase(),revisionId);}
 private boolean isRevisionReferenced(SQLiteDatabase db,String revisionId){
  for(String sql:new String[]{"SELECT 1 FROM branch_refs WHERE revision_id=? LIMIT 1","SELECT 1 FROM checkpoint_refs WHERE revision_id=? LIMIT 1","SELECT 1 FROM revision_external_refs WHERE revision_id=? LIMIT 1","SELECT 1 FROM revisions WHERE source_revision_id=? LIMIT 1"})if(exists(db,sql,new String[]{revisionId}))return true;return false;
 }

 int collectUnreferenced(String reason,long now){
  SQLiteDatabase db=helper.getWritableDatabase();db.beginTransaction();try{long before=count(db,"gc_candidates");db.execSQL("INSERT OR IGNORE INTO gc_candidates(revision_id,discovered_at,reason) SELECT r.revision_id,?,? FROM revisions r WHERE NOT EXISTS(SELECT 1 FROM branch_refs b WHERE b.revision_id=r.revision_id) AND NOT EXISTS(SELECT 1 FROM checkpoint_refs c WHERE c.revision_id=r.revision_id) AND NOT EXISTS(SELECT 1 FROM revision_external_refs e WHERE e.revision_id=r.revision_id) AND NOT EXISTS(SELECT 1 FROM revisions child WHERE child.source_revision_id=r.revision_id)",new Object[]{now,reason});long added=count(db,"gc_candidates")-before;db.setTransactionSuccessful();return (int)Math.min(Integer.MAX_VALUE,Math.max(0,added));}finally{db.endTransaction();}
 }

 int purgeUnreferenced(){
  SQLiteDatabase db=helper.getWritableDatabase();db.beginTransaction();int removed=0;try{List<String> ids=new ArrayList<>();try(Cursor c=db.query("gc_candidates",new String[]{"revision_id"},null,null,null,null,"discovered_at")){while(c.moveToNext())ids.add(c.getString(0));}for(String id:ids){if(isRevisionReferenced(db,id)){db.delete("gc_candidates","revision_id=?",new String[]{id});continue;}StorageModels.RevisionRecord r=loadRevision(id,true);if(!r.hashValid())throw new IllegalStateException("Revision内容哈希不匹配："+id);removed+=db.delete("revisions","revision_id=?",new String[]{id});}db.setTransactionSuccessful();return removed;}finally{db.endTransaction();}
 }

 Map<String,Long> stats(){Map<String,Long> out=new LinkedHashMap<>();SQLiteDatabase db=helper.getReadableDatabase();for(String table:new String[]{"books_storage","chapters","revisions","branches","branch_refs","checkpoints","request_runs","gc_candidates"}){try(Cursor c=db.rawQuery("SELECT COUNT(*) FROM "+table,null)){c.moveToFirst();out.put(table,c.getLong(0));}}try(Cursor c=db.rawQuery("SELECT COALESCE(SUM(length(CAST(r.content AS BLOB))),0) FROM gc_candidates g JOIN revisions r ON r.revision_id=g.revision_id",null)){c.moveToFirst();out.put("gc_candidate_bytes",c.getLong(0));}out.put("database_bytes",new java.io.File(db.getPath()).length()+new java.io.File(db.getPath()+"-wal").length()+new java.io.File(db.getPath()+"-shm").length());return out;}

 private void enqueueIfUnreferenced(SQLiteDatabase db,String revisionId,String reason,long now){if(!isRevisionReferenced(db,revisionId)){ContentValues v=new ContentValues();v.put("revision_id",revisionId);v.put("discovered_at",now);v.put("reason",reason);db.insertWithOnConflict("gc_candidates",null,v,SQLiteDatabase.CONFLICT_IGNORE);}}
 private ContentValues revisionValues(String revisionId,String chapterId,String content,String sourceKind,String sourceRevisionId,long now){ContentValues v=new ContentValues();v.put("revision_id",revisionId);v.put("chapter_id",chapterId);v.put("content",content);v.put("content_hash",StorageModels.sha256(content));v.put("created_at",now);v.put("source_kind",sourceKind);if(sourceRevisionId==null)v.putNull("source_revision_id");else v.put("source_revision_id",sourceRevisionId);return v;}
 private static String emptyToNull(String value){return value==null||value.isEmpty()?null:value;}
 private static boolean exists(SQLiteDatabase db,String sql,String[] args){try(Cursor c=db.rawQuery(sql,args)){return c.moveToFirst();}}
 private static String scalar(SQLiteDatabase db,String sql,String[] args){try(Cursor c=db.rawQuery(sql,args)){return c.moveToFirst()?c.getString(0):null;}}
 private static long count(SQLiteDatabase db,String table){try(Cursor c=db.rawQuery("SELECT COUNT(*) FROM "+table,null)){c.moveToFirst();return c.getLong(0);}}
 private static void requireChapter(SQLiteDatabase db,String id){if(!exists(db,"SELECT 1 FROM chapters WHERE chapter_id=? AND deleted_at IS NULL",new String[]{id}))throw new IllegalArgumentException("章节不存在");}
 private static void requireActiveBranch(SQLiteDatabase db,String id){if(!exists(db,"SELECT 1 FROM branches WHERE branch_id=? AND status='ACTIVE'",new String[]{id}))throw new IllegalArgumentException("活动分支不存在");}
 private static void requireActiveBranch(SQLiteDatabase db,String bookId,String id){if(!exists(db,"SELECT 1 FROM branches WHERE book_id=? AND branch_id=? AND status='ACTIVE'",new String[]{bookId,id}))throw new IllegalArgumentException("作品的活动分支不存在");}
 private static void requireRevisionChapter(SQLiteDatabase db,String revisionId,String chapterId){if(!exists(db,"SELECT 1 FROM revisions WHERE revision_id=? AND chapter_id=?",new String[]{revisionId,chapterId}))throw new IllegalArgumentException("Revision与章节不匹配");}
}
