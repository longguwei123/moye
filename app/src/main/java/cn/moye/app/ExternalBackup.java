package cn.moye.app;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import org.json.JSONObject;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** SAF writes are worker operations. Success means the newly created document was read back. */
final class ExternalBackup {
 private static final AtomicBoolean WRITING=new AtomicBoolean();
 private final Context context;private final SharedPreferences prefs;
 ExternalBackup(Context context){this.context=context.getApplicationContext();prefs=this.context.getSharedPreferences("external-backup",Context.MODE_PRIVATE);}
 State status(){return new State(prefs.getString("treeUri",""),prefs.getString("directoryName",""),prefs.getBoolean("enabled",false),prefs.getLong("lastSuccessAt",0),prefs.getLong("lastAttemptAt",0),prefs.getString("lastError",""),prefs.getString("lastFileName",""),prefs.getString("lastUri",""),WRITING.get());}
 boolean shouldBackup(){State s=status();return !s.writing&&BackupPolicy.due(s.enabled,!s.treeUri.isEmpty(),System.currentTimeMillis(),s.lastSuccessAt,s.lastAttemptAt);}
 boolean hasDirectoryPermission(){String selected=status().treeUri;if(selected.isEmpty())return false;for(UriPermission permission:context.getContentResolver().getPersistedUriPermissions())if(selected.equals(permission.getUri().toString())&&permission.isReadPermission()&&permission.isWritePermission())return true;return false;}
 void setEnabled(boolean enabled)throws IOException{
  if(enabled&&!hasDirectoryPermission())throw new IOException(context.getString(R.string.backup_directory_unavailable));
  if(!prefs.edit().putBoolean("enabled",enabled).commit())throw new IOException(context.getString(R.string.backup_preferences_failed));
 }
 void selectDirectory(Uri tree,int flags)throws Exception{
  if(WRITING.get())throw new IOException(context.getString(R.string.backup_in_progress));
  if(tree==null||!DocumentsContract.isTreeUri(tree))throw new IOException(context.getString(R.string.backup_directory_unavailable));
  int grants=flags&(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
  if(grants!=(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION))throw new IOException(context.getString(R.string.backup_directory_unavailable));
  ContentResolver resolver=context.getContentResolver();resolver.takePersistableUriPermission(tree,grants);
  Uri directory=DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree));String name="";
  try(Cursor row=resolver.query(directory,new String[]{DocumentsContract.Document.COLUMN_DISPLAY_NAME,DocumentsContract.Document.COLUMN_MIME_TYPE,DocumentsContract.Document.COLUMN_FLAGS},null,null,null)){
   if(row==null||!row.moveToFirst()||!DocumentsContract.Document.MIME_TYPE_DIR.equals(row.getString(1))||(row.getLong(2)&DocumentsContract.Document.FLAG_DIR_SUPPORTS_CREATE)==0)throw new IOException(context.getString(R.string.backup_directory_unavailable));name=row.getString(0);
  }
  // Selecting a location never enables recurring writes by itself.
  if(!prefs.edit().putString("treeUri",tree.toString()).putString("directoryName",name==null?"":name).putBoolean("enabled",false).putLong("lastSuccessAt",0).putLong("lastAttemptAt",0).putString("lastFileName","").putString("lastUri","").putString("lastError","").commit())throw new IOException(context.getString(R.string.backup_preferences_failed));
 }
 Result writeSnapshot(JSONObject snapshot)throws Exception{
  if(!WRITING.compareAndSet(false,true))throw new IOException(context.getString(R.string.backup_in_progress));
  long attemptedAt=System.currentTimeMillis();
  try{
   if(!prefs.edit().putLong("lastAttemptAt",attemptedAt).commit())throw new IOException(context.getString(R.string.backup_preferences_failed));
   if(!hasDirectoryPermission())throw new IOException(context.getString(R.string.backup_directory_unavailable));
   String encoded=BackupPolicy.encode(snapshot,attemptedAt);byte[] bytes=encoded.getBytes(StandardCharsets.UTF_8);String hash=BackupPolicy.sha256(bytes);
   Uri tree=Uri.parse(status().treeUri),directory=DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree));
   String name="moye-"+new SimpleDateFormat("yyyyMMdd-HHmmss-SSS",Locale.ROOT).format(new Date(attemptedAt))+"-"+UUID.randomUUID().toString().substring(0,8)+".json";
   Uri target=DocumentsContract.createDocument(context.getContentResolver(),directory,"application/json",name);if(target==null)throw new IOException(context.getString(R.string.backup_write_failed));
   try(OutputStream out=context.getContentResolver().openOutputStream(target,"w")){if(out==null)throw new IOException(context.getString(R.string.backup_write_failed));out.write(bytes);out.flush();}
   byte[] reread;try(InputStream input=context.getContentResolver().openInputStream(target)){if(input==null)throw new IOException(context.getString(R.string.backup_verify_failed));reread=readBounded(input);}
   if(!hash.equals(BackupPolicy.sha256(reread)))throw new IOException(context.getString(R.string.backup_verify_failed));BackupPolicy.decode(new String(reread,StandardCharsets.UTF_8));
   long success=BackupPolicy.successAfterAttempt(status().lastSuccessAt,attemptedAt,true);
   if(!prefs.edit().putLong("lastSuccessAt",success).putString("lastFileName",name).putString("lastUri",target.toString()).putString("lastError","").commit())throw new IOException(context.getString(R.string.backup_preferences_failed));
   return new Result(target,name,hash,attemptedAt);
  }catch(Exception error){recordFailure(error);throw error;}finally{WRITING.set(false);}
 }
 void recordFailure(Exception error){String message=error.getMessage();if(message==null||message.trim().isEmpty())message=error.getClass().getSimpleName();prefs.edit().putString("lastError",message.substring(0,Math.min(600,message.length()))).apply();}
 private byte[] readBounded(InputStream in)throws IOException{ByteArrayOutputStream output=new ByteArrayOutputStream();byte[] buffer=new byte[8192];int n;while((n=in.read(buffer))!=-1){if(output.size()>BackupPolicy.MAX_BYTES-n)throw new IOException(context.getString(R.string.backup_too_large));output.write(buffer,0,n);}return output.toByteArray();}
 static final class Result {
  final Uri uri;final String fileName,sha256;final long createdAt;
  Result(Uri uri,String fileName,String sha256,long createdAt){this.uri=uri;this.fileName=fileName;this.sha256=sha256;this.createdAt=createdAt;}
 }
 static final class State {
  final String treeUri,directoryName,lastError,lastFileName,lastUri;final boolean enabled,writing;final long lastSuccessAt,lastAttemptAt;
  State(String treeUri,String directoryName,boolean enabled,long lastSuccessAt,long lastAttemptAt,String lastError,String lastFileName,String lastUri,boolean writing){this.treeUri=treeUri;this.directoryName=directoryName;this.enabled=enabled;this.lastSuccessAt=lastSuccessAt;this.lastAttemptAt=lastAttemptAt;this.lastError=lastError;this.lastFileName=lastFileName;this.lastUri=lastUri;this.writing=writing;}
 }
}
