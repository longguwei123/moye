package cn.moye.app;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

/** RESTRICT self references must be removed from leaves, never by updating immutable rows. */
final class RevisionCleanup {
 static void clearUnreferencedGraph(SQLiteDatabase db){
  while(true){db.execSQL("DELETE FROM revisions WHERE revision_id NOT IN (SELECT source_revision_id FROM revisions WHERE source_revision_id IS NOT NULL)");try(Cursor c=db.rawQuery("SELECT changes()",null)){c.moveToFirst();if(c.getInt(0)==0)break;}}
  try(Cursor c=db.rawQuery("SELECT 1 FROM revisions LIMIT 1",null)){if(c.moveToFirst())throw new IllegalStateException("Revision仍有引用或形成循环，拒绝清理");}
 }
 private RevisionCleanup(){}
}
