package cn.moye.app;

import org.junit.Test;
import java.lang.reflect.Modifier;
import static org.junit.Assert.*;

public class StorageModelsTest {
 @Test public void sha256IsStableForUnicodeContent(){assertEquals("9497c9f696cb00dc7e515a9f05b182160b71b80f645de828d3777af34320e11a",StorageModels.sha256("墨页 revision 版本一"));assertEquals(StorageModels.sha256("正文"),StorageModels.sha256(new String("正文")));}

 @Test public void migrationCannotSkipRequiredStates(){
  assertTrue(StorageModels.MigrationPhase.NOT_MIGRATED.canMoveTo(StorageModels.MigrationPhase.BACKUP_CREATED));
  assertTrue(StorageModels.MigrationPhase.NOT_MIGRATED.canMoveTo(StorageModels.MigrationPhase.FAILED_ROLLED_BACK));
  assertFalse(StorageModels.MigrationPhase.NOT_MIGRATED.canMoveTo(StorageModels.MigrationPhase.DUAL_WRITE_VALIDATING));
  assertFalse(StorageModels.MigrationPhase.BACKUP_CREATED.canMoveTo(StorageModels.MigrationPhase.SWITCHED_TO_SQLITE));
  assertTrue(StorageModels.MigrationPhase.BACKUP_CREATED.canMoveTo(StorageModels.MigrationPhase.DUAL_WRITE_VALIDATING));
  assertTrue(StorageModels.MigrationPhase.DUAL_WRITE_VALIDATING.canMoveTo(StorageModels.MigrationPhase.SWITCHED_TO_SQLITE));
  assertTrue(StorageModels.MigrationPhase.DUAL_WRITE_VALIDATING.canMoveTo(StorageModels.MigrationPhase.FAILED_ROLLED_BACK));
  assertFalse(StorageModels.MigrationPhase.SWITCHED_TO_SQLITE.canMoveTo(StorageModels.MigrationPhase.NOT_MIGRATED));
  assertTrue(StorageModels.MigrationPhase.FAILED_ROLLED_BACK.canMoveTo(StorageModels.MigrationPhase.BACKUP_CREATED));
 }

 @Test public void unknownCannotBecomeRunningByStateTransition(){
  assertTrue(StorageModels.RequestStatus.RUNNING.canMoveTo(StorageModels.RequestStatus.UNKNOWN));
  assertTrue(StorageModels.RequestStatus.UNKNOWN.canMoveTo(StorageModels.RequestStatus.ABANDONED));
  assertFalse(StorageModels.RequestStatus.UNKNOWN.canMoveTo(StorageModels.RequestStatus.RUNNING));
  assertFalse(StorageModels.RequestStatus.UNKNOWN.canMoveTo(StorageModels.RequestStatus.SUCCEEDED));
 }

 @Test public void revisionRecordIsImmutableAndChecksHash()throws Exception{
  String text="不可原地修改的正文";StorageModels.RevisionRecord record=new StorageModels.RevisionRecord("r1","c1",text,StorageModels.sha256(text),1L,"EDIT",null);assertTrue(record.hashValid());
  for(String field:new String[]{"revisionId","chapterId","content","contentHash","createdAt","sourceKind","sourceRevisionId"})assertTrue(field+" must be final",Modifier.isFinal(StorageModels.RevisionRecord.class.getDeclaredField(field).getModifiers()));
  assertFalse(new StorageModels.RevisionRecord("r2","c1",text,StorageModels.sha256("别的正文"),2L,"EDIT","r1").hashValid());
 }
}
