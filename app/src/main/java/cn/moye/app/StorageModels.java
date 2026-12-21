package cn.moye.app;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

final class StorageModels {
 private StorageModels(){}
 static String id(){return UUID.randomUUID().toString();}
 static String sha256(String value){
  try{
   byte[] bytes=MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
   StringBuilder out=new StringBuilder(64);for(byte b:bytes)out.append(String.format(Locale.ROOT,"%02x",b&255));return out.toString();
  }catch(Exception e){throw new IllegalStateException(e);}
 }
 static void requireId(String value,String label){if(value==null||value.trim().isEmpty())throw new IllegalArgumentException(label+"不能为空");}

 enum MigrationPhase {
  NOT_MIGRATED,
  BACKUP_CREATED,
  DUAL_WRITE_VALIDATING,
  SWITCHED_TO_SQLITE,
  FAILED_ROLLED_BACK;

  boolean canMoveTo(MigrationPhase next){
   if(next==this)return next==DUAL_WRITE_VALIDATING;
   switch(this){
    case NOT_MIGRATED:return next==BACKUP_CREATED||next==FAILED_ROLLED_BACK;
    case BACKUP_CREATED:return next==DUAL_WRITE_VALIDATING||next==FAILED_ROLLED_BACK;
    case DUAL_WRITE_VALIDATING:return next==SWITCHED_TO_SQLITE||next==FAILED_ROLLED_BACK;
    case FAILED_ROLLED_BACK:return next==BACKUP_CREATED;
    default:return false;
   }
  }
 }

 enum RequestStatus {
  RUNNING,SUCCEEDED,FAILED,CANCELLED,UNKNOWN,ABANDONED;
  boolean canMoveTo(RequestStatus next){
   if(this==RUNNING)return next==SUCCEEDED||next==FAILED||next==CANCELLED||next==UNKNOWN;
   return this==UNKNOWN&&next==ABANDONED;
  }
 }

 static final class RevisionRecord {
  final String revisionId,chapterId,content,contentHash,sourceKind,sourceRevisionId;
  final long createdAt;
  RevisionRecord(String revisionId,String chapterId,String content,String contentHash,long createdAt,String sourceKind,String sourceRevisionId){
   this.revisionId=revisionId;this.chapterId=chapterId;this.content=content;this.contentHash=contentHash;this.createdAt=createdAt;this.sourceKind=sourceKind;this.sourceRevisionId=sourceRevisionId;
  }
  boolean hashValid(){return contentHash.equals(StorageModels.sha256(content));}
 }

 static final class ChapterMeta {
  final String chapterId,revisionId,title,instruction,metadataJson;
  final int ordinal;
  ChapterMeta(String chapterId,String revisionId,int ordinal,String title,String instruction,String metadataJson){
   this.chapterId=chapterId;this.revisionId=revisionId;this.ordinal=ordinal;this.title=title;this.instruction=instruction;this.metadataJson=metadataJson;
  }
 }
}
