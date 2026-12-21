package cn.moye.app;

import android.content.Context;
import android.database.sqlite.*;

final class MoyeDatabase extends SQLiteOpenHelper {
 static final String NAME="moye.db";
 static final int VERSION=2;

 MoyeDatabase(Context context){this(context,NAME);}
 MoyeDatabase(Context context,String name){super(context,name,null,VERSION);setWriteAheadLoggingEnabled(true);}

 @Override public void onConfigure(SQLiteDatabase db){super.onConfigure(db);db.setForeignKeyConstraintsEnabled(true);db.execSQL("PRAGMA synchronous=FULL");}

 @Override public void onCreate(SQLiteDatabase db){
  db.execSQL("CREATE TABLE books_storage (book_id TEXT PRIMARY KEY,current_branch_id TEXT NOT NULL,canonical_branch_id TEXT NOT NULL,created_at INTEGER NOT NULL,updated_at INTEGER NOT NULL)");
  db.execSQL("CREATE TABLE branches (branch_id TEXT PRIMARY KEY,book_id TEXT NOT NULL REFERENCES books_storage(book_id) ON DELETE RESTRICT,name TEXT NOT NULL,status TEXT NOT NULL CHECK(status IN ('ACTIVE','PRUNED','DELETED')),created_at INTEGER NOT NULL,updated_at INTEGER NOT NULL,pruned_at INTEGER,deleted_at INTEGER)");
  db.execSQL("CREATE INDEX idx_branches_book_status ON branches(book_id,status)");
  db.execSQL("CREATE TABLE chapters (chapter_id TEXT PRIMARY KEY,book_id TEXT NOT NULL REFERENCES books_storage(book_id) ON DELETE RESTRICT,initial_ordinal INTEGER NOT NULL CHECK(initial_ordinal>=0),initial_title TEXT NOT NULL,created_at INTEGER NOT NULL,deleted_at INTEGER)");
  db.execSQL("CREATE INDEX idx_chapters_book_identity ON chapters(book_id,deleted_at,initial_ordinal)");
  db.execSQL("CREATE TABLE revisions (revision_id TEXT PRIMARY KEY,chapter_id TEXT NOT NULL REFERENCES chapters(chapter_id) ON DELETE RESTRICT,content TEXT NOT NULL,content_hash TEXT NOT NULL CHECK(length(content_hash)=64),created_at INTEGER NOT NULL,source_kind TEXT NOT NULL CHECK(source_kind IN ('MIGRATION','EDIT','CONFIRM','RESTORE')),source_revision_id TEXT REFERENCES revisions(revision_id) ON DELETE RESTRICT)");
  db.execSQL("CREATE INDEX idx_revisions_chapter_created ON revisions(chapter_id,created_at)");
  db.execSQL("CREATE INDEX idx_revisions_chapter_id ON revisions(chapter_id,revision_id)");
  db.execSQL("CREATE INDEX idx_revisions_hash ON revisions(content_hash)");
  db.execSQL("CREATE TRIGGER revisions_no_update BEFORE UPDATE ON revisions BEGIN SELECT RAISE(ABORT,'REVISION_IMMUTABLE'); END");
  db.execSQL("CREATE TRIGGER revisions_source_same_chapter_insert BEFORE INSERT ON revisions WHEN NEW.source_revision_id IS NOT NULL AND (SELECT chapter_id FROM revisions WHERE revision_id=NEW.source_revision_id)<>NEW.chapter_id BEGIN SELECT RAISE(ABORT,'SOURCE_REVISION_CHAPTER_MISMATCH'); END");
  db.execSQL("CREATE TABLE branch_refs (branch_id TEXT NOT NULL REFERENCES branches(branch_id) ON DELETE RESTRICT,chapter_id TEXT NOT NULL REFERENCES chapters(chapter_id) ON DELETE RESTRICT,revision_id TEXT NOT NULL REFERENCES revisions(revision_id) ON DELETE RESTRICT,ordinal INTEGER NOT NULL CHECK(ordinal>=0),title TEXT NOT NULL,instruction TEXT NOT NULL DEFAULT '',metadata_json TEXT NOT NULL DEFAULT '{}',attached_at INTEGER NOT NULL,PRIMARY KEY(branch_id,chapter_id),UNIQUE(branch_id,ordinal))");
  db.execSQL("CREATE INDEX idx_branch_refs_revision ON branch_refs(revision_id)");
  db.execSQL("CREATE INDEX idx_branch_refs_branch_chapter ON branch_refs(branch_id,chapter_id)");
  db.execSQL("CREATE TRIGGER branch_refs_same_chapter_insert BEFORE INSERT ON branch_refs WHEN (SELECT chapter_id FROM revisions WHERE revision_id=NEW.revision_id)<>NEW.chapter_id BEGIN SELECT RAISE(ABORT,'REVISION_CHAPTER_MISMATCH'); END");
  db.execSQL("CREATE TRIGGER branch_refs_same_chapter_update BEFORE UPDATE OF revision_id,chapter_id ON branch_refs WHEN (SELECT chapter_id FROM revisions WHERE revision_id=NEW.revision_id)<>NEW.chapter_id BEGIN SELECT RAISE(ABORT,'REVISION_CHAPTER_MISMATCH'); END");
  db.execSQL("CREATE TRIGGER branch_refs_same_book_insert BEFORE INSERT ON branch_refs WHEN (SELECT book_id FROM branches WHERE branch_id=NEW.branch_id)<>(SELECT book_id FROM chapters WHERE chapter_id=NEW.chapter_id) BEGIN SELECT RAISE(ABORT,'BRANCH_CHAPTER_BOOK_MISMATCH'); END");
  db.execSQL("CREATE TRIGGER branch_refs_same_book_update BEFORE UPDATE OF branch_id,chapter_id ON branch_refs WHEN (SELECT book_id FROM branches WHERE branch_id=NEW.branch_id)<>(SELECT book_id FROM chapters WHERE chapter_id=NEW.chapter_id) BEGIN SELECT RAISE(ABORT,'BRANCH_CHAPTER_BOOK_MISMATCH'); END");
  db.execSQL("CREATE TABLE checkpoints (checkpoint_id TEXT PRIMARY KEY,book_id TEXT NOT NULL REFERENCES books_storage(book_id) ON DELETE RESTRICT,branch_id TEXT REFERENCES branches(branch_id) ON DELETE RESTRICT,reason TEXT NOT NULL,metadata_json TEXT NOT NULL DEFAULT '{}',created_at INTEGER NOT NULL,deleted_at INTEGER)");
  db.execSQL("CREATE TABLE checkpoint_refs (checkpoint_id TEXT NOT NULL REFERENCES checkpoints(checkpoint_id) ON DELETE RESTRICT,chapter_id TEXT NOT NULL REFERENCES chapters(chapter_id) ON DELETE RESTRICT,revision_id TEXT NOT NULL REFERENCES revisions(revision_id) ON DELETE RESTRICT,ordinal INTEGER NOT NULL CHECK(ordinal>=0),title TEXT NOT NULL,instruction TEXT NOT NULL DEFAULT '',metadata_json TEXT NOT NULL DEFAULT '{}',PRIMARY KEY(checkpoint_id,chapter_id))");
  db.execSQL("CREATE INDEX idx_checkpoint_refs_revision ON checkpoint_refs(revision_id)");
  db.execSQL("CREATE TRIGGER checkpoint_refs_same_chapter_insert BEFORE INSERT ON checkpoint_refs WHEN (SELECT chapter_id FROM revisions WHERE revision_id=NEW.revision_id)<>NEW.chapter_id BEGIN SELECT RAISE(ABORT,'REVISION_CHAPTER_MISMATCH'); END");
  db.execSQL("CREATE TRIGGER checkpoint_refs_same_chapter_update BEFORE UPDATE OF revision_id,chapter_id ON checkpoint_refs WHEN (SELECT chapter_id FROM revisions WHERE revision_id=NEW.revision_id)<>NEW.chapter_id BEGIN SELECT RAISE(ABORT,'REVISION_CHAPTER_MISMATCH'); END");
  db.execSQL("CREATE TRIGGER checkpoint_refs_same_book_insert BEFORE INSERT ON checkpoint_refs WHEN (SELECT book_id FROM checkpoints WHERE checkpoint_id=NEW.checkpoint_id)<>(SELECT book_id FROM chapters WHERE chapter_id=NEW.chapter_id) BEGIN SELECT RAISE(ABORT,'CHECKPOINT_CHAPTER_BOOK_MISMATCH'); END");
  db.execSQL("CREATE TRIGGER checkpoint_refs_same_book_update BEFORE UPDATE OF checkpoint_id,chapter_id ON checkpoint_refs WHEN (SELECT book_id FROM checkpoints WHERE checkpoint_id=NEW.checkpoint_id)<>(SELECT book_id FROM chapters WHERE chapter_id=NEW.chapter_id) BEGIN SELECT RAISE(ABORT,'CHECKPOINT_CHAPTER_BOOK_MISMATCH'); END");
  db.execSQL("CREATE TABLE revision_external_refs (owner_type TEXT NOT NULL,owner_id TEXT NOT NULL,revision_id TEXT NOT NULL REFERENCES revisions(revision_id) ON DELETE RESTRICT,created_at INTEGER NOT NULL,PRIMARY KEY(owner_type,owner_id,revision_id))");
  db.execSQL("CREATE INDEX idx_external_refs_revision ON revision_external_refs(revision_id)");
  db.execSQL("CREATE TABLE gc_candidates (revision_id TEXT PRIMARY KEY REFERENCES revisions(revision_id) ON DELETE CASCADE,discovered_at INTEGER NOT NULL,reason TEXT NOT NULL)");
  db.execSQL("CREATE TABLE request_runs (request_id TEXT PRIMARY KEY,retry_of_request_id TEXT REFERENCES request_runs(request_id) ON DELETE SET NULL,provider_request_id TEXT,book_id TEXT,branch_id TEXT,chapter_id TEXT,revision_id TEXT,request_type TEXT NOT NULL,model TEXT NOT NULL DEFAULT '',status TEXT NOT NULL CHECK(status IN ('RUNNING','SUCCEEDED','FAILED','CANCELLED','UNKNOWN','ABANDONED')),prompt_summary TEXT NOT NULL,material_summary TEXT NOT NULL DEFAULT '',estimated_tokens INTEGER,prompt_tokens INTEGER,completion_tokens INTEGER,total_tokens INTEGER,output_excerpt TEXT NOT NULL DEFAULT '',error_summary TEXT NOT NULL DEFAULT '',created_at INTEGER NOT NULL,dispatched_at INTEGER,finished_at INTEGER,updated_at INTEGER NOT NULL)");
  db.execSQL("CREATE INDEX idx_request_runs_time ON request_runs(created_at DESC)");
  db.execSQL("CREATE INDEX idx_request_runs_book_time ON request_runs(book_id,created_at DESC)");
  db.execSQL("CREATE INDEX idx_request_runs_status ON request_runs(status,updated_at)");
  db.execSQL("CREATE TABLE migration_meta (migration_id TEXT PRIMARY KEY,state TEXT NOT NULL CHECK(state IN ('NOT_MIGRATED','BACKUP_CREATED','DUAL_WRITE_VALIDATING','SWITCHED_TO_SQLITE','FAILED_ROLLED_BACK')),schema_version INTEGER NOT NULL,backup_path TEXT,backup_sha256 TEXT,consecutive_write_checks INTEGER NOT NULL DEFAULT 0,required_write_checks INTEGER NOT NULL DEFAULT 3,full_validation_hash TEXT,last_error TEXT,started_at INTEGER,updated_at INTEGER NOT NULL,switched_at INTEGER)");
  GenerationResults.createSchema(db);
 }

 @Override public void onUpgrade(SQLiteDatabase db,int oldVersion,int newVersion){if(oldVersion==1&&newVersion==2){GenerationResults.createSchema(db);return;}throw new SQLiteException("Unsupported database upgrade "+oldVersion+" -> "+newVersion);}
}
